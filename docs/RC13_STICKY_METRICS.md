# RC13 — Freeform sticky-group metric changes

## Root cause
`onConfigChanged` formerly revalidated the overlays and persisted the new appearance while leaving the old intended coordinates intact. `StickyGroups.detect` uses the current integer button cell plus configured gap, so the new dimensions could dissolve a previously adjacent group. The same shared configuration path is used by the sidebar and standard RuneLite settings.

## Fix
Track the last applied integer cell size and gap when building Freeform overlays. On a committed size or spacing config change, cancel an in-progress drag, capture the canonical intended layout, detect groups with the previous dimensions, and reconstruct their grid relationships using the existing adjacency tolerance. Preserve inferred start, center or end alignment on each axis and keep unclamped intended coordinates; the existing viewport resolver handles rigid temporary clipping. Save the updated working snapshot directly, with the current appearance, so the ordinary non-positional save path cannot replace it with stale positions. Retain a readable previous working snapshot for undo when its metrics match the prior geometry. No new serialized fields or config keys.

The existing drag and snap algorithms, drawer direction, artwork/skin rendering, and independent preset formats are unchanged. Loose tabs retain their intended top-left positions. Reflow is only performed on metric changes, never every frame. Independent clusters can still grow into one another in crowded layouts; no new automatic collision or wrap system is introduced. Ambiguous legacy groups with inconsistent grid topology are not forcibly reorganized. If the prior release already broke a layout, reload a known-good preset or manually re-snap before changing dimensions again.

## Verification
- Java 11 geometry subset compiled against the RC12 limited fixture API.
- 57 geometry and source-contract test methods / 27,815 assertions passed, including 576 old/new size-gap combinations, L-shaped/vertical/horizontal groups, exact spacing, near-tolerance chains, independent tabs, viewport shrink/restore, and serialization.
- 32 existing skin/overlay fixture assertions passed (headless).
- 69 Java files parsed at Java 11 source level.
- Added a real RuneLite/Mockito configuration-event regression in InputPipelineTest; not executed here because Gradle distribution download was blocked by DNS. See RC13_GRADLE_ATTEMPT.txt.

## Live acceptance
1. Save a preset; create horizontal, vertical and L-shaped groups in Freeform with Stick Together enabled. Change spacing from 2 to 12 and back; each neighboring pair must keep the selected gap.
2. Change button size from 80 to 150 to 50 percent, drag the entire group after each change, and repeat with typed values and sidebar nudge controls.
3. Repeat near the right/bottom edges, while narrow in Stretched Mode, and after enlarging again. Confirm no permanent compression or rearrangement and that preset/undo restoration works.
4. Repeat with Stick Together disabled: independent tabs should not be reflowed. Confirm docked layouts, drawer and skin appearance remain functional.
5. Restart client and verify the updated size, spacing and intended coordinates survive.
