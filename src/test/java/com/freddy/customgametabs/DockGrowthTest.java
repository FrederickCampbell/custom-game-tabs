package com.freddy.customgametabs;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class DockGrowthTest
{
    @Test public void directionsPreserveDefaultAndMirrorAcrossGrid()
    {
        assertEquals(0, DockGrowth.RIGHT_DOWN.column(0, 3));
        assertEquals(0, DockGrowth.RIGHT_DOWN.row(0, 3, 2));
        assertEquals(2, DockGrowth.LEFT_DOWN.column(0, 3));
        assertEquals(1, DockGrowth.RIGHT_UP.row(0, 3, 2));
        assertEquals(2, DockGrowth.LEFT_UP.column(0, 3));
        assertEquals(1, DockGrowth.LEFT_UP.row(0, 3, 2));
    }

    @Test public void everyDirectionAndPartialGridHasUniqueInBoundsCells()
    {
        for (DockGrowth growth : DockGrowth.values())
        for (int count = 1; count <= 14; count++)
        for (int columns = 1; columns <= count; columns++)
        {
            int rows = (count + columns - 1) / columns;
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < count; i++)
            {
                int x = growth.column(i, columns);
                int y = growth.row(i, columns, rows);
                assertTrue(x >= 0 && x < columns);
                assertTrue(y >= 0 && y < rows);
                assertTrue(seen.add(y * columns + x));
            }
        }
    }
}
