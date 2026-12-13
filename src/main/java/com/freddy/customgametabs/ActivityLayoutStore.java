package com.freddy.customgametabs;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;

/** Persists complete activity layouts while reusing the 2.1.x keys for migration. */
@Singleton
final class ActivityLayoutStore
{
    static final int PRESET_COUNT = 8;
    private static final String NAME_PREFIX = "layoutName";

    private static final String PRESET_PREFIX = "freeformPreset";
    private static final String RECOVERY_KEY = "freeformRecovery";
    private static final String WORKING_KEY = "freeformWorking";

    private final ConfigManager configManager;
    // At most ten snapshot keys. Compare raw text so profile switches and external edits invalidate naturally.
    private final Map<String, String> encodedCache = new HashMap<>();
    private final Map<String, ActivityLayoutSnapshot> snapshotCache = new HashMap<>();

    @Inject
    ActivityLayoutStore(ConfigManager configManager)
    {
        this.configManager = configManager;
    }

    ActivityLayoutSnapshot loadPreset(int slot)
    {
        return validSlot(slot)
            ? load(presetKey(slot))
            : null;
    }

    void savePreset(int slot, ActivityLayoutSnapshot snapshot)
    {
        if (validSlot(slot) && snapshot != null)
        {
            save(presetKey(slot), snapshot);
        }
    }

    boolean hasPreset(int slot)
    {
        return loadPreset(slot) != null;
    }

    ActivityLayoutSnapshot loadRecovery()
    {
        return load(RECOVERY_KEY);
    }

    void saveRecovery(ActivityLayoutSnapshot snapshot)
    {
        if (snapshot != null)
        {
            save(RECOVERY_KEY, snapshot);
        }
    }

    boolean hasRecovery()
    {
        return loadRecovery() != null;
    }

    ActivityLayoutSnapshot loadWorking()
    {
        return load(WORKING_KEY);
    }

    void saveWorking(ActivityLayoutSnapshot snapshot)
    {
        if (snapshot != null)
        {
            save(WORKING_KEY, snapshot);
        }
    }

    boolean hasWorking()
    {
        return loadWorking() != null;
    }

    String presetName(int slot)
    {
        if (!validSlot(slot))
        {
            return "";
        }
        final String name = normalizeName(configManager.getConfiguration(CustomGameTabsConfig.GROUP, NAME_PREFIX + slot));
        return name.isEmpty() ? "Layout " + slot : name;
    }

    void renamePreset(int slot, String value)
    {
        if (!validSlot(slot))
        {
            return;
        }
        final String name = normalizeName(value);
        if (name.isEmpty())
        {
            configManager.unsetConfiguration(CustomGameTabsConfig.GROUP, NAME_PREFIX + slot);
        }
        else
        {
            configManager.setConfiguration(CustomGameTabsConfig.GROUP, NAME_PREFIX + slot, name);
        }
    }

    boolean isPresetOccupied(int slot)
    {
        if (!validSlot(slot)) return false;
        String raw = configManager.getConfiguration(CustomGameTabsConfig.GROUP, presetKey(slot));
        return raw != null && !raw.isBlank();
    }

    LayoutTransfer.Entry exportEntry(int slot)
    {
        if (!validSlot(slot)) throw new IllegalArgumentException("Invalid slot");
        String name = normalizeName(configManager.getConfiguration(CustomGameTabsConfig.GROUP, NAME_PREFIX + slot));
        String raw = configManager.getConfiguration(CustomGameTabsConfig.GROUP, presetKey(slot));
        return new LayoutTransfer.Entry(slot, name, raw == null || raw.isBlank() ? null : raw);
    }

    LayoutTransfer exportAll()
    {
        java.util.List<LayoutTransfer.Entry> entries = new java.util.ArrayList<>();
        for (int slot = 1; slot <= PRESET_COUNT; slot++) entries.add(exportEntry(slot));
        return new LayoutTransfer(true, entries);
    }

    void importEntry(int slot, LayoutTransfer.Entry entry)
    {
        if (!validSlot(slot) || entry.snapshot == null) throw new IllegalArgumentException("Invalid layout");
        // Preserve v1 placement-only semantics and the existing config keys.
        configManager.setConfiguration(CustomGameTabsConfig.GROUP, presetKey(slot), entry.snapshot);
        renamePreset(slot, entry.name);
    }

    void importTransfer(LayoutTransfer transfer, int destination)
    {
        if (transfer.all)
        {
            // Merge occupied slots only. An empty slot in a shared backup never deletes local data.
            for (LayoutTransfer.Entry entry : transfer.entries)
                if (entry.snapshot != null) importEntry(entry.slot, entry);
        }
        else importEntry(destination, transfer.entries.get(0));
    }

    static boolean isSnapshotKey(String key)
    {
        return WORKING_KEY.equals(key) || RECOVERY_KEY.equals(key)
            || (key != null && key.startsWith(PRESET_PREFIX));
    }

    static boolean isNameKey(String key)
    {
        return key != null && key.startsWith(NAME_PREFIX);
    }

    static String normalizeName(String value)
    {
        if (value == null)
        {
            return "";
        }
        final String name = value.replaceAll("[\\p{Cntrl}]", " ").strip();
        final int count = name.codePointCount(0, name.length());
        return count <= 32 ? name : name.substring(0, name.offsetByCodePoints(0, 32));
    }

    void clearAll()
    {
        for (int slot = 1; slot <= PRESET_COUNT; slot++)
        {
            configManager.unsetConfiguration(CustomGameTabsConfig.GROUP, presetKey(slot));
            configManager.unsetConfiguration(CustomGameTabsConfig.GROUP, NAME_PREFIX + slot);
        }
        configManager.unsetConfiguration(CustomGameTabsConfig.GROUP, RECOVERY_KEY);
        configManager.unsetConfiguration(CustomGameTabsConfig.GROUP, WORKING_KEY);
    }

    private synchronized ActivityLayoutSnapshot load(String key)
    {
        final String encoded = configManager.getConfiguration(CustomGameTabsConfig.GROUP, key);
        if (!encodedCache.containsKey(key) || !Objects.equals(encodedCache.get(key), encoded))
        {
            encodedCache.put(key, encoded);
            snapshotCache.put(key, ActivityLayoutSnapshot.parse(encoded));
        }
        return snapshotCache.get(key);
    }

    private void save(String key, ActivityLayoutSnapshot snapshot)
    {
        configManager.setConfiguration(
            CustomGameTabsConfig.GROUP,
            key,
            snapshot.encode()
        );
    }

    private static String presetKey(int slot)
    {
        return PRESET_PREFIX + slot;
    }

    private static boolean validSlot(int slot)
    {
        return slot >= 1 && slot <= PRESET_COUNT;
    }
}
