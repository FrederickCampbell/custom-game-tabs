# 2.3.1-rc2 — separate customization candidate

**Gate:** First install and manually accept RC1. Then back up your actual RuneLite profile/settings before RC2; pass `-Rc1Accepted` to the RC2 installer. No live gameplay acceptance has been done here. RC2 is a continuation of the RC1 source; a separate local commit provides a clean rollback/review boundary. No public repository/Plugin Hub changes.

## Implemented

- Four dock growth modes: right/down (original), left/down, right/up and left/up. The same integer row/column mapping is used by rendering, absolute hit-region publication and projected freeform coordinates. Existing responsive wrapping and rectangle extents are retained. Changing growth never changes which native operation a tab represents, moves native interface contents, or translates input. The dropdown is disabled in freeform mode.
- Eight layout slots, including the original slots 1–3 unchanged. Name each independently (e.g. Slayer, Bossing, Skilling). New layout names are separate profile-scoped `layoutName1`–`layoutName8` config keys, never embedded in layout geometry. Names are bounded to 32 Unicode code points, and blank restores the default. A single compact selector and three buttons replace the original three repeated rows. No new navigation window, threads, external dependencies, or per-frame scans.
- Keep original presets and `verticaltabsreplacement`. Added slots use `freeformPreset4`–`freeformPreset8`. Names never modify saved geometry. Reset explicitly clears all eight layouts and names. Original recovery behavior remains.
- Existing v1/v2/v3 snapshots remain readable. v3 has the original right/down growth. v1/v2 lack appearance and therefore retain the existing appearance settings when loaded, as before. A new v4 snapshot extends the appearance record with an explicit growth enum; malformed or mismatched version/field counts are rejected. Default growth continues to write v3; nondefault growth writes v4. **Downgrade warning:** RC1/2.3.0 cannot read a v4 snapshot. Back up the RuneLite profile before testing RC2; if downgrading, restore that profile or first load/resave affected slots using right/down. Slots 4–8 and names are ignored by older versions.

## Acceptance

Run the original RC1 checklist again, then test all four growth modes in a dock with 1, 4 and 14 columns, and at a width that triggers responsive wrapping. Compare actual rendered location with click and hover; check incomplete final rows, right-click menus and conversion to Freeform. Drawer, dock and native menu behavior must remain unchanged. Save different growth directions in slots 1, 3 and 8; name them, restart, switch profiles, load and restore previous. Verify existing v1–v3 layouts load and default-direction slots remain v3. Test long names and the narrow sidebar at OS scaling settings; no full RuneLite Swing screenshot available here.

## Deliberately not implemented yet

Multiple independent bars, per-bar/individual appearance inheritance, bar-to-bar anchoring, extra drawers, per-preset dock position, and a transaction-based editor require new ownership and migration contracts. They remain gated on the live Stretched Mode/native-menu checks. See RC1_ENGINEERING_HISTORY.md for the roadmap and source research. No broad source rewrite or claimed compatibility guarantee. Actual FPS and memory remain unmeasured; compare equivalent baseline and new layouts using the RC1 profiling procedure.
