package com.freddy.customgametabs;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lightweight snapshot of freeform clusters that should move as units. */
final class StickyGroups
{
    private static final int TOLERANCE = 3;

    private final List<LinkedHashSet<Integer>> groups;

    StickyGroups()
    {
        this.groups = new ArrayList<>();
    }

    private StickyGroups(List<LinkedHashSet<Integer>> groups)
    {
        this.groups = groups;
    }

    static StickyGroups detect(
        Map<Integer, Point> locations,
        int cellSize,
        int gap
    )
    {
        final List<Integer> tabs = new ArrayList<>(locations.keySet());
        final Map<Integer, Set<Integer>> adjacency = new LinkedHashMap<>();

        for (int tab : tabs)
        {
            adjacency.put(tab, new LinkedHashSet<>());
        }

        for (int i = 0; i < tabs.size(); i++)
        {
            final int a = tabs.get(i);
            final Point pa = locations.get(a);

            for (int j = i + 1; j < tabs.size(); j++)
            {
                final int b = tabs.get(j);
                final Point pb = locations.get(b);

                if (adjacent(pa, pb, cellSize, gap))
                {
                    adjacency.get(a).add(b);
                    adjacency.get(b).add(a);
                }
            }
        }

        final Set<Integer> visited = new LinkedHashSet<>();
        final List<LinkedHashSet<Integer>> detected = new ArrayList<>();

        for (int start : tabs)
        {
            if (!visited.add(start))
            {
                continue;
            }

            final LinkedHashSet<Integer> component = new LinkedHashSet<>();
            final ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(start);

            while (!queue.isEmpty())
            {
                final int current = queue.removeFirst();
                component.add(current);

                for (int next : adjacency.get(current))
                {
                    if (visited.add(next))
                    {
                        queue.addLast(next);
                    }
                }
            }

            if (component.size() > 1)
            {
                detected.add(component);
            }
        }

        return new StickyGroups(detected);
    }

    static StickyGroups parse(String encoded)
    {
        final StickyGroups result = new StickyGroups();
        if (encoded == null || encoded.isBlank())
        {
            return result;
        }

        final List<LinkedHashSet<Integer>> parsed = new ArrayList<>();
        for (String rawGroup : encoded.split(";"))
        {
            final LinkedHashSet<Integer> group = new LinkedHashSet<>();
            for (String rawTab : rawGroup.split(","))
            {
                try
                {
                    final int tab = Integer.parseInt(rawTab.trim());
                    if (LayoutSpec.isValidTab(tab))
                    {
                        group.add(tab);
                    }
                }
                catch (NumberFormatException ignored)
                {
                    // Ignore malformed historical/custom data.
                }
            }

            if (group.size() > 1)
            {
                parsed.add(group);
            }
        }

        return new StickyGroups(parsed);
    }

    String encode()
    {
        final StringBuilder out = new StringBuilder();
        boolean firstGroup = true;

        for (Set<Integer> group : groups)
        {
            if (!firstGroup)
            {
                out.append(';');
            }

            boolean firstTab = true;
            for (int tab : group)
            {
                if (!firstTab)
                {
                    out.append(',');
                }
                out.append(tab);
                firstTab = false;
            }

            firstGroup = false;
        }

        return out.toString();
    }

    boolean isEmpty()
    {
        return groups.isEmpty();
    }

    List<Integer> membersFor(int tabIndex)
    {
        for (Set<Integer> group : groups)
        {
            if (group.contains(tabIndex))
            {
                return new ArrayList<>(group);
            }
        }

        return Collections.singletonList(tabIndex);
    }

    StickyGroups retain(Collection<Integer> allowed)
    {
        final Set<Integer> permitted = new LinkedHashSet<>(allowed);
        final List<LinkedHashSet<Integer>> filtered = new ArrayList<>();

        for (Set<Integer> group : groups)
        {
            final LinkedHashSet<Integer> kept = new LinkedHashSet<>();
            for (int tab : group)
            {
                if (permitted.contains(tab))
                {
                    kept.add(tab);
                }
            }

            if (kept.size() > 1)
            {
                filtered.add(kept);
            }
        }

        return new StickyGroups(filtered);
    }

    List<List<Integer>> asLists()
    {
        final List<List<Integer>> out = new ArrayList<>();
        for (Set<Integer> group : groups)
        {
            out.add(new ArrayList<>(group));
        }
        return out;
    }

    /** Reflow only old, geometrically connected groups. Derive grid coordinates
     * from the original adjacency edges, not from already-resized rectangles. */
    Map<Integer, Point> reflow(Map<Integer, Point> locations, int oldCell, int oldGap,
        int newCell, int newGap, int canvasWidth, int canvasHeight)
    {
        final Map<Integer, Point> result = new LinkedHashMap<>();
        locations.forEach((tab, point) -> result.put(tab, new Point(point)));
        final int step = Math.max(1, newCell) + Math.max(0, newGap);
        if (oldCell == newCell && oldGap == newGap) return result;
        for (Set<Integer> group : groups)
        {
            final Map<Integer, Point> grid = new LinkedHashMap<>();
            final ArrayDeque<Integer> queue = new ArrayDeque<>();
            final int start = group.iterator().next();
            if (!locations.containsKey(start)) continue;
            grid.put(start, new Point());
            queue.add(start);
            while (!queue.isEmpty())
            {
                final int tab = queue.removeFirst();
                final Point origin = locations.get(tab);
                final Point cell = grid.get(tab);
                for (int next : group)
                {
                    final Point target = locations.get(next);
                    if (grid.containsKey(next) || target == null
                        || !adjacent(origin, target, oldCell, oldGap)) continue;
                    final int dx = target.x - origin.x, dy = target.y - origin.y;
                    final boolean horizontal = Math.abs(dx) > Math.abs(dy);
                    grid.put(next, new Point(cell.x + (horizontal ? Integer.signum(dx) : 0),
                        cell.y + (horizontal ? 0 : Integer.signum(dy))));
                    queue.add(next);
                }
            }
            // Do not invent relationships for invalid or ambiguous historical geometry.
            if (grid.size() != group.size() || new LinkedHashSet<>(grid.values()).size() != grid.size()) continue;
            // Reject inconsistent cycles rather than silently folding a group.
            boolean consistent = true;
            for (int a : group)
            for (int b : group)
            {
                if (a == b || !adjacent(locations.get(a), locations.get(b), oldCell, oldGap)) continue;
                final Point pa = locations.get(a), pb = locations.get(b);
                final Point ga = grid.get(a), gb = grid.get(b);
                final int dx = pb.x - pa.x, dy = pb.y - pa.y;
                final boolean horizontal = Math.abs(dx) > Math.abs(dy);
                if (gb.x - ga.x != (horizontal ? Integer.signum(dx) : 0)
                    || gb.y - ga.y != (horizontal ? 0 : Integer.signum(dy))) consistent = false;
            }
            if (!consistent) continue;
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            int gx0 = Integer.MAX_VALUE, gy0 = Integer.MAX_VALUE;
            int gx1 = Integer.MIN_VALUE, gy1 = Integer.MIN_VALUE;
            for (int tab : group)
            {
                final Point p = locations.get(tab), g = grid.get(tab);
                minX = Math.min(minX, p.x); minY = Math.min(minY, p.y);
                maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y);
                gx0 = Math.min(gx0, g.x); gy0 = Math.min(gy0, g.y);
                gx1 = Math.max(gx1, g.x); gy1 = Math.max(gy1, g.y);
            }
            final int oldWidth = maxX - minX + oldCell, oldHeight = maxY - minY + oldCell;
            final int newWidth = (gx1 - gx0) * step + newCell, newHeight = (gy1 - gy0) * step + newCell;
            final int x = preserveAnchor(minX, oldWidth, newWidth, canvasWidth);
            final int y = preserveAnchor(minY, oldHeight, newHeight, canvasHeight);
            for (int tab : group)
            {
                final Point g = grid.get(tab);
                result.put(tab, new Point(x + (g.x - gx0) * step, y + (g.y - gy0) * step));
            }
        }
        return result;
    }

    private static int preserveAnchor(int origin, int oldExtent, int newExtent, int viewport)
    {
        final ViewportPlacement.Anchor anchor = ViewportPlacement.inferAnchor(origin, oldExtent, viewport);
        // Keep intended coordinates even if the enlarged component cannot fit.
        // The existing viewport resolver handles temporary clipping as a unit.
        return origin + (anchor == ViewportPlacement.Anchor.END ? oldExtent - newExtent
            : anchor == ViewportPlacement.Anchor.CENTER ? oldExtent / 2 - newExtent / 2 : 0);
    }

    private static boolean adjacent(
        Point a,
        Point b,
        int cellSize,
        int gap
    )
    {
        final int step = Math.max(1, cellSize) + Math.max(0, gap);
        final boolean horizontal =
            Math.abs(Math.abs(a.x - b.x) - step) <= TOLERANCE
                && Math.abs(a.y - b.y) <= TOLERANCE;
        final boolean vertical =
            Math.abs(Math.abs(a.y - b.y) - step) <= TOLERANCE
                && Math.abs(a.x - b.x) <= TOLERANCE;
        return horizontal || vertical;
    }
}
