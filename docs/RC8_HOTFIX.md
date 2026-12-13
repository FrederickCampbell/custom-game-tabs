# RC8 — protected RuneLite API hotfix

RC7 failed the user's full Gradle compile because `Overlay.setMovable(boolean)` is protected. Both external calls now invoke a package-private `CustomGameTabsOverlay.setLayoutLocked(boolean)` wrapper, which delegates to the inherited method. No movement algorithms or config formats changed.

Validation: compiled the actual modified dock overlay with Java 11 against limited API stubs, correcting the overlay stub to use the protected visibility reported by the real compiler. Lock/unlock smoke test passed. Existing standalone Classic snap/cluster smoke test passed (10 assertions). Added a real-API JUnit test in OverlayHitLifecycleTest for the full Gradle run. Full RuneLite build and live testing remain unverified in this environment (previous Gradle download failed DNS). The installer still requires clean test build before promotion.
