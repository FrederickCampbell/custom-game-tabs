package com.freddy.customgametabs;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

/** Direction selection uses exactly the same wrapped extent as the renderer. */
final class DrawerPlacement
{
    static Point handle(DrawerDirection direction, Rectangle dock, int cell, int gap)
    {
        switch (direction)
        {
            case RIGHT: return new Point(dock.x + dock.width + gap, dock.y);
            case UP: return new Point(dock.x, dock.y - cell - gap);
            case DOWN: return new Point(dock.x, dock.y + dock.height + gap);
            default: return new Point(dock.x - cell - gap, dock.y);
        }
    }

    static DrawerDirection choose(DrawerDirection requested, Point handle, Rectangle dock,
        int count, int cell, int gap, Dimension canvas)
    {
        return choose(requested, handle, dock, count, cell, gap, canvas, true, 0);
    }

    static DrawerDirection choose(DrawerDirection requested, Point handle, Rectangle dock,
        int count, int cell, int gap, Dimension canvas, boolean autoFit, int tabsPerLine)
    {
        if (!autoFit && requested != DrawerDirection.AUTO)
        {
            return requested;
        }
        DrawerDirection[] choices = dock != null && dock.width > dock.height
            ? new DrawerDirection[] {DrawerDirection.UP, DrawerDirection.DOWN, DrawerDirection.LEFT, DrawerDirection.RIGHT}
            : new DrawerDirection[] {DrawerDirection.LEFT, DrawerDirection.RIGHT, DrawerDirection.UP, DrawerDirection.DOWN};
        if (requested != DrawerDirection.AUTO)
        {
            DrawerDirection opposite = requested == DrawerDirection.LEFT ? DrawerDirection.RIGHT
                : requested == DrawerDirection.RIGHT ? DrawerDirection.LEFT
                : requested == DrawerDirection.UP ? DrawerDirection.DOWN : DrawerDirection.UP;
            choices = new DrawerDirection[] {requested, opposite, choices[0], choices[1], choices[2], choices[3]};
        }
        // AUTO historically preferred the side with the most free space, with
        // perpendicular expansion preferred for a dock when that side fits.
        // Keep the actual wrapped footprint check, but restore that preference
        // rather than using the iteration order to break equally good fits.
        if (requested == DrawerDirection.AUTO)
        {
            choices = new DrawerDirection[] {DrawerDirection.LEFT, DrawerDirection.RIGHT,
                DrawerDirection.UP, DrawerDirection.DOWN};
        }
        DrawerDirection best = choices[0];
        long leastMovement = Long.MAX_VALUE;
        for (DrawerDirection direction : choices)
        {
            DrawerGeometry geometry = new DrawerGeometry(direction, count, cell, gap, canvas, autoFit, tabsPerLine);
            Point anchor = dock == null ? handle : handle(direction, dock, cell, gap);
            Point offset = geometry.handleOffset();
            Dimension size = geometry.size();
            int x = anchor.x - offset.x;
            int y = anchor.y - offset.y;
            int clampedX = Math.max(0, Math.min(x, Math.max(0, canvas.width - size.width)));
            int clampedY = Math.max(0, Math.min(y, Math.max(0, canvas.height - size.height)));
            long movement = Math.abs((long) x - clampedX) + Math.abs((long) y - clampedY)
                + Math.max(0, size.width - canvas.width) + Math.max(0, size.height - canvas.height);
            if (movement < leastMovement || (requested == DrawerDirection.AUTO
                && movement == leastMovement && preferAuto(direction, best, handle, dock, cell, canvas, movement == 0)))
            {
                leastMovement = movement;
                best = direction;
            }
        }
        return best;
    }

    private static boolean preferAuto(DrawerDirection candidate, DrawerDirection current,
        Point handle, Rectangle dock, int cell, Dimension canvas, boolean fits)
    {
        if (fits && dock != null)
        {
            boolean vertical = dock.height >= dock.width;
            boolean candidatePerpendicular = horizontal(candidate) == vertical;
            boolean currentPerpendicular = horizontal(current) == vertical;
            if (candidatePerpendicular != currentPerpendicular)
            {
                return candidatePerpendicular;
            }
        }
        return space(candidate, handle, dock, cell, canvas) > space(current, handle, dock, cell, canvas);
    }

    private static boolean horizontal(DrawerDirection direction)
    {
        return direction == DrawerDirection.LEFT || direction == DrawerDirection.RIGHT;
    }

    private static int space(DrawerDirection direction, Point handle, Rectangle dock, int cell, Dimension canvas)
    {
        // Original 2.3.0 available-space calculation. The movement score above
        // still includes the exact handle gap and the full two-dimensional size.
        int x = dock == null ? handle.x : dock.x;
        int y = dock == null ? handle.y : dock.y;
        switch (direction)
        {
            case LEFT: return Math.max(0, x - (dock == null ? 0 : cell));
            case RIGHT: return Math.max(0, canvas.width - x - (dock == null ? 0 : dock.width) - cell);
            case UP: return Math.max(0, y - (dock == null ? 0 : cell));
            case DOWN: return Math.max(0, canvas.height - y - (dock == null ? 0 : dock.height) - cell);
            default: throw new IllegalArgumentException("Unresolved drawer direction");
        }
    }
}
