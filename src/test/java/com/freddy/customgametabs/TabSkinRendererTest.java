package com.freddy.customgametabs;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.SpriteManager;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TabSkinRendererTest
{
    private static final int NORMAL = SpriteID.PreEocStones.MIDDLE;
    private static final int ACTIVE = SpriteID.PreEocStones.MIDDLE_SELECTED;
    private static final int ROW = InterfaceID.ToplevelPreEoc.SIDE_MOVABLE_BACKGROUND;
    private static final int STONE = InterfaceID.ToplevelPreEoc.STONE0;
    private final Client client = mock(Client.class);
    private final SpriteManager manager = mock(SpriteManager.class);
    private final Map<Integer, SpritePixels> global = new HashMap<>(), widgets = new HashMap<>();
    private final TabSkinRenderer renderer = new TabSkinRenderer(client, manager);
    private final CustomGameTabsConfig defaults = new CustomGameTabsConfig() {};
    private final CustomGameTabsConfig nativeMode = new CustomGameTabsConfig()
    {
        @Override public SkinAppearance skinAppearance() { return SkinAppearance.NATIVE; }
    };

    public TabSkinRendererTest()
    {
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
        when(client.getSpriteOverrides()).thenReturn(global);
        when(client.getWidgetSpriteOverrides()).thenReturn(widgets);
        Widget row = mock(Widget.class);
        when(row.getSpriteId()).thenReturn(NORMAL);
        when(client.getWidget(ROW)).thenReturn(row);
        when(manager.getSprite(NORMAL, 0)).thenReturn(image(Color.GRAY, 8, 8));
        when(manager.getSprite(ACTIVE, 0)).thenReturn(image(Color.RED, 8, 8));
    }

    @Test public void autoDoesNotChangeUnskinnedOrCustomColors()
    {
        assertFalse(paint(defaults, false, false, 100).painted);
        global.put(NORMAL, sprite(Color.BLUE, 8, 8, 0, 0));
        assertFalse(paint(new CustomGameTabsConfig() {
            @Override public Color buttonColor() { return Color.BLACK; }
        }, false, false, 100).painted);
        assertFalse(paint(new CustomGameTabsConfig() {
            @Override public SkinAppearance skinAppearance() { return SkinAppearance.CUSTOM; }
        }, false, false, 100).painted);
        assertEquals(Color.BLUE.getRGB(), paint(nativeMode, false, false, 100).center());
    }

    @Test public void activeAndWidgetOverridesAndRemovalAreLive()
    {
        SpritePixels blue = sprite(Color.BLUE, 8, 8, 0, 0);
        SpritePixels green = sprite(Color.GREEN, 8, 8, 0, 0);
        SpritePixels red = sprite(Color.RED, 8, 8, 0, 0);
        global.put(NORMAL, blue);
        global.put(ACTIVE, red);
        assertEquals(Color.BLUE.getRGB(), paint(defaults, false, false, 100).center());
        widgets.put(ROW, green);
        assertEquals(Color.GREEN.getRGB(), paint(defaults, false, false, 100).center());
        assertEquals(Color.RED.getRGB(), paint(defaults, true, false, 100).center());
        widgets.put(STONE, blue);
        assertEquals(Color.BLUE.getRGB(), paint(defaults, true, false, 100).center());
        paint(defaults, true, false, 100);
        verify(green, times(1)).toBufferedImage();
        widgets.clear(); global.clear();
        assertFalse(paint(defaults, false, false, 100).painted);
        assertEquals(Color.GRAY.getRGB(), paint(nativeMode, false, false, 100).center());
        assertEquals(Color.RED.getRGB(), paint(nativeMode, true, false, 100).center());
    }

    @Test public void partialSkinKeepsNormalArtAndOpacity()
    {
        global.put(NORMAL, sprite(Color.BLUE, 8, 8, 0, 0));
        assertEquals(Color.BLUE.getRGB(), paint(defaults, true, false, 100).center());
        assertEquals(128, paint(defaults, false, true, 50).center() >>> 24);
        assertEquals(0, paint(defaults, false, false, 0).center());
    }

    @Test public void paddingAndInvalidArtworkDoNotChangeBounds()
    {
        global.put(NORMAL, sprite(Color.BLUE, 8, 8, 2, 2));
        Result result = paint(defaults, false, false, 100);
        assertEquals(0, result.image.getRGB(5, 5));
        assertEquals(Color.BLUE.getRGB(), result.center());
        assertEquals(0, result.image.getRGB(44, 20));
        SpritePixels malformed = mock(SpritePixels.class);
        when(malformed.getMaxWidth()).thenReturn(9999);
        when(malformed.getMaxHeight()).thenReturn(9999);
        global.put(NORMAL, malformed);
        assertFalse(paint(defaults, false, false, 100).painted);
        verify(malformed, never()).toBufferedImage();
    }

    @Test public void wrongRootAndMissingAssetsFallBack()
    {
        when(manager.getSprite(NORMAL, 0)).thenReturn(null);
        assertFalse(paint(nativeMode, false, false, 100).painted);
        when(client.getTopLevelInterfaceId()).thenReturn(-1);
        global.put(NORMAL, sprite(Color.BLUE, 8, 8, 0, 0));
        assertFalse(paint(defaults, false, false, 100).painted);
    }

    @Test public void renderingModeDoesNotChangeOverlayGeometry()
    {
        when(client.getGameState()).thenReturn(net.runelite.api.GameState.LOGGED_IN);
        when(client.getRealDimensions()).thenReturn(new java.awt.Dimension(800, 800));
        global.put(NORMAL, sprite(Color.BLUE, 8, 8, 0, 0));
        final SkinAppearance[] mode = { SkinAppearance.CUSTOM };
        final TabLayoutMode[] layout = { TabLayoutMode.FREEFORM };
        CustomGameTabsConfig config = new CustomGameTabsConfig() {
            @Override public SkinAppearance skinAppearance() { return mode[0]; }
            @Override public TabLayoutMode layoutMode() { return layout[0]; }
            @Override public String drawerTabs() { return "3"; }
        };
        TabIconRenderer icons = new TabIconRenderer(manager, client);
        NativeTabController nativeTabs = mock(NativeTabController.class);
        CustomGameTabOverlay loose = new CustomGameTabOverlay(client, config, icons, nativeTabs, 0);
        CustomGameTabsOverlay dock = new CustomGameTabsOverlay(client, config, icons, nativeTabs);
        DrawerOverlay drawer = new DrawerOverlay(client, config, icons, nativeTabs);
        loose.getBounds().setLocation(100, 100);
        dock.getBounds().setLocation(100, 100);
        drawer.getBounds().setLocation(300, 100);
        java.awt.Dimension looseSize = render(loose);
        assertTrue(loose.contains(110, 110));
        mode[0] = SkinAppearance.NATIVE;
        assertEquals(looseSize, render(loose));
        assertTrue(loose.contains(110, 110));
        layout[0] = TabLayoutMode.DOCKED;
        mode[0] = SkinAppearance.CUSTOM;
        java.awt.Dimension dockSize = render(dock);
        java.util.Map<Integer, java.awt.Point> locations = dock.captureButtonLocations();
        java.awt.Dimension drawerSize = render(drawer);
        java.awt.Point handle = drawer.getHandleLocation();
        assertNotNull(handle);
        mode[0] = SkinAppearance.NATIVE;
        assertEquals(dockSize, render(dock));
        assertEquals(locations, dock.captureButtonLocations());
        assertEquals(drawerSize, render(drawer));
        assertEquals(handle, drawer.getHandleLocation());
        assertTrue(drawer.handleContains(handle.x + 2, handle.y + 2));
    }

    private static java.awt.Dimension render(net.runelite.client.ui.overlay.Overlay overlay)
    {
        Graphics2D g = new BufferedImage(800, 800, BufferedImage.TYPE_INT_ARGB).createGraphics();
        try { return overlay.render(g); }
        finally { g.dispose(); }
    }

    private Result paint(CustomGameTabsConfig config, boolean selected, boolean hovered, int opacity)
    {
        BufferedImage canvas = new BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        try { return new Result(renderer.paint(g, config, 0, new Rectangle2D.Double(4, 4, 36, 36), selected, hovered, opacity), canvas); }
        finally { g.dispose(); }
    }

    private static SpritePixels sprite(Color color, int w, int h, int x, int y)
    {
        SpritePixels result = mock(SpritePixels.class);
        when(result.getWidth()).thenReturn(w);
        when(result.getHeight()).thenReturn(h);
        when(result.getMaxWidth()).thenReturn(w + x * 2);
        when(result.getMaxHeight()).thenReturn(h + y * 2);
        when(result.getOffsetX()).thenReturn(x);
        when(result.getOffsetY()).thenReturn(y);
        when(result.toBufferedImage()).thenReturn(image(color, w, h));
        return result;
    }

    private static BufferedImage image(Color color, int w, int h)
    {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try { g.setColor(color); g.fillRect(0, 0, w, h); }
        finally { g.dispose(); }
        return image;
    }

    private static final class Result
    {
        final boolean painted;
        final BufferedImage image;
        Result(boolean painted, BufferedImage image) { this.painted = painted; this.image = image; }
        int center() { return image.getRGB(22, 22); }
    }
}
