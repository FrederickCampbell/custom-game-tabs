package com.freddy.customgametabs;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TabLayoutsPanelTest
{
    @Test
    public void tabControlsFitTheStandardSidebarAndHaveAccessibleNames() throws Exception
    {
        CustomGameTabsPlugin plugin = mock(CustomGameTabsPlugin.class);
        when(plugin.getLayoutMode()).thenReturn(TabLayoutMode.FREEFORM);
        when(plugin.getButtonsPerRow()).thenReturn(2);
        when(plugin.getDrawerDirection()).thenReturn(DrawerDirection.AUTO);
        when(plugin.getTabOrder()).thenReturn(IntStream.range(0, 14).boxed().collect(Collectors.toList()));
        when(plugin.getTabState(anyInt())).thenReturn(TabState.MAIN);
        when(plugin.isDrawerEnabled()).thenReturn(true);
        when(plugin.isLayoutAvailable()).thenReturn(true);
        SwingUtilities.invokeAndWait(() ->
        {
            TabLayoutsPanel panel = new TabLayoutsPanel(plugin);
            assertNull("Tab details start collapsed", find(panel, "state-0"));
            ((javax.swing.JButton) find(panel, "show-tabs")).doClick(0);
            panel.setSize(225, panel.getPreferredSize().height);
            layout(panel);
            for (int tab = 0; tab < 14; tab++)
            {
                Component state = find(panel, "state-" + tab);
                assertNotNull(state);
                assertTrue(state instanceof JComboBox);
                assertEquals(LayoutSpec.TABS[tab].getName() + " placement",
                    state.getAccessibleContext().getAccessibleName());
                assertTrue(state.getX() + state.getWidth() <= state.getParent().getWidth());
                Component down = find(panel, "down-" + tab);
                assertTrue(down.getX() + down.getWidth() <= down.getParent().getWidth());
                assertTrue(down.getHeight() >= 24);
                assertTrue("Each tab row must stay compact", down.getParent().getParent().getHeight() <= 32);
            }
            BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            try { panel.paint(graphics); }
            finally { graphics.dispose(); }
            try
            {
                File directory = new File("build/reports/ui");
                directory.mkdirs();
                ImageIO.write(image, "png", new File(directory, "tab-layouts.png"));
            }
            catch (Exception e) { throw new AssertionError(e); }
        });
    }

    @Test
    public void quickSettingsAndSharingStayAccessibleWithoutAnInspector() throws Exception
    {
        CustomGameTabsPlugin plugin = mock(CustomGameTabsPlugin.class);
        when(plugin.getLayoutMode()).thenReturn(TabLayoutMode.FREEFORM);
        when(plugin.getButtonScale()).thenReturn(100);
        when(plugin.getButtonSpacing()).thenReturn(2);
        when(plugin.getButtonsPerRow()).thenReturn(2);
        when(plugin.isSnapButtons()).thenReturn(true);
        when(plugin.isLayoutAvailable()).thenReturn(true);
        SwingUtilities.invokeAndWait(() -> {
            TabLayoutsPanel panel = new TabLayoutsPanel(plugin);
            assertNull(find(panel, "Export all presets"));
            assertNull(find(panel, "show-recovery"));
            assertNull(find(panel, "control-Buttons per row"));
            assertNull(find(panel, "Reset layout"));
            javax.swing.JButton disclosure = (javax.swing.JButton) find(panel, "show-manage");
            assertEquals("Manage layouts", disclosure.getText());
            assertNotNull(disclosure.getIcon());
            assertEquals(net.runelite.client.ui.FontManager.getRunescapeSmallFont(), find(panel, "preset-select").getFont());
            assertEquals(net.runelite.client.ui.FontManager.getRunescapeSmallFont(), find(panel, "value-Button size").getFont());
            ((javax.swing.JSlider) find(panel, "control-Button size")).setValue(125);
            ((javax.swing.JSlider) find(panel, "control-Spacing")).setValue(5);
            ((javax.swing.JCheckBox) find(panel, "control-Snap buttons")).doClick(0);
            ((javax.swing.JCheckBox) find(panel, "control-Lock layout")).doClick(0);
            ((javax.swing.JButton) find(panel, "show-manage")).doClick(0);
            assertNotNull(find(panel, "Export all presets"));
            assertNotNull(find(panel, "Import layout(s)"));
            assertNotNull(find(panel, "control-Reset grid columns"));
            assertNotNull(find(panel, "Reset layout"));
            ((javax.swing.JButton) find(panel, "show-drawer")).doClick(0);
            assertNotNull(find(panel, "control-Direction"));
            assertNull(find(panel, "control-Open now"));
            assertNull(find(panel, "control-Dock growth"));
        });
        verify(plugin).setButtonScale(125);
        verify(plugin).setButtonSpacing(5);
        verify(plugin).setSnapButtons(false);
        verify(plugin).setLayoutLocked(true);
    }

    private static Component find(Component component, String name)
    {
        if (name.equals(component.getName())) return component;
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                Component found = find(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void layout(Container component)
    {
        component.doLayout();
        for (Component child : component.getComponents())
        {
            if (child instanceof Container) layout((Container) child);
        }
    }
}
