package com.freddy.customgametabs;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JOptionPane;
import javax.swing.JSeparator;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/** Live activity-layout editor. Unlike ConfigPanel, every control can refresh after preset loads. */
final class TabLayoutsPanel extends PluginPanel
{
    private static final Color MUTED_TEXT = SidebarDesign.MUTED;

    private final CustomGameTabsPlugin plugin;
    private final JLabel status = new JLabel(" ");
    private boolean refreshing;
    private int selectedPreset = 1;
    private boolean showTabs;
    private boolean showDrawer;
    private boolean showManage;
    private boolean refreshQueued;
    private boolean dirty;
    private final java.util.Map<Integer, JLabel> tabLabels = new java.util.HashMap<>();
    private Integer draggingTab;

    TabLayoutsPanel(CustomGameTabsPlugin plugin)
    {
        this.plugin = plugin;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(new EmptyBorder(8, 8, 8, 8));
        setBackground(SidebarDesign.BACKGROUND);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() && dirty) refresh();
        });
        rebuild();
    }

    void refresh()
    {
        if (!SwingUtilities.isEventDispatchThread())
        {
            SwingUtilities.invokeLater(this::refresh);
            return;
        }
        dirty = true;
        if (!isShowing() || refreshQueued) return;
        refreshQueued = true;
        SwingUtilities.invokeLater(() -> {
            refreshQueued = false;
            if (dirty && isShowing()) rebuild();
        });
    }

    void showStatus(String text)
    {
        if (!SwingUtilities.isEventDispatchThread())
        {
            SwingUtilities.invokeLater(() -> showStatus(text));
            return;
        }
        status.setText(text == null || text.isBlank() ? " " : text);
    }

    private void rebuild()
    {
        if (!SwingUtilities.isEventDispatchThread())
        {
            SwingUtilities.invokeLater(this::rebuild);
            return;
        }

        dirty = false;
        final String focused = focusedControl(this);
        javax.swing.JViewport viewport = (javax.swing.JViewport) SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, this);
        java.awt.Point scroll = viewport == null ? null : viewport.getViewPosition();
        tabLabels.clear();
        refreshing = true;
        final String statusText = status.getText();
        removeAll();

        addTitle("Custom Game Tabs", SidebarDesign.GOLD);
        addHelp(plugin.isLayoutAvailable()
            ? "Alt-drag to arrange tabs."
            : "Tabs appear when logged in using Resizable Modern mode.");
        addPresets();
        addSpacerSeparator();
        addLayoutControls();
        addQuickAppearance();
        if (plugin.getLayoutMode() == TabLayoutMode.FREEFORM) addStickControl();
        JCheckBox lock = new JCheckBox();
        lock.setSelected(plugin.isLayoutLocked());
        lock.addActionListener(e -> { if (!refreshing) plugin.setLayoutLocked(lock.isSelected()); });
        add(labeledControl("Lock layout", lock));
        addSpacerSeparator();
        int main = 0, drawer = 0, hidden = 0;
        for (int tab = 0; tab < LayoutSpec.TABS.length; tab++)
        {
            TabState state = plugin.getTabState(tab);
            if (state == TabState.DRAWER) drawer++;
            else if (state == TabState.HIDDEN) hidden++;
            else main++;
        }
        addDisclosure("Tabs", "show-tabs", showTabs, () -> showTabs = !showTabs);
        addHelp(main + " main · " + drawer + " drawer · " + hidden + " hidden");
        if (showTabs) addTabControls();
        addDisclosure("Drawer", "show-drawer", showDrawer, () -> showDrawer = !showDrawer);
        if (showDrawer) addDrawerControls();
        if (plugin.hasPreviousLayout())
        {
            JButton undo = wideButton("Undo last layout change");
            undo.setToolTipText("Restore the layout from before the last move, reset or preset load");
            undo.addActionListener(e -> plugin.restorePreviousLayout());
            add(undo);
        }

        status.setFont(FontManager.getRunescapeSmallFont());
        status.setForeground(MUTED_TEXT);
        status.setHorizontalAlignment(SwingConstants.LEFT);
        status.setAlignmentX(LEFT_ALIGNMENT);
        status.setText(statusText == null ? " " : statusText);
        add(status);

        refreshing = false;
        revalidate();
        repaint();
        restoreFocus(this, focused);
        if (viewport != null && scroll != null) SwingUtilities.invokeLater(() -> {
            if (SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, this) == viewport)
                viewport.setViewPosition(new java.awt.Point(0, Math.min(scroll.y, Math.max(0, getHeight() - viewport.getHeight()))));
        });
    }

    private void addDisclosure(String title, String id, boolean expanded, Runnable toggle)
    {
        JButton button = SidebarDesign.section(title, expanded);
        identify(button, id, title + (expanded ? ", expanded" : ", collapsed"));
        button.addActionListener(e -> { toggle.run(); rebuild(); });
        add(button);
        SidebarDesign.gap(this, 4);
    }

    private void addPresets()
    {
        addSectionTitle("Presets");
        final JComboBox<String> selector = new JComboBox<>();
        for (int slot = 1; slot <= ActivityLayoutStore.PRESET_COUNT; slot++)
        {
            final String name = plugin.getActivityPresetName(slot);
            selector.addItem(slot + " · " + (name == null || name.isBlank() ? "Layout " + slot : name) + (plugin.hasActivityPreset(slot) ? "  ✓" : plugin.isPresetOccupied(slot) ? "  (unreadable)" : "  (empty)"));
        }
        selector.setPrototypeDisplayValue("8 · Layout 8  (empty)");
        selector.setSelectedIndex(selectedPreset - 1);
        selector.setToolTipText((String) selector.getSelectedItem());
        selector.setAlignmentX(LEFT_ALIGNMENT);
        selector.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        identify(selector, "preset-select", "Select saved layout slot");
        styleControl(selector);
        add(selector);
        add(Box.createRigidArea(new Dimension(0, 3)));

        final JPanel actions = new JPanel(new GridLayout(1, 3, 4, 0));
        actions.setBackground(SidebarDesign.BACKGROUND);
        actions.setAlignmentX(LEFT_ALIGNMENT);
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        final JButton load = SidebarDesign.button("Load", true);
        final JButton save = SidebarDesign.button("Save", false);
        final JButton rename = SidebarDesign.button("Rename", false);
        identify(load, "preset-load", "Load selected layout");
        identify(save, "preset-save", "Save selected layout");
        identify(rename, "preset-name", "Rename selected layout");
        load.setEnabled(plugin.hasActivityPreset(selectedPreset));
        load.setToolTipText("Load the selected layout");
        save.setToolTipText("Save the current setup to this slot");
        save.setEnabled(plugin.isLayoutAvailable());
        rename.setToolTipText("Name this layout; blank restores its default name");
        selector.addActionListener(e ->
        {
            if (!refreshing && selector.getSelectedIndex() >= 0)
            {
                selectedPreset = selector.getSelectedIndex() + 1;
                selector.setToolTipText((String) selector.getSelectedItem());
                load.setEnabled(plugin.hasActivityPreset(selectedPreset));
                if (showManage) SwingUtilities.invokeLater(this::rebuild);
            }
        });
        load.addActionListener(e -> plugin.loadActivityPreset(selectedPreset));
        save.addActionListener(e -> {
            if (confirmOverwrite(selectedPreset)) plugin.saveActivityPreset(selectedPreset);
        });
        rename.addActionListener(e ->
        {
            final int slot = selectedPreset;
            final String value = JOptionPane.showInputDialog(this, "Layout name", plugin.getActivityPresetName(slot));
            if (value != null)
            {
                plugin.renameActivityPreset(slot, value);
            }
        });
        actions.add(load);
        actions.add(save);
        actions.add(rename);
        add(actions);
        SidebarDesign.gap(this, 4);
        addDisclosure("Manage layouts", "show-manage", showManage, () -> showManage = !showManage);
        if (showManage)
        {
            addTransferControls();
            SidebarDesign.gap(this, 6);
            addFreeformControls();
        }
    }

    private boolean confirmOverwrite(int slot)
    {
        return !plugin.isPresetOccupied(slot) || JOptionPane.showConfirmDialog(this,
            "Replace saved layout " + slot + "?", "Replace layout", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
    }

    private void addTransferControls()
    {
        JButton copy = wideButton("Export saved layout");
        copy.setEnabled(plugin.hasActivityPreset(selectedPreset));
        copy.addActionListener(e -> plugin.exportLayouts(selectedPreset, false, false, this::showExport));
        add(copy); SidebarDesign.gap(this, 3);
        JButton current = wideButton("Export current layout");
        current.setEnabled(plugin.isLayoutAvailable());
        current.addActionListener(e -> plugin.exportLayouts(selectedPreset, false, true, this::showExport));
        add(current); SidebarDesign.gap(this, 3);
        JButton all = wideButton("Export all presets");
        all.addActionListener(e -> plugin.exportLayouts(selectedPreset, true, false, this::showExport));
        add(all); SidebarDesign.gap(this, 3);
        JButton importButton = wideButton("Import layout(s)");
        importButton.addActionListener(e -> importText());
        add(importButton); SidebarDesign.gap(this, 3);
        JButton duplicate = wideButton("Duplicate saved layout");
        duplicate.setEnabled(plugin.hasActivityPreset(selectedPreset));
        duplicate.addActionListener(e -> {
            Integer[] slots = java.util.stream.IntStream.rangeClosed(1, ActivityLayoutStore.PRESET_COUNT)
                .filter(i -> i != selectedPreset).boxed().toArray(Integer[]::new);
            Integer to = (Integer) JOptionPane.showInputDialog(this, "Copy to slot", "Duplicate layout",
                JOptionPane.PLAIN_MESSAGE, null, slots, slots[0]);
            if (to != null && confirmOverwrite(to)) plugin.duplicateActivityPreset(selectedPreset, to);
        });
        add(duplicate);
    }

    private void showExport(String text)
    {
        javax.swing.JTextArea area = transferArea(text);
        area.setEditable(false);
        area.selectAll();
        Object[] options = {"Copy", "Close"};
        if (JOptionPane.showOptionDialog(this, new javax.swing.JScrollPane(area), "Copy layout export",
            JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]) == 0)
        {
            try {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
                showStatus("Layout copied");
            } catch (IllegalStateException | SecurityException ex) { showStatus("Clipboard unavailable; open export again and copy manually"); }
        }
    }

    private void importText()
    {
        javax.swing.JTextArea area = transferArea("");
        if (JOptionPane.showConfirmDialog(this, new javax.swing.JScrollPane(area), "Paste layout export",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try
        {
            LayoutTransfer transfer = LayoutTransfer.decode(area.getText());
            if (transfer.all)
            {
                if (JOptionPane.showConfirmDialog(this, "Import occupied slots from this backup? Existing layouts in those slots will be replaced. Export your presets first if needed. Empty entries do not erase local slots.",
                    "Import all presets", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            }
            else if (!confirmOverwrite(selectedPreset)) return;
            plugin.importLayouts(transfer, selectedPreset);
        }
        catch (IllegalArgumentException ex) { JOptionPane.showMessageDialog(this, "Invalid or unsupported layout export. Nothing was imported."); }
    }

    private static javax.swing.JTextArea transferArea(String value)
    {
        javax.swing.JTextArea area = new javax.swing.JTextArea(value, 8, 35);
        area.setFont(FontManager.getRunescapeSmallFont());
        area.setLineWrap(true);
        area.setWrapStyleWord(false);
        return area;
    }

    private void addQuickAppearance()
    {
        add(quickSlider("Button size", "%", plugin.getButtonScale(), 25, 200, 100, plugin::setButtonScale));
        add(quickSlider("Spacing", " px", plugin.getButtonSpacing(), 0, 20, 2, plugin::setButtonSpacing));
    }

    private JPanel quickSlider(String title, String unit, int current, int min, int max, int defaultValue, java.util.function.IntConsumer update)
    {
        final JPanel row = rowPanel();
        final PrecisionSlider controls = new PrecisionSlider(title, unit, current, min, max, defaultValue,
            value -> { if (!refreshing && SwingUtilities.isDescendingFrom(row, this)) update.accept(value); });
        final JLabel label = SidebarDesign.label(title, false);
        label.setForeground(SidebarDesign.TEXT);
        label.setLabelFor(controls.slider());
        row.add(label, BorderLayout.WEST);
        row.add(controls, BorderLayout.CENTER);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 25));
        return row;
    }

    private void addLayoutControls()
    {
        addSectionTitle("Layout");

        final JComboBox<TabLayoutMode> mode = new JComboBox<>(TabLayoutMode.values());
        mode.setSelectedItem(plugin.getLayoutMode());
        mode.addActionListener(e ->
        {
            if (!refreshing)
            {
                plugin.setLayoutMode((TabLayoutMode) mode.getSelectedItem());
            }
        });
        add(labeledControl("Mode", mode));

        final JSpinner rows = new JSpinner(new SpinnerNumberModel(
            Math.max(1, Math.min(LayoutSpec.TABS.length, plugin.getButtonsPerRow())),
            1,
            LayoutSpec.TABS.length,
            1
        ));
        rows.addChangeListener(e ->
        {
            if (!refreshing)
            {
                plugin.setButtonsPerRow((Integer) rows.getValue());
            }
        });
        if (plugin.getLayoutMode() == TabLayoutMode.DOCKED) add(labeledControl("Buttons per row", rows));

        final JComboBox<DockGrowth> growth = new JComboBox<>(DockGrowth.values());
        final DockGrowth current = plugin.getDockGrowth();
        growth.setSelectedItem(current == null ? DockGrowth.RIGHT_DOWN : current);
        growth.setEnabled(plugin.getLayoutMode() == TabLayoutMode.DOCKED);
        growth.addActionListener(e ->
        {
            if (!refreshing)
            {
                plugin.setDockGrowth((DockGrowth) growth.getSelectedItem());
            }
        });
        if (plugin.getLayoutMode() == TabLayoutMode.DOCKED) add(labeledControl("Dock growth", growth));
    }

    private void addTabControls()
    {
        addHelp("Main / Drawer / Hidden. Drag a tab name to reorder, or use the arrows.");
        JButton resetOrder = wideButton("Reset tab order");
        resetOrder.addActionListener(e -> plugin.resetTabOrder());
        add(resetOrder); SidebarDesign.gap(this, 4);
        final List<Integer> order = plugin.getTabOrder();

        for (int position = 0; position < order.size(); position++)
        {
            final int tab = order.get(position);
            final JPanel row = rowPanel();
            final JLabel label = SidebarDesign.label(LayoutSpec.TABS[tab].getName(), false);
            label.setForeground(SidebarDesign.TEXT);
            label.setToolTipText(LayoutSpec.TABS[tab].getName());
            label.setMinimumSize(new Dimension(0, 26));
            label.setToolTipText(LayoutSpec.TABS[tab].getName() + " — drag to reorder");
            tabLabels.put(tab, label);
            installTabDrag(label, tab);
            if (plugin.getLayoutMode() == TabLayoutMode.FREEFORM && plugin.getTabState(tab) == TabState.MAIN)
            {
                javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
                javax.swing.JMenuItem reset = new javax.swing.JMenuItem("Reset position to grid");
                reset.setFont(FontManager.getRunescapeSmallFont());
                reset.setEnabled(!plugin.isLayoutLocked());
                reset.addActionListener(e -> plugin.resetTabPosition(tab));
                menu.add(reset);
                label.setComponentPopupMenu(menu);
                label.setToolTipText(LayoutSpec.TABS[tab].getName() + " — drag to reorder; right-click to reset position");
            }
            row.add(label, BorderLayout.CENTER);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
            row.setBorder(new EmptyBorder(1, 0, 1, 0));

            final JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 1, 0));
            actions.setBackground(SidebarDesign.BACKGROUND);

            final JComboBox<TabState> state = new JComboBox<>(TabState.values());
            state.setSelectedItem(plugin.getTabState(tab));
            identify(state, "state-" + tab, LayoutSpec.TABS[tab].getName() + " placement");
            label.setLabelFor(state);
            state.setPreferredSize(new Dimension(76, 26));
            state.addActionListener(e ->
            {
                if (!refreshing)
                {
                    plugin.setTabState(tab, (TabState) state.getSelectedItem());
                }
            });

            final JButton up = SidebarDesign.button("↑", false);
            final JButton down = SidebarDesign.button("↓", false);
            compactButton(up);
            compactButton(down);
            identify(up, "up-" + tab, "Move " + LayoutSpec.TABS[tab].getName() + " earlier");
            identify(down, "down-" + tab, "Move " + LayoutSpec.TABS[tab].getName() + " later");
            up.setEnabled(position > 0);
            down.setEnabled(position < order.size() - 1);
            up.setToolTipText("Move earlier");
            down.setToolTipText("Move later");
            up.addActionListener(e -> plugin.moveTab(tab, -1));
            down.addActionListener(e -> plugin.moveTab(tab, 1));

            styleControl(state);
            actions.add(state);
            actions.add(up);
            actions.add(down);
            row.add(actions, BorderLayout.EAST);
            add(row);
            add(Box.createRigidArea(new Dimension(0, 2)));
        }
        plugin.requestTabIcons(icons -> {
            if (!showTabs) return;
            for (java.util.Map.Entry<Integer, BufferedImage> entry : icons.entrySet())
            {
                JLabel label = tabLabels.get(entry.getKey());
                if (label != null) {
                    BufferedImage image = entry.getValue();
                    double factor = Math.min(14.0 / image.getWidth(), 14.0 / image.getHeight());
                    BufferedImage scaled = new BufferedImage(Math.max(1, (int)(image.getWidth()*factor)), Math.max(1, (int)(image.getHeight()*factor)), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D graphics = scaled.createGraphics();
                    try {
                        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        graphics.drawImage(image, 0, 0, scaled.getWidth(), scaled.getHeight(), null);
                    } finally { graphics.dispose(); }
                    label.setIcon(new javax.swing.ImageIcon(scaled));
                    label.setIconTextGap(2);
                }
            }
        });
    }

    private void installTabDrag(JLabel label, int tab)
    {
        label.setTransferHandler(new javax.swing.TransferHandler() {
            @Override public int getSourceActions(javax.swing.JComponent c) { return MOVE; }
            @Override protected java.awt.datatransfer.Transferable createTransferable(javax.swing.JComponent c) {
                draggingTab = tab;
                return new java.awt.datatransfer.StringSelection(Integer.toString(tab));
            }
            @Override public boolean canImport(TransferSupport support) {
                return support.isDrop() && draggingTab != null && draggingTab != tab && support.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor);
            }
            @Override public boolean importData(TransferSupport support) {
                if (!canImport(support)) return false;
                java.util.List<Integer> order = plugin.getTabOrder();
                int from = order.indexOf(draggingTab), to = order.indexOf(tab);
                if (from < 0 || to < 0) return false;
                plugin.moveTab(draggingTab, to - from);
                return true;
            }
            @Override protected void exportDone(javax.swing.JComponent source, java.awt.datatransfer.Transferable data, int action) { draggingTab = null; }
        });
        label.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override public void mouseDragged(java.awt.event.MouseEvent e) {
                if (draggingTab == null && (e.getModifiersEx() & java.awt.event.InputEvent.BUTTON1_DOWN_MASK) != 0)
                    label.getTransferHandler().exportAsDrag(label, e, javax.swing.TransferHandler.MOVE);
            }
        });
    }

    private void addDrawerControls()
    {
        if (!plugin.isDrawerEnabled())
        {
            addHelp("Drawer tabs are unavailable while the drawer is disabled.");
        }

        final JCheckBox enabled = new JCheckBox();
        enabled.setSelected(plugin.isDrawerEnabled());
        enabled.addActionListener(e ->
        {
            if (!refreshing)
            {
                plugin.setDrawerEnabled(enabled.isSelected());
            }
        });
        add(labeledControl("Enabled", enabled));

        final JComboBox<DrawerDirection> direction = new JComboBox<>(DrawerDirection.values());
        direction.setSelectedItem(plugin.getDrawerDirection());
        direction.setEnabled(plugin.isDrawerEnabled());
        direction.addActionListener(e ->
        {
            if (!refreshing)
            {
                plugin.setDrawerDirection((DrawerDirection) direction.getSelectedItem());
            }
        });
        add(labeledControl("Direction", direction));

        final JCheckBox closeAfter = new JCheckBox();
        closeAfter.setSelected(plugin.isDrawerCloseAfterSelection());
        closeAfter.setEnabled(plugin.isDrawerEnabled());
        closeAfter.addActionListener(e ->
        {
            if (!refreshing)
            {
                plugin.setDrawerCloseAfterSelection(closeAfter.isSelected());
            }
        });
        add(labeledControl("Close after selection", closeAfter));
    }

    private void addStickControl()
    {
        final boolean freeform = plugin.getLayoutMode() == TabLayoutMode.FREEFORM;

        JCheckBox snap = new JCheckBox();
        snap.setSelected(plugin.isSnapButtons());
        snap.addActionListener(e -> { if (!refreshing) plugin.setSnapButtons(snap.isSelected()); });
        add(labeledControl("Snap buttons", snap));
        final JCheckBox stick = new JCheckBox();
        stick.setSelected(plugin.isStickTogether());
        stick.setEnabled(freeform);
        stick.setToolTipText("When on, tabs that are currently snapped together move as one. Turn off to separate them again.");
        stick.addActionListener(e ->
        {
            if (!refreshing)
            {
                plugin.setStickTogether(stick.isSelected());
            }
        });
        add(labeledControl("Stick Together", stick));
    }

    private void addFreeformControls()
    {
        final boolean freeform = plugin.getLayoutMode() == TabLayoutMode.FREEFORM;
        if (freeform)
        {
            final JSpinner rows = new JSpinner(new SpinnerNumberModel(Math.max(1, Math.min(LayoutSpec.TABS.length,
                plugin.getButtonsPerRow())), 1, LayoutSpec.TABS.length, 1));
            rows.addChangeListener(e -> { if (!refreshing) plugin.setButtonsPerRow((Integer) rows.getValue()); });
            add(labeledControl("Reset grid columns", rows));
            final JButton reset = wideButton("Reset layout");
            reset.setEnabled(plugin.isLayoutAvailable() && !plugin.isLayoutLocked());
            reset.setToolTipText("Reassemble main tabs using the reset grid columns. Saved presets are not changed.");
            reset.addActionListener(e -> {
                if (JOptionPane.showConfirmDialog(this, "Reset the current arrangement? Saved presets are unchanged.",
                    "Reset layout", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) plugin.resetWorkingLayout();
            });
            add(reset);
        }

        if (plugin.hasUpgradeBackup())
        {
            final JButton backup = wideButton("Restore upgrade backup");
            backup.setEnabled(plugin.isLayoutAvailable());
            backup.setToolTipText("Restore the older layout saved before RC4 migration; the current layout is backed up first.");
            backup.addActionListener(e ->
            {
                if (JOptionPane.showConfirmDialog(this, "Restore the saved upgrade layout?",
                    "Restore layout", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
                {
                    plugin.restoreUpgradeBackup();
                }
            });
            add(Box.createRigidArea(new Dimension(0, 4)));
            add(backup);
        }
    }

    private void addHelp(String text)
    {
        final JLabel help = new JLabel("<html><body style='width:190px'>" + text + "</body></html>");
        help.setForeground(MUTED_TEXT);
        help.setAlignmentX(LEFT_ALIGNMENT);
        help.setFont(FontManager.getRunescapeSmallFont());
        help.setBorder(new EmptyBorder(2, 0, 4, 0));
        add(help);
    }

    private static void identify(Component component, String id, String description)
    {
        component.setName(id);
        if (component.getAccessibleContext() != null)
        {
            component.getAccessibleContext().setAccessibleName(description);
        }
    }

    private static String focusedControl(Component root)
    {
        Component focused = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focused == null || !SwingUtilities.isDescendingFrom(focused, root))
        {
            return null;
        }
        // Editors can be nested several levels inside their named control.
        while (focused != null && focused != root)
        {
            if (focused.getName() != null)
            {
                return focused.getName();
            }
            focused = focused.getParent();
        }
        return null;
    }

    private static void restoreFocus(Component component, String name)
    {
        if (name == null)
        {
            return;
        }
        if (name.equals(component.getName()) && component.isEnabled())
        {
            component.requestFocusInWindow();
            return;
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                restoreFocus(child, name);
            }
        }
    }

    static BufferedImage createNavigationIcon()
    {
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = image.createGraphics();
        try
        {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            final Color outline = new Color(79, 54, 28);
            final Color gold = new Color(219, 166, 67);
            graphics.setColor(outline);
            graphics.fillRoundRect(1, 1, 6, 6, 2, 2);
            graphics.fillRoundRect(9, 1, 6, 6, 2, 2);
            graphics.fillRoundRect(1, 9, 6, 6, 2, 2);
            graphics.fillRoundRect(9, 9, 6, 6, 2, 2);
            graphics.setColor(gold);
            graphics.fillRoundRect(2, 2, 4, 4, 1, 1);
            graphics.fillRoundRect(10, 2, 4, 4, 1, 1);
            graphics.fillRoundRect(2, 10, 4, 4, 1, 1);
            graphics.fillRoundRect(10, 10, 4, 4, 1, 1);
        }
        finally
        {
            graphics.dispose();
        }
        return image;
    }

    private void addTitle(String text, Color color)
    {
        final JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(FontManager.getRunescapeBoldFont());
        label.setAlignmentX(LEFT_ALIGNMENT);
        add(label);
    }

    private void addSectionTitle(String text)
    {
        JLabel label = SidebarDesign.label(text.toUpperCase(java.util.Locale.ROOT), false);
        label.setAlignmentX(LEFT_ALIGNMENT);
        add(label);
        SidebarDesign.gap(this, 3);
    }

    private void addSpacerSeparator()
    {
        add(Box.createRigidArea(new Dimension(0, 5)));
        final JSeparator separator = new JSeparator();
        separator.setForeground(SidebarDesign.LINE);
        separator.setBackground(SidebarDesign.LINE);
        separator.setAlignmentX(LEFT_ALIGNMENT);
        separator.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        separator.setBorder(BorderFactory.createEmptyBorder());
        add(separator);
        add(Box.createRigidArea(new Dimension(0, 5)));
    }

    private JPanel rowPanel()
    {
        final JPanel row = new JPanel(new BorderLayout(4, 0));
        row.setBackground(SidebarDesign.BACKGROUND);
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        return row;
    }

    private JPanel labeledControl(String labelText, java.awt.Component control)
    {
        final JPanel row = rowPanel();
        final JLabel label = SidebarDesign.label(labelText, false);
        label.setForeground(SidebarDesign.TEXT);
        label.setLabelFor(control);
        identify(control, "control-" + labelText, labelText);
        row.add(label, BorderLayout.WEST);
        styleControl(control);
        row.add(control, BorderLayout.EAST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 25));
        row.setBorder(new EmptyBorder(0, 0, 1, 0));
        return row;
    }

    private static void styleControl(Component control)
    {
        control.setFont(FontManager.getRunescapeSmallFont());
        control.setForeground(SidebarDesign.TEXT);
        control.setBackground(SidebarDesign.CONTROL);
        if (control instanceof JCheckBox) ((JCheckBox) control).setOpaque(false);
        if (control instanceof JComboBox)
        {
            JComboBox<?> combo = (JComboBox<?>) control;
            combo.setRenderer(new javax.swing.DefaultListCellRenderer()
            {
                @Override public Component getListCellRendererComponent(javax.swing.JList<?> list, Object value,
                    int index, boolean selected, boolean focus)
                {
                    super.getListCellRendererComponent(list, value, index, selected, focus);
                    setFont(FontManager.getRunescapeSmallFont());
                    return this;
                }
            });
        }
        if (control instanceof JSpinner)
        {
            JSpinner spinner = (JSpinner) control;
            if (spinner.getEditor() instanceof JSpinner.DefaultEditor)
            {
                javax.swing.JFormattedTextField input = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
                input.setFont(FontManager.getRunescapeSmallFont());
                input.setForeground(SidebarDesign.TEXT);
                input.setBackground(SidebarDesign.CONTROL);
            }
        }
    }

    private static JButton wideButton(String text)
    {
        final JButton button = SidebarDesign.button(text, false);
        identify(button, text, text);
        button.setAlignmentX(LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, button.getPreferredSize().height));
        return button;
    }

    private static void compactButton(JButton button)
    {
        button.setBorder(BorderFactory.createLineBorder(SidebarDesign.LINE));
        button.setMargin(new java.awt.Insets(1, 4, 1, 4));
        button.setPreferredSize(new Dimension(28, 26));
    }
}
