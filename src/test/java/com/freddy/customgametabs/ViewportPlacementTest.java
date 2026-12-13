package com.freddy.customgametabs;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class ViewportPlacementTest
{
    @Test public void exactOffsetsFollowThreeNativeStyleAnchors()
    {
        assertEquals(24, ViewportPlacement.resolveAxis(24, 42, 1200, 500, ViewportPlacement.Anchor.START));
        assertEquals(424, ViewportPlacement.resolveAxis(1124, 42, 1200, 500, ViewportPlacement.Anchor.END));
        assertEquals(229, ViewportPlacement.resolveAxis(579, 42, 1200, 500, ViewportPlacement.Anchor.CENTER));
        assertEquals(ViewportPlacement.Anchor.START, ViewportPlacement.inferAnchor(24, 42, 1200));
        assertEquals(ViewportPlacement.Anchor.CENTER, ViewportPlacement.inferAnchor(579, 42, 1200));
        assertEquals(ViewportPlacement.Anchor.END, ViewportPlacement.inferAnchor(1124, 42, 1200));
    }

    @Test public void impossibleFitRetainsSelectedEdgeRatherThanCollapsingOrWrapping()
    {
        assertEquals(-50, ViewportPlacement.fitAxis(-200, 150, 100, ViewportPlacement.Anchor.END));
        assertEquals(0, ViewportPlacement.fitAxis(-200, 150, 100, ViewportPlacement.Anchor.START));
        assertEquals(-25, ViewportPlacement.fitAxis(-200, 150, 100, ViewportPlacement.Anchor.CENTER));
        Rectangle parent = ViewportPlacement.rigidParent(new Dimension(100,100), new Point(-50,0),42,42);
        assertTrue(parent.contains(new Rectangle(-50,0,42,42)));
        assertNull(ViewportPlacement.rigidParent(new Dimension(100,100), new Point(20,20),42,42));
    }

    @Test public void offscreenPixelsAreNeverClickable()
    {
        TabHitRegions regions = new TabHitRegions(new Rectangle(-20,0,150,42),
            new Rectangle(95,0,42,42), Map.of(3,new Rectangle(-20,0,42,42)), new Dimension(100,100));
        assertEquals(3, regions.tabAt(0,10));
        assertEquals(-1, regions.tabAt(-1,10));
        assertTrue(regions.handleContains(99,10));
        assertFalse(regions.handleContains(100,10));
        assertFalse(regions.contains(100,10));
        assertEquals(new Point(-20,0), regions.locations().get(3));
    }

    @Test public void resizingDoesNotChangeConfiguredColumnsOrExplicitDrawerRows()
    {
        CustomGameTabsConfig cfg = new CustomGameTabsConfig() { @Override public int buttonsPerRow() { return 7; } };
        for (int width : new int[]{100, 250, 500, 1000})
        for (int height : new int[]{100, 503, 900})
        {
            assertEquals(7, DockMetrics.columns(cfg, 14, width, height));
            DrawerGeometry drawer = new DrawerGeometry(DrawerDirection.LEFT, 6,42,2,new Dimension(width,height),false,3);
            assertEquals(new Dimension(174,86),drawer.size());
            assertEquals(new Point(132,0),drawer.handleOffset());
            assertEquals(DrawerDirection.LEFT, DrawerPlacement.choose(DrawerDirection.LEFT,
                new Point(0,0), null,6,42,2,new Dimension(width,height),false,3));
        }
    }

    @Test public void sharedDockGeometryKeepsEveryConfiguredCellAndGrowthDirection()
    {
        for (DockGrowth growth : DockGrowth.values())
        for (int count = 1; count <= 14; count++)
        for (int columns = 1; columns <= count; columns++)
        {
            DockGeometry geometry = new DockGeometry(count, columns, 42, 2, 3, growth);
            assertTrue(geometry.matches(count, columns, 42, 2, 3, growth));
            java.util.Set<java.awt.geom.Rectangle2D> cells = new java.util.HashSet<>();
            for (int i = 0; i < count; i++)
            {
                java.awt.geom.Rectangle2D cell = geometry.cell(i);
                assertTrue(cells.add(cell));
                assertTrue(cell.getMinX() >= 3 && cell.getMinY() >= 3);
                assertTrue(cell.getMaxX() <= geometry.width - 3 && cell.getMaxY() <= geometry.height - 3);
            }
        }
    }

    @Test public void canonicalSnapshotRestoresAfterNarrowingAndCenterStaysCentered()
    {
        ActivityLayoutSnapshot snapshot = ActivityLayoutSnapshot.parse("2|1200|800|FREEFORM|1|0,1,2,3,4,5,6,7,8,9,10,11,12,13|MMMMMMMMMMMMMM|true|LEFT|true|false|1124,720|true|0,1|0,1080,720;1,1124,720;2,579,379");
        assertNotNull(snapshot);
        String original = snapshot.encode();
        Map<Integer,Point> smaller = snapshot.resolveLocations(500,503,42);
        assertEquals(new Point(380,423), smaller.get(0));
        assertEquals(new Point(424,423), smaller.get(1));
        assertEquals(new Point(229,230), smaller.get(2));
        Map<Integer,Point> tiny = snapshot.resolveLocations(60,503,42);
        assertEquals(44, tiny.get(1).x-tiny.get(0).x);
        assertEquals(snapshot.intendedLocations(), snapshot.resolveLocations(1200,800,42));
        assertEquals(original, snapshot.encode());
    }
}
