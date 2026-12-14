package com.freddy.customgametabs;

import java.awt.*;
import java.awt.event.*;
import java.util.function.IntConsumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicSliderUI;
import net.runelite.client.ui.FontManager;

/** A bounded, sidebar-only integer editor. Preview while dragging; commit once on release. */
final class PrecisionSlider extends JPanel
{
    private static final String HELP = "Drag; Shift-drag or middle-drag for precision. Ctrl-wheel or arrows: 1; add Shift: 5. Click value to edit; Enter applies, Esc cancels. Right-click value: default.";
    private final JSlider slider;
    private final JTextField field;
    private final IntConsumer update;
    private final String unit;
    private final int defaultValue;
    private int committed;
    private boolean normalDrag, fineDrag, syncing;
    private int dragX, dragValue, dragButton;
    private double wheelRemainder;

    PrecisionSlider(String title, String unit, int current, int min, int max, int defaultValue, IntConsumer update)
    {
        super(new BorderLayout(3, 0));
        this.unit = unit;
        this.update = update;
        this.defaultValue = Math.max(min, Math.min(max, defaultValue));
        committed = Math.max(min, Math.min(max, current));
        setOpaque(false);
        slider = new JSlider(min, max, committed)
        {
            @Override protected void processMouseEvent(MouseEvent e)
            {
                if (precisionMouse(e)) return;
                if (e.getID() == MouseEvent.MOUSE_PRESSED && SwingUtilities.isLeftMouseButton(e)) normalDrag = true;
                super.processMouseEvent(e);
                if (e.getID() == MouseEvent.MOUSE_RELEASED && normalDrag)
                {
                    normalDrag = false;
                    commit();
                }
            }
            @Override protected void processMouseMotionEvent(MouseEvent e)
            {
                if (!precisionMotion(e)) super.processMouseMotionEvent(e);
            }
        };
        slider.setName("control-" + title);
        slider.getAccessibleContext().setAccessibleName(title);
        slider.setOpaque(false);
        slider.setForeground(SidebarDesign.GOLD);
        slider.setFont(FontManager.getRunescapeSmallFont());
        slider.setUI(new CompactSliderUI(slider));
        slider.setPreferredSize(new Dimension(72, 22));
        slider.setMinimumSize(new Dimension(24, 22));
        slider.setToolTipText(HELP);
        field = new JTextField()
        {
            @Override protected void processMouseEvent(MouseEvent e)
            {
                if (precisionMouse(e)) return;
                if (e.getID() == MouseEvent.MOUSE_PRESSED && SwingUtilities.isRightMouseButton(e))
                {
                    setAndCommit(PrecisionSlider.this.defaultValue);
                    return;
                }
                super.processMouseEvent(e);
            }
            @Override protected void processMouseMotionEvent(MouseEvent e)
            {
                if (!precisionMotion(e)) super.processMouseMotionEvent(e);
            }
        };
        field.setName("value-" + title);
        field.getAccessibleContext().setAccessibleName(title + " exact value");
        field.setFont(FontManager.getRunescapeSmallFont());
        field.setForeground(SidebarDesign.GOLD);
        field.setCaretColor(SidebarDesign.TEXT);
        field.setBackground(SidebarDesign.CONTROL);
        field.setSelectionColor(SidebarDesign.LINE);
        field.setSelectedTextColor(SidebarDesign.TEXT);
        field.setHorizontalAlignment(JTextField.CENTER);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(SidebarDesign.LINE), new EmptyBorder(1, 2, 1, 2)));
        field.setPreferredSize(new Dimension(42, 22));
        field.setToolTipText(HELP);
        field.addFocusListener(new FocusAdapter()
        {
            @Override public void focusGained(FocusEvent e) { field.selectAll(); }
            @Override public void focusLost(FocusEvent e) { showValue(); }
        });
        field.addActionListener(e -> applyText());
        for (JComponent c : new JComponent[]{slider, field})
        {
            bind(c, "UP", "increment", () -> nudge(1));
            bind(c, "DOWN", "decrement", () -> nudge(-1));
            bind(c, "shift UP", "increment-five", () -> nudge(5));
            bind(c, "shift DOWN", "decrement-five", () -> nudge(-5));
            if (c == slider)
            {
                bind(c, "RIGHT", "increment-right", () -> nudge(1));
                bind(c, "LEFT", "decrement-left", () -> nudge(-1));
                bind(c, "shift RIGHT", "increment-right-five", () -> nudge(5));
                bind(c, "shift LEFT", "decrement-left-five", () -> nudge(-5));
                bind(c, "PAGE_UP", "page-up", () -> nudge(5));
                bind(c, "PAGE_DOWN", "page-down", () -> nudge(-5));
                bind(c, "HOME", "minimum", () -> setAndCommit(min));
                bind(c, "END", "maximum", () -> setAndCommit(max));
            }
            bind(c, "ESCAPE", "cancel-value", this::cancel);
            c.addMouseWheelListener(this::wheel);
        }
        slider.addChangeListener(e -> {
            if (syncing) return;
            showValue();
            if (!normalDrag && !fineDrag && !slider.getValueIsAdjusting()) commit();
        });
        add(slider, BorderLayout.CENTER);
        add(field, BorderLayout.EAST);
        showValue();
    }

    JSlider slider() { return slider; }

    private void showValue()
    {
        String value = slider.getValue() + unit;
        if (!value.equals(field.getText())) field.setText(value);
    }

    private void applyText()
    {
        String value = field.getText().trim();
        String suffix = unit.trim();
        if (!suffix.isEmpty() && value.endsWith(suffix)) value = value.substring(0, value.length() - suffix.length()).trim();
        try { setAndCommit(Integer.parseInt(value)); }
        catch (NumberFormatException ex) { Toolkit.getDefaultToolkit().beep(); showValue(); }
    }

    private void commit()
    {
        showValue();
        int value = slider.getValue();
        if (value != committed)
        {
            committed = value;
            update.accept(value);
        }
    }

    private void setAndCommit(int value)
    {
        syncing = true;
        try { slider.setValue(Math.max(slider.getMinimum(), Math.min(slider.getMaximum(), value))); }
        finally { syncing = false; }
        commit();
    }

    private void nudge(int delta) { setAndCommit(slider.getValue() + delta); }

    private void cancel()
    {
        syncing = true;
        try { slider.setValue(committed); slider.setValueIsAdjusting(false); }
        finally { syncing = false; }
        normalDrag = false;
        fineDrag = false;
        showValue();
    }

    private boolean precisionMouse(MouseEvent e)
    {
        if (e.getID() == MouseEvent.MOUSE_PRESSED && (SwingUtilities.isMiddleMouseButton(e)
            || (SwingUtilities.isLeftMouseButton(e) && e.isShiftDown())))
        {
            fineDrag = true;
            dragButton = e.getButton();
            dragX = e.getXOnScreen();
            dragValue = slider.getValue();
            e.getComponent().requestFocusInWindow();
            return true;
        }
        if (fineDrag && e.getID() == MouseEvent.MOUSE_RELEASED && e.getButton() == dragButton)
        {
            fineDrag = false;
            commit();
            return true;
        }
        return false;
    }

    private boolean precisionMotion(MouseEvent e)
    {
        if (!fineDrag || e.getID() != MouseEvent.MOUSE_DRAGGED) return false;
        slider.setValue(dragValue + (e.getXOnScreen() - dragX) / 6);
        return true;
    }

    private void wheel(MouseWheelEvent e)
    {
        if (e.isControlDown())
        {
            wheelRemainder -= e.getPreciseWheelRotation();
            int steps = (int) wheelRemainder;
            wheelRemainder -= steps;
            if (steps != 0) nudge(steps * (e.isShiftDown() ? 5 : 1));
            e.consume();
            return;
        }
        // Update only the enclosing sidebar scrollbar; never synthesize input.
        JScrollPane scroll = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
        if (scroll != null && scroll.isWheelScrollingEnabled())
        {
            JScrollBar bar = scroll.getVerticalScrollBar();
            if (e.isShiftDown() || bar == null || !bar.isVisible()) bar = scroll.getHorizontalScrollBar();
            int rotation = e.getWheelRotation();
            if (bar != null && bar.isVisible() && rotation != 0)
            {
                int direction = Integer.signum(rotation);
                boolean block = e.getScrollType() == MouseWheelEvent.WHEEL_BLOCK_SCROLL;
                int increment = block ? bar.getBlockIncrement(direction) : bar.getUnitIncrement(direction);
                long steps = block ? rotation : e.getUnitsToScroll();
                long next = (long) bar.getValue() + steps * Math.max(1, increment);
                bar.setValue((int) Math.max(bar.getMinimum(), Math.min((long) bar.getMaximum() - bar.getVisibleAmount(), next)));
            }
        }
        e.consume();
    }

    private static void bind(JComponent c, String stroke, String name, Runnable action)
    {
        c.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(stroke), name);
        c.getActionMap().put(name, new AbstractAction()
        {
            @Override public void actionPerformed(ActionEvent e) { action.run(); }
        });
    }

    private static final class CompactSliderUI extends BasicSliderUI
    {
        CompactSliderUI(JSlider slider) { super(slider); }
        @Override protected Dimension getThumbSize() { return new Dimension(9, 14); }
        @Override public void paintTrack(Graphics g)
        {
            int y = trackRect.y + trackRect.height / 2 - 2;
            int x = trackRect.x, width = Math.max(0, trackRect.width);
            g.setColor(SidebarDesign.LINE);
            g.fillRect(x, y, width, 4);
            g.setColor(SidebarDesign.GOLD);
            g.fillRect(x, y, Math.max(0, Math.min(width, thumbRect.x + thumbRect.width / 2 - x)), 4);
        }
        @Override public void paintThumb(Graphics g)
        {
            g.setColor(slider.isEnabled() ? SidebarDesign.GOLD : SidebarDesign.MUTED);
            g.fillRoundRect(thumbRect.x, thumbRect.y + 2, thumbRect.width, thumbRect.height - 4, 3, 3);
        }
    }
}
