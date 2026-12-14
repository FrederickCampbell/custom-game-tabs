package com.freddy.customgametabs;

import com.google.inject.Provides;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.PostClientTick;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.events.VarClientIntChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@PluginDescriptor(
    name = "Custom Game Tabs",
    description = "Move, resize, arrange, and style Resizable Modern game tabs",
    tags = {"tabs", "interface", "ui", "movable", "customizable"},
    configName = CustomGameTabsConfig.GROUP
)
public class CustomGameTabsPlugin extends Plugin
{
    private static final Logger log = LoggerFactory.getLogger(CustomGameTabsPlugin.class);

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private OverlayManager overlayManager;
    @Inject private ClientToolbar clientToolbar;
    @Inject private MouseManager mouseManager;
    @Inject private ConfigManager configManager;
    @Inject private TabIconRenderer iconRenderer;
    @Inject private TabSnapManager snapManager;
    @Inject private TabTooltipPresenter tooltipPresenter;
    @Inject private DrawManager drawManager;
    private final Runnable drawComplete = this::completeFrame;
    @Inject private ActivityLayoutStore activityLayoutStore;
    @Inject private NativeTabController nativeTabController;
    @Inject private CustomGameTabsOverlay dockOverlay;
    @Inject private DrawerOverlay drawerOverlay;
    @Inject private NativeTabPresentation nativeTabPresentation;
    @Inject private NativeTabMenuBridge nativeTabMenuBridge;
    @Inject private CustomGameTabsConfig config;

    private final List<CustomGameTabOverlay> looseOverlays = new CopyOnWriteArrayList<>();
    private volatile boolean running;
    private volatile boolean inputAvailable;
    private volatile long inputGeneration;
    private volatile long lifecycleGeneration;
    private volatile boolean dragCaptured;

    private volatile TabLayoutsPanel layoutsPanel;
    private volatile NavigationButton layoutsNavigation;
    private StickyGroups stickyGroups = new StickyGroups();
    private volatile boolean drawerExpanded;
    private boolean applyingActivityLayout;
    private int restoreWorkingCountdown;
    private int lastCanvasWidth = -1;
    private int lastCanvasHeight = -1;
    private int freeformCellSize = -1;
    private int freeformGap;

    private volatile boolean leftGestureCaptured;
    private volatile boolean suppressNextLeftClick;

    /* Alt-drag bookkeeping. CGT owns the entire Freeform gesture so RuneLite's
     * generic overlay mover cannot independently re-anchor one stone or leak the
     * same Alt-drag through to game-camera input. */
    private boolean altDragGesture;
    private InputViewport altDragViewport;
    private StickyGroups groupsBeforeDrag;
    private ActivityLayoutSnapshot snapshotBeforeDrag;
    private boolean altDragDrawer;
    private int altDragTab = -1;
    private int dragStartMouseX;
    private int dragStartMouseY;
    private Point dragStartDrawerHandle;
    private Map<Integer, Point> dragStartLocations = new LinkedHashMap<>();

    /* AWT callbacks must not query Widget state. Publish client-thread bounds. */
    private volatile Rectangle[] sidePanelBounds = new Rectangle[0];

    private final MouseAdapter mouseAdapter = new MouseAdapter()
    {
        @Override
        public MouseEvent mouseMoved(MouseEvent event)
        {
            if (!client.isMenuOpen())
            {
                updateHover(event.getX(), event.getY());
            }
            return event;
        }

        @Override
        public MouseEvent mouseDragged(MouseEvent event)
        {
            if (client.isMenuOpen())
            {
                return event;
            }

            if (leftGestureCaptured)
            {
                event.consume();
                return event;
            }

            if (dragCaptured)
            {
                final int x = event.getX();
                final int y = event.getY();
                final InputViewport viewport = captureInputViewport();
                queueInput(() ->
                {
                    if (validateDragViewport(viewport))
                    {
                        previewAltDrag(x, y);
                    }
                });
                event.consume();
                return event;
            }

            if (!event.isAltDown())
            {
                updateHover(event.getX(), event.getY());
            }
            return event;
        }

        @Override
        public MouseEvent mouseExited(MouseEvent event)
        {
            if (!client.isMenuOpen())
            {
                clearHover();
            }
            return event;
        }

        @Override
        public MouseEvent mousePressed(MouseEvent event)
        {
            // AWT can omit mouseClicked after a drag. Never let an old captured
            // click suppress a subsequent, unrelated native interface click.
            if (SwingUtilities.isLeftMouseButton(event))
            {
                resetClickGesture();
            }
            if (client.isMenuOpen())
            {
                resetClickGesture();
                dragCaptured = false;
                queueInput(CustomGameTabsPlugin.this::resetAltDrag);
                return event;
            }

            if (event.isAltDown() && SwingUtilities.isLeftMouseButton(event))
            {
                final int x = event.getX();
                final int y = event.getY();
                dragCaptured = !config.layoutLocked() && config.layoutMode() == TabLayoutMode.FREEFORM && ownsInputSurface(x, y);
                if (dragCaptured)
                {
                    final InputViewport viewport = captureInputViewport();
                    queueInput(() ->
                    {
                        if (viewport.sameAs(captureInputViewport()))
                        {
                            beginAltDrag(x, y);
                            if (altDragGesture)
                            {
                                altDragViewport = viewport;
                            }
                        }
                    });
                    suppressNextLeftClick = true;
                    event.consume();
                }
                return event;
            }

            dragCaptured = false;
            queueInput(CustomGameTabsPlugin.this::resetAltDrag);
            final int x = event.getX();
            final int y = event.getY();
            if (!ownsInputSurface(x, y) || !SwingUtilities.isLeftMouseButton(event))
            {
                return event;
            }

            leftGestureCaptured = true;
            suppressNextLeftClick = true;
            event.consume();

            if (drawerOverlay.handleContains(x, y))
            {
                queueInput(CustomGameTabsPlugin.this::toggleDrawer);
                return event;
            }

            final int tabIndex = tabAt(x, y);
            if (tabIndex >= 0)
            {
                final boolean fromDrawer = drawerOverlay.tabAt(x, y) == tabIndex;
                queueInput(() ->
                {
                    nativeTabController.activateTab(tabIndex);
                    if (fromDrawer && config.drawerCloseAfterSelection())
                    {
                        setDrawerExpanded(false, true);
                    }
                });
            }
            return event;
        }

        @Override
        public MouseEvent mouseReleased(MouseEvent event)
        {
            if (dragCaptured)
            {
                if (!SwingUtilities.isLeftMouseButton(event))
                {
                    return event;
                }
                final int endX = event.getX();
                final int endY = event.getY();
                final InputViewport viewport = captureInputViewport();
                dragCaptured = false;
                queueInput(() ->
                {
                    if (validateDragViewport(viewport))
                    {
                        finishAltDrag(altDragDrawer, altDragTab, dragStartMouseX, dragStartMouseY,
                            endX, endY, dragStartDrawerHandle, copyPoints(dragStartLocations));
                        resetAltDrag();
                    }
                });
                event.consume();
                return event;
            }

            if (client.isMenuOpen())
            {
                leftGestureCaptured = false;
                return event;
            }

            if (leftGestureCaptured && SwingUtilities.isLeftMouseButton(event))
            {
                leftGestureCaptured = false;
                event.consume();
            }
            return event;
        }

        @Override
        public MouseEvent mouseClicked(MouseEvent event)
        {
            if (client.isMenuOpen())
            {
                suppressNextLeftClick = false;
                return event;
            }

            if (suppressNextLeftClick && SwingUtilities.isLeftMouseButton(event))
            {
                suppressNextLeftClick = false;
                event.consume();
            }
            return event;
        }
    };

    @Override
    protected void startUp()
    {
        running = true;
        final long generation = lifecycleGeneration;
        clientThread.invoke(() ->
        {
            if (running && generation == lifecycleGeneration)
            {
                initialize();
            }
        });
    }

    private void initialize()
    {
        applyingActivityLayout = true;
        try
        {
            migrateLegacyConfiguration();
        }
        finally
        {
            applyingActivityLayout = false;
        }
        nativeTabController.startUp();
        // Reserve the first slot for RuneLite's translator (or its core overlay
        // listener when stretching is disabled), ahead of ordinary plugin listeners.
        mouseManager.registerMouseListener(1, mouseAdapter);
        drawManager.registerEveryFrameListener(drawComplete);
        tooltipPresenter.setTextSupplier(this::hoveredTooltip);
        overlayManager.add(tooltipPresenter);

        final Dimension startupDimensions = client.getRealDimensions();
        lastCanvasWidth = startupDimensions.width;
        lastCanvasHeight = startupDimensions.height;

        final ActivityLayoutSnapshot working = activityLayoutStore.loadWorking();
        if (working != null)
        {
            applyActivitySettings(working);
        }
        else
        {
            drawerExpanded = false;
            stickyGroups = new StickyGroups();
        }

        final Map<Integer, Point> positions = working != null
            && config.layoutMode() == TabLayoutMode.FREEFORM
            ? resolveLocations(working)
            : null;
        final Point drawerHandle = working != null
            && config.layoutMode() == TabLayoutMode.FREEFORM
            ? resolveDrawerHandle(working)
            : null;

        rebuildOverlays(positions, drawerHandle);
        addLayoutsNavigation();
        clientThread.invoke(nativeTabPresentation::update);
        restoreWorkingCountdown = client.getGameState() == GameState.LOGGED_IN ? 2 : 0;
    }

    @Override
    protected void shutDown()
    {
        running = false;
        lifecycleGeneration++;
        inputAvailable = false;
        inputGeneration++;
        mouseManager.unregisterMouseListener(mouseAdapter);
        drawManager.unregisterEveryFrameListener(drawComplete);
        tooltipPresenter.setTextSupplier(() -> null);
        overlayManager.remove(tooltipPresenter);
        resetClickGesture();
        dragCaptured = false;
        sidePanelBounds = new Rectangle[0];
        removeLayoutsNavigation();
        clientThread.invoke(() ->
        {
            if (client.getGameState() == GameState.LOGGED_IN)
            {
                saveWorkingSnapshot();
            }
            removeAllOverlays();
            iconRenderer.clear();
            TabLayout.clearCache();
            nativeTabController.shutDown();
            nativeTabPresentation.restoreAll();
        });
    }

    private void queueInput(Runnable action)
    {
        final long generation = inputGeneration;
        clientThread.invokeLater(() ->
        {
            if (running && generation == inputGeneration
                && client.getGameState() == GameState.LOGGED_IN
                && LayoutSpec.forRoot(client.getTopLevelInterfaceId()) != null)
            {
                action.run();
            }
        });
    }

    @Subscribe
    public void onBeforeRender(BeforeRender event)
    {
        // Retain the last visible targets while the next frame is prepared.
        dockOverlay.beginFrame();
        drawerOverlay.beginFrame();
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlay.beginFrame();
        }
        final net.runelite.api.Point mouse = client.getMouseCanvasPosition();
        if (mouse != null && !client.isMenuOpen())
        {
            updateHover(mouse.getX(), mouse.getY());
        }
    }

    private void completeFrame()
    {
        // DrawManager runs after presentation in both software and GPU rendering.
        dockOverlay.completeFrame();
        drawerOverlay.completeFrame();
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlay.completeFrame();
        }
    }

    private String hoveredTooltip()
    {
        final net.runelite.api.Point mouse = client.getMouseCanvasPosition();
        if (!config.showTooltip() || mouse == null || !ownsInputSurface(mouse.getX(), mouse.getY()))
        {
            return null;
        }
        final int x = mouse.getX();
        final int y = mouse.getY();
        int tab = -1;
        if (drawerOverlay.wasRenderedThisFrame() && drawerOverlay.containsInputSurface(x, y))
        {
            tab = drawerOverlay.tabAt(x, y);
        }
        else if (config.layoutMode() == TabLayoutMode.DOCKED && dockOverlay.wasRenderedThisFrame())
        {
            tab = dockOverlay.tabAt(x, y);
        }
        else if (config.layoutMode() == TabLayoutMode.FREEFORM)
        {
            for (int i = looseOverlays.size() - 1; i >= 0; i--)
            {
                CustomGameTabOverlay overlay = looseOverlays.get(i);
                if (overlay.wasRenderedThisFrame() && overlay.contains(x, y))
                {
                    tab = overlay.getTabIndex();
                    break;
                }
            }
        }
        return tab < 0 ? null : nativeTabController.getTabName(tab);
    }

    private void invalidateHitRegions()
    {
        dockOverlay.invalidateHitRegions();
        drawerOverlay.invalidateHitRegions();
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlay.invalidateHitRegions();
        }
    }

    @Provides
    CustomGameTabsConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(CustomGameTabsConfig.class);
    }

    @Override
    public void resetConfiguration()
    {
        activityLayoutStore.clearAll();
        stickyGroups = new StickyGroups();
        drawerExpanded = false;
        refreshLayoutsPanel();
    }

    @Subscribe
    public void onPostClientTick(PostClientTick event)
    {
        handleCanvasResize();
        refreshInputGeometry();

        if (client.getGameState() == GameState.LOGGED_IN)
        {
            nativeTabPresentation.update();

            if (config.layoutMode() == TabLayoutMode.DOCKED)
            {
                positionDrawerForDock();
            }

            if (restoreWorkingCountdown > 0)
            {
                restoreWorkingCountdown--;
                if (restoreWorkingCountdown == 0)
                {
                    restoreWorkingAfterLoadScreen();
                }
            }

            if (!activityLayoutStore.hasWorking() && hasRenderableLayout())
            {
                saveWorkingSnapshot();
            }
        }

        nativeTabController.onPostClientTick();
    }

    @Subscribe(priority = -100)
    public void onPostMenuSort(PostMenuSort event)
    {
        if (client.getGameState() != GameState.LOGGED_IN || client.isMenuOpen())
        {
            return;
        }

        final net.runelite.api.Point mouse = client.getMouseCanvasPosition();
        if (mouse == null)
        {
            return;
        }

        // PostMenuSort can run after the native side panel changes but before
        // PostClientTick republishes the bounds used by AWT mouse callbacks.
        // Read live widget geometry here on the client thread, so inventory
        // actions are never replaced using a stale side-panel exclusion.
        final LayoutSpec layout = LayoutSpec.forRoot(client.getTopLevelInterfaceId());
        if (layout == null)
        {
            return;
        }
        sidePanelBounds = layout.captureSidePanelBounds(client);

        final int x = mouse.getX();
        final int y = mouse.getY();
        nativeTabMenuBridge.prepareMenu(tabAt(x, y), ownsInputSurface(x, y));
    }

    @Subscribe
    public void onVarClientIntChanged(VarClientIntChanged event)
    {
        if (event.getIndex() == VarClientID.TOPLEVEL_PANEL)
        {
            nativeTabController.onTopLevelPanelChanged();
        }
    }

    @Subscribe
    public void onWidgetLoaded(WidgetLoaded event)
    {
        if (event.getGroupId() == InterfaceID.TOPLEVEL_PRE_EOC)
        {
            inputGeneration++;
            invalidateHitRegions();
            nativeTabPresentation.restoreAll();
            nativeTabController.onTopLevelRebuilt();
            clientThread.invokeLater(nativeTabPresentation::update);
            if (client.getGameState() == GameState.LOGGED_IN)
            {
                restoreWorkingCountdown = Math.max(restoreWorkingCountdown, 1);
            }
        }
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged event)
    {
        inputAvailable = false;
        inputGeneration++;
        invalidateHitRegions();
        clientThread.invokeLater(() ->
        {
            if (!running)
            {
                return;
            }
            nativeTabController.startUp();
            nativeTabPresentation.restoreAll();
            nativeTabPresentation.update();

            final ActivityLayoutSnapshot working = activityLayoutStore.loadWorking();
            if (working != null)
            {
                applyActivitySettings(working);
            }
            else
            {
                drawerExpanded = false;
                stickyGroups = new StickyGroups();
            }

            rebuildOverlays(
                working != null && config.layoutMode() == TabLayoutMode.FREEFORM
                    ? resolveLocations(working)
                    : null,
                working != null && config.layoutMode() == TabLayoutMode.FREEFORM
                    ? resolveDrawerHandle(working)
                    : null
            );
            restoreWorkingCountdown = client.getGameState() == GameState.LOGGED_IN ? 2 : 0;
            refreshLayoutsPanel();
        });
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        final GameState state = event.getGameState();

        /* The working snapshot is already updated whenever the user changes the
         * layout (drag, preset, state/order, drawer, etc.). Do NOT recapture it
         * while entering a loading/hop state: RuneLite may already be rebuilding
         * overlay geometry at that point, and saving then can overwrite the good
         * working layout with a transient default/top-right anchor. */
        if (state != GameState.LOGGED_IN)
        {
            inputAvailable = false;
            inputGeneration++;
            invalidateHitRegions();
            resetAltDrag();
            restoreWorkingCountdown = 0;
            sidePanelBounds = new Rectangle[0];
        }

        refreshLayoutsPanel();
        nativeTabController.onGameStateChanged(state);

        if (state == GameState.LOGGED_IN)
        {
            /* Do not restore during GameStateChanged itself. Wait for the rebuilt
             * top-level interface and overlay bounds to settle, then reapply the
             * canonical working snapshot. */
            restoreWorkingCountdown = 2;
        }
        else if (state == GameState.LOGIN_SCREEN)
        {
            nativeTabPresentation.restoreAll();
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (!CustomGameTabsConfig.GROUP.equals(event.getGroup()) || applyingActivityLayout)
        {
            return;
        }

        final String key = event.getKey();
        // Render-only global preference: never revalidate, reposition or save a layout for this.
        if ("skinAppearance".equals(key)) return;
        if ("layoutLocked".equals(key))
        {
            clientThread.invoke(() -> {
                if (!running) return;
                if (config.layoutLocked()) cancelViewportDrag();
                dockOverlay.setLayoutLocked(config.layoutLocked());
                refreshLayoutsPanel();
            });
            return;
        }
        if (ActivityLayoutStore.isNameKey(key) || ActivityLayoutStore.isSnapshotKey(key))
        {
            refreshLayoutsPanel();
            return;
        }
        clientThread.invoke(() ->
        {
            if (!running)
            {
                return;
            }
            if (config.layoutMode() == TabLayoutMode.FREEFORM
                && ("buttonScale".equals(key) || "gap".equals(key)))
            {
                applyFreeformMetricChange();
                refreshLayoutsPanel();
                return;
            }
            final Map<Integer, Point> positions = currentFreeformLocations();
            final Point handle = drawerOverlay.getHandleLocation();
            final Map<Integer, Point> dockSeed = "layoutMode".equals(key)
                && config.layoutMode() == TabLayoutMode.FREEFORM
                ? dockOverlay.captureButtonLocations()
                : new LinkedHashMap<>();

            nativeTabPresentation.update();

            if ("layoutMode".equals(key))
            {
                handleLayoutModeChange(dockSeed, handle);
            }
            else if (requiresOverlayRebuild(key))
            {
                stickyGroups = stickyGroups.retain(TabLayout.mainOrder(config));
                rebuildOverlays(seedMissingMainLocations(positions), handle);
                saveWorkingSnapshot();
            }
            else
            {
                revalidateOverlays();
                if (config.layoutMode() == TabLayoutMode.DOCKED)
                {
                    positionDrawerForDock();
                }
                else
                {
                    repositionFreeformDrawer(handle);
                }
                saveWorkingSnapshot();
            }

            refreshLayoutsPanel();
        });
    }

    private void applyFreeformMetricChange()
    {
        // The config event arrives after the value has changed. Keep the last
        // applied geometry so even coalesced size/spacing events use the old step.
        final int newCell = DockMetrics.buttonCellSize(config);
        final int newGap = DockMetrics.gap(config);
        final int oldCell = freeformCellSize;
        final int oldGap = freeformGap;
        freeformCellSize = newCell;
        freeformGap = newGap;
        if (oldCell == newCell && oldGap == newGap)
        {
            // A percentage change can leave the integer cell unchanged. Do
            // not replace live coordinates during an in-progress drag.
            nativeTabPresentation.update();
            revalidateOverlays();
            if (!altDragGesture) saveWorkingSnapshot();
            return;
        }
        cancelViewportDrag();

        final ActivityLayoutSnapshot prior = activityLayoutStore.loadWorking();
        final ActivityLayoutSnapshot captured = captureCurrentActivity();
        final ActivityLayoutSnapshot updated = captured.reflowMetrics(oldCell, oldGap, newCell, newGap);
        if (updated != captured && prior != null && prior.hasAppearance()
            && prior.getLayoutMode() == TabLayoutMode.FREEFORM
            && prior.getAppearance().getGap() == oldGap
            && DockMetrics.buttonCellSize(prior.getAppearance().getButtonScale()) == oldCell)
        {
            activityLayoutStore.saveRecovery(prior);
        }
        nativeTabPresentation.update();
        revalidateOverlays();
        stickyGroups = updated.getStickyGroups();
        applyLocations(resolveLocations(updated));
        if (config.drawerEnabled() && !TabLayout.drawerOrder(config).isEmpty())
        {
            final Point handle = resolveDrawerHandle(updated);
            repositionFreeformDrawerPreview(handle != null ? handle
                : defaultFreeformDrawerHandle(currentFreeformLocations()));
        }
        // Persist the new *intended* geometry directly; the normal save path
        // intentionally reuses old positions for non-positional settings.
        activityLayoutStore.saveWorking(updated);
    }

    private static boolean requiresOverlayRebuild(String key)
    {
        return "tabOrder".equals(key)
            || "drawerTabs".equals(key)
            || (key != null && key.startsWith("show"));
    }

    private void handleLayoutModeChange(Map<Integer, Point> dockSeed, Point drawerHandle)
    {
        if (config.layoutMode() == TabLayoutMode.FREEFORM)
        {
            final Map<Integer, Point> seed = dockSeed == null || dockSeed.isEmpty()
                ? seedMissingMainLocations(currentFreeformLocations())
                : dockSeed;
            rebuildOverlays(seedMissingMainLocations(seed), drawerHandle);
        }
        else
        {
            if (!looseOverlays.isEmpty())
            {
                saveRecoverySnapshot();
            }
            rebuildOverlays(null, drawerHandle);
        }
        saveWorkingSnapshot();
    }

    private void restoreWorkingAfterLoadScreen()
    {
        final ActivityLayoutSnapshot working = activityLayoutStore.loadWorking();
        if (working == null)
        {
            return;
        }

        /* A loading screen may cause RuneLite to re-anchor the live Overlay
         * instances. Reapply our canonical working coordinates after the new
         * top-level interface exists, rather than requiring the user to press
         * Load again. */
        if (config.layoutMode() == TabLayoutMode.FREEFORM)
        {
            applyLocations(resolveLocations(working));
            final Point handle = resolveDrawerHandle(working);
            if (handle != null)
            {
                repositionFreeformDrawerPreview(handle);
            }
        }
        else
        {
            positionDrawerForDock();
        }
    }

    private void rebuildOverlays(Map<Integer, Point> forcedLocations, Point drawerHandle)
    {
        final Point previousHandle = drawerHandle != null
            ? new Point(drawerHandle)
            : drawerOverlay.getHandleLocation();

        removeAllOverlays();
        clearHover();

        if (config.layoutMode() == TabLayoutMode.FREEFORM)
        {
            freeformCellSize = DockMetrics.buttonCellSize(config);
            freeformGap = DockMetrics.gap(config);
            for (int tabIndex : TabLayout.mainOrder(config))
            {
                final CustomGameTabOverlay overlay = new CustomGameTabOverlay(
                    client,
                    config,
                    iconRenderer,
                    nativeTabController,
                    tabIndex
                );
                looseOverlays.add(overlay);
                overlayManager.add(overlay);

                final Point location = forcedLocations == null ? null : forcedLocations.get(tabIndex);
                if (location != null)
                {
                    placeResolvedOverlay(overlay, location);
                }
            }
            stickyGroups = stickyGroups.retain(TabLayout.mainOrder(config));
        }
        else
        {
            dockOverlay.configurationChanged();
            dockOverlay.setLayoutLocked(config.layoutLocked());
            overlayManager.add(dockOverlay);
        }

        drawerOverlay.setExpanded(drawerExpanded);
        overlayManager.add(drawerOverlay);

        if (config.layoutMode() == TabLayoutMode.FREEFORM)
        {
            final Point handle = previousHandle != null
                ? previousHandle
                : defaultFreeformDrawerHandle(
                    forcedLocations == null ? currentFreeformLocations() : forcedLocations
                );
            repositionFreeformDrawer(handle);
        }
        else
        {
            positionDrawerForDock();
        }
    }

    private void revalidateOverlays()
    {
        dockOverlay.configurationChanged();
        drawerOverlay.revalidate();
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlay.revalidate();
        }
    }

    private void removeAllOverlays()
    {
        inputGeneration++;
        invalidateHitRegions();
        resetAltDrag();
        overlayManager.remove(dockOverlay);
        overlayManager.remove(drawerOverlay);
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlayManager.remove(overlay);
        }
        looseOverlays.clear();
    }

    private int tabAt(int x, int y)
    {
        if (drawerOverlay.containsInputSurface(x, y))
        {
            // The handle also occludes tabs below it; never project their menus.
            return drawerOverlay.tabAt(x, y);
        }

        if (config.layoutMode() == TabLayoutMode.DOCKED)
        {
            return dockOverlay.tabAt(x, y);
        }

        for (int index = looseOverlays.size() - 1; index >= 0; index--)
        {
            final CustomGameTabOverlay overlay = looseOverlays.get(index);
            if (overlay.contains(x, y))
            {
                return overlay.getTabIndex();
            }
        }
        return -1;
    }

    private boolean ownsInputSurface(int x, int y)
    {
        if (!running || !inputAvailable)
        {
            return false;
        }
        for (Rectangle bounds : sidePanelBounds)
        {
            if (bounds.contains(x, y))
            {
                return false;
            }
        }

        if (drawerOverlay.containsInputSurface(x, y))
        {
            return true;
        }

        return config.layoutMode() == TabLayoutMode.DOCKED
            ? dockOverlay.containsInputSurface(x, y)
            : tabAt(x, y) >= 0;
    }

    private void refreshInputGeometry()
    {
        if (client.getGameState() != GameState.LOGGED_IN)
        {
            inputAvailable = false;
            sidePanelBounds = new Rectangle[0];
            return;
        }

        final LayoutSpec layout = LayoutSpec.forRoot(client.getTopLevelInterfaceId());
        final boolean wasAvailable = inputAvailable;
        inputAvailable = layout != null;
        if (wasAvailable != inputAvailable)
        {
            refreshLayoutsPanel();
        }
        sidePanelBounds = layout == null
            ? new Rectangle[0]
            : layout.captureSidePanelBounds(client);
    }

    private void updateHover(int x, int y)
    {
        if (!ownsInputSurface(x, y))
        {
            clearHover();
            return;
        }

        drawerOverlay.onMouseMoved(x, y);
        if (drawerOverlay.containsInputSurface(x, y))
        {
            dockOverlay.onMouseExited();
            for (CustomGameTabOverlay overlay : looseOverlays)
            {
                overlay.setHovered(false);
            }
            return;
        }

        if (config.layoutMode() == TabLayoutMode.DOCKED)
        {
            dockOverlay.onMouseMoved(x, y);
            return;
        }

        final int hoveredTab = tabAt(x, y);
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlay.setHovered(overlay.getTabIndex() == hoveredTab);
        }
    }

    private void clearHover()
    {
        dockOverlay.onMouseExited();
        drawerOverlay.onMouseExited();
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            overlay.setHovered(false);
        }
    }

    private void beginAltDrag(int x, int y)
    {
        resetAltDrag();
        if (config.layoutLocked() || config.layoutMode() != TabLayoutMode.FREEFORM || !ownsInputSurface(x, y))
        {
            return;
        }

        altDragGesture = true;
        groupsBeforeDrag = stickyGroups;
        snapshotBeforeDrag = captureCurrentActivity();
        dragStartMouseX = x;
        dragStartMouseY = y;

        if (drawerOverlay.containsInputSurface(x, y))
        {
            altDragDrawer = true;
            dragStartDrawerHandle = drawerOverlay.getHandleLocation();
            if (dragStartDrawerHandle != null)
            {
                placeDrawerHandle(dragStartDrawerHandle, false);
            }
            log.debug("[CGT 2.2.2] begin drawer drag handle={}", dragStartDrawerHandle);
            return;
        }

        final int tab = tabAt(x, y);
        final CustomGameTabOverlay moving = overlayForTab(tab);
        if (moving == null)
        {
            resetAltDrag();
            return;
        }

        altDragTab = tab;
        final Map<Integer, Point> current = currentFreeformLocations();
        if (config.stickTogether())
        {
            /* Geometry is authoritative. This picks up a tab snapped/touched
             * after Stick Together was originally enabled. */
            stickyGroups = StickyGroups.detect(
                current,
                DockMetrics.buttonCellSize(config),
                DockMetrics.gap(config)
            );
        }

        final List<Integer> members = config.stickTogether()
            ? stickyGroups.membersFor(tab)
            : java.util.Collections.singletonList(tab);
        for (int member : members)
        {
            final Point point = current.get(member);
            final CustomGameTabOverlay overlay = overlayForTab(member);
            if (point != null && overlay != null)
            {
                final Point canonical = new Point(point);
                dragStartLocations.put(member, new Point(canonical));
                canonicalizeOverlayForDrag(overlay, canonical);
                overlay.setEditingHighlight(true);
            }
        }

        if (dragStartLocations.isEmpty())
        {
            resetAltDrag();
            return;
        }

        log.debug(
            "[CGT 2.2.2] begin tab drag tab={} stick={} members={}",
            tab,
            config.stickTogether(),
            dragStartLocations.keySet()
        );
    }

    private void previewAltDrag(int x, int y)
    {
        if (!altDragGesture)
        {
            return;
        }

        final int dx = x - dragStartMouseX;
        final int dy = y - dragStartMouseY;

        if (altDragDrawer)
        {
            if (dragStartDrawerHandle != null)
            {
                repositionFreeformDrawerPreview(
                    clampHandle(new Point(
                        dragStartDrawerHandle.x + dx,
                        dragStartDrawerHandle.y + dy
                    ))
                );
            }
            return;
        }

        if (altDragTab < 0 || dragStartLocations.isEmpty())
        {
            return;
        }

        final Point delta = clampedGroupDelta(dx, dy, dragStartLocations);
        for (Map.Entry<Integer, Point> entry : dragStartLocations.entrySet())
        {
            final CustomGameTabOverlay overlay = overlayForTab(entry.getKey());
            if (overlay != null)
            {
                overlay.setPreferredPosition(null);
                overlay.setPreferredLocation(new Point(
                    entry.getValue().x + delta.x,
                    entry.getValue().y + delta.y
                ));
                overlay.revalidate();
            }
        }
    }

    private void finishAltDrag(
        boolean drawer,
        int tab,
        int startX,
        int startY,
        int endX,
        int endY,
        Point drawerStart,
        Map<Integer, Point> starts
    )
    {
        if (config.layoutMode() != TabLayoutMode.FREEFORM)
        {
            return;
        }

        final int dx = endX - startX;
        final int dy = endY - startY;

        if (drawer)
        {
            if (drawerStart != null)
            {
                final Point handle = clampHandle(new Point(drawerStart.x + dx, drawerStart.y + dy));
                if (!handle.equals(drawerStart)) rememberDragUndo();
                repositionFreeformDrawer(handle);
                log.debug("[CGT 2.2.2] finish drawer drag handle={}", handle);
                saveWorkingSnapshot(false);
            }
            return;
        }

        final CustomGameTabOverlay moving = overlayForTab(tab);
        if (moving == null || starts.isEmpty())
        {
            return;
        }

        Point delta = clampedGroupDelta(dx, dy, starts);
        Map<Integer, Point> proposed = translatedLocations(starts, delta);

        if (config.snapLooseButtons())
        {
            final Point movingPoint = proposed.get(tab);
            if (movingPoint != null)
            {
                final int cell = DockMetrics.buttonCellSize(config);
                final TabSnapManager.SnapResult snap = snapManager.findSnap(
                    tab,
                    movingPoint,
                    cell,
                    looseOverlays,
                    starts.keySet()
                );
                if (snap != null)
                {
                    final int snapDx = snap.location.x - movingPoint.x;
                    final int snapDy = snap.location.y - movingPoint.y;
                    delta = clampedGroupDelta(
                        delta.x + snapDx,
                        delta.y + snapDy,
                        starts
                    );
                    proposed = translatedLocations(starts, delta);
                    log.debug(
                        "[CGT 2.2.2] snap tab={} target={} members={} desired={}",
                        tab,
                        snap.targetTab,
                        starts.keySet(),
                        snap.location
                    );
                }
            }
        }

        if (!proposed.equals(starts)) rememberDragUndo();
        for (Map.Entry<Integer, Point> entry : proposed.entrySet())
        {
            final CustomGameTabOverlay overlay = overlayForTab(entry.getKey());
            if (overlay != null)
            {
                placeOverlay(overlay, entry.getValue());
            }
        }

        final Map<Integer, Point> finalLocations = currentFreeformLocations();
        finalLocations.putAll(copyPoints(proposed));
        stickyGroups = config.stickTogether()
            ? StickyGroups.detect(
                finalLocations,
                DockMetrics.buttonCellSize(config),
                DockMetrics.gap(config)
            )
            : new StickyGroups();

        log.debug(
            "[CGT 2.2.2] finish tab drag tab={} members={} delta={} groups={}",
            tab,
            starts.keySet(),
            delta,
            stickyGroups.asLists()
        );
        saveWorkingSnapshot(false);
    }

    private void canonicalizeOverlayForDrag(CustomGameTabOverlay overlay, Point location)
    {
        overlayManager.resetOverlay(overlay);
        overlay.setPreferredPosition(null);
        overlay.setPreferredLocation(new Point(location));
        overlay.revalidate();
    }

    private static Map<Integer, Point> translatedLocations(
        Map<Integer, Point> starts,
        Point delta
    )
    {
        final Map<Integer, Point> translated = new LinkedHashMap<>();
        for (Map.Entry<Integer, Point> entry : starts.entrySet())
        {
            translated.put(
                entry.getKey(),
                new Point(entry.getValue().x + delta.x, entry.getValue().y + delta.y)
            );
        }
        return translated;
    }

    private Point clampedGroupDelta(int dx, int dy, Map<Integer, Point> starts)
    {
        final Dimension dimensions = client.getRealDimensions();
        final int cell = DockMetrics.buttonCellSize(config);
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (Point point : starts.values())
        {
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            maxX = Math.max(maxX, point.x + cell);
            maxY = Math.max(maxY, point.y + cell);
        }

        if (minX == Integer.MAX_VALUE)
        {
            return new Point(0, 0);
        }

        final int clampedX = clamp(dx, -minX, Math.max(-minX, dimensions.width - maxX));
        final int clampedY = clamp(dy, -minY, Math.max(-minY, dimensions.height - maxY));
        return new Point(clampedX, clampedY);
    }

    /** RuneLite translates events before our listener. This signature is only
     * a validity check: it must never be used to translate event coordinates. */
    private InputViewport captureInputViewport()
    {
        final Dimension logical = client.getRealDimensions();
        final boolean stretched = client.isStretchedEnabled();
        return new InputViewport(logical, stretched ? client.getStretchedDimensions() : logical, stretched);
    }

    private boolean validateDragViewport(InputViewport eventViewport)
    {
        if (!altDragGesture || altDragViewport == null)
        {
            return false;
        }
        if (!altDragViewport.sameAs(eventViewport) || !altDragViewport.sameAs(captureInputViewport()))
        {
            cancelViewportDrag();
            return false;
        }
        return true;
    }

    /** A resize or scaling toggle makes the old drag origin incomparable.
     * Restore the pre-gesture preview without committing transient coordinates.
     * AWT retains ownership of the original press until release. */
    private void cancelViewportDrag()
    {
        if (!altDragGesture)
        {
            return;
        }
        if (altDragDrawer && dragStartDrawerHandle != null)
        {
            repositionFreeformDrawerPreview(dragStartDrawerHandle);
            drawerOverlay.invalidateHitRegions();
        }
        for (Map.Entry<Integer, Point> entry : dragStartLocations.entrySet())
        {
            final CustomGameTabOverlay overlay = overlayForTab(entry.getKey());
            if (overlay != null)
            {
                overlay.setPreferredPosition(null);
                overlay.setPreferredLocation(new Point(entry.getValue()));
                overlay.getBounds().setLocation(entry.getValue());
                overlay.invalidateHitRegions();
                overlay.revalidate();
            }
        }
        if (groupsBeforeDrag != null)
        {
            stickyGroups = groupsBeforeDrag;
        }
        resetAltDrag();
    }

    private void rememberDragUndo()
    {
        if (snapshotBeforeDrag != null) activityLayoutStore.saveRecovery(snapshotBeforeDrag);
    }

    private void resetAltDrag()
    {
        for (int tab : dragStartLocations.keySet())
        {
            CustomGameTabOverlay overlay = overlayForTab(tab);
            if (overlay != null) overlay.setEditingHighlight(false);
        }
        snapshotBeforeDrag = null;
        altDragGesture = false;
        altDragViewport = null;
        groupsBeforeDrag = null;
        altDragDrawer = false;
        altDragTab = -1;
        dragStartDrawerHandle = null;
        dragStartLocations = new LinkedHashMap<>();
    }

    private void resetClickGesture()
    {
        leftGestureCaptured = false;
        suppressNextLeftClick = false;
    }

    private CustomGameTabOverlay overlayForTab(int tabIndex)
    {
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            if (overlay.getTabIndex() == tabIndex)
            {
                return overlay;
            }
        }
        return null;
    }

    private void toggleDrawer()
    {
        setDrawerExpanded(!drawerExpanded, true);
    }

    private void setDrawerExpanded(boolean expanded, boolean save)
    {
        final Point anchor = drawerOverlay.intendedHandleLocation();
        drawerExpanded = expanded;
        drawerOverlay.setExpanded(expanded);

        if (config.layoutMode() == TabLayoutMode.FREEFORM)
        {
            repositionFreeformDrawerPreview(
                anchor == null ? defaultFreeformDrawerHandle(currentFreeformLocations()) : anchor
            );
        }
        else
        {
            positionDrawerForDock();
        }

        log.debug("[CGT 2.2.2] drawer expanded={} handle={}", expanded, drawerOverlay.getHandleLocation());

        if (save)
        {
            saveWorkingSnapshot();
            refreshLayoutsPanel();
        }
    }

    private void repositionFreeformDrawer(Point requestedHandle)
    {
        if (config.layoutMode() != TabLayoutMode.FREEFORM
            || !config.drawerEnabled()
            || TabLayout.drawerOrder(config).isEmpty())
        {
            return;
        }

        final Point handle = requestedHandle == null
            ? defaultFreeformDrawerHandle(currentFreeformLocations())
            : clampHandle(requestedHandle);
        final DrawerDirection direction = resolveDrawerDirection(handle, null);
        drawerOverlay.setEffectiveDirection(direction);
        drawerOverlay.setExpanded(drawerExpanded);
        placeDrawerHandle(handle, true);
    }

    private void repositionFreeformDrawerPreview(Point requestedHandle)
    {
        if (config.layoutMode() != TabLayoutMode.FREEFORM
            || !config.drawerEnabled()
            || TabLayout.drawerOrder(config).isEmpty())
        {
            return;
        }

        final Point handle = clampHandle(requestedHandle);
        final DrawerDirection direction = resolveDrawerDirection(handle, null);
        drawerOverlay.setEffectiveDirection(direction);
        drawerOverlay.setExpanded(drawerExpanded);
        placeDrawerHandle(handle, false);
    }

    private void positionDrawerForDock()
    {
        if (config.layoutMode() != TabLayoutMode.DOCKED
            || !config.drawerEnabled()
            || TabLayout.drawerOrder(config).isEmpty())
        {
            return;
        }

        final Rectangle dock = dockOverlay.getBounds();
        if (dock == null || dock.isEmpty())
        {
            return;
        }

        final DrawerDirection direction = resolveDrawerDirection(null, dock);
        drawerOverlay.setEffectiveDirection(direction);
        drawerOverlay.setExpanded(drawerExpanded);

        final int cell = DockMetrics.buttonCellSize(config);
        final int gap = DockMetrics.gap(config);
        final Point handle = DrawerPlacement.handle(direction, dock, cell, gap);

        placeDrawerHandle(clampHandle(handle), false);
    }

    private DrawerDirection resolveDrawerDirection(Point handle, Rectangle dock)
    {
        final Point anchor = handle == null && dock == null
            ? defaultFreeformDrawerHandle(currentFreeformLocations()) : handle;
        return DrawerPlacement.choose(config.drawerDirection(), anchor, dock,
            TabLayout.drawerOrder(config).size(), DockMetrics.buttonCellSize(config),
            DockMetrics.gap(config), client.getRealDimensions(), config.autoFitDrawer(), config.drawerTabsPerLine());
    }

    private void placeDrawerHandle(Point handle, boolean persist)
    {
        final Point topLeft = drawerOverlay.topLeftForHandle(handle);
        final Dimension content = drawerOverlay.contentSize();
        final Dimension canvas = client.getRealDimensions();
        final Point clampedTopLeft = new Point(
            clamp(topLeft.x, 0, Math.max(0, canvas.width - content.width)),
            clamp(topLeft.y, 0, Math.max(0, canvas.height - content.height))
        );

        if (!config.autoFitDrawer())
        {
            // A user-selected handle is the anchor. Never move it to accommodate expansion.
            clampedTopLeft.setLocation(topLeft);
        }

        drawerOverlay.getBounds().setSize(content);
        if (persist)
        {
            overlayManager.resetOverlay(drawerOverlay);
            drawerOverlay.setPreferredPosition(null);
            drawerOverlay.setPreferredLocation(clampedTopLeft);
            drawerOverlay.revalidate();
            overlayManager.saveOverlay(drawerOverlay);
        }
        else
        {
            final Point current = drawerOverlay.getPreferredLocation();
            if (current == null || !current.equals(clampedTopLeft))
            {
                drawerOverlay.setPreferredPosition(null);
                drawerOverlay.setPreferredLocation(clampedTopLeft);
                drawerOverlay.revalidate();
            }
        }
    }

    private Point clampHandle(Point handle)
    {
        final Dimension canvas = client.getRealDimensions();
        final int cell = DockMetrics.buttonCellSize(config);
        return new Point(
            clamp(handle.x, 0, Math.max(0, canvas.width - cell)),
            clamp(handle.y, 0, Math.max(0, canvas.height - cell))
        );
    }

    private Point defaultFreeformDrawerHandle()
    {
        return defaultFreeformDrawerHandle(currentFreeformLocations());
    }

    private Point defaultFreeformDrawerHandle(Map<Integer, Point> mainLocations)
    {
        final Dimension canvas = client.getRealDimensions();
        final int cell = DockMetrics.buttonCellSize(config);
        final int gap = DockMetrics.gap(config);

        if (mainLocations != null && !mainLocations.isEmpty())
        {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (Point point : mainLocations.values())
            {
                minX = Math.min(minX, point.x);
                minY = Math.min(minY, point.y);
                maxX = Math.max(maxX, point.x + cell);
                maxY = Math.max(maxY, point.y + cell);
            }

            final Point[] candidates = new Point[]
            {
                new Point(maxX + gap, minY),
                new Point(minX - cell - gap, minY),
                new Point(minX, maxY + gap),
                new Point(minX, minY - cell - gap)
            };
            for (Point candidate : candidates)
            {
                if (candidate.x >= 0
                    && candidate.y >= 0
                    && candidate.x + cell <= canvas.width
                    && candidate.y + cell <= canvas.height)
                {
                    return candidate;
                }
            }
        }

        return new Point(Math.max(0, canvas.width - cell - 12), 12);
    }

    /* ---------- Sidebar-facing activity editor ---------- */

    TabLayoutMode getLayoutMode()
    {
        return config.layoutMode();
    }

    boolean isLayoutAvailable()
    {
        return inputAvailable;
    }

    int getButtonsPerRow()
    {
        return config.buttonsPerRow();
    }

    List<Integer> getTabOrder()
    {
        return TabLayout.fullOrder(config);
    }

    TabState getTabState(int tabIndex)
    {
        return TabLayout.state(config, tabIndex);
    }

    boolean isDrawerEnabled()
    {
        return config.drawerEnabled();
    }

    DrawerDirection getDrawerDirection()
    {
        return config.drawerDirection();
    }

    boolean isDrawerCloseAfterSelection()
    {
        return config.drawerCloseAfterSelection();
    }

    boolean isDrawerExpanded()
    {
        return drawerExpanded;
    }

    boolean isStickTogether()
    {
        return config.stickTogether();
    }

    int getButtonScale() { return config.buttonScale(); }
    int getButtonSpacing() { return config.gap(); }
    boolean isSnapButtons() { return config.snapLooseButtons(); }
    boolean isLayoutLocked() { return config.layoutLocked(); }
    void setButtonScale(int value) { if (value != config.buttonScale()) configManager.setConfiguration(CustomGameTabsConfig.GROUP, "buttonScale", clamp(value, 25, 200)); }
    void setButtonSpacing(int value) { if (value != config.gap()) configManager.setConfiguration(CustomGameTabsConfig.GROUP, "gap", clamp(value, 0, 20)); }
    void setSnapButtons(boolean value) { if (value != config.snapLooseButtons()) configManager.setConfiguration(CustomGameTabsConfig.GROUP, "snapLooseButtons", value); }
    void setLayoutLocked(boolean value) { if (value != config.layoutLocked()) configManager.setConfiguration(CustomGameTabsConfig.GROUP, "layoutLocked", value); }

    void exportLayouts(int slot, boolean all, boolean current, java.util.function.Consumer<String> result)
    {
        clientThread.invoke(() -> {
            if (!running) return;
            try
            {
                LayoutTransfer transfer;
                if (all) transfer = activityLayoutStore.exportAll();
                else if (current)
                {
                    if (!inputAvailable || !hasRenderableLayout()) { showLayoutsStatus("Log in to export current layout"); return; }
                    ActivityLayoutSnapshot snapshot = captureCurrentActivity();
                    transfer = new LayoutTransfer(false, java.util.Collections.singletonList(new LayoutTransfer.Entry(slot, "Current layout", snapshot.encode())));
                }
                else transfer = new LayoutTransfer(false, java.util.Collections.singletonList(activityLayoutStore.exportEntry(slot)));
                String text = transfer.encode();
                SwingUtilities.invokeLater(() -> { if (running) result.accept(text); });
            }
            catch (IllegalArgumentException ex) { showLayoutsStatus("Cannot export this layout"); }
        });
    }

    void importLayouts(LayoutTransfer transfer, int slot)
    {
        clientThread.invoke(() -> {
            if (!running) return;
            activityLayoutStore.importTransfer(transfer, slot);
            refreshLayoutsPanel();
            showLayoutsStatus(transfer.all ? "Imported saved layouts" : "Imported layout " + slot);
        });
    }

    void duplicateActivityPreset(int from, int to)
    {
        clientThread.invoke(() -> {
            if (!running || from == to) return;
            try
            {
                activityLayoutStore.importEntry(to, activityLayoutStore.exportEntry(from));
                refreshLayoutsPanel();
                showLayoutsStatus("Copied layout to slot " + to);
            }
            catch (IllegalArgumentException ex) { showLayoutsStatus("Cannot duplicate this layout"); }
        });
    }

    void requestTabIcons(java.util.function.Consumer<Map<Integer, BufferedImage>> result)
    {
        clientThread.invoke(() -> {
            if (!running) return;
            LayoutSpec layout = LayoutSpec.forRoot(client.getTopLevelInterfaceId());
            Map<Integer, BufferedImage> icons = new LinkedHashMap<>();
            if (layout != null)
                for (int tab = 0; tab < LayoutSpec.TABS.length; tab++)
                {
                    BufferedImage image = iconRenderer.imageFor(client.getWidget(layout.getIconId(tab)));
                    if (image != null) icons.put(tab, image);
                }
            SwingUtilities.invokeLater(() -> { if (running) result.accept(icons); });
        });
    }

    boolean isPresetOccupied(int slot) { return activityLayoutStore.isPresetOccupied(slot); }

    /** Return one freeform tab to its existing reset-grid slot, never move its neighbours. */
    void resetTabPosition(int tab)
    {
        clientThread.invoke(() -> {
            if (!running || !inputAvailable || config.layoutLocked() || config.layoutMode() != TabLayoutMode.FREEFORM) return;
            CustomGameTabOverlay overlay = overlayForTab(tab);
            if (overlay == null) return;
            Map<Integer, Point> positions = currentFreeformLocations();
            ActivityLayoutSnapshot previous = activityLayoutStore.loadWorking();
            Dimension canvas = client.getRealDimensions();
            if (previous != null && (previous.getCanvasWidth() != canvas.width || previous.getCanvasHeight() != canvas.height
                || !previous.intendedLocations().equals(positions)))
            {
                showLayoutsStatus("Restore the saved viewport before resetting a tab"); return;
            }
            Point target = buildWorkingGrid().get(tab);
            if (target == null || target.equals(positions.get(tab))) return;
            int cell = DockMetrics.buttonCellSize(config);
            Rectangle proposed = new Rectangle(target.x, target.y, cell, cell);
            if (target.x < 0 || target.y < 0 || proposed.getMaxX() > canvas.width || proposed.getMaxY() > canvas.height)
            { showLayoutsStatus("Grid slot is outside the viewport"); return; }
            for (Map.Entry<Integer, Point> entry : positions.entrySet())
                if (entry.getKey() != tab && proposed.intersects(new Rectangle(entry.getValue().x, entry.getValue().y, cell, cell)))
                { showLayoutsStatus("Grid slot is occupied; move the other tab first"); return; }
            if (config.drawerEnabled() && drawerOverlay.getBounds() != null && proposed.intersects(drawerOverlay.getBounds()))
            { showLayoutsStatus("Grid slot is occupied by the drawer"); return; }
            saveRecoverySnapshot();
            placeOverlay(overlay, target);
            positions.put(tab, target);
            stickyGroups = config.stickTogether() ? StickyGroups.detect(positions, cell, DockMetrics.gap(config)) : new StickyGroups();
            saveWorkingSnapshot(false);
            refreshLayoutsPanel();
            showLayoutsStatus("Reset tab position");
        });
    }

    void resetTabOrder()
    {
        List<Integer> order = new ArrayList<>();
        for (int tab = 0; tab < LayoutSpec.TABS.length; tab++) order.add(tab);
        configManager.setConfiguration(CustomGameTabsConfig.GROUP, "tabOrder", TabLayout.canonicalOrderString(order));
    }

    boolean hasActivityPreset(int slot)
    {
        return activityLayoutStore.hasPreset(slot);
    }

    String getActivityPresetName(int slot)
    {
        return activityLayoutStore.presetName(slot);
    }

    void renameActivityPreset(int slot, String value)
    {
        clientThread.invoke(() ->
        {
            if (!running) { return; }
            activityLayoutStore.renamePreset(slot, value);
            refreshLayoutsPanel();
            showLayoutsStatus("Renamed layout " + slot);
        });
    }

    DockGrowth getDockGrowth() { return config.dockGrowth(); }

    void setDockGrowth(DockGrowth growth)
    {
        if (growth != null && growth != config.dockGrowth())
        {
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "dockGrowth", growth.name());
        }
    }

    boolean hasPreviousLayout()
    {
        return activityLayoutStore.hasRecovery();
    }

    void setLayoutMode(TabLayoutMode mode)
    {
        if (mode != null && mode != config.layoutMode())
        {
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "layoutMode", mode.name());
        }
    }

    void setButtonsPerRow(int value)
    {
        final int bounded = clamp(value, 1, LayoutSpec.TABS.length);
        if (bounded != config.buttonsPerRow())
        {
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "buttonsAcross", bounded);
        }
    }

    void setTabState(int tabIndex, TabState state)
    {
        if (!LayoutSpec.isValidTab(tabIndex) || state == null || state == TabLayout.state(config, tabIndex))
        {
            return;
        }

        clientThread.invoke(() ->
        {
            final Map<Integer, Point> positions = currentFreeformLocations();
            final Point handle = drawerOverlay.getHandleLocation();
            final Set<Integer> drawerTabs = TabLayout.parse(config.drawerTabs());

            applyingActivityLayout = true;
            try
            {
                if (state == TabState.HIDDEN)
                {
                    configManager.setConfiguration(CustomGameTabsConfig.GROUP, TabLayout.showKey(tabIndex), false);
                    drawerTabs.remove(tabIndex);
                }
                else
                {
                    configManager.setConfiguration(CustomGameTabsConfig.GROUP, TabLayout.showKey(tabIndex), true);
                    if (state == TabState.DRAWER)
                    {
                        drawerTabs.add(tabIndex);
                    }
                    else
                    {
                        drawerTabs.remove(tabIndex);
                    }
                }
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerTabs", TabLayout.encodeTabs(drawerTabs));
            }
            finally
            {
                applyingActivityLayout = false;
            }

            stickyGroups = stickyGroups.retain(TabLayout.mainOrder(config));
            rebuildOverlays(seedMissingMainLocations(positions), handle);
            saveWorkingSnapshot();
            refreshLayoutsPanel();
        });
    }

    void moveTab(int tabIndex, int delta)
    {
        if (!LayoutSpec.isValidTab(tabIndex) || delta == 0)
        {
            return;
        }

        final List<Integer> order = TabLayout.fullOrder(config);
        final int from = order.indexOf(tabIndex);
        final int to = clamp(from + delta, 0, order.size() - 1);
        if (from < 0 || from == to)
        {
            return;
        }
        order.remove(from);
        order.add(to, tabIndex);
        configManager.setConfiguration(
            CustomGameTabsConfig.GROUP,
            "tabOrder",
            TabLayout.canonicalOrderString(order)
        );
    }

    void setDrawerEnabled(boolean enabled)
    {
        if (enabled != config.drawerEnabled())
        {
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerEnabled", enabled);
        }
    }

    void setDrawerDirection(DrawerDirection direction)
    {
        clientThread.invoke(() ->
        {
            if (direction == null || direction == config.drawerDirection())
            {
                return;
            }
            final Point handle = drawerOverlay.getHandleLocation();
            applyingActivityLayout = true;
            try
            {
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerDirection", direction.name());
            }
            finally
            {
                applyingActivityLayout = false;
            }
            if (config.layoutMode() == TabLayoutMode.FREEFORM)
            {
                repositionFreeformDrawer(handle);
            }
            else
            {
                positionDrawerForDock();
            }
            saveWorkingSnapshot();
            refreshLayoutsPanel();
        });
    }

    void setDrawerOpen(boolean open)
    {
        clientThread.invoke(() -> setDrawerExpanded(open, true));
    }

    void setDrawerCloseAfterSelection(boolean close)
    {
        if (close != config.drawerCloseAfterSelection())
        {
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerCloseAfterSelection", close);
        }
    }

    void setStickTogether(boolean stick)
    {
        if (stick == config.stickTogether())
        {
            return;
        }

        clientThread.invoke(() ->
        {
            applyingActivityLayout = true;
            try
            {
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "stickTogether", stick);
            }
            finally
            {
                applyingActivityLayout = false;
            }

            stickyGroups = stick
                ? StickyGroups.detect(
                    currentFreeformLocations(),
                    DockMetrics.buttonCellSize(config),
                    DockMetrics.gap(config)
                )
                : new StickyGroups();
            log.debug(
                "[CGT 2.2.2] stickTogether={} groups={}",
                stick,
                stickyGroups.asLists()
            );
            saveWorkingSnapshot();
            showLayoutsStatus(stick ? "Stuck snapped tabs together" : "Tabs move independently");
            refreshLayoutsPanel();
        });
    }

    void saveActivityPreset(int slot)
    {
        clientThread.invoke(() ->
        {
            final ActivityLayoutSnapshot snapshot = captureCurrentActivity();
            if (snapshot == null)
            {
                showLayoutsStatus("Nothing to save");
                return;
            }
            activityLayoutStore.savePreset(slot, snapshot);
            activityLayoutStore.saveWorking(snapshot);
            showLayoutsStatus("Saved Layout " + slot);
            refreshLayoutsPanel();
        });
    }

    void loadActivityPreset(int slot)
    {
        clientThread.invoke(() ->
        {
            final ActivityLayoutSnapshot snapshot = activityLayoutStore.loadPreset(slot);
            if (snapshot == null)
            {
                showLayoutsStatus("Layout " + slot + " is empty");
                refreshLayoutsPanel();
                return;
            }

            saveRecoverySnapshot();
            applyActivitySnapshot(snapshot);
            saveWorkingSnapshot();
            showLayoutsStatus("Loaded Layout " + slot);
            refreshLayoutsPanel();
        });
    }

    void resetWorkingLayout()
    {
        clientThread.invoke(() ->
        {
            if (config.layoutMode() != TabLayoutMode.FREEFORM || looseOverlays.isEmpty())
            {
                return;
            }
            saveRecoverySnapshot();
            applyLocations(buildWorkingGrid());
            saveWorkingSnapshot(false);
            showLayoutsStatus("Working layout reset");
            refreshLayoutsPanel();
        });
    }

    void restorePreviousLayout()
    {
        clientThread.invoke(() ->
        {
            final ActivityLayoutSnapshot snapshot = activityLayoutStore.loadRecovery();
            if (snapshot == null)
            {
                showLayoutsStatus("No previous layout");
                refreshLayoutsPanel();
                return;
            }
            applyActivitySnapshot(snapshot);
            saveWorkingSnapshot();
            showLayoutsStatus("Restored previous layout");
            refreshLayoutsPanel();
        });
    }

    /** Optional recovery of the legacy snapshot saved by the experimental RC4 upgrade. */
    boolean hasUpgradeBackup()
    {
        return ActivityLayoutSnapshot.parse(configManager.getConfiguration(
            CustomGameTabsConfig.GROUP, "modularPlacementBackupRC4Legacy")) != null;
    }

    void restoreUpgradeBackup()
    {
        clientThread.invoke(() ->
        {
            if (!running || !inputAvailable) return;
            final ActivityLayoutSnapshot snapshot = ActivityLayoutSnapshot.parse(configManager.getConfiguration(
                CustomGameTabsConfig.GROUP, "modularPlacementBackupRC4Legacy"));
            if (snapshot == null)
            {
                showLayoutsStatus("No readable upgrade backup");
                return;
            }
            saveRecoverySnapshot();
            applyActivitySnapshot(snapshot);
            refreshLayoutsPanel();
            showLayoutsStatus("Restored saved upgrade layout");
        });
    }

    private void applyActivitySnapshot(ActivityLayoutSnapshot snapshot)
    {
        applyActivitySettings(snapshot);
        final Map<Integer, Point> locations = config.layoutMode() == TabLayoutMode.FREEFORM
            ? resolveLocations(snapshot)
            : null;
        final Point handle = config.layoutMode() == TabLayoutMode.FREEFORM
            ? resolveDrawerHandle(snapshot)
            : null;
        rebuildOverlays(locations, handle);
        activityLayoutStore.saveWorking(snapshot);
    }

    private void applyActivitySettings(ActivityLayoutSnapshot snapshot)
    {
        applyingActivityLayout = true;
        try
        {
            if (snapshot.isLegacyPlacementOnly())
            {
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "layoutMode", TabLayoutMode.FREEFORM.name());
                drawerExpanded = false;
                stickyGroups = new StickyGroups();
                return;
            }

            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "layoutMode", snapshot.getLayoutMode().name());
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "buttonsAcross", snapshot.getButtonsPerRow());
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "tabOrder", TabLayout.canonicalOrderString(snapshot.getOrder()));

            final Set<Integer> drawer = new LinkedHashSet<>();
            for (int tab = 0; tab < LayoutSpec.TABS.length; tab++)
            {
                final TabState state = snapshot.getState(tab);
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, TabLayout.showKey(tab), state != TabState.HIDDEN);
                if (state == TabState.DRAWER)
                {
                    drawer.add(tab);
                }
            }
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerTabs", TabLayout.encodeTabs(drawer));
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerEnabled", snapshot.isDrawerEnabled());
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerDirection", snapshot.getDrawerDirection().name());
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "drawerCloseAfterSelection", snapshot.isDrawerCloseAfterSelection());
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, "stickTogether", snapshot.isStickTogether());

            if (snapshot.hasAppearance())
            {
                final ActivityLayoutSnapshot.Appearance appearance = snapshot.getAppearance();
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "buttonScale", appearance.getButtonScale());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "gap", appearance.getGap());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "idleOpacity", appearance.getIdleOpacity());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "hoverOpacity", appearance.getHoverOpacity());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "selectedOpacity", appearance.getSelectedOpacity());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "frameOpacity", appearance.getFrameOpacity());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "showTooltip", appearance.isShowTooltip());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "buttonColor", appearance.getButtonColor());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "hoverColor", appearance.getHoverColor());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "selectedColor", appearance.getSelectedColor());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "borderColor", appearance.getBorderColor());
                configManager.setConfiguration(CustomGameTabsConfig.GROUP, "dockGrowth", appearance.getDockGrowth().name());
            }

            drawerExpanded = snapshot.isDrawerExpanded();
            stickyGroups = snapshot.isStickTogether()
                ? snapshot.getStickyGroups().retain(TabLayout.mainOrder(config))
                : new StickyGroups();
        }
        finally
        {
            applyingActivityLayout = false;
        }
    }

    private ActivityLayoutSnapshot captureCurrentActivity()
    {
        return captureCurrentActivity(true);
    }

    private ActivityLayoutSnapshot captureCurrentActivity(boolean preservePlacement)
    {
        final Dimension dimensions = client.getRealDimensions();
        final ActivityLayoutSnapshot prior = preservePlacement ? activityLayoutStore.loadWorking() : null;
        final Map<Integer, Point> liveLocations = currentFreeformLocations();
        final Map<Integer, Point> intended = prior == null ? null : prior.intendedLocations();
        final boolean reusePlacement = prior != null
            && config.layoutMode() == TabLayoutMode.FREEFORM
            && prior.getLayoutMode() == TabLayoutMode.FREEFORM
            && intended.keySet().equals(liveLocations.keySet());
        final TabState[] states = new TabState[LayoutSpec.TABS.length];
        for (int tab = 0; tab < states.length; tab++)
        {
            states[tab] = TabLayout.state(config, tab);
        }

        return new ActivityLayoutSnapshot(
            reusePlacement ? prior.getCanvasWidth() : dimensions.width,
            reusePlacement ? prior.getCanvasHeight() : dimensions.height,
            config.layoutMode(),
            config.buttonsPerRow(),
            TabLayout.fullOrder(config),
            states,
            config.drawerEnabled(),
            config.drawerDirection(),
            config.drawerCloseAfterSelection(),
            drawerExpanded,
            reusePlacement ? prior.getDrawerHandle() : drawerOverlay.intendedHandleLocation(),
            config.stickTogether(),
            stickyGroups,
            reusePlacement ? intended : liveLocations,
            new ActivityLayoutSnapshot.Appearance(
                config.buttonScale(),
                config.gap(),
                config.idleOpacity(),
                config.hoverOpacity(),
                config.selectedOpacity(),
                config.frameOpacity(),
                config.showTooltip(),
                config.buttonColor(),
                config.hoverColor(),
                config.selectedColor(),
                config.borderColor(),
                config.dockGrowth() == DockGrowth.RIGHT_DOWN ? null : config.dockGrowth()
            )
        );
    }

    private void saveRecoverySnapshot()
    {
        final ActivityLayoutSnapshot snapshot = captureCurrentActivity();
        if (snapshot != null)
        {
            activityLayoutStore.saveRecovery(snapshot);
        }
    }

    private void saveWorkingSnapshot()
    {
        saveWorkingSnapshot(true);
    }

    private void saveWorkingSnapshot(boolean preservePlacement)
    {
        final ActivityLayoutSnapshot snapshot = captureCurrentActivity(preservePlacement);
        if (snapshot != null)
        {
            activityLayoutStore.saveWorking(snapshot);
        }
    }

    private void handleCanvasResize()
    {
        // Display-only scaling changes matter too, even if logical size is unchanged.
        if (altDragGesture && altDragViewport != null && !altDragViewport.sameAs(captureInputViewport()))
        {
            cancelViewportDrag();
        }
        final Dimension dimensions = client.getRealDimensions();
        if (dimensions == null || dimensions.width <= 0 || dimensions.height <= 0) return;
        final int width = dimensions.width;
        final int height = dimensions.height;

        if (lastCanvasWidth <= 0 || lastCanvasHeight <= 0)
        {
            lastCanvasWidth = width;
            lastCanvasHeight = height;
            return;
        }

        if (width == lastCanvasWidth && height == lastCanvasHeight)
        {
            return;
        }

        final int previousWidth = lastCanvasWidth;
        final int previousHeight = lastCanvasHeight;

        /* If a resize somehow happens during an owned Alt-drag, leave the old
         * dimensions pending. The first tick after release will then perform
         * the resize reflow instead of silently accepting transient geometry. */
        if (altDragGesture)
        {
            return;
        }

        lastCanvasWidth = width;
        lastCanvasHeight = height;

        if (client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }
        if (config.layoutMode() == TabLayoutMode.DOCKED)
        {
            dockOverlay.configurationChanged();
            return; // RuneLite retains native dock anchoring and dragging.
        }

        final ActivityLayoutSnapshot working = activityLayoutStore.loadWorking();
        if (working == null)
        {
            return;
        }

        final Map<Integer, Point> resolved = working.resolveLocations(
            width,
            height,
            DockMetrics.buttonCellSize(config)
        );
        applyLocations(resolved);

        if (config.drawerEnabled() && !TabLayout.drawerOrder(config).isEmpty())
        {
            final Point handle = resolveDrawerHandle(working);
            if (handle != null)
            {
                repositionFreeformDrawerPreview(handle);
            }
        }

        /* Keep membership from the canonical snapshot. Its geometry is
         * translated rigidly, so resizing must never dissolve a group. */
        stickyGroups = working.isStickTogether()
            ? working.getStickyGroups().retain(TabLayout.mainOrder(config))
            : new StickyGroups();

        log.debug(
            "[CGT 2.2.2] canvas resize {}x{} -> {}x{} groups={} positions={}",
            previousWidth,
            previousHeight,
            width,
            height,
            stickyGroups.asLists(),
            resolved
        );
    }

    private Map<Integer, Point> resolveLocations(ActivityLayoutSnapshot snapshot)
    {
        final Dimension dimensions = client.getRealDimensions();
        return snapshot.resolveLocations(
            dimensions.width,
            dimensions.height,
            DockMetrics.buttonCellSize(config)
        );
    }

    private Point resolveDrawerHandle(ActivityLayoutSnapshot snapshot)
    {
        final Dimension dimensions = client.getRealDimensions();
        final int cell = DockMetrics.buttonCellSize(config);
        // A saved handle is user intent, even if it matches the historical default.
        return snapshot.resolveDrawerHandle(
            dimensions.width,
            dimensions.height,
            cell
        );
    }

    private void applyLocations(Map<Integer, Point> locations)
    {
        if (locations == null || locations.isEmpty())
        {
            return;
        }
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            final Point location = locations.get(overlay.getTabIndex());
            if (location != null)
            {
                /* Resolved layouts are already clamped as whole rigid
                 * components. Never clamp each tab independently here: that
                 * is precisely what collapses a right-edge sticky group into
                 * a stack when the canvas narrows. */
                placeResolvedOverlay(overlay, location);
            }
        }
    }

    private void placeResolvedOverlay(CustomGameTabOverlay overlay, Point location)
    {
        // CGT-owned, non-movable overlays have an absolute native origin established at creation/drag.
        // RuneLite's origin setters are package-private; never use reflection to access them.
        overlay.setPreferredPosition(null);
        overlay.setPreferredLocation(new Point(location));
        overlay.getBounds().setLocation(location);
        int cell = DockMetrics.buttonCellSize(config);
        overlay.getBounds().setSize(cell, cell);
        overlay.invalidateHitRegions();
        overlay.revalidate();
    }

    private void placeOverlay(CustomGameTabOverlay overlay, Point location)
    {
        overlayManager.resetOverlay(overlay);
        overlay.setPreferredPosition(null);
        overlay.setPreferredLocation(new Point(location));
        overlay.getBounds().setLocation(location);
        overlay.invalidateHitRegions();
        overlay.revalidate();
        overlayManager.saveOverlay(overlay);
    }

    private Point clampTabLocation(Point location)
    {
        final Dimension dimensions = client.getRealDimensions();
        final int cell = DockMetrics.buttonCellSize(config);
        return new Point(
            clamp(location.x, 0, Math.max(0, dimensions.width - cell)),
            clamp(location.y, 0, Math.max(0, dimensions.height - cell))
        );
    }

    private Map<Integer, Point> currentFreeformLocations()
    {
        final Map<Integer, Point> current = new LinkedHashMap<>();
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            final Rectangle bounds = overlay.getBounds();
            if (overlay.getPreferredLocation() != null)
            {
                current.put(overlay.getTabIndex(), new Point(overlay.getPreferredLocation()));
            }
            else if (bounds != null && !bounds.isEmpty())
            {
                current.put(overlay.getTabIndex(), bounds.getLocation());
            }
        }
        return current;
    }

    private Map<Integer, Point> seedMissingMainLocations(Map<Integer, Point> existing)
    {
        final Map<Integer, Point> result = copyPoints(existing);
        final List<Integer> main = TabLayout.mainOrder(config);
        if (main.isEmpty())
        {
            return result;
        }

        int anchorX = Integer.MAX_VALUE;
        int anchorY = Integer.MAX_VALUE;
        for (Point point : result.values())
        {
            anchorX = Math.min(anchorX, point.x);
            anchorY = Math.min(anchorY, point.y);
        }
        if (anchorX == Integer.MAX_VALUE)
        {
            anchorX = Math.max(0, client.getRealDimensions().width - DockMetrics.buttonCellSize(config) - 12);
            anchorY = 12;
        }

        final int cell = DockMetrics.buttonCellSize(config);
        final int gap = DockMetrics.gap(config);
        final int columns = Math.max(1, Math.min(config.buttonsPerRow(), main.size()));
        for (int i = 0; i < main.size(); i++)
        {
            final int tab = main.get(i);
            if (!result.containsKey(tab))
            {
                result.put(
                    tab,
                    clampTabLocation(new Point(
                        anchorX + (i % columns) * (cell + gap),
                        anchorY + (i / columns) * (cell + gap)
                    ))
                );
            }
        }
        return result;
    }

    private Map<Integer, Point> buildWorkingGrid()
    {
        final Map<Integer, Point> current = currentFreeformLocations();
        final List<Integer> order = TabLayout.mainOrder(config);
        final Map<Integer, Point> result = new LinkedHashMap<>();
        if (order.isEmpty())
        {
            return result;
        }

        int anchorX = Integer.MAX_VALUE;
        int anchorY = Integer.MAX_VALUE;
        for (Point point : current.values())
        {
            anchorX = Math.min(anchorX, point.x);
            anchorY = Math.min(anchorY, point.y);
        }
        if (anchorX == Integer.MAX_VALUE)
        {
            anchorX = 0;
            anchorY = 0;
        }

        final int cell = DockMetrics.buttonCellSize(config);
        final int gap = DockMetrics.gap(config);
        final int columns = Math.max(1, Math.min(config.buttonsPerRow(), order.size()));
        final int rows = (order.size() + columns - 1) / columns;
        final int gridWidth = columns * cell + Math.max(0, columns - 1) * gap;
        final int gridHeight = rows * cell + Math.max(0, rows - 1) * gap;
        final Dimension dimensions = client.getRealDimensions();
        anchorX = clamp(anchorX, 0, Math.max(0, dimensions.width - gridWidth));
        anchorY = clamp(anchorY, 0, Math.max(0, dimensions.height - gridHeight));

        for (int i = 0; i < order.size(); i++)
        {
            result.put(
                order.get(i),
                new Point(
                    anchorX + (i % columns) * (cell + gap),
                    anchorY + (i / columns) * (cell + gap)
                )
            );
        }
        return result;
    }

    private boolean hasRenderableLayout()
    {
        if (config.layoutMode() == TabLayoutMode.DOCKED)
        {
            return dockOverlay.getBounds() != null && !dockOverlay.getBounds().isEmpty();
        }
        if (looseOverlays.isEmpty())
        {
            return TabLayout.mainOrder(config).isEmpty();
        }
        for (CustomGameTabOverlay overlay : looseOverlays)
        {
            if (overlay.getBounds() == null || overlay.getBounds().isEmpty())
            {
                return false;
            }
        }
        return true;
    }

    private static Map<Integer, Point> copyPoints(Map<Integer, Point> source)
    {
        final Map<Integer, Point> copy = new LinkedHashMap<>();
        if (source != null)
        {
            for (Map.Entry<Integer, Point> entry : source.entrySet())
            {
                if (entry.getValue() != null)
                {
                    copy.put(entry.getKey(), new Point(entry.getValue()));
                }
            }
        }
        return copy;
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }

    private void addLayoutsNavigation()
    {
        if (!SwingUtilities.isEventDispatchThread())
        {
            SwingUtilities.invokeLater(this::addLayoutsNavigation);
            return;
        }
        if (!running || layoutsNavigation != null)
        {
            return;
        }

        layoutsPanel = new TabLayoutsPanel(this);
        final BufferedImage icon = TabLayoutsPanel.createNavigationIcon();
        layoutsNavigation = NavigationButton.builder()
            .tooltip("Tab Layouts")
            .icon(icon)
            .priority(6)
            .panel(layoutsPanel)
            .build();
        clientToolbar.addNavigation(layoutsNavigation);
        refreshLayoutsPanel();
    }

    private void removeLayoutsNavigation()
    {
        if (!SwingUtilities.isEventDispatchThread())
        {
            SwingUtilities.invokeLater(this::removeLayoutsNavigation);
            return;
        }
        if (layoutsNavigation != null)
        {
            clientToolbar.removeNavigation(layoutsNavigation);
        }
        layoutsNavigation = null;
        layoutsPanel = null;
    }

    private void refreshLayoutsPanel()
    {
        final TabLayoutsPanel panel = layoutsPanel;
        if (panel != null)
        {
            panel.refresh();
        }
    }

    private void showLayoutsStatus(String text)
    {
        final TabLayoutsPanel panel = layoutsPanel;
        if (panel != null)
        {
            panel.showStatus(text);
        }
    }
    private void migrateLegacyConfiguration()
    {
        migrateColumns();
        migrateHiddenButtons();
        migrateLayoutMode();
        migrateButtonScale();
        migrateDefaultColors();
        removeObsoleteInterfaceSettings();
    }

    private void removeObsoleteInterfaceSettings()
    {
        final String[] keys =
        {
            "scaleSidePanel",
            "sidePanelScale",
            "useGlobalUiScale",
            "globalUiMagnification",
            "keepSidePanelOpen",
            "restoreLastSidePanel",
            "lastSidePanelTab",
            "hideVanillaRail",
            "snapLinks",
            "columns",
            "hiddenTabs",
            "layoutStyle",
            "buttonSize"
        };

        for (String key : keys)
        {
            configManager.unsetConfiguration(
                CustomGameTabsConfig.GROUP,
                key
            );
        }
    }

    private void migrateColumns()
    {
        if (
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonsAcross"
            ) != null
        )
        {
            return;
        }

        final String oldColumns =
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                "columns"
            );

        if ("ONE".equalsIgnoreCase(oldColumns))
        {
            configManager.setConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonsAcross",
                1
            );
        }
        else if ("TWO".equalsIgnoreCase(oldColumns))
        {
            configManager.setConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonsAcross",
                2
            );
        }
        else if (
            oldColumns != null
                && oldColumns.matches("\\d+")
        )
        {
            configManager.setConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonsAcross",
                oldColumns
            );
        }
    }

    private void migrateHiddenButtons()
    {
        final String hidden =
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                "hiddenTabs"
            );

        if (hidden == null || hidden.isBlank())
        {
            return;
        }

        for (int tabIndex : TabLayout.parse(hidden))
        {
            final String key = TabLayout.showKey(tabIndex);

            if (
                configManager.getConfiguration(
                    CustomGameTabsConfig.GROUP,
                    key
                ) == null
            )
            {
                configManager.setConfiguration(
                    CustomGameTabsConfig.GROUP,
                    key,
                    false
                );
            }
        }
    }

    private void migrateLayoutMode()
    {
        final String existingMode =
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                "layoutMode"
            );

        if (existingMode == null)
        {
            final String separate =
                configManager.getConfiguration(
                    CustomGameTabsConfig.GROUP,
                    "moveSeparately"
                );
            final String oldMode =
                configManager.getConfiguration(
                    CustomGameTabsConfig.GROUP,
                    "layoutStyle"
                );

            final boolean freeform =
                "true".equalsIgnoreCase(separate)
                    || "MOVE_ONE_BY_ONE".equalsIgnoreCase(oldMode);

            configManager.setConfiguration(
                CustomGameTabsConfig.GROUP,
                "layoutMode",
                freeform
                    ? TabLayoutMode.FREEFORM.name()
                    : TabLayoutMode.DOCKED.name()
            );
        }

        configManager.unsetConfiguration(
            CustomGameTabsConfig.GROUP,
            "moveSeparately"
        );
    }

    private void migrateButtonScale()
    {
        final String raw =
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonScale"
            );

        if (raw != null && raw.matches("\\d+"))
        {
            final int value = Math.max(
                25,
                Math.min(200, Integer.parseInt(raw))
            );

            if (!raw.equals(Integer.toString(value)))
            {
                configManager.setConfiguration(
                    CustomGameTabsConfig.GROUP,
                    "buttonScale",
                    value
                );
            }

            return;
        }

        if (raw != null && raw.matches("PERCENT_\\d+"))
        {
            final int value = Math.max(
                25,
                Math.min(
                    200,
                    Integer.parseInt(
                        raw.substring("PERCENT_".length())
                    )
                )
            );

            configManager.setConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonScale",
                value
            );
            return;
        }

        final String oldSize =
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                "buttonSize"
            );

        int legacyPixels = 42;

        if (oldSize != null)
        {
            try
            {
                legacyPixels = Integer.parseInt(oldSize);
            }
            catch (NumberFormatException ignored)
            {
                legacyPixels = 42;
            }
        }

        final int estimatedPercent = Math.round(
            legacyPixels * 100.0f / 42.0f
        );

        configManager.setConfiguration(
            CustomGameTabsConfig.GROUP,
            "buttonScale",
            Math.max(25, Math.min(200, estimatedPercent))
        );
    }

    private void migrateDefaultColors()
    {
        migrateDefaultColor(
            "buttonColor",
            new java.awt.Color(41, 38, 32, 230),
            new java.awt.Color(49, 38, 26, 238)
        );
        migrateDefaultColor(
            "hoverColor",
            new java.awt.Color(75, 64, 45, 240),
            new java.awt.Color(82, 62, 36, 246)
        );
        migrateDefaultColor(
            "selectedColor",
            new java.awt.Color(97, 76, 39, 245),
            new java.awt.Color(112, 82, 35, 250)
        );
        migrateDefaultColor(
            "borderColor",
            new java.awt.Color(126, 100, 54, 240),
            new java.awt.Color(151, 113, 49, 248)
        );
    }

    private void migrateDefaultColor(
        String key,
        java.awt.Color oldDefault,
        java.awt.Color newDefault
    )
    {
        final java.awt.Color current =
            configManager.getConfiguration(
                CustomGameTabsConfig.GROUP,
                key,
                java.awt.Color.class
            );

        if (current != null && current.equals(oldDefault))
        {
            configManager.setConfiguration(
                CustomGameTabsConfig.GROUP,
                key,
                newDefault
            );
        }
    }
}
