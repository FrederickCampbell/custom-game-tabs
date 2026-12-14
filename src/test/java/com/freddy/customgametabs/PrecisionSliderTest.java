package com.freddy.customgametabs;

import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PrecisionSliderTest
{
    @Test public void exactValuesNudgesAndBounds() throws Exception
    {
        SwingUtilities.invokeAndWait(() -> {
            List<Integer> commits = new ArrayList<>();
            PrecisionSlider panel = new PrecisionSlider("Size", "%", 80, 25, 200, 100, commits::add);
            JSlider slider = panel.slider();
            JTextField value = (JTextField) panel.getComponent(1);
            value.setText("83"); value.postActionEvent();
            assertEquals("83%", value.getText());
            assertEquals(List.of(83), commits);
            value.setText("999"); value.postActionEvent();
            assertEquals(200, slider.getValue());
            action(value, "decrement-five");
            action(slider, "decrement");
            assertEquals(194, slider.getValue());
            value.setText("29"); action(value, "cancel-value");
            assertEquals("194%", value.getText());
            value.setText("bad"); value.postActionEvent();
            assertEquals("194%", value.getText());
            assertEquals(List.of(83, 200, 195, 194), commits);
            mouse(value, MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON3, 10);
            assertEquals(100, slider.getValue());
            assertEquals(Integer.valueOf(100), commits.get(commits.size()-1));
        });
    }

    @Test public void wheelAndDragCommitOnlyIntendedChanges() throws Exception
    {
        SwingUtilities.invokeAndWait(() -> {
            List<Integer> commits = new ArrayList<>();
            PrecisionSlider panel = new PrecisionSlider("Size", "%", 80, 25, 200, 100, commits::add);
            JSlider slider = panel.slider();
            JTextField value = (JTextField) panel.getComponent(1);
            panel.setSize(125, 22); panel.doLayout();
            JPanel content = new JPanel(new java.awt.BorderLayout());
            content.setPreferredSize(new java.awt.Dimension(125, 400));
            content.add(panel, java.awt.BorderLayout.NORTH);
            JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setSize(160, 100); scroll.doLayout();
            content.setSize(125, 400); content.doLayout();
            JScrollBar bar = scroll.getVerticalScrollBar();
            bar.setUnitIncrement(4); bar.setValue(50);
            int before = bar.getValue();
            assertTrue(before > 12);
            int[] forwarded = {0};
            scroll.addMouseWheelListener(e -> forwarded[0]++);
            wheel(slider, 0, -1);
            assertEquals(before - 12, bar.getValue());
            assertEquals(0, forwarded[0]);
            scroll.setWheelScrollingEnabled(false);
            wheel(value, 0, 1);
            assertEquals(before - 12, bar.getValue());
            scroll.setWheelScrollingEnabled(true);
            wheel(value, 0, 1);
            assertEquals(before, bar.getValue());
            assertEquals(80, slider.getValue());
            assertEquals("increment-five", value.getInputMap().get(KeyStroke.getKeyStroke("shift UP")));
            wheel(slider, InputEvent.CTRL_DOWN_MASK, -1);
            wheel(value, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, 1);
            assertEquals(List.of(81, 76), commits);
            mouse(slider, MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON2_DOWN_MASK, MouseEvent.BUTTON2, 20);
            mouse(slider, MouseEvent.MOUSE_DRAGGED, InputEvent.BUTTON2_DOWN_MASK, MouseEvent.NOBUTTON, 38);
            assertEquals(79, slider.getValue());
            assertEquals("79%", value.getText());
            assertEquals(2, commits.size());
            mouse(slider, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.BUTTON2, 38);
            assertEquals(List.of(81, 76, 79), commits);
            mouse(value, MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, MouseEvent.BUTTON1, 40);
            mouse(value, MouseEvent.MOUSE_DRAGGED, InputEvent.BUTTON1_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, MouseEvent.NOBUTTON, 16);
            assertEquals(75, slider.getValue());
            mouse(value, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.BUTTON1, 16);
            assertEquals(List.of(81, 76, 79, 75), commits);
            slider.setValueIsAdjusting(true); slider.setValue(110); slider.setValue(111);
            assertEquals(4, commits.size());
            slider.setValueIsAdjusting(false);
            assertEquals(List.of(81, 76, 79, 75, 111), commits);
        });
    }

    private static void action(JComponent c, String name)
    {
        c.getActionMap().get(name).actionPerformed(new ActionEvent(c, ActionEvent.ACTION_PERFORMED, name));
    }
    private static void wheel(JComponent c, int mods, int rotation)
    {
        c.dispatchEvent(new MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, 1L, mods, 5, 5, 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, rotation));
    }
    private static void mouse(JComponent c, int type, int mods, int button, int screenX)
    {
        c.dispatchEvent(new MouseEvent(c, type, 1L, mods, 5, 5, screenX, 20, 1, false, button));
    }
}
