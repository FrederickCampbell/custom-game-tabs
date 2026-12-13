package com.freddy.customgametabs;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.*;

public class DrawerPlacementTest
{
    @Test
    public void wrappedDirectionUsesFullTwoDimensionalFootprint()
    {
        Dimension canvas = new Dimension(765, 503);
        // Four runs fit horizontally; a 14-tab straight line does not.
        assertEquals(DrawerDirection.RIGHT, DrawerPlacement.choose(DrawerDirection.RIGHT,
            new Point(0, 0), null, 14, 84, 20, canvas));
        // Cross-axis footprint matters as well as the requested expansion axis.
        DrawerDirection result = DrawerPlacement.choose(DrawerDirection.RIGHT,
            new Point(0, 419), null, 14, 84, 20, canvas);
        assertEquals(DrawerDirection.UP, result);
        DrawerGeometry geometry = new DrawerGeometry(result, 14, 84, 20, canvas);
        Point offset = geometry.handleOffset();
        Dimension size = geometry.size();
        assertTrue(419 - offset.y + size.height <= canvas.height);
        assertTrue(size.width <= canvas.width);
    }

    @Test
    public void autoFreeformPrefersMostRoomEvenWhenSeveralDirectionsFit()
    {
        Dimension canvas = new Dimension(800, 600);
        for (boolean autoFit : new boolean[]{false, true})
        {
            assertEquals(DrawerDirection.RIGHT, DrawerPlacement.choose(DrawerDirection.AUTO,
                new Point(250, 280), null, 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.LEFT, DrawerPlacement.choose(DrawerDirection.AUTO,
                new Point(550, 280), null, 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.UP, DrawerPlacement.choose(DrawerDirection.AUTO,
                new Point(384, 450), null, 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.DOWN, DrawerPlacement.choose(DrawerDirection.AUTO,
                new Point(384, 50), null, 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.LEFT, DrawerPlacement.choose(DrawerDirection.AUTO,
                new Point(384, 284), null, 3, 32, 2, canvas, autoFit, 0));
        }
    }

    @Test
    public void autoDockPrefersRoomierPerpendicularSideWhenItFits()
    {
        Dimension canvas = new Dimension(800, 600);
        for (boolean autoFit : new boolean[]{false, true})
        {
            assertEquals(DrawerDirection.RIGHT, DrawerPlacement.choose(DrawerDirection.AUTO,
                null, new Rectangle(100, 250, 32, 100), 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.LEFT, DrawerPlacement.choose(DrawerDirection.AUTO,
                null, new Rectangle(660, 250, 32, 100), 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.DOWN, DrawerPlacement.choose(DrawerDirection.AUTO,
                null, new Rectangle(350, 100, 100, 32), 3, 32, 2, canvas, autoFit, 0));
            assertEquals(DrawerDirection.UP, DrawerPlacement.choose(DrawerDirection.AUTO,
                null, new Rectangle(350, 460, 100, 32), 3, 32, 2, canvas, autoFit, 0));
        }
    }

    @Test
    public void explicitDirectionsNeverFlipWithoutAutoFit()
    {
        for (DrawerDirection direction : new DrawerDirection[]{DrawerDirection.LEFT, DrawerDirection.RIGHT,
            DrawerDirection.UP, DrawerDirection.DOWN})
        for (Point handle : new Point[]{new Point(0, 0), new Point(768, 568)})
        {
            assertEquals(direction, DrawerPlacement.choose(direction, handle, null, 14, 32, 2,
                new Dimension(800, 600), false, 0));
        }
    }

    @Test
    public void explicitAutoFitStillPrefersRequestedDirectionWhenItFits()
    {
        Dimension canvas = new Dimension(800, 600);
        assertEquals(DrawerDirection.LEFT, DrawerPlacement.choose(DrawerDirection.LEFT,
            new Point(250, 280), null, 3, 32, 2, canvas, true, 0));
        assertEquals(DrawerDirection.RIGHT, DrawerPlacement.choose(DrawerDirection.LEFT,
            new Point(0, 280), null, 3, 32, 2, canvas, true, 0));
    }
}
