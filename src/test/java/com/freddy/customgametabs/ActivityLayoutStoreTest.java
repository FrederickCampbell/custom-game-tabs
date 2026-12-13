package com.freddy.customgametabs;

import net.runelite.client.config.ConfigManager;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ActivityLayoutStoreTest
{
    @Test
    public void newNamedSlotsDoNotChangeExistingPresetKeys()
    {
        ConfigManager manager = mock(ConfigManager.class);
        ActivityLayoutStore store = new ActivityLayoutStore(manager);
        assertEquals("Layout 1", store.presetName(1));
        assertEquals("Layout 8", store.presetName(8));
        store.renamePreset(8, "  Bossing  ");
        verify(manager).setConfiguration(CustomGameTabsConfig.GROUP, "layoutName8", "Bossing");
        store.renamePreset(8, " ");
        verify(manager).unsetConfiguration(CustomGameTabsConfig.GROUP, "layoutName8");
        when(manager.getConfiguration(CustomGameTabsConfig.GROUP, "freeformPreset8")).thenReturn("1|800|600|3,100,100");
        assertNotNull(store.loadPreset(8));
        assertNull(store.loadPreset(9));
        assertEquals(32, ActivityLayoutStore.normalizeName("a".repeat(40)).length());
    }

    @Test
    public void unchangedTextReusesSnapshotButExternalChangeAndRemovalInvalidate()
    {
        ConfigManager manager = mock(ConfigManager.class);
        String key = "freeformWorking";
        when(manager.getConfiguration(CustomGameTabsConfig.GROUP, key)).thenReturn("1|800|600|3,100,100");
        ActivityLayoutStore store = new ActivityLayoutStore(manager);
        ActivityLayoutSnapshot initial = store.loadWorking();
        assertNotNull(initial);
        assertSame(initial, store.loadWorking());
        when(manager.getConfiguration(CustomGameTabsConfig.GROUP, key)).thenReturn("1|800|600|3,200,100");
        assertNotSame(initial, store.loadWorking());
        when(manager.getConfiguration(CustomGameTabsConfig.GROUP, key)).thenReturn(null);
        assertFalse(store.hasWorking());
    }
    @Test
    public void importsPreserveLegacyPlacementBytesAndEmptySlotsDoNotEraseData()
    {
        ConfigManager manager = mock(ConfigManager.class);
        ActivityLayoutStore store = new ActivityLayoutStore(manager);
        String old = "1|800|600|3,100,100";
        java.util.List<LayoutTransfer.Entry> entries = new java.util.ArrayList<>();
        for (int i = 1; i <= 8; i++) entries.add(new LayoutTransfer.Entry(i, "Bossing", i == 2 ? old : null));
        store.importTransfer(new LayoutTransfer(true, entries), 1);
        verify(manager).setConfiguration(CustomGameTabsConfig.GROUP, "freeformPreset2", old);
        verify(manager).setConfiguration(CustomGameTabsConfig.GROUP, "layoutName2", "Bossing");
        verifyNoMoreInteractions(manager);
    }

}
