# Candidate verification

- 55 Java sources parsed with Java 11 compiler source settings: zero syntax errors. Not a complete build.
- Standalone Java 11-targeted compile of DockGrowth, ActivityLayoutSnapshot, StickyGroups, and associated enums with a minimal LayoutSpec tab-range stub (not RuneLite integration). 12,200 assertions passed across 420 grid configurations and preset compatibility cases, including v1/v2/v3 and v4 round trips and invalid versions.
- RC1's independently tested viewport logic is unchanged.
- Added 5 JUnit methods: 2 pure growth cases, 1 snapshot round trip, 1 named-slot store test and 1 actual rendered/projected hit-region integration test. These and all prior integration tests must be run by the installer.
- Full Gradle build remains blocked by Gradle distribution DNS/network failure. No live-game acceptance or real FPS/heap benchmarks claimed.
