package com.freddy.customgametabs;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

final class TabLayout
{
    private static final String[] SHOW_KEYS = new String[]
    {
        "showCombat", "showSkills", "showQuests", "showInventory",
        "showEquipment", "showPrayer", "showMagic", "showFriendsChat",
        "showIgnore", "showFriends", "showLogout", "showOptions",
        "showEmotes", "showMusic"
    };

    private static final String[] CANONICAL_NAMES = new String[]
    {
        "combat", "skills", "quests", "inventory", "equipment", "prayer",
        "magic", "friends chat", "ignore", "friends", "logout", "options",
        "emotes", "music"
    };

    // Only retain the latest value for each setting, not an ever-growing map of
    // presets. Immutable entries can safely be shared by the client thread and EDT.
    private static volatile ParsedTabs cachedOrder;
    private static volatile ParsedTabs cachedDrawer;
    private static final int MAX_CACHED_TEXT = 4096;

    private static final class ParsedTabs
    {
        final String text;
        final int mask;
        final List<Integer> completeOrder;

        ParsedTabs(String text)
        {
            this.text = text;
            final LinkedHashSet<Integer> parsed = parse(text);
            int bits = 0;
            for (int tab : parsed) bits |= 1 << tab;
            mask = bits;
            for (int tab = 0; tab < LayoutSpec.TABS.length; tab++) parsed.add(tab);
            completeOrder = List.copyOf(parsed);
        }
    }

    private static ParsedTabs parsedTabs(String text, boolean drawer)
    {
        ParsedTabs cached = drawer ? cachedDrawer : cachedOrder;
        if (cached != null && Objects.equals(cached.text, text)) return cached;
        ParsedTabs parsed = new ParsedTabs(text);
        // Oversized configuration strings still work, but are not retained.
        if (text == null || text.length() <= MAX_CACHED_TEXT)
        {
            if (drawer) cachedDrawer = parsed;
            else cachedOrder = parsed;
        }
        return parsed;
    }

    static void clearCache()
    {
        cachedOrder = null;
        cachedDrawer = null;
    }

    private TabLayout()
    {
    }

    static List<Integer> fullOrder(CustomGameTabsConfig config)
    {
        // Keep the public-to-package contract: callers may reorder this copy.
        return new ArrayList<>(parsedTabs(config.tabOrder(), false).completeOrder);
    }

    static List<Integer> mainOrder(CustomGameTabsConfig config)
    {
        return orderFor(config, TabState.MAIN);
    }

    static List<Integer> drawerOrder(CustomGameTabsConfig config)
    {
        return orderFor(config, TabState.DRAWER);
    }

    static List<Integer> includedOrder(CustomGameTabsConfig config)
    {
        return orderFor(config, null);
    }

    private static List<Integer> orderFor(CustomGameTabsConfig config, TabState requested)
    {
        final int drawer = parsedTabs(config.drawerTabs(), true).mask;
        final List<Integer> order = parsedTabs(config.tabOrder(), false).completeOrder;
        final List<Integer> result = new ArrayList<>(order.size());
        for (int tab : order)
        {
            if (isShown(config, tab)
                && (requested == null || ((drawer & (1 << tab)) != 0) == (requested == TabState.DRAWER)))
            {
                result.add(tab);
            }
        }
        return result;
    }

    /** Compatibility alias for 2.1.x tests/helpers. */
    static List<Integer> visibleOrder(CustomGameTabsConfig config)
    {
        return mainOrder(config);
    }

    static TabState state(CustomGameTabsConfig config, int tabIndex)
    {
        if (!isShown(config, tabIndex))
        {
            return TabState.HIDDEN;
        }

        final int drawer = parsedTabs(config.drawerTabs(), true).mask;
        return (drawer & (1 << tabIndex)) != 0
            ? TabState.DRAWER
            : TabState.MAIN;
    }

    static String showKey(int tabIndex)
    {
        return tabIndex >= 0 && tabIndex < SHOW_KEYS.length
            ? SHOW_KEYS[tabIndex]
            : "";
    }

    static String canonicalOrderString(List<Integer> order)
    {
        final StringBuilder out = new StringBuilder();
        final LinkedHashSet<Integer> sanitized = new LinkedHashSet<>();
        if (order != null)
        {
            for (Integer tab : order)
            {
                if (tab != null && LayoutSpec.isValidTab(tab))
                {
                    sanitized.add(tab);
                }
            }
        }
        for (int tab = 0; tab < LayoutSpec.TABS.length; tab++)
        {
            sanitized.add(tab);
        }

        boolean first = true;
        for (int tab : sanitized)
        {
            if (!first)
            {
                out.append(", ");
            }
            out.append(CANONICAL_NAMES[tab]);
            first = false;
        }
        return out.toString();
    }

    static String encodeTabs(Set<Integer> tabs)
    {
        final StringBuilder out = new StringBuilder();
        boolean first = true;
        for (int tab : tabs)
        {
            if (!LayoutSpec.isValidTab(tab))
            {
                continue;
            }
            if (!first)
            {
                out.append(',');
            }
            out.append(tab);
            first = false;
        }
        return out.toString();
    }

    static boolean isShown(CustomGameTabsConfig config, int tabIndex)
    {
        switch (tabIndex)
        {
            case 0: return config.showCombat();
            case 1: return config.showSkills();
            case 2: return config.showQuests();
            case 3: return config.showInventory();
            case 4: return config.showEquipment();
            case 5: return config.showPrayer();
            case 6: return config.showMagic();
            case 7: return config.showFriendsChat();
            case 8: return config.showIgnore();
            case 9: return config.showFriends();
            case 10: return config.showLogout();
            case 11: return config.showOptions();
            case 12: return config.showEmotes();
            case 13: return config.showMusic();
            default: return false;
        }
    }

    static LinkedHashSet<Integer> parse(String text)
    {
        final LinkedHashSet<Integer> result = new LinkedHashSet<>();
        if (text == null || text.isBlank())
        {
            return result;
        }

        for (String raw : text.split("[,;\\n]+"))
        {
            final int resolved = resolve(raw);
            if (resolved >= 0)
            {
                result.add(resolved);
            }
        }
        return result;
    }

    private static int resolve(String raw)
    {
        final String token = normalize(raw);
        if (token.isEmpty())
        {
            return -1;
        }

        switch (token)
        {
            case "0": case "combat": case "combatoptions": case "attack": return 0;
            case "1": case "skills": case "stats": return 1;
            case "2": case "quest": case "quests": case "questlist": return 2;
            case "3": case "inventory": case "inv": case "bag": return 3;
            case "4": case "equipment": case "wornequipment": case "gear": return 4;
            case "5": case "prayer": case "prayers": return 5;
            case "6": case "magic": case "spellbook": case "spells": return 6;
            case "7": case "friendschat": case "friendchat": case "fc": case "clanchat": return 7;
            case "8": case "ignore": case "ignorelist": return 8;
            case "9": case "friend": case "friends": case "friendlist": return 9;
            case "10": case "logout": case "exit": return 10;
            case "11": case "option": case "options": case "setting": case "settings": return 11;
            case "12": case "emote": case "emotes": return 12;
            case "13": case "music": case "musicplayer": return 13;
            default: return -1;
        }
    }

    private static String normalize(String value)
    {
        return value == null
            ? ""
            : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
