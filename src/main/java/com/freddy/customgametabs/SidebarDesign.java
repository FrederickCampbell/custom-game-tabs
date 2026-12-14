package com.freddy.customgametabs;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.FontManager;

/** Shared Swing design system adapted from Character Export RC14 (Copyright 2026 DZWNK, BSD-2-Clause; see docs/CHARACTER_EXPORT_LICENSE.txt). No timers or custom painting. */
final class SidebarDesign
{
    static final Color BACKGROUND = new Color(31, 32, 34);
    static final Color SURFACE = new Color(39, 40, 43);
    static final Color CONTROL = new Color(46, 47, 50);
    static final Color LINE = new Color(64, 65, 68);
    static final Color TEXT = new Color(228, 226, 220);
    static final Color MUTED = new Color(168, 170, 174);
    static final Color GOLD = new Color(199, 169, 106);
    static final Color SUCCESS = new Color(141, 190, 151);
    static final Color WARNING = new Color(218, 181, 107);
    static final Color ERROR = new Color(225, 133, 133);
    static final int CONTROL_HEIGHT = 28;
    private SidebarDesign() {}

    /** Only inspect this plugin's own controls, on the Swing event thread. */
    static String focusedControl(Component root)
    {
        Component focused = focusedDescendant(root);
        while (focused != null && focused != root)
        {
            if (focused.getName() != null) return focused.getName();
            focused = focused.getParent();
        }
        return null;
    }

    private static Component focusedDescendant(Component component)
    {
        if (component.isFocusOwner()) return component;
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                Component focused = focusedDescendant(child);
                if (focused != null) return focused;
            }
        }
        return null;
    }

    static JPanel column()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setAlignmentX(Component.CENTER_ALIGNMENT);
        return panel;
    }

    static JLabel label(String text, boolean prominent)
    {
        JLabel label = new JLabel(text);
        label.setFont(prominent ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont());
        label.setForeground(prominent ? TEXT : MUTED);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        label.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        return label;
    }

    static JButton button(String text, boolean primary)
    {
        JButton button = new JButton(text);
        button.setFont(FontManager.getRunescapeBoldFont());
        button.setForeground(primary ? GOLD : TEXT);
        button.setBackground(CONTROL);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(primary ? GOLD : LINE), new EmptyBorder(3, 7, 3, 7)));
        button.setPreferredSize(new Dimension(85, CONTROL_HEIGHT));
        button.setMinimumSize(new Dimension(0, CONTROL_HEIGHT));
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, CONTROL_HEIGHT));
        return button;
    }

    static JPanel actionPair(JButton left, JButton right)
    {
        JPanel row = new JPanel(new GridLayout(1, 2, 5, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.CENTER_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, CONTROL_HEIGHT));
        row.add(left);
        row.add(right);
        return row;
    }

    static void gap(JPanel panel, int pixels)
    {
        panel.add(Box.createRigidArea(new Dimension(0, pixels)));
    }

    static void updateText(JLabel label, String text)
    {
        if (!Objects.equals(label.getText(), text)) label.setText(text);
    }

    static JButton section(String title, boolean expanded)
    {
        JButton header = button(title, false);
        header.setIcon(new Icon()
        {
            public int getIconWidth() { return 10; }
            public int getIconHeight() { return 10; }
            public void paintIcon(Component c, java.awt.Graphics g, int x, int y)
            {
                java.awt.Graphics2D graphics = (java.awt.Graphics2D) g.create();
                try
                {
                    graphics.setColor(c.getForeground());
                    graphics.setStroke(new java.awt.BasicStroke(1.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                    if (expanded) graphics.drawPolyline(new int[]{x+2,x+5,x+8}, new int[]{y+3,y+6,y+3}, 3);
                    else graphics.drawPolyline(new int[]{x+3,x+6,x+3}, new int[]{y+2,y+5,y+8}, 3);
                }
                finally { graphics.dispose(); }
            }
        });
        header.setIconTextGap(7);
        header.setHorizontalAlignment(SwingConstants.LEFT);
        header.setForeground(expanded ? GOLD : TEXT);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.getAccessibleContext().setAccessibleName(title + (expanded ? ", expanded" : ", collapsed"));
        return header;
    }
}
