package com.freddy.customgametabs;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Drawer handle plus its temporary row/column of drawer-only tabs. */
final class DrawerOverlay extends Overlay
{
    private static final Color HANDLE_FILL = new Color(49, 38, 26, 245);
    private static final Color ARROW_GOLD = new Color(219, 166, 67);
    private static final Color ARROW_OUTLINE = new Color(79, 54, 28);
    private final DrawerAnimation animation = new DrawerAnimation();

    private final Client client;
    private final CustomGameTabsConfig config;
    private final TabIconRenderer iconRenderer;
    private final NativeTabController nativeTabController;

    private volatile TabHitRegions hitRegions = TabHitRegions.EMPTY;
    private boolean renderedThisFrame;
    private volatile boolean expanded;
    private volatile DrawerDirection effectiveDirection = DrawerDirection.LEFT;
    private volatile int hoveredTab = -1;
    private volatile boolean hoveredHandle;

    @Inject
    DrawerOverlay(
        Client client,
        CustomGameTabsConfig config,
        TabIconRenderer iconRenderer,
        NativeTabController nativeTabController
    )
    {
        this.client = client;
        this.config = config;
        this.iconRenderer = iconRenderer;
        this.nativeTabController = nativeTabController;

        setPosition(OverlayPosition.TOP_RIGHT);
        setLayer(OverlayLayer.MANUAL);
        drawAfterLayer(InterfaceID.ToplevelPreEoc.MAP_CONTAINER);
        /* Non-dynamic overlays with lower priority draw later. Keep drawer over CGT tabs. */
        setPriority(PRIORITY_HIGH);
        setSnappable(false);
        setMovable(false);
        setDragTargetable(false);
        setMinimumSize(8);
    }

    @Override
    public String getName()
    {
        return "Custom Game Tabs Drawer";
    }

    @Override
    public Rectangle getParentBounds()
    {
        if (config.autoFitDrawer()) return null;
        Rectangle bounds = getBounds();
        return ViewportPlacement.rigidParent(client.getRealDimensions(), getPreferredLocation(), bounds.width, bounds.height);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        final LayoutSpec layout = LayoutSpec.forRoot(client.getTopLevelInterfaceId());
        final List<Integer> drawerTabs = TabLayout.drawerOrder(config);

        if (client.getGameState() != GameState.LOGGED_IN
            || layout == null
            || !config.drawerEnabled()
            || drawerTabs.isEmpty())
        {
            clearBounds();
            return null;
        }

        final Map<Integer, Rectangle2D> buttonBounds = new LinkedHashMap<>();
        applyQualityHints(graphics);
        final Dimension canvas = client.getRealDimensions();
        if (canvas != null) graphics.clipRect(-getBounds().x, -getBounds().y, canvas.width, canvas.height);

        final int cell = DockMetrics.buttonCellSize(config);
        final double buttonSize = DockMetrics.buttonSizeExact(config);
        final double radius = DockMetrics.cornerRadiusExact(config);
        final double animation = animationProgress();

        /* Keep the handle at one stable local offset whether open or closed.
         * CGT owns input/movement, so a full transparent layout rectangle cannot
         * accidentally become a native RuneLite drag surface. */
        final DrawerGeometry geometry = geometry(drawerTabs.size());
        final Point handleOffset = geometry.handleOffset();
        final Dimension content = geometry.size();
        final int totalWidth = content.width;
        final int totalHeight = content.height;

        final Rectangle2D.Double localHandle = new Rectangle2D.Double(
            handleOffset.x,
            handleOffset.y,
            cell,
            cell
        );

        final Rectangle2D handleBounds = new Rectangle2D.Double(
            getBounds().x + localHandle.x,
            getBounds().y + localHandle.y,
            localHandle.width,
            localHandle.height
        );

        if (animation > 0.001)
        {
            for (int position = 0; position < drawerTabs.size(); position++)
            {
                final int tabIndex = drawerTabs.get(position);
                final Point tabOffset = geometry.tabOffset(position);
                final double animatedX = handleOffset.x
                    + (tabOffset.x - handleOffset.x) * animation;
                final double animatedY = handleOffset.y
                    + (tabOffset.y - handleOffset.y) * animation;
                final Rectangle2D.Double localBounds = new Rectangle2D.Double(
                    animatedX,
                    animatedY,
                    buttonSize,
                    buttonSize
                );

                buttonBounds.put(tabIndex, new Rectangle2D.Double(
                    getBounds().x + localBounds.x,
                    getBounds().y + localBounds.y,
                    localBounds.width,
                    localBounds.height
                ));

                final boolean selected = nativeTabController.isTabActive(tabIndex);
                final boolean hovered = hoveredTab == tabIndex;
                final int baseOpacity = selected
                    ? config.selectedOpacity()
                    : hovered ? config.hoverOpacity() : config.idleOpacity();
                final int opacity = (int) Math.round(baseOpacity * animation);

                drawButton(
                    graphics,
                    layout,
                    tabIndex,
                    localBounds,
                    selected,
                    hovered,
                    opacity,
                    radius
                );
            }
        }


        // Paint the handle last so its click target matches the visible top layer.
        drawHandle(graphics, localHandle, radius);
        renderedThisFrame = true;
        hitRegions = new TabHitRegions(null, handleBounds, buttonBounds, canvas);
        return new Dimension(Math.max(1, totalWidth), Math.max(1, totalHeight));
    }

    void setExpanded(boolean expanded)
    {
        if (this.expanded == expanded)
        {
            return;
        }
        animation.setExpanded(expanded, System.nanoTime());
        this.expanded = expanded;
        revalidate();
    }

    boolean isExpanded()
    {
        return expanded;
    }

    void setEffectiveDirection(DrawerDirection direction)
    {
        final DrawerDirection resolved = direction == null || direction == DrawerDirection.AUTO
            ? DrawerDirection.LEFT : direction;
        if (effectiveDirection != resolved)
        {
            effectiveDirection = resolved;
            revalidate();
        }
    }

    DrawerDirection getEffectiveDirection()
    {
        return effectiveDirection;
    }

    int tabAt(int x, int y)
    {
        final TabHitRegions regions = hitRegions;
        return regions.handleContains(x, y) ? -1 : regions.tabAt(x, y);
    }

    boolean handleContains(int x, int y)
    {
        return hitRegions.handleContains(x, y);
    }

    boolean containsInputSurface(int x, int y)
    {
        return hitRegions.contains(x, y);
    }

    Point getHandleLocation()
    {
        final Point location = hitRegions.handleLocation();
        if (location != null)
        {
            return location;
        }

        final Point preferred = getPreferredLocation();
        if (preferred == null)
        {
            return null;
        }
        final List<Integer> drawerTabs = TabLayout.drawerOrder(config);
        final Point offset = geometry(drawerTabs.size()).handleOffset();
        return new Point(preferred.x + offset.x, preferred.y + offset.y);
    }

    Point intendedHandleLocation()
    {
        Point preferred = getPreferredLocation();
        if (preferred == null) return getHandleLocation();
        Point offset = geometry(TabLayout.drawerOrder(config).size()).handleOffset();
        return new Point(preferred.x + offset.x, preferred.y + offset.y);
    }

    Point topLeftForHandle(Point handleLocation)
    {
        final List<Integer> drawerTabs = TabLayout.drawerOrder(config);
        final Point offset = geometry(drawerTabs.size()).handleOffset();
        return new Point(handleLocation.x - offset.x, handleLocation.y - offset.y);
    }

    Dimension contentSize()
    {
        return geometry(TabLayout.drawerOrder(config).size()).size();
    }

    private DrawerGeometry geometry(int count)
    {
        return new DrawerGeometry(effectiveDirection, count, DockMetrics.buttonCellSize(config),
            DockMetrics.gap(config), client.getRealDimensions(), config.autoFitDrawer(), config.drawerTabsPerLine());
    }

    void onMouseMoved(int x, int y)
    {
        hoveredTab = tabAt(x, y);
        hoveredHandle = handleContains(x, y);
    }

    void onMouseExited()
    {
        hoveredTab = -1;
        hoveredHandle = false;
    }

    private void drawHandle(Graphics2D graphics, Rectangle2D.Double bounds, double radius)
    {
        final float strokeWidth = DockMetrics.borderWidth(config);
        final double inset = strokeWidth / 2.0;
        final RoundRectangle2D.Double shape = new RoundRectangle2D.Double(
            bounds.x + inset,
            bounds.y + inset,
            Math.max(0.5, bounds.width - strokeWidth),
            Math.max(0.5, bounds.height - strokeWidth),
            radius,
            radius
        );

        final int opacity = hoveredHandle ? config.hoverOpacity() : Math.max(config.idleOpacity(), 70);
        if (!iconRenderer.drawSkin(graphics, config, -1, shape.getBounds2D(), expanded, hoveredHandle, opacity))
        {
            graphics.setColor(withOpacity(hoveredHandle ? config.hoverColor() : HANDLE_FILL, opacity));
            graphics.fill(shape);
            graphics.setColor(withOpacity(config.borderColor(), opacity));
            graphics.setStroke(new BasicStroke(strokeWidth));
            graphics.draw(shape);
        }

        final int cx = (int) Math.round(bounds.getCenterX());
        final int cy = (int) Math.round(bounds.getCenterY());
        final int arm = Math.max(3, (int) Math.round(bounds.width * 0.16));
        final DrawerDirection arrowDirection = expanded
            ? opposite(effectiveDirection)
            : effectiveDirection;
        final Polygon arrow = arrowPolygon(arrowDirection, cx, cy, arm);

        graphics.setColor(ARROW_OUTLINE);
        graphics.setStroke(new BasicStroke(Math.max(2f, strokeWidth + 1f)));
        graphics.drawPolygon(arrow);
        graphics.setColor(ARROW_GOLD);
        graphics.fillPolygon(arrow);
    }

    private void drawButton(
        Graphics2D graphics,
        LayoutSpec layout,
        int tabIndex,
        Rectangle2D.Double bounds,
        boolean selected,
        boolean hovered,
        int opacity,
        double radius
    )
    {
        final Color fill = selected
            ? config.selectedColor()
            : hovered ? config.hoverColor() : config.buttonColor();
        final float strokeWidth = DockMetrics.borderWidth(config);
        final double inset = strokeWidth / 2.0;
        final RoundRectangle2D.Double shape = new RoundRectangle2D.Double(
            bounds.x + inset,
            bounds.y + inset,
            Math.max(0.5, bounds.width - strokeWidth),
            Math.max(0.5, bounds.height - strokeWidth),
            radius,
            radius
        );

        if (!iconRenderer.drawSkin(graphics, config, tabIndex, shape.getBounds2D(), selected, hovered, opacity))
        {
            graphics.setColor(withOpacity(fill, opacity));
            graphics.fill(shape);
            graphics.setColor(withOpacity(selected ? config.borderColor().brighter() : config.borderColor(), opacity));
            graphics.setStroke(new BasicStroke(strokeWidth));
            graphics.draw(shape);
        }

        final Widget iconWidget = client.getWidget(layout.getIconId(tabIndex));
        iconRenderer.draw(
            graphics,
            iconWidget,
            LayoutSpec.TABS[tabIndex],
            shape.getBounds2D(),
            opacity
        );
    }

    private double animationProgress()
    {
        return animation.progress(System.nanoTime());
    }

    private static DrawerDirection opposite(DrawerDirection direction)
    {
        switch (direction)
        {
            case LEFT: return DrawerDirection.RIGHT;
            case RIGHT: return DrawerDirection.LEFT;
            case UP: return DrawerDirection.DOWN;
            case DOWN: return DrawerDirection.UP;
            default: return DrawerDirection.LEFT;
        }
    }

    private static Polygon arrowPolygon(DrawerDirection direction, int cx, int cy, int arm)
    {
        switch (direction)
        {
            case RIGHT:
                return new Polygon(
                    new int[] {cx - arm, cx - arm, cx + arm},
                    new int[] {cy - arm, cy + arm, cy},
                    3
                );
            case UP:
                return new Polygon(
                    new int[] {cx - arm, cx + arm, cx},
                    new int[] {cy + arm, cy + arm, cy - arm},
                    3
                );
            case DOWN:
                return new Polygon(
                    new int[] {cx - arm, cx + arm, cx},
                    new int[] {cy - arm, cy - arm, cy + arm},
                    3
                );
            case LEFT:
            default:
                return new Polygon(
                    new int[] {cx + arm, cx + arm, cx - arm},
                    new int[] {cy - arm, cy + arm, cy},
                    3
                );
        }
    }

    private static void applyQualityHints(Graphics2D graphics)
    {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
    }

    private static Color withOpacity(Color color, int percent)
    {
        final int alpha = Math.round(color.getAlpha() * Math.max(0, Math.min(100, percent)) / 100.0f);
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    boolean wasRenderedThisFrame()
    {
        return renderedThisFrame;
    }

    void beginFrame()
    {
        renderedThisFrame = false;
    }

    void completeFrame()
    {
        if (!renderedThisFrame)
        {
            invalidateHitRegions();
        }
    }

    void invalidateHitRegions()
    {
        renderedThisFrame = false;
        hitRegions = TabHitRegions.EMPTY;
    }

    void clearBounds()
    {
        renderedThisFrame = false;
        hitRegions = TabHitRegions.EMPTY;
        hoveredTab = -1;
        hoveredHandle = false;
    }
}
