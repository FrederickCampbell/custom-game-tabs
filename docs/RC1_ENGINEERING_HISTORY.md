# 2.3.1 RC1 — engineering history and coordinate contract

Baseline: supplied archive, detached HEAD `97ce24280dbed375be92d44d46e5021e411e1a79`, version 2.3.0. Local branch refs: main, origin/main, origin/audit/input-lifecycle-polish, origin/fix/inventory-tooltip-ownership-guard. No remote changes made. The archive contains all 19 commits listed below. Historical reports are evidence of prior tests, not a fresh verification of this candidate.

## Historical ledger

| Commit | Engineering lesson / regression protection |
|---|---|
| 8e6eb34 | Initial release; grouped/individual navigation and user-controlled appearance. |
| aa817e3 | Preserve BSD-2 license corrected during review. |
| fed9095 | Plugin Hub rejected direct client.menuAction; use the native widget's OnOp listener, gamevals, and supported root. PluginHubComplianceTest, NativeTabActivationTest. |
| 0a296cc | Native panel state and locking corrections; retain native widget lifecycle and legitimate panel changes. NativeTabControllerTest, NativeTabPresentationTest. |
| f7c861f | 2.2.2 release; historical baseline for audit. |
| 34fef81 | Stretched listener ordering, native overlay lifecycle, client-thread drag dispatch, responsive wrapping, immutable hit regions, native sprite overrides, bounded state. InputPipelineTest, OverlayHitLifecycleTest, LayoutTest, TabIconRendererTest. |
| 60bccd0 | First audit's append listener and clearing at BeforeRender were insufficient: ordinary consumers could steal input and visible regions briefly disappeared. Slot 1 reserves the translator/core slot; retain hit regions until draw completion. Late tooltip fallback yields to Mouse Highlight. DrawerGeometry/DrawerPlacement share footprint; compact sidebar. |
| 7c5136b | Keep the exact native op-1 entry primary after managed menu replay, without removing third-party options. NativeTabMenuBridgeTest. |
| f5c9ea3 | Regression for Combat tab with Sailing Reorderer. |
| a4933f6 | Documents tooltip collision and targeted correction. |
| e53ce12 | Gradle project version 2.3.0. |
| cfc0fa6 | Plugin Hub metadata 2.3.0. |
| 1ac80d6 | Documents accepted 2.3.0 release and combat correction. |
| d7d92ae | Merge PR #5; retain frame continuity, drawer behavior and input order. |
| e105c36 | Reproduces stale native inventory ownership before next PostClientTick. |
| 3804572 | Refresh live native bounds inside PostMenuSort, while AWT continues using published bounds. |
| dc72ea2 | Missing mouse position must not rewrite native menus. |
| ac82906 | Foreign inventory menu preservation test. |
| 97ce242 | Documents remaining inventory-hover uncertainty and manual retest gate. |

See original ENGINEERING_AUDIT.md, PR5_REGRESSION_FOLLOWUP.md and INVENTORY_TOOLTIP_RETEST.md for source-level evidence, failed approaches, historical live acceptance status and detailed test mapping. In particular, the original audit's initial append-listener and frame-start invalidation descriptions were superseded by 60bccd0. The supplied build XML records 63 tests, 0 failures/errors/skips across 23 suites; these were generated before this candidate. Current review rechecked upstream source for MouseManager, StretchedModePlugin and TranslateMouseListener, PR #5 and original Hub review #14531. Public issue history #1–4 comes from the earlier audit; not all current issue comments or addon histories were independently refreshed in this pass.

## Architectural Decisions That Must Not Be Accidentally Reversed

- Native OnOp is the sole tab activation mechanism; never add direct menuAction or synthetic input. Source widget identity matters. Keep native panel and F-key state authoritative.
- Slot 1 in MouseManager is intentional. Stretched Mode inserts its translator at 0; it transforms each event before dispatch to subsequent listeners. A competing consumer at priority zero is not automatically compatible. No second transform and no independent HiDPI scale calculation.
- Native inventory/side-panel geometry has priority over custom tabs. PostMenuSort reads live bounds; AWT uses immutable/published bounds. Preserve foreign menu entries, minimenu ownership, absent-cursor no-op, native op priority, and exact widget identity.
- Keep the last published hit snapshot during frame preparation; expire omitted overlays at DrawManager completion; invalidate explicitly at lifecycle boundaries. Drawer handle occludes underlying tabs; later-painted overlapping tabs win. Do not replace this with mutable overlay bounds.
- Freeform gesture state belongs to client thread. AWT captures and consumes the original user gesture and queues logical coordinates. Reject obsolete work with generation guards. Native dock movement stays native. No automatic gameplay input.
- Keep drawer placement, wrapping and animation coherent. Idempotent animation target and stable handle prevent stationary-cursor regressions.
- Save intentional layout edits; never capture transient loading-screen bounds. Restore from canonical working snapshot after root settles; rigid groups must not be clamped individually. Keep `verticaltabsreplacement` and v1/v2/v3 formats.
- Tooltip fallback belongs after Mouse Highlight and yields to an existing tooltip. Do not clear the native queue or filter strings specific to one plugin.
- Keep resource-pack override lookup and identity-safe cache invalidation. Preserve compact rows and accessible labels.

## Coordinate-space model and new finding

| Boundary | Coordinate space |
|---|---|
| AWT before RuneLite translator | Canvas display units, not necessarily physical monitor pixels |
| TranslateMouseListener | Converts display to logical using independent display/logical width and height ratios |
| CGT MouseAdapter (slot 1) | Already-translated logical coordinates; no rescaling |
| Client mouse canvas position / native widget bounds | Logical game coordinates |
| Overlay render | Local geometry offset by absolute logical overlay origin |
| TabHitRegions | Immutable absolute logical geometry, published from rendered rectangles |
| Saved freeform snapshot | Logical canvas dimensions plus coordinates; resolved as rigid components on resize |

The baseline intentionally deferred logical resize handling while an Alt-drag was active. An old drag origin can therefore be subtracted from a later event translated with a different transform, causing a wrong delta and an incorrect final saved position. A display-only scaling change does not even enter the old logical-resize branch. This is a source-level gap; it is **not confirmed as the cause of the user's unspecified current Stretched Mode symptom**.

RC1 adds an immutable InputViewport signature (logical/display sizes and stretch flag), captured for owned freeform Alt-drag events. Begin, preview and release compare the signature without translating coordinates. A mismatch cancels the preview and restores the start locations and sticky membership; the normal canonical resize path then runs. The captured release is still consumed. No normal gameplay per-frame sampling is added. Also clear stale click suppression on a new left press because a prior drag may not produce mouseClicked. Add tests for display-only scale changes and missing click; existing integration tests remain unchanged.

Limitations: a transform changing and returning between observations may not be detected; the signature does not capture display-server-specific offsets; native dock dragging remains RuneLite's responsibility. Current game scripts, actual HiDPI and other priority-zero listeners still require user testing. Inventory tooltip cause remains unconfirmed. No claim of full Stretched Mode resolution or FPS improvement.

## Research sources and customization roadmap

- https://github.com/FrederickCampbell/custom-game-tabs/pull/5 — historical input/lifecycle corrections; merged, not a new live verification.
- https://github.com/runelite/plugin-hub/pull/14531 — maintainers requested BSD license and replacement of direct menuAction, explicitly addressed with native OnOp.
- https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/input/MouseManager.java — ordered CopyOnWrite listener chain with consumption short circuit.
- https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/stretchedmode/TranslateMouseListener.java — per-axis translation, event recreation and consumed flag propagation.
- https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/stretchedmode/StretchedModePlugin.java — translator inserted at 0, removed on shutdown.
- https://github.com/Nevcairiel/Bartender4/blob/master/ButtonBar.lua — independently configurable rows, padding and X/Y growth, explicit layout update methods. Borrow geometry and modularity, not WoW secure action automation.
- https://github.com/tullamods/Dominos/blob/main/Dominos/core/frame.lua — reusable acquired/released frames, settings and anchor lifecycle. Borrow ownership and cleanup; do not port secure state scripts.
- https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features and https://github.com/runelite/runelite/wiki/Plugin-Hub-Review — scope remains game-tab navigation only; no moving protected native action click zones, no input injection. No new approval implied.

Sequence: RC1 narrow correctness and manual acceptance; RC2 optional named layouts and directional dock geometry; then independently owned bars with unique tab membership, anchor graph with cycle validation, inherited appearance, and transactional editing. Per-preset dock position requires a recoverable schema extension and native dock anchoring integration. Multiple drawers, bar-to-bar anchors, per-tab style overrides and in-game edit mode must not land until interaction ordering is accepted. A single Studio window is justified only when contextual controls outgrow the existing compact editor. Keep runtime rendering allocation/caching audit separate from behavior changes; do not cache mutable widget identities or remove defensive geometry copies. Profile actual equivalent layouts in client using JFR/GC/FPS measurements; no benchmark claims yet.
