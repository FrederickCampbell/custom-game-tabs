## 2.4.0-rc15 — Measured layout parsing optimization

- Cache the last parsed tab-order and drawer-membership strings separately; use a fixed fourteen-tab bitmask and immutable cached ordering, while preserving mutable copies returned to callers and immediate visibility changes.
- Do not retain oversized settings; clear the caches on shutdown. No new configuration keys or runtime dependencies.
- Retain RC14 rendering, input, skinning, sticky-group geometry, drawer behavior, presets and compliance corrections unchanged. A hit-region optimization was evaluated and rejected because CPU results were inconclusive.
- See `docs/RC15_PERFORMANCE_AUDIT.md` for isolated measurements, limitations and local profiling steps. Full RuneLite-linked Gradle and live validation are pending.

## 2.4.0-rc14 — Plugin Hub compliance cleanup

- Preserve sidebar focus by inspecting only the plugin's own component tree.
- Scroll the sidebar via its scrollbar model, without synthetic wheel events.
- Extend the production-source compliance scan and add sidebar regression coverage.
- No changes to native tab operations, rendering, sticky groups, snapping, geometry, or saved layouts.

## 2.4.0-rc13 — Preserve sticky groups when changing button dimensions

- Capture the old Freeform cell size and spacing before applying the new dimensions. Reflow snapped groups on their canonical coordinates using the existing sticky adjacency rule.
- Preserve rows, columns, grid shape and inferred edge/center anchors; save the new intended coordinates rather than the temporarily clamped viewport.
- Keep separate loose tabs at their intended positions and retain the drawer's existing handle placement and rendering path. Stick Together off retains independent placement.
- Existing presets, native input, artwork, snapping and drag gesture logic are unchanged. Previously corrupted or ambiguous arrangements may need a saved preset or manual re-snap.
- Regression geometry and source-contract tests pass in a limited Java 11 harness; full Gradle and live-client acceptance are still required.

## 2.4.0-rc12 — Native interface skin compatibility candidate

- Add Auto, Native skin and Custom colors artwork preference in normal RuneLite appearance settings.
- Read active modern tab stone replacements through the public client API; use existing icon override support. Apply button artwork in docked, freeform and drawer rendering, including the drawer handle.
- Preserve custom color choices, configured opacity, geometry, snapping, input, and preset format. No mandatory dependencies or new polling tasks.
- Partial or malformed skins fall back safely; exact arbitrary pack chrome and live client compatibility are not certified.
- See `docs/RC12_SKIN_COMPATIBILITY.md` for research and validation limitations.

## 2.4.0-rc11 — Precision sidebar controls

- Match Character Export RC14's small control fonts consistently, including combo renderers, spinner editors and tab labels.
- Replace the size/spacing value labels with editable exact inputs; support arrow-key nudging, Ctrl-wheel, Shift-modified steps, and middle/Shift-drag.
- Commit drag changes on release; ordinary wheel scrolling remains intact. Enter applies typed input; Escape or loss of focus discards unconfirmed text. Right-click resets the individual value.
- No changes to gameplay, sticky groups, snapping, layout serialization, or drawer geometry.
- Java 11 Swing fixture and precision regression methods passed; full Gradle/live-client verification remains necessary.

## 2.4.0-rc10 — Classic sidebar polish

- Match Character Export’s compact typography and disclosure styling with right/down chevrons.
- Move reset and upgrade recovery into Manage layouts; show undo only when available.
- Use compact size and spacing sliders; keep reset grid columns in layout management for Freeform.
- Remove redundant drawer open control; retain native handle behavior. No movement, snapping, or saved-layout format changes.
- Java 11 sidebar fixture checked; full Gradle and live client verification remain required.

## 2.4.0-rc9 — Classic drawer direction hotfix

- Restore the historical Auto preference for the roomiest fitting direction, including perpendicular expansion for docks.
- Preserve actual wrapped geometry and least-displacement fallback when no direction fits, as well as explicit direction behavior and fixed handle anchoring.
- No changes to saved layouts, input, movement, sticky groups, or sidebar. Full Gradle validation remains required.

## 2.4.0-rc8 — Classic QoL compilation hotfix

- Route dock layout locking through a method on the overlay subclass, where RuneLite’s protected setMovable method is accessible.
- Add a regression test for native dock movement lock/unlock. No geometry, snapping, sticky-group, or layout-format changes.
- Full Gradle validation remains required before installation.

## 2.4.0-rc7 — Classic QoL (validation candidate)

- Add versioned text sharing for current/saved layouts and all eight preset slots. Validate imported payloads before writing; preserve original snapshot bytes, including placement-only v1 presets. Merge occupied slots only and confirm replacements. Duplicate a saved preset without loading it.
- Show saved/empty/unreadable slot state, quick size/spacing, Snap Buttons and Stick Together together, and layout lock. Hide dock-only controls in Freeform; grid column count remains available in Recovery.
- Add tab counts, native sprite thumbnails when available, drag-reorder with arrow fallback, default order reset, and a guarded individual grid-position reset. Keep the existing single drawer and all Classic placement algorithms.
- Add a green outline during freeform group drags and capture the previous layout once per committed move for recovery. Do not serialize on mouse motion. Defer rebuilding hidden sidebars, coalesce refreshes, and preserve focus/scroll position when possible.
- Full Gradle build and live RuneLite acceptance remain release gates; see docs/RC7_QOL.md.

## 2.4.0-rc6 — Classic rollback (validation candidate)

- Restore the pre-rewrite 2.3.1-RC3 implementation and original magnetic/sticky-group workflow. Remove experimental modular bars, independent drawers, native bar overlay bridge, alternate gesture model, and experimental Studio/inspector code from production.
- Keep RC3's Stretched Mode, input-lifecycle, menu, tooltip, clipping, and responsive-geometry corrections. No new movement or snapping algorithm.
- Adapt Character Export RC14 sidebar styling to the original controls; collapse tab membership, drawer options, and recovery by default. Global appearance is back in RuneLite's standard plugin configuration.
- Honor the saved drawer handle, even when it coincides with the old default. Provide explicit recovery of the legacy upgrade snapshot if present. Experimental configuration data remains untouched.
- Retain every pre-rewrite test, adapt the sidebar test to open its collapsed section, and add EventBus registration, snap/cluster, and saved drawer placement checks.
- Install using a manifest-verified staging rollback; known obsolete experimental source files are removed only in staging, with the live source archived after a successful build. Unknown/modified obsolete source files block promotion.

## 2.3.1-rc3 — Fixed layout / responsive anchors (development candidate)

- Preserve configured dock columns by default; retain previous adaptive behavior as opt-in.
- Add explicit drawer line length and optional automatic drawer fitting; explicit expansion direction no longer flips unless opted in.
- Share cached dock geometry between renderer and projected positions; keep RuneLite native dock placement.
- Resolve freeform edge and center anchors in logical canvas coordinates; preserve rigid component spacing. Clip rendering and hit testing to the actual logical viewport, including oversized groups.
- Stop writing native overlay preferences on the resize path; preserve canonical placement on passive saves with unchanged membership. Keep original placement when loading presets at a different size.
- Avoid reprocessing internal snapshot configuration events as geometry edits.
- Preserve existing native tab/menu behavior and v1–v4 snapshot formats. See RC3 documentation for caveats and test status.

# Changelog

## 2.3.0 - 2026-11-14
- Follow up on live-test regressions: retain hitboxes until a replacement frame completes, put CGT input ahead of ordinary plugin consumers while preserving translation, arbitrate tooltips after Mouse Highlight, restore compact sidebar rows, and use wrapped geometry for drawer direction selection.
- Fix Stretched Mode listener ordering and invalidate hit regions when overlays are not drawn.
- Serialize freeform gestures on the client thread and cancel stale queued input during lifecycle transitions.
- Make drawer animation target changes idempotent and hit testing follow paint order.
- Wrap oversized drawers and adapt dock columns to the available logical viewport without rewriting preferences.
- Respect widget/global sprite overrides and improve narrow-sidebar controls, accessible names and explanations.
- Cache unchanged snapshots, remove redundant snapping code, reduce diagnostic logging, and add Java 11 CI and behavioral regression tests.
- Preserve configuration keys and existing preset formats. Correct Combat Options hover priority while retaining third-party tab context-menu actions such as Sailing Reorderer's controls.
- User-reported live acceptance of ordinary tab, drawer, tooltip, and Stretched Mode behavior; keep broader third-party conflict coverage as an ongoing compatibility test.

## 2.2.2 - 2026-09-15
- Upgrade new activity presets to snapshot v3 so **Save/Load** restores button size/spacing, opacity, tooltip visibility, and normal/hover/active/border colors exactly as saved.
- Keep v1/v2 presets backward-compatible without inventing appearance they never recorded; loading them preserves the current appearance until they are re-saved as v3.
- Treat each sticky Freeform cluster as one rigid resize component so narrowing the client cannot collapse grouped tabs into the same corner.
- Preserve nearest-edge affinity on live client resize: left-half components keep their left gap, right-half components keep their right gap, with the same behavior vertically.
- Add live canvas-resize detection that reapplies the canonical working snapshot before transient RuneLite overlay clamping can become the new layout.
- Never clamp resolved sticky members independently during snapshot restore/resize.
- Preserve sticky membership across resize and add regression tests for right-edge growth/shrink, independent left/right groups, and too-small canvases.

## 2.2.1 - 2026-09-15
- Own Freeform Alt-drag before RuneLite's generic overlay mover so moving custom tabs no longer leaks into camera movement or independent overlay-origin anchoring.
- Make Stick Together and Snap Buttons coexist: sticky groups move live as rigid units, can snap as units, and are re-detected after drops so newly attached tabs join immediately.
- Re-anchor Freeform snapshots as one rigid shape on client resize instead of scaling each tab coordinate independently, preserving exact internal spacing.
- Add a short eased drawer open/close animation, keep the handle geometrically stable, and migrate only the old isolated top-right default handle beside the Main cluster.
- Add targeted `[CGT 2.2.1]` runtime logging for input ownership, drag groups, snaps, drawer state, and legacy-handle migration.

## 2.2.0 - 2026-09-15
- Turn the Tab Layouts sidebar into the live activity-layout editor while leaving global appearance/behavior controls in RuneLite's normal plugin config.
- Upgrade the three preset slots from position-only snapshots to complete activity layouts: mode, row count, order, Main/Drawer/Hidden state, drawer behavior, freeform positions, drawer-handle position, and Stick Together groups.
- Add Main / Drawer / Hidden tab states so drawer-only tabs remain accessible without forcing permanently hidden tabs back into view.
- Add an OSRS-style drawer with Auto / Up / Down / Left / Right expansion, optional close-after-selection, remembered open state, and a movable handle in Freeform mode.
- Add the one-click Stick Together toggle: currently snapped/touching freeform clusters move as independent groups and separate again without changing position when disabled.
- Preserve legacy 2.1.x position-only presets and upgrade them naturally when re-saved.
- Reapply the canonical working Freeform layout after loading screens/top-level interface rebuilds so tabs do not fall back to RuneLite's transient top-right/default anchor.
- Keep drawer and main-tab activation on the native backing-widget OnOp path; no `client.menuAction` invocation is used.

## 2.1.2 - 2026-09-15
- Fix freeform preset loads collapsing tabs into the bottom-right corner by clearing RuneLite's persisted overlay origin before applying absolute snapshot coordinates.
- Use RuneLite's real overlay dimensions for freeform snapshot scaling/clamping.
- Persist a dedicated working freeform snapshot and restore it on startup/login so loose tabs return to the layout the user actually left.
- Normalize loose-tab placement after Alt-drag so future restarts and preset loads are not affected by mixed RIGHT/BOTTOM overlay origins.
- Preserve current freeform positions when button visibility/order changes rebuild the loose overlays.

## 2.1.1 - 2026-09-15
- Fix RuneLite startup failure caused by the package-private `TabLayoutMode` config enum being inaccessible to RuneLite's dynamic config proxy.
- Add a regression test requiring plugin-defined return types exposed by `CustomGameTabsConfig` to be public.

## 2.1.0 - 2026-09-14
- Replace the legacy Move Separately toggle with explicit Docked and Freeform layout modes while keeping Buttons Per Row for vertical, horizontal, and grid docks.
- Entering Freeform now unlocks the currently visible dock geometry in place instead of reviving historical loose-overlay coordinates.
- Add a lightweight RuneLite sidebar panel with three explicit Freeform preset slots plus non-destructive Reset Working Layout and Restore Previous Layout actions.
- Save preset/recovery positions as resolution-aware snapshots; visibility and button order remain global settings rather than preset state.
- Move Button Order into the Buttons section and remove the obsolete Advanced section.
- Make Show Tab Names off by default for new installs and route optional names through RuneLite's shared tooltip manager, yielding to native or already-queued tooltips.
- Keep loose overlay names stable for RuneLite position persistence even when the game's live tab action label changes.

## 2.0.2 - 2026-09-14
- Keep reconstructed native tab actions as real `CC_OP` / `CC_OP_LOW_PRIORITY` entries so RuneScape executes secondary tab operations normally.
- Use native static-widget menu coordinates (`param0 = -1`, backing STONE component id in `param1`) while preserving `MenuEntryAdded` replay for RuneLite-injected widget options.
- Cache each backing STONE's live primary action label and use it for hover names, with the existing tab definition only as fallback.
- Show the same native hover name for grouped and individually moved buttons.

## 2.0.1 - 2026-09-14
- Fix AWT/client-thread crash by caching native side-panel bounds on PostClientTick.
- Mouse hit-testing no longer calls RuneLite Widget visibility APIs off the client thread.
- Simplify overlay hit-testing to consume render-state snapshots.

## 2.0.0 - local development

- Refactored Java/package naming to `CustomGameTabs*` under `com.freddy.customgametabs`.
- Removed local release-candidate/test naming from the maintained source tree.
- Kept RuneScape responsible for tab and side-panel lifetime; no panel locking, restoration, or interface blocklists.
- Kept native `OnOp` forwarding for left-click actions.
- Added native-widget menu projection for right-click compatibility, including RuneLite-managed widget menu options keyed to the backing tab stone.
- Custom tab surfaces suppress scene/object menu entries underneath them.
- Changed tab rendering to a manual hook after the Resizable Modern minimap layer so the real side panel renders above overlapping custom tabs.
- Kept stateless one-shot snapping and RuneLite's own overlay persistence as the sole position state.
- Preserved only the historical config-group string as an intentional compatibility identifier for existing RuneLite settings.

## 2.3.1-rc1 — local correctness candidate (not published)

- Retain RuneLite slot-one listener ordering and exactly one native coordinate transformation.
- Cancel freeform Alt-drags when their display/logical viewport changes; restore pre-drag geometry rather than save a mixed-transform delta.
- Clear stale left-click suppression before a new physical press.
- Add viewport and input-pipeline regression cases; preserve all existing tests and configuration keys.
- Historical audit and validation-first installer included. Full Gradle and live client acceptance pending.

## 2.3.1-rc2 — customization candidate (not published)

- Add four dock growth directions with identical render/projected placement mapping.
- Expand saved layouts to eight nameable slots in one compact selector.
- Version nondefault directional appearance snapshots as v4; retain v1–v3 parsing and v3 default encoding.
- Add migration, geometry, hit-region and named-slot regressions. Requires RC1 live acceptance and complete candidate build before installation.
