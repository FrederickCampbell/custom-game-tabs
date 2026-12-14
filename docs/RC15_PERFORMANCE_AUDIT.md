# Custom Game Tabs 2.4.0-RC15 — Performance audit

**Decision:** Local candidate; no GitHub or Plugin Hub mutation. Baseline: exact RC14 Compliance ZIP, SHA-256 `e2223e40d5a4877b244c490143f79f28a3ed2b6dd1bd6db2925832979974c1e9`; all 120 manifest entries verified. Baseline is the newest supplied candidate, not a claimed approved release. On inspection, source main still pointed to RC13 (`cb2cb828c7e2b9dd4d7578f9fbd6054137c1163a`), and Hub manifest to 2.2.2 (`f7c861fe0a19995d401cabb3361a4812ed43a88d`). No newer validated successor was found on main. This is an offline audit of source and representative isolated workloads, not a production client profile.

## Executive decision

The most compelling measured cost was layout string reparsing, not the number of Java classes. Each visible Freeform overlay checks `TabLayout.state(config, tabIndex)`, which reparses drawer membership; the drawer calls `drawerOrder`, and Docked mode repeatedly calls the order methods in rendering and positioning. Each parse uses split and per-token regex normalization, linked sets and lists. At high frame rates this produces unnecessary garbage. The candidate changes only `TabLayout.java` and adds one cache clear on the existing client-thread shutdown cleanup in `CustomGameTabsPlugin.java`. The two most recent configuration strings are compared by value; parsed masks and orderings are immutable; visibility is always read live; public-to-package order methods continue returning detached mutable lists. No new timers, listeners, threads, dependencies, config keys, or native client actions.

An experimental freeform hit-region snapshot reuse was measured, then rejected: steady-state allocation fell but CPU timings varied and moving cases gained a small overhead in some forks. It is not included in RC15. The renderer and hit-region classes are identical to RC14.

## Upstream research and applicability

Source inspection performed 2026-12-13. Links point to upstream source or documented history; upstream master can change. The following actual source excerpts were inspected, together with earlier skin audit sources retained in RC12 documentation:

- [RuneLite OverlayRenderer](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/ui/overlay/OverlayRenderer.java), blob `32f8f65977881b8872d859ba37f2ee63eaa50ea4`: renderAfterLayer delegates to renderOverlays; safeRender wraps individual overlays. Existing RuneLite overlay scheduling and clipping should stay authoritative. Do not add independent drawing loops or assume graphics state is private across draw calls. [WidgetOverlay](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/ui/overlay/WidgetOverlay.java) caches parent geometry, supporting narrow caching only when identity and inputs are known.
- [EventBus](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/eventbus/EventBus.java), blob `2786e619472d2aaa3e8011c4d9ce348f02dbf610`, invokes subscribers synchronously in `post`; [ClientThread](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/callback/ClientThread.java), blob `29f88cb0c92fe2a3a00f1c35c77def0a11c7f70a`, invokes immediately on the client thread or queues work. [Hooks](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/callback/Hooks.java), blob `ca872eb73b7f39e0a62eabeee50597150adceb75`, posts PostClientTick, renders after layers and processes completed draws. Do not move widget access to background threads. Client tick, game tick and displayed frame are distinct; a frame cap does not establish event frequency.
- [Stretched Mode](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/stretchedmode/StretchedModePlugin.java), blob `85480e64a56891fb3488fae18ee1f1ce07cdd958`, controls integer/aspect/fast scaling and invalidates stretching on configuration. [Stretched Mode documentation](https://github.com/runelite/runelite/wiki/Stretched-Mode). Retain logical-coordinate hit regions and existing translated input. Do not re-scale mouse coordinates independently.
- [GPU](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/gpu/GpuPlugin.java), blob `8c233cb381e288146af47ac375fa3dfc41a53d76`, prepares interface textures and processes draw completion. [117 HD source](https://github.com/117HD/RLHD/blob/master/src/main/java/rs117/hd/HdPlugin.java) and [README](https://github.com/117HD/RLHD): separate renderer; compare software, GPU and HD in separate runs, never enable both GPU renderers to establish a benchmark. [GPU issue #19804](https://github.com/runelite/runelite/issues/19804) illustrates renderer/platform-specific issues; does not implicate CGT. [117 HD issue #936](https://github.com/117HD/RLHD/issues/936) reports renderer switching/UI issues; keep driver and renderer fixed inside each A/B run. Java2D hardware acceleration also varies by platform ([RuneLite wiki](https://github.com/runelite/runelite/wiki/Disable-Hardware-Acceleration)).
- [GroundItemsPlugin](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/grounditems/GroundItemsPlugin.java), blob `d6b99073e096f56b6a9f67de3518b1d379947d71`, maintains item state through spawn/despawn/quantity events rather than scanning the entire scene every frame. CGT already works with a maximum of fourteen selectors, not the world scene. Apply the principle (avoid repeating unchanged computations), not a new tracking framework.
- [SpriteManager](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/game/SpriteManager.java), earlier inspected blob `5920682dd795a34a445e5d31ed7b5738a16dd2d2`, caches archive sprite images (128 entries; access expiry). Ordinary lookups do not automatically retrieve every override. [Interface Layout MenuButtonSprites](https://github.com/wukuna/interface-layout/blob/22fa84c1c901a2ad17e68fff33a0c34e8d9a827d/src/main/java/com/interfacelayout/layout/menu/MenuButtonSprites.java) uses bounded maps and sprite reference identity; its [overlay](https://github.com/wukuna/interface-layout/blob/22fa84c1c901a2ad17e68fff33a0c34e8d9a827d/src/main/java/com/interfacelayout/layout/menu/MenuButtonOverlay.java) preserves clipping, transforms and native appearance. [October 27 overlay implementation](https://github.com/wukuna/interface-layout/commit/ba35036981ba4b4e07b97580bfa78d1644374d6d) and [November 3 maintenance](https://github.com/wukuna/interface-layout/commit/d79da2c2a75f1bc43cd28150460821b8b3cb0323) were reviewed in the preceding skin audit. RC14 already uses identity-based replacement caching; do not import the other project's movement engine.
- [Interface Styles](https://github.com/runelite/runelite/blob/master/runelite-client/src/main/java/net/runelite/client/plugins/interfacestyles/InterfaceStylesPlugin.java) replaces/removes sprite and widget overrides; [offset correction May 18](https://github.com/runelite/runelite/commit/f42b0dab6507c79b482e1c8f794c7cb0ec6454c4). [Resource Packs SpritesOverride](https://github.com/melkypie/resource-packs/blob/d87ce4d1d24ae7baf236fb51b923766b1962031b/src/main/java/melky/resourcepacks/features/overrides/SpritesOverride.java) resets/applies overrides on pack reload/login; [cache fix July 2](https://github.com/melkypie/resource-packs/commit/2a6b8aa3775a290fdf394a270690882a009567a0) and [login handling June 30](https://github.com/melkypie/resource-packs/commit/1e6bf17e6bf326dee9a37596562b2dc82307a9d6). Keep render-driven identity checks; there is no established common skin notification API for every pack/plugin. No dependency on private plugin events.
- [Oracle Java 11 JFR guide](https://docs.oracle.com/en/java/javase/11/troubleshoot/troubleshoot-performance-issues-using-jfr.html), [ThreadMXBean](https://docs.oracle.com/en/java/javase/11/docs/api/jdk.management/com/sun/management/ThreadMXBean.html), [JDK diagnostic tools](https://docs.oracle.com/en/java/javase/11/troubleshoot/diagnostic-tools.html). Use JFR outside the plugin and measure CPU/allocations instead of assuming that every object is a performance problem. Swing EDT is retained for UI actions; no global focus or input injection. Java2D clipping, interpolation and isolated graphics contexts maintain pixel quality and state isolation; premature raster caching may alter subpixel behavior.

## Ranked findings

Severity denotes the demonstrated or expected impact **within CGT**, not the whole game. No critical live-client bottleneck has been established.

| Rank | Finding | Frequency | Classification | Decision/evidence |
|---|---|---|---|---|
| 1 | Tab order and drawer regex parsing, linked sets, repeated normalization | Each Freeform state query; dock/drawer order calls in render and positioning | Meaningful, measured | Cache immutable parsed values. 31.9x and 29.1x median isolated CPU ratio. |
| 2 | Docked `positionDrawerForDock` recomputes placement, membership and content every PostClientTick | Client tick in docked mode, drawer enabled | Meaningful candidate | Parsing reduced; defer geometry signature until live tick profile shows impact. Existing placement only revalidates if changed. |
| 3 | `NativeTabPresentation.update` checks 32 native widgets; `NativeTabController` reads 14 action labels and allocates fallback name array | Logged-in PostClientTick; additional rebuild events | Meaningful candidate | Defer event-only replacement. Game scripts and other plugins can alter state without dedicated change events. Consider copy-on-change labels and combining queries after profiling; retain current correctness guard. |
| 4 | Java2D icon bicubic scaling, shape drawing, alpha, cloned graphics, transforms | Per visible tab per render | Potentially meaningful, unmeasured | Do not reduce quality or share mutable graphics. Profile Java2D in live client first. |
| 5 | `TabHitRegions` immutable rectangles, maps and copies | Each frame, including stable handle | Minor/meaningful allocation candidate | Prototype rejected: stationary allocation reduction but mixed CPU; moving workload not demonstrably better. Preserve immutable snapshot semantics and stale-target protection. |
| 6 | `LayoutSpec.captureSidePanelBounds` twice through tick and menu paths | Tick/menu processing | Minor, possibly cumulative | Current repeated live lookup prevents inventory menu interception before next tick; retain. Empty immutable-array reuse possible later. |
| 7 | Native menu reconstruction removes existing entries, creates native CC_OPs and emits compatibility events | Only owned input surface; PostMenuSort | Potentially meaningful when hovered | Do not cache menu entries/events or suppress third-party menus. Need profile on hover versus away. Review native menu bridge separately for compliance. |
| 8 | `TabIconRenderer` original sprite map has no explicit cap; trim views retain backing image; replaced skin refs held until revisited or clear | Pack changes, dynamic icons, session lifetime | Meaningful memory risk to measure | IDs limited by actual widget/sprite variants in typical use but not mathematically capped. `TabSkinRenderer` keyspace bounded and rejects malformed/oversized textures. Defer cap/unification until real pack churn tests. |
| 9 | Sidebar reconstructs Swing tree after change | Config changes; visible sidebar only after coalescing | Minor/event burst | RC14 already skips rebuilding hidden sidebar and coalesces EDT refresh; numeric drag commits once. Don't replace entire sidebar. |
| 10 | Sticky detection O(n²), reflow, serialization, migrations | Drop, reset, metric/viewport changes, preset operations/startup | Premature | At fourteen tabs at most 91 pairs per detect; current correctness more important. No per-frame graph rebuild observed. |

## All production classes — class-level review

| Class | Review, existing protection, recommendation |
|---|---|
| ActivityLayoutSnapshot | Immutable-style copied positions/states, bounded 14-tab encode/decode, metric and viewport reflow only on changes. Keep formats, anchors and legacy migration; profile preset/resize bursts. |
| ActivityLayoutStore | Ten snapshot keys (working/recovery/eight presets), synchronized raw-text/snapshot cache; `hasWorking` still does a config read per tick. Keep; examine retained snapshots after disable only if live heap warrants. |
| CustomGameTabOverlay | One active Freeform button per overlay, quality hints, per-frame shape/colors/hit snapshot. Parsing fixed indirectly. No renderer or clip mutation. |
| CustomGameTabsConfig | Config proxy calls frequent; caching all values risks profile/config races. Preserve namespace, defaults, user color behavior. |
| CustomGameTabsOverlay | Dock skips wrong layout/empty state; existing cached DockGeometry; loops visible buttons and frame. Keep; future style snapshot or stable hit regions contingent on profile. |
| CustomGameTabsPlugin | Orchestrates 8 event subscribers, draw callbacks, gesture guards, input lifecycle, overlay rebuilds, config writes. Tick refresh, dock drawer placement and menu refresh are candidates; parse work removed, clear on shutdown. Preserve generation checks and side-panel exclusions. |
| DockGeometry | Immutable count/columns/size/padding/growth, constant-time cell; existing matches cache. Keep. |
| DockGrowth | Enum arithmetic and display label only. Keep. |
| DockMetrics | Small arithmetic but repeated config reads. Keep until profile supports frame-local metrics. |
| DrawerAnimation | 170ms reversible cubic easing; stable endpoints; no timer. Do not replace time-based animation with frame-count logic. |
| DrawerDirection | Enum. Keep. |
| DrawerGeometry | Wrapped layout computes offsets/sizes using integer arithmetic; modest point allocations; repeated on closed/expanded drawer. Potential cache keyed by direction/count/cell/gap/viewport/fit/rows after profiling. |
| DrawerOverlay | Collapsed skips tab paint; handle still drawn and geometry/hit snapshot built. Expanded/animating does per-tab draw and positions. Preserve animation, clipping and z-order. |
| DrawerPlacement | Evaluates at most six directions; allocates small geometry/points. Potential memoization only on unchanged dock and canvas inputs; preserve tie-breaking. |
| InputViewport | Immutable logical/display signature; compare during captured drag. Keep scaling contract. |
| LayoutSpec | Static 14 widget definitions; captures side panel bounds and validity; current copies necessary across threads. Don't cache mutable Widget objects across rebuilds. |
| LayoutTransfer | User-initiated bounded text import/export; validated sizes and canonical formats. Keep. |
| NativeTabController | OnOp activation and native label refresh; 14 lookups and fresh names array each tick. Keep activation exact; profile label copy-on-change opportunity. |
| NativeTabMenuBridge | Reconstructs native menu for owned overlay surfaces, replays MenuEntryAdded and prioritizes native primary action. No cache of mutable menu object; maintain compliance and freshness. |
| NativeTabPresentation | Hides native selectors/background, remembers widget identity and restores on shutdown; repeated check is deliberate robustness. Keep. |
| PrecisionSlider | Manual precise gestures, commit on release, direct scrollbar model on EDT. No periodic work. Keep. |
| SidebarDesign | Shared static palette and compact controls; component-local focus tree traversal only on rebuild. Keep. |
| SkinAppearance | Enum. Keep. |
| SnapDirection | Enum. Keep. |
| StickyGroups | Small adjacency traversal and metric reflow, only meaningful during edits; preserve tolerance and anchored shape. Keep. |
| TabDefinition | Immutable name/fallback strings. Keep. |
| TabHitRegions | Detached immutable viewport-aware rectangles, later paint wins, empty sentinel; allocates per draw. Reuse experiment rejected. |
| TabIconRenderer | Cached trimmed originals and per-widget overrides, identity invalidation, clear on shutdown; Java2D bicubic transforms per button. Profile pack churn and interpolation. No scaling change. |
| TabLayout | Major redundant parse identified; two-value immutable caches and 14-bit membership mask. Preserve parser aliases, mutable detached lists and live visibility. Changed. |
| TabLayoutMode | Enum. Keep. |
| TabLayoutsPanel | Rebuilds only visible dirty panel; refresh queued/coalesced on EDT, deferred while hidden. Component recreation on settings changes acceptable unless profile shows latency. |
| TabSkinRenderer | Read-only public override maps; identity caches padded images; guards dimensions and keeps custom fallback. No independent polling. Potential shared cache only if heap/CPU shows benefit; keep semantics. |
| TabSnapManager | Linear candidate search over maximum 14 tabs during dragging; no scene traversal. Keep. |
| TabState | Enum. Keep. |
| TabTooltipPresenter | Tooltip supplier; skips blank/menu/other tooltip; allocates tooltip only if used. Keep optional feature and precedence. |
| ViewportPlacement | Constant-time axis clamp/anchor logic; handles impossible fit without changing rigid shapes. Keep. |

## Measurement method and baseline

Host: Linux x86-64 container, Intel Xeon Platinum 8573C, cgroup quota four CPUs, OpenJDK 21.0.12.1 HotSpot, `javac --release 11`. No actual RuneLite dependencies/runtime. `bench.py` compiles actual RC14 and candidate classes from their trees, with minimal API signature stubs for config annotations and widget access; the config is a plain implementation, not RuneLite's proxy. No Java2D rendering or game I/O in measured scenarios. Fixed 128 MiB JVM heap; three fresh processes/version, interleaved order, six 3,000-operation warm-up batches and twelve measured batches of 3,000 operations per scenario/process. Thread CPU and thread allocated bytes from HotSpot MXBean outside production; monotonic wall clock; volatile result escape/checksum; identical checksums on both versions. All percentiles below are of batch-average wall ns/op, not individual frame percentiles. JFR separate fixed-work run, excluded from main timing. CSV contains every batch and negative controls. This is a small custom microbenchmark, not JMH; JIT/container noise evident in unchanged hit-region controls. Do not interpret exact ratios as universal.

| Workload | RC14 median CPU us/op | RC15 median CPU us/op | RC14 median allocated B/op | RC15 median allocated B/op |
|---|---:|---:|---:|---:|
| 8 Freeform membership queries + 1 drawer order (6 drawer tabs) | 33.208 | 1.040 | 100336 | 128 |
| 1 main order + 5 drawer-order queries (dock burst model, not a claimed exact tick) | 54.518 | 1.875 | 171648 | 576 |
| 8 stationary hit snapshots (unchanged negative control) | 0.659 | 1.162 | 2688 | 2688 |
| 8 moving hit snapshots (unchanged negative control) | 0.551 | 1.658 | 2304 | 2688 |

| Workload | RC14 wall mean / median / p95 / p99 (us/op) | RC15 wall mean / median / p95 / p99 (us/op) |
|---|---|---|
| Freeform membership | 38.877 / 35.486 / 65.593 / 79.217 | 1.427 / 1.037 / 3.144 / 3.215 |
| Dock order | 58.869 / 58.468 / 71.419 / 77.392 | 2.299 / 1.873 / 7.663 / 9.495 |
| Stationary hit (unchanged) | 0.774 / 0.714 / 1.343 / 1.428 | 1.315 / 1.282 / 2.059 / 2.698 |
| Moving hit (unchanged) | 0.824 / 0.549 / 1.973 / 2.081 | 1.875 / 1.767 / 3.583 / 5.064 |

The negative controls vary substantially despite byte-identical hit code, likely due to JVM compilation, escape analysis, allocation pressure, scheduling and measurement noise; this makes small timing differences untrustworthy. The two parsing workloads show large, repeated allocation reductions and lower CPU across forks. Freeform conditional extrapolation: 6.020 MB/s -> 0.00768 MB/s at 60 FPS; 14.448 -> 0.01843 at 144; 24.081 -> 0.03072 at 240, if exactly one measured workload occurs per frame. Do not combine dock burst and Freeform numbers or claim these are actual client allocation rates. CPU budget saved under same assumption at 240 FPS is about 7.72 ms of CPU per second, not 7.72 ms per frame.

Separate JFR run with same fixed workload and 128 MiB heap: 194 recorded garbage-collection events in RC14 versus 6 in RC15; rounded recording durations 8 and 1 seconds. Includes correctness, warm-up, measurement, all scenarios and JFR overhead. Counts are for these workloads only, not client GC frequency or pause distributions. Raw JFR summaries and CSV are included; record again with `--jfr --forks 1` if desired. Retained heap, GC pause percentiles, startup/shutdown time, actual input latency, total FPS and client render times are **not measured**. No credible FPS increase claimed.

## Memory, lifecycle and performance safety

- Two bounded parsed entries (order and drawer), each at most 4,096 Java string characters retained, a fourteen-entry immutable list of boxed tab IDs, and a mask; no growing preset map. Exact retained bytes not measured. Strings longer than the bound parse normally but are not retained. Cache entries are volatile, immutable, and keyed by string value. Races may compute an entry twice but cannot return a different input's parsed result; no config object or native widget retained. Visibility remains live. Cache clears on shutdown inside existing client-thread cleanup. No cache of mutable returned lists.
- Original icon cache (`trimmedSprites`) is not explicitly bounded; likely small in normal use, but many variant sprite IDs could accumulate until disable. Subimage retains the original raster; override entries replace when identity changes. Skin renderer keys limited to known row/stone/sprite IDs, caps dimensions at 256 and caches only one source per key. No conversion per unchanged override. Some stale entries can remain until revisited/clear. Test memory plateau with pack churn before adding limits; do not duplicate or copy all images preemptively.
- Activity store is fixed to ten snapshot keys; native hidden-widget map replaces per component identity and clears on restore. Hit regions invalidated when not rendered; retained immutable snapshots guard input. Mouse listener, draw listener, tooltip supplier, overlay removal, sidebar navigation and icon cleanup already exist in shutdown. Live lifecycle leak test is still needed.
- No added event subscription, config write, timer, I/O, network, task or background thread. All existing user-triggered settings/presets retain semantics. Native per-tick freshness, drag generation guards, offscreen clipping and live side-panel checks retained. No quality hints or alpha changes. No new runtime memory profiling API.

## Regression and compliance

The actual previous test sources are retained. Added two JUnit tests in `PerformanceCacheTest` for changes across profile-like config objects, visibility, oversized text, clear and detached mutable list semantics. Offline test runner invokes 69 existing/new methods, 27,912 assertion calls, using minimal JUnit assertion/API signatures and fallback fonts. This is not the full JUnit/RuneLite integration suite. Randomized deterministic workload checks: 58,000 comparisons per JVM across 2,000 membership/order and 2,000 viewport/hit-region variations; 6 runs (348,000 checks), identical checksums, all pass. Geometry, reflow, layout transfer, source contracts, precision slider and focus tests run in the subset. Actual native widget, event bus and sprite-mock integration tests are not run here. Full Gradle command attempted, blocked by `UnknownHostException: services.gradle.org` at wrapper download. Local installer must pass real Gradle tests before promotion.

Production source-pattern test passes all 36 Java files. Java 11 target preserved; changes are Java 11-compatible collections/volatile/bit operations. No `client.menuAction`, reflection, global focus API, input synthesis, runtime management or network calls added; no new runtime dependencies; BSD license preserved. Profiling tools live in docs outside runtime source and are never included in the standard JAR. Prior reviewer [PR #14531](https://github.com/runelite/plugin-hub/pull/14531) license/native OnOp corrections remain. Review [current restricted APIs](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features) and [Plugin Hub instructions](https://github.com/runelite/plugin-hub-tooling/blob/master/templateplugin/AGENTS.md). Native CC_OP menu projection remains a pre-existing review point; this is not formal Plugin Hub approval. No claim that RC14 or RC15 has passed live testing or Hub review.

## Reproduce the offline results

Extract RC14 and RC15 source ZIPs. With a HotSpot JDK 11 or newer and Python 3 in PATH, run from any directory:

```powershell
python '<RC15>\docs\performance\bench.py' '<RC14>' '<RC15>' > benchmark.csv
python '<RC15>\docs\performance\bench.py' '<RC14>' '<RC15>' --jfr --forks 1 > jfr-benchmark.csv
python '<RC15>\docs\performance\offline_tests.py' '<RC15>'
```

Replace placeholders with the extracted project roots (containing `src`). `jfr summary rc14.jfr` and `jfr summary rc15.jfr` summarize the recordings; open in JDK Mission Control for sample stacks and pause durations. Do not compare JFR raw sample counts as exact bytes. Benchmark source compiles actual classes using only stubbed RuneLite signatures; the isolated test runner has a minimal assertion shim and deliberately excludes native integration tests.

## Live-client profiling and acceptance plan (Windows)

1. Close Dev Manager/client before installing each candidate. Back up config via existing presets; install RC14/RC15 with the validation-first installer, or keep two development source directories. Build/launch through Dev Manager; use the same RuneLite/JDK versions, profile, game scene, canvas size, FPS cap, resource pack, graphics options, and other enabled plugins. Follow [Jagex account development-client login](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts). Do not automate gameplay. Use manual clicks/drags only.
2. Use a compatible JDK with `jcmd.exe` and `jfr.exe`. Run `jcmd -l` to identify the client JVM (not Gradle or launcher), then use the supplied external script:

```powershell
& '<RC15>\docs\performance\Capture-RuneLite.ps1' -ClientPid 12345 -Label RC14-freeform-240 -Seconds 120
```

Replace PID and label for each run. If jcmd is not in PATH, pass `-Jcmd 'C:\path\to\jdk\bin\jcmd.exe'`. Same OS account required; attach may be disabled in some launcher environments. The script records JFR profile, process CPU/working set/private bytes and heap info before/after, without input injection or forced GC. Do not send recordings publicly: JVM recordings can contain machine paths or other private metadata. Run `jfr summary <client.jfr>` and open with JMC. Filter by package `com.freddy.customgametabs` and Client/EDT threads, inspect execution samples, allocation hotspots, monitor waits, GC pauses, and allocation-rate timeline. CPU samples estimate hotspots, not exact per-render duration. Process private bytes and working set are not retained Java heap. For retained heap compare class histograms or heap dumps after the same manual disable/idle sequence, outside timed runs (heap dumps can pause the client and contain private data). For real frame times use an external frame capture tool compatible with the selected Java/OpenGL rendering path; confirm it captures the actual client, not the launcher. If unavailable report average FPS only, and mark frame percentiles unavailable. For exact method and input latency profiling, use a separate instrumented development build or profiler, not production code. Do not infer p99 frame time from JFR execution samples or mean FPS.
3. Warm each scenario 30–60 s; collect at least three 120 s repetitions, alternate RC14/RC15 ordering, compare enabled versus disabled first. Record renderer and cap separately; 60, 144, 240 and uncapped only if the client/hardware supports them. Record actual observed FPS, median/p95/p99 frame intervals, process CPU seconds per wall second, allocation rate, GC counts and pause percentiles. Use identical scene and camera, avoid unrelated downloads and keep thermal/power state consistent. Compare confidence/spread across runs rather than one screenshot.

| Scenario | Manual actions and acceptance |
|---|---|
| Disabled vs enabled, default dock | Same scene, fixed canvas. Check native rail restoration on disable; compare baseline plugin cost. |
| Freeform, all 14 visible | No input first; then hover several buttons and native side panel. Verify all tabs and right-click entries. |
| Docked / Freeform with 8+6 drawer | Closed, expanded, repeated manual open/close; verify handle stays stable and direction/animation unchanged. |
| Sticky groups | Drag horizontal/vertical/L groups, change size and spacing; retain topology, snap/unstick behavior, save/reload; no config writes mid-drag beyond existing semantics. |
| Stretched Mode | Toggle separately; narrow/restore window; drag, hover and click; ensure offscreen hit protection and correct coordinates. |
| Auto, Native, Custom artwork | Change skins, switch between several packs, including partial/invalid replacements; icon and chrome correct; repeat 20+ switches for memory plateau. |
| Sidebar open/closed | Adjust sliders with exact text, Ctrl-wheel, precision drag, keyboard focus; regular scrolling; save/import/export. Compare EDT sampling and repeated rebuilds. |
| Renderer combinations | Software, GPU, 117 HD in independent runs. Do not compare different game scenes, scales or graphics settings as if controlled. |
| Lifecycle | Record startup/enable/disable timestamps manually or with profiler, 10+ toggle cycles, logout/hop/load; verify no stale overlay/input capture, no old sprite or layout state; inspect retained objects after idle. |
| Long session | 30–60 minutes ordinary play with many plugins; compare allocation/heap/GC trend; repeat after disable. |

Acceptance: full Gradle clean/test/build, no native-input/layout/visual regression, stable memory across switch and enable/disable cycles, no material CPU/frame-time regression versus RC14 under equivalent conditions. If noise overwhelms small effects, don't optimize further. Candidate is not published. No need to change a pending submission for this experiment.
