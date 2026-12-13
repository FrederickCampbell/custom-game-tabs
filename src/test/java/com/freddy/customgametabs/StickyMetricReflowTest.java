package com.freddy.customgametabs;

import java.awt.Point;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class StickyMetricReflowTest
{
    private static ActivityLayoutSnapshot snapshot(boolean stick, String positions)
    {
        return ActivityLayoutSnapshot.parse("2|1000|800|FREEFORM|4|0,1,2,3,4,5,6,7,8,9,10,11,12,13|"
            + "MMMMMMMMMMMMMM|true|LEFT|false|true|900,700|" + stick + "||" + positions);
    }

    @Test public void changingGapThenScaleKeepsBothAxesAndMembership()
    {
        ActivityLayoutSnapshot original = snapshot(true, "0,100,100;1,144,100;2,144,144;3,800,500;4,800,544;5,400,400");
        String encoded = original.encode();
        ActivityLayoutSnapshot spaced = original.reflowMetrics(42, 2, 42, 12);
        Map<Integer, Point> p = spaced.intendedLocations();
        assertEquals(new Point(100,100), p.get(0));
        assertEquals(new Point(154,100), p.get(1));
        assertEquals(new Point(154,154), p.get(2));
        assertEquals(new Point(800,490), p.get(3));
        assertEquals(new Point(800,544), p.get(4));
        assertEquals(new Point(400,400), p.get(5));
        assertEquals(List.of(0,1,2), StickyGroups.detect(p,42,12).membersFor(1));
        assertEquals(List.of(3,4), StickyGroups.detect(p,42,12).membersFor(3));
        ActivityLayoutSnapshot larger = spaced.reflowMetrics(42,12,63,12);
        p = larger.intendedLocations();
        assertEquals(new Point(175,175), p.get(2));
        assertEquals(75, p.get(4).y-p.get(3).y);
        assertEquals(List.of(0,1,2), StickyGroups.detect(p,63,12).membersFor(0));
        assertEquals(List.of(3,4), StickyGroups.detect(p,63,12).membersFor(4));
        assertEquals(original.getDrawerHandle(), larger.getDrawerHandle());
        assertEquals(encoded, original.encode());
        assertEquals(p, ActivityLayoutSnapshot.parse(larger.encode()).intendedLocations());
        assertEquals(original.intendedLocations(), larger.reflowMetrics(63,12,42,2).intendedLocations());
    }

    @Test public void rightAndBottomAnchorsKeepTheirOriginalEdgeGapsEvenWhenNarrowed()
    {
        ActivityLayoutSnapshot original = snapshot(true, "0,870,670;1,914,670;2,914,714");
        ActivityLayoutSnapshot resized = original.reflowMetrics(42,2,84,20);
        Map<Integer, Point> p = resized.intendedLocations();
        assertEquals(new Point(872,672), p.get(2));
        assertEquals(new Point(768,568), p.get(0));
        Map<Integer, Point> narrow = resized.resolveLocations(100,90,84);
        assertEquals(104, narrow.get(1).x-narrow.get(0).x);
        assertEquals(104, narrow.get(2).y-narrow.get(1).y);
        assertEquals(List.of(0,1,2), StickyGroups.detect(narrow,84,20).membersFor(0));
        assertEquals(p, resized.resolveLocations(1000,800,84));
        assertEquals(original.intendedLocations(), resized.reflowMetrics(84,20,42,2).intendedLocations());
    }

    @Test public void looseTabsAreNotReflowedAndTurningStickOffKeepsOldCoordinates()
    {
        ActivityLayoutSnapshot original = snapshot(false, "0,100,100;1,144,100;2,300,300");
        ActivityLayoutSnapshot changed = original.reflowMetrics(42,2,84,20);
        assertEquals(original.intendedLocations(), changed.intendedLocations());
        assertTrue(changed.getStickyGroups().isEmpty());
    }

    @Test public void normalizationPreservesToleranceConnectedChainAcrossExtremeSizes()
    {
        Map<Integer,Point> original = new LinkedHashMap<>();
        for (int i=0; i<10; i++) original.put(i,new Point(20+i*14,50+i*2)); // old step 11, within tolerance
        StickyGroups groups = StickyGroups.detect(original,11,0);
        Map<Integer,Point> updated = groups.reflow(original,11,0,84,20,2000,1000);
        assertEquals(10, StickyGroups.detect(updated,84,20).membersFor(0).size());
        for (int i=1; i<10; i++)
        {
            assertEquals(104,updated.get(i).x-updated.get(i-1).x);
            assertEquals(updated.get(i-1).y,updated.get(i).y);
        }
    }

    @Test public void everySupportedSizeAndGapPairPreservesAnExactLShape()
    {
        for (int oldScale : new int[]{25,50,80,100,137,200})
        for (int newScale : new int[]{25,50,80,100,137,200})
        for (int oldGap : new int[]{0,2,12,20})
        for (int newGap : new int[]{0,2,12,20})
        {
            int oldCell=DockMetrics.buttonCellSize(oldScale), newCell=DockMetrics.buttonCellSize(newScale);
            int oldStep=oldCell+oldGap, newStep=newCell+newGap;
            Map<Integer,Point> original=Map.of(0,new Point(100,100),1,new Point(100+oldStep,100),2,new Point(100+oldStep,100+oldStep));
            StickyGroups groups=StickyGroups.detect(original,oldCell,oldGap);
            Map<Integer,Point> changed=groups.reflow(original,oldCell,oldGap,newCell,newGap,2000,1000);
            assertEquals(newStep,changed.get(1).x-changed.get(0).x);
            assertEquals(newStep,changed.get(2).y-changed.get(1).y);
            assertEquals(3,StickyGroups.detect(changed,newCell,newGap).membersFor(0).size());
        }
    }
}
