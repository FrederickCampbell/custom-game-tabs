package com.freddy.customgametabs;

import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class SidebarDesignTest
{
    @Test public void findsFocusOnlyWithinNamedSidebarControls() throws Exception
    {
        SwingUtilities.invokeAndWait(() -> {
            JPanel root = new JPanel();
            JPanel named = new JPanel();
            named.setName("control");
            JTextField field = new JTextField()
            {
                @Override public boolean isFocusOwner() { return true; }
            };
            named.add(field);
            root.add(named);
            assertEquals("control", SidebarDesign.focusedControl(root));
            field.setName("exact-value");
            assertEquals("exact-value", SidebarDesign.focusedControl(root));
            named.remove(field);
            assertNull(SidebarDesign.focusedControl(root));
        });
    }
}
