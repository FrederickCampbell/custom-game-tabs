# RC7 Classic QoL — validation candidate

## Scope
RC6 Classic remains the implementation baseline. The snapping algorithm, sticky-group detection, native menu/activation path and viewport coordinate model are not replaced. A transient green editing outline and one recovery snapshot per committed Freeform drag are the only additions to the movement workflow; a global lock can suppress movement.

## Sidebar and sharing
- Open **Share & manage** for exports of the current arrangement, selected saved layout, or all eight slots. Copy the text to a file or share it with another player. Import into a selected slot, then load explicitly. The all-slots import merges occupied source slots; empty entries do not erase local slots. Confirm replacement and export an independent backup first if necessary.
- Existing v1–v4 snapshot strings remain unchanged. Sharing wraps those strings in a bounded, versioned text envelope; it does not introduce an additional working-layout format. Unknown versions, malformed input, duplicate slots and excessive coordinates are rejected before persistence. Native dock screen location and global snap, lock and optional fitting settings are not part of the historical snapshot format. Legacy v1 retains its placement-only semantics. Presets are not account identifiers or credentials, but avoid sharing anything you put in preset names that you consider private.
- Quick size, spacing, snap, stick and lock controls use the existing configuration values (lock is a new global key, off by default). Lock prevents overlay dragging; it is not a lock on explicit preset loads or settings edits. The original config gear remains available. Dock-only options are shown only for Docked mode; the Freeform reset grid's column setting is accessible when Recovery is expanded.
- Tab counts, native sprite thumbnails when available, name drag-to-reorder and original arrow controls. Right-click a Main tab name to return it to its grid slot. The reset is refused if the slot is occupied, outside the viewport, or the current positions differ from the saved viewport. Restore Previous Layout restores the full pre-move/reset/load snapshot, rather than keeping an unlimited history.
- Hidden sidebar refreshes are deferred and visible updates coalesced. No periodic tasks are introduced.

## Validation performed in development environment
- Java 11 parser: 63 source/test files accepted.
- 54 standalone regression methods / 26,064 assertions passed (includes 3 export-format tests), using local narrow RuneLite and JUnit assertion stubs. Separate Classic snap/cluster smoke check: 10 assertions passed. These checks are not a full RuneLite build.
- LayoutTransfer, ActivityLayoutStore, config and the Swing sidebar were compiled under Java 11 using narrow fixtures. The actual Swing sidebar was rendered at 225px, with fixture checks for disclosure, quick size/spacing, lock/snap/stick actions and compact rows. Previews in docs/previews use fixture data and fallback fonts; native sprite availability is not shown.
- Additional Mockito tests for the storage merge, sidebar controls and movement recovery are included for full Gradle execution but were not executed locally.
- Full Gradle attempt: blocked downloading Gradle 8.10 (`UnknownHostException: services.gradle.org`). No actual client compile, real EventBus integration run, Windows installer execution, or FPS measurement in this environment.

## Manual acceptance after local build
1. Complete the entire RC6 Classic checklist in RC6_CLASSIC.md, especially sticky group joining/moving, Stretched Mode, viewport shrink/restore and native tab clicks/menus. Do not assume these are fixed by standalone tests.
2. Export a saved Freeform layout, import into an empty slot, and load. Verify same-size placement, group arrangement, tab membership and colors. Repeat with a legacy v1 slot. Duplicate a saved layout and verify the source remains unchanged. Export all slots and import; verify empty source slots leave destination data alone. Cancel an overwrite and verify no change; try malformed text and verify no write.
3. Check quick size/spacing and Snap/Stick controls update the same config values as the standard configuration. Check saved/empty indicators and that the panel refreshes on reopen. Expand Tabs and reorder with both drag and arrow controls; verify native icons where available and text fallback. Reset order without moving Freeform positions.
4. Lock and unlock in Freeform and Docked modes; normal native tab actions must still work. Verify green outlines only while dragging and disappearing on release/cancellation. Move a cluster, then restore the previous layout; check exact geometry. Reset an individual tab via sidebar when the grid slot is free; reject occupied slots and temporarily constrained viewport. Do not alter other positions.
5. Keep existing profile backups; previous experimental config is neither interpreted nor erased. No changes published to GitHub or Plugin Hub.
