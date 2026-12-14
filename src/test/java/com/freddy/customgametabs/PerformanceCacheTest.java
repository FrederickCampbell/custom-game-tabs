package com.freddy.customgametabs;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class PerformanceCacheTest
{
    private static final class Settings implements CustomGameTabsConfig
    {
        String order = "magic, bag; magic\nsettings";
        String drawer = "magic, inventory";
        boolean skills = true;
        @Override public String tabOrder() { return order; }
        @Override public String drawerTabs() { return drawer; }
        @Override public boolean showSkills() { return skills; }
    }

    @Test public void cachesFollowValueChangesAcrossProfilesAndClear()
    {
        Settings a = new Settings(), b = new Settings();
        b.order = "music, combat";
        b.drawer = "exit";
        assertEquals(Arrays.asList(6, 3), TabLayout.drawerOrder(a));
        assertEquals(Arrays.asList(10), TabLayout.drawerOrder(b));
        assertEquals(TabState.DRAWER, TabLayout.state(a, 3));
        a.drawer = "skills";
        assertEquals(TabState.MAIN, TabLayout.state(a, 3));
        assertEquals(TabState.DRAWER, TabLayout.state(a, 1));
        a.skills = false;
        assertEquals(TabState.HIDDEN, TabLayout.state(a, 1));
        assertTrue(TabLayout.drawerOrder(a).isEmpty());
        a.skills = true;
        a.drawer = null;
        assertEquals(TabState.MAIN, TabLayout.state(a, 1));
        a.drawer = " ".repeat(4097) + "music";
        assertEquals(Arrays.asList(13), TabLayout.drawerOrder(a));
        TabLayout.clearCache();
        assertEquals(Arrays.asList(13), TabLayout.drawerOrder(a));
    }

    @Test public void returnedListsRemainMutableAndDetached()
    {
        Settings a = new Settings();
        List<Integer> first = TabLayout.fullOrder(a);
        first.clear();
        assertEquals(14, TabLayout.fullOrder(a).size());
        assertEquals(Integer.valueOf(6), TabLayout.fullOrder(a).get(0));
        TabLayout.drawerOrder(a).clear();
        assertEquals(Arrays.asList(6, 3), TabLayout.drawerOrder(a));
        a.order = "exit, skills";
        assertEquals(Integer.valueOf(10), TabLayout.fullOrder(a).get(0));
    }

}
