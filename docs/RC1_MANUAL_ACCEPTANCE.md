# Required user-operated acceptance — 2.3.1-rc1

Close RuneLite and Dev Manager before running INSTALL.ps1. Keep a copy of the current RuneLite profile/settings. Launch from Dev Manager after successful compilation or run `gradlew.bat run` in the installed source. Jagex login instructions: https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts.

1. Record the exact current Stretched Mode failure before updating: visual location, click position, dock/freeform/drawer, logical dimensions, display dimensions, GPU, aspect-ratio/integer options and other UI plugins.
2. Repeat with RC1; run both enable orders and two toggles, fractional/nonuniform and integer scaling. The displayed tab alone should respond. Test ordinary click, hover, right-click, F-keys and stationary drawer toggles.
3. In Freeform mode Alt-drag one tab, a sticky group and the drawer. While holding the gesture, change viewport size or Stretched scaling (e.g. resize the window). The preview should cancel without jumping or committing mismatched coordinates; releasing should not click the game. Retry normally, restart and verify layout.
4. After a captured drag, click a normal native item and verify the click/tooltip/menu works without an extra click. Repeat with native inventory/bag overlap, Combat Options + Sailing Reorderer, and Mouse Highlight. Keep previous plugin settings fixed for comparisons.
5. Hop, log out/in, disable/re-enable, resize and switch profiles. Verify canonical saved layout remains correct. Test native dock drag separately.
6. Complete original MANUAL_TEST_PLAN.md and INVENTORY_TOOLTIP_RETEST.md. If remaining issues persist, record exact dimensions, state and reproduction. Do not publish to Plugin Hub until accepted.

Performance: compare same layout and client settings at the same location, with plugin off, baseline on and candidate on. Use repeated 60-second samples after warmup; record median and p95 frame time, CPU and Java heap/GC using JFR or a supported profiler. Test idle, drawer animation and drag separately; no claim of FPS improvement from isolated source parsing.
