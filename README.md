# Custom Game Tabs

**2.4.0-RC9 Classic drawer direction hotfix** — compact preset sharing and everyday layout controls on the RC6 Classic baseline. The original sticky-group and snapping algorithms remain unchanged. See [QoL notes and acceptance](docs/RC7_QOL.md).

Custom Game Tabs replaces the visible Resizable Modern game-tab rail with configurable RuneLite overlays while keeping RuneScape's native tab widgets as the behavioral source of truth.

## Design

- Direct left-clicks reuse the native tab `OnOp` listener. Reconstructed right-click actions remain native `CC_OP` / `CC_OP_LOW_PRIORITY` entries so RuneScape performs the selected widget operation.
- The backing `STONE` widgets remain in RuneScape's normal hierarchy and provide action labels, listeners, and widget identity. The plugin does not maintain its own panel-open state.
- `MenuEntryAdded` is replayed with the backing component id so RuneLite-managed widget menu options can attach to a custom tab.
- Custom tab surfaces suppress scene/object/NPC menu entries underneath them, like native UI controls. Once RuneScape's minimenu is open, it owns mouse input.
- Custom tabs render after the Resizable Modern minimap layer and before the native side-panel layers, so the real side panel visually and interactively wins overlaps.
- `client.menuAction(...)` is never used. Game-tab activation follows the native `OnOp` path accepted during Plugin Hub review.

## Activity layouts

The **Tab Layouts** sidebar is the live editor for activity-specific layouts. Each of the eight nameable saved layouts stores geometry, behavior, and appearance:

- Docked or Freeform mode and Buttons per row
- Tab order
- Per-tab **Main / Drawer / Hidden** state
- Drawer enabled state, direction, open/closed state, and close-after-selection behavior
- Freeform tab positions and the Freeform drawer-handle position
- **Stick Together** state and detected snapped groups
- Button size/spacing, opacity, tab-name tooltip visibility, and button/border colors

The dock’s absolute screen position remains a global RuneLite overlay preference; it is not stored separately in each preset. Loading a newly saved layout restores its recorded geometry/behavior and visual appearance. Older v1/v2 presets remain readable; because they never recorded appearance, they keep the current appearance when loaded and gain appearance data the next time they are saved.

## Sharing and quick controls

Expand **Share & manage** to export the selected saved layout, export the current arrangement, export all eight slots, import a layout into the selected slot, or duplicate a saved layout. Exports are versioned copyable text. Importing a bundle merges occupied source slots; empty source slots never erase local presets. Import does not automatically load a layout. Existing slots require confirmation before replacement. Export your presets first if you want an independent backup. Freeform geometry and all fields contained in the existing v1–v4 snapshots are preserved; native dock position, global snap/lock and optional fit settings are not per-preset data.

The sidebar provides quick size, spacing, snap/stick and layout lock controls. The existing settings remain usable through the standard config panel where applicable. Drag tab names to reorder, or use the original arrow buttons. Right-click a Main tab name to reset that tab to its grid slot if safe. Lock Layout prevents overlay drag editing, not explicit preset changes or configuration changes. A green outline identifies members of the currently dragged freeform group. Restore Previous Layout restores a full previous snapshot, not an unlimited undo history.

## Drawer

Tabs assigned to **Drawer** stay out of the main layout but remain available through a compact OSRS-style drawer handle. Truly **Hidden** tabs do not appear in either place.

The drawer supports **Auto / Up / Down / Left / Right** expansion with a short eased slide/fade animation. Auto chooses a useful direction from the current dock/handle geometry. Explicit directions stay fixed by default. Optional Auto-fit drawer restores automatic wrapping and direction fallback; Drawer tabs per line permits explicit wrapping. In Freeform mode the drawer handle itself can be Alt-dragged.

## Freeform behavior

- Freeform positions are stored in a canonical activity snapshot and reapplied after loading screens, world transitions, and rebuilt top-level interfaces instead of falling back to RuneLite's transient default/top-right anchor. Window-size changes re-anchor each sticky group or standalone button as a rigid component so internal button spacing remains pixel-identical.
- One-shot button snapping remains available with or without **Stick Together**. When enabled, an entire snapped/touching cluster moves and snaps as one rigid unit, and newly attached tabs join the detected cluster immediately.
- Turning **Stick Together** on freezes the currently snapped/touching clusters as independently movable groups. Turning it off leaves every tab exactly where it is and makes them independent again.
- Reset Working Layout changes only the current layout; saved presets are untouched. Restore Previous Layout recovers the complete setup captured before the last committed freeform move, reset or preset load.

## Appearance and global behavior

RuneLite's normal plugin configuration remains the live editor for button size/spacing, opacity, colors, and optional tab-name tooltips. Those appearance values are captured into newly saved activity layouts so **Load** reproduces what the layout looked like when it was saved. **Snap Buttons** remains a global interaction preference rather than part of a preset.

Tab-name tooltips are off by default. When enabled, the plugin uses RuneLite's shared tooltip pipeline and yields when the game or another RuneLite plugin already has a tooltip active or queued.

## Layout support

Resizable Modern (`TOPLEVEL_PRE_EOC`) only.

## Development

The public plugin name is **Custom Game Tabs**. Java implementation classes live under `com.freddy.customgametabs`. The persisted config group remains `verticaltabsreplacement` intentionally so existing RuneLite profiles and enable-state behavior are not broken by the code refactor.

## Verification and known limitations

See the [engineering audit](docs/ENGINEERING_AUDIT.md) for findings, source comparisons and regression evidence, and the [manual test plan](docs/MANUAL_TEST_PLAN.md) for release acceptance. Stretched Mode uses RuneLite’s input translator; dock and drawer layouts follow the logical viewport without changing configured rows, sizes, or spacing unless automatic fitting is explicitly enabled. Avoid enabling another plugin’s tab-management feature at the same time. Extremely small viewports cannot contain arbitrarily large freeform groups.

### Local candidate 2.3.1-rc1

Read [engineering history](docs/RC1_ENGINEERING_HISTORY.md) and [manual acceptance](docs/RC1_MANUAL_ACCEPTANCE.md). The candidate addresses a resize-during-drag gap; it is not a confirmed fix for every Stretched Mode report. `INSTALL.ps1` validates the source before replacing the Dev Manager project and archives the previous source. Existing RuneLite profiles are not edited by the installer. No Plugin Hub update is included.

### Local candidate 2.3.1-rc2

After RC1 live acceptance, see [customization and migration notes](docs/RC2_CUSTOMIZATION.md). Includes named layouts and four directional dock growth modes. Back up RuneLite profile before using new nondefault growth presets; older releases cannot parse v4 layouts. Run `INSTALL.ps1 -Rc1Accepted` only after RC1 is accepted. No Plugin Hub publication is included.

### Local candidate 2.3.1-rc3

See [responsive layout policy and acceptance](docs/RC3_RESPONSIVE_LAYOUT.md). Fixed layout is now the default: native dock placement and logical freeform anchors retain the configured geometry. Auto-wrap and auto-fit are opt-in profile preferences. No live-game or full Gradle verification has been performed in the development container.
