package com.freddy.customgametabs;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Real snap and cluster geometry, with only overlay bounds mocked. */
public class ClassicSnapTest
{
    @Test public void snappedTabJoinsExistingGroupAtExactConfiguredGap()
    {
        CustomGameTabsConfig config = new CustomGameTabsConfig() {};
        TabSnapManager manager = new TabSnapManager(config);
        CustomGameTabOverlay one = overlay(1, 144, 100);
        CustomGameTabOverlay two = overlay(2, 188, 100);
        TabSnapManager.SnapResult result = manager.findSnap(0, new Point(103, 102), 42,
            List.of(one, two), List.of(0));
        assertNotNull(result);
        assertEquals(1, result.targetTab);
        assertEquals(new Point(100, 100), result.location);
        Map<Integer, Point> locations = new LinkedHashMap<>();
        locations.put(0, result.location);
        locations.put(1, one.getBounds().getLocation());
        locations.put(2, two.getBounds().getLocation());
        StickyGroups group = StickyGroups.detect(locations, 42, 2);
        assertEquals(List.of(0, 1, 2), group.membersFor(0));
        assertEquals(List.of(0, 1, 2), group.membersFor(2));
        locations.replaceAll((id, point) -> new Point(point.x + 60, point.y + 80));
        assertEquals(List.of(0, 1, 2), StickyGroups.detect(locations, 42, 2).membersFor(1));
        assertEquals(new Point(160, 180), locations.get(0));
        assertEquals(new Point(248, 180), locations.get(2));
    }

    @Test public void cannotSnapOntoOwnGroupAndCanDisableSnapping()
    {
        CustomGameTabOverlay one = overlay(1, 144, 100);
        TabSnapManager manager = new TabSnapManager(new CustomGameTabsConfig() {});
        assertNull(manager.findSnap(0, new Point(103, 102), 42, List.of(one), List.of(0, 1)));
        TabSnapManager disabled = new TabSnapManager(new CustomGameTabsConfig()
        {
            @Override public boolean snapLooseButtons() { return false; }
        });
        assertNull(disabled.findSnap(0, new Point(103, 102), 42, List.of(one), List.of(0)));
    }

    private static CustomGameTabOverlay overlay(int tab, int x, int y)
    {
        CustomGameTabOverlay overlay = mock(CustomGameTabOverlay.class);
        when(overlay.getTabIndex()).thenReturn(tab);
        when(overlay.getBounds()).thenReturn(new Rectangle(x, y, 42, 42));
        return overlay;
    }
}
