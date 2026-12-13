package com.freddy.customgametabs;

import java.awt.Point;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A bounded, plain-text envelope around the existing Classic preset format. */
final class LayoutTransfer
{
    private static final String PREFIX = "CGT-CLASSIC-1:";
    private static final int MAX_TEXT = 65536;
    private static final int MAX_SNAPSHOT = 4096;
    private static final int MAX_COORDINATE = 32768;

    static final class Entry
    {
        final int slot;
        final String name;
        final String snapshot;

        Entry(int slot, String name, String snapshot)
        {
            if (slot < 1 || slot > ActivityLayoutStore.PRESET_COUNT) throw invalid();
            this.slot = slot;
            this.name = ActivityLayoutStore.normalizeName(name);
            this.snapshot = snapshot;
            if (snapshot != null) validateSnapshot(snapshot);
        }
    }

    final boolean all;
    final List<Entry> entries;

    LayoutTransfer(boolean all, List<Entry> entries)
    {
        this.all = all;
        this.entries = List.copyOf(entries);
        if (entries.size() != (all ? ActivityLayoutStore.PRESET_COUNT : 1)) throw invalid();
        Set<Integer> slots = new HashSet<>();
        for (Entry entry : entries)
            if (!slots.add(entry.slot) || (!all && entry.snapshot == null)) throw invalid();
    }

    String encode()
    {
        StringBuilder out = new StringBuilder(all ? "all" : "one");
        for (Entry entry : entries)
            out.append('\n').append(entry.slot).append(':').append(pack(entry.name)).append(':')
                .append(entry.snapshot == null ? "-" : pack(entry.snapshot));
        return PREFIX + pack(out.toString());
    }

    static LayoutTransfer decode(String input)
    {
        if (input == null || input.length() > MAX_TEXT) throw invalid();
        String text = input.strip();
        if (!text.startsWith(PREFIX)) throw invalid();
        try
        {
            String[] lines = unpack(text.substring(PREFIX.length())).split("\n", -1);
            boolean all = "all".equals(lines[0]);
            if (!all && !"one".equals(lines[0])) throw invalid();
            if (lines.length != (all ? ActivityLayoutStore.PRESET_COUNT + 1 : 2)) throw invalid();
            List<Entry> entries = new ArrayList<>();
            for (int i = 1; i < lines.length; i++)
            {
                String[] fields = lines[i].split(":", -1);
                if (fields.length != 3) throw invalid();
                String name = unpack(fields[1]);
                if (!name.equals(ActivityLayoutStore.normalizeName(name))) throw invalid();
                entries.add(new Entry(Integer.parseInt(fields[0]), name,
                    "-".equals(fields[2]) ? null : unpack(fields[2])));
            }
            return new LayoutTransfer(all, entries);
        }
        catch (IllegalArgumentException ex) { throw invalid(); }
    }

    private static void validateSnapshot(String raw)
    {
        if (raw.length() > MAX_SNAPSHOT) throw invalid();
        ActivityLayoutSnapshot snapshot = ActivityLayoutSnapshot.parse(raw);
        if (snapshot == null || snapshot.getCanvasWidth() > MAX_COORDINATE
            || snapshot.getCanvasHeight() > MAX_COORDINATE) throw invalid();
        String[] fields = raw.split("\\|", -1);
        if (Integer.parseInt(fields[1]) <= 0 || Integer.parseInt(fields[2]) <= 0) throw invalid();
        for (Point point : snapshot.intendedLocations().values()) validatePoint(point);
        validatePoint(snapshot.getDrawerHandle());
        // New exports use canonical snapshot strings. Legacy v1 is placement-only;
        // retain its original form rather than expanding it into a complete layout.
        if (snapshot.isLegacyPlacementOnly())
        {
            if (fields.length != 4) throw invalid();
            Set<Integer> seen = new HashSet<>();
            for (String item : fields[3].split(";", -1))
            {
                String[] coords = item.split(",", -1);
                if (coords.length != 3) throw invalid();
                int tab = Integer.parseInt(coords[0]);
                if (!LayoutSpec.isValidTab(tab) || !seen.add(tab)) throw invalid();
                validatePoint(new Point(Integer.parseInt(coords[1]), Integer.parseInt(coords[2])));
            }
        }
        else if (!snapshot.encode().equals(raw)) throw invalid();
    }

    private static void validatePoint(Point p)
    {
        if (p != null && (Math.abs((long) p.x) > MAX_COORDINATE || Math.abs((long) p.y) > MAX_COORDINATE)) throw invalid();
    }

    private static String pack(String value)
    {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String unpack(String value)
    {
        String result = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        if (!pack(result).equals(value)) throw invalid();
        return result;
    }

    private static IllegalArgumentException invalid()
    {
        return new IllegalArgumentException("Invalid or unsupported Classic layout export.");
    }
}
