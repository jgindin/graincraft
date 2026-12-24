# Phase 2b Implementation Plan: face grain

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use
> checkbox (`- [ ]`) syntax for tracking. When a task is finished, add a **Status:** line under its
> heading saying what was done and where it differs from the steps.

**Goal:** Face grain as a third kind of board, with face-grain stripes and a bookmatch, cathedral
figure in the preview that follows the recipe, bandsaw shop settings, face-grain warnings and a
build guide that shows each board's ring direction.

**Architecture:** Face grain is a third view of the existing recipe engine (`View.FACE_GRAIN_TOP`),
not a new model. The stripes builder gains a face-grain branch; a new `BookmatchBuilder` uses one
new step, `Step.Resaw`. Source strips carry a heart side, layout pieces carry the face's depth in
strip coordinates, and the texture draws cathedral figure from those. The app's grain picker gets a
third segment, and the pattern picker groups patterns by the grains they allow.

**Tech Stack:** as phase 2a (see `gradle/libs.versions.toml`). No new dependencies.

**Spec:** [phase-2b-face-grain-design.md](phase-2b-face-grain-design.md). Read it, and the
[phase 2a design](phase-2-patterns-design.md) it builds on, before starting. This plan argues from
them; where they disagree, the face-grain design wins.

## Global Constraints

- Everything in `AGENTS.md` binds: `:core` pure (JVM and Wasm), no `java.*` in `commonMain`,
  Material 3 with no colour literals or `fontSize =` outside `ui/theme`, `ui/preview` and
  `ui/diagram`, a `testTag` on every interactive element, ktfmt and detekt with no suppressions,
  test first, and every new test mutation-checked.
- **Shop numbers are `Length`**; tests assert `Length` values, never displayed text, except in
  message and formatting tests.
- **No existing board changes.** Examples A to F give identical numbers, cut parts, board feet,
  stage text, layouts and texture seeds, and `verifyRoborazziDesktop` passes with no existing golden
  re-recorded except the design-pane and picker goldens Task 7 changes (the grain picker gains a
  segment, the picker gains a group).
- **Face-grain thickness:** 1/2" to 3"; edge and end grain stay 3/4" to 3". `T + a` must not exceed
  the thickest surfaced stock; face-grain strips are never laminated.
- **Every strip in a face-grain board lies flat**, narrow strips and the seam strip included, has a
  heart side, counts in the alternation, and shows cathedral figure.
- **Heart side alternates** down, up, down… from the first strip across the width; a bookmatch's
  halves take theirs from the blank's transform.
- **Bookmatch half width** `h = (W + 2e − s) / 2` rounded **up** to 1/64"; both halves equal; any
  extra comes off with the edge trim, split evenly. Blank `B = 2(T + a) + k + 2c`.
- **Shop defaults:** `resawMaxHeight` 6" (`null` = no bandsaw), `bandsawKerf` 1/16",
  `resawCleanup` 1/32". Additive JSON fields; `schemaVersion` of the shop file and design schema 2
  unchanged.
- **Face grain uses each wood's edge-grain rating** and reasons; the message names "face-grain".
- **Seam strip width** 1/8" to 1".
- **Version control:** `jj`, one commit per task on its own bookmark, one PR per task, stacked,
  "Rebase and merge". Each PR bumps `versionName` in `version.properties` by 0.01, adds a
  `CHANGELOG.md` entry (newest first, "(not yet released)" as the existing ones), and updates
  `docs/CODE-TOUR.md`. Commit messages are a plain sentence plus the `Co-Authored-By:` trailer you
  were given.

```bash
./gradlew :core:allTests
./gradlew :core:jvmTest --tests '<Class>'
./gradlew :app:desktopTest --tests '<Class>'
./gradlew ktfmtCheck detekt
./gradlew verifyRoborazziDesktop
./scripts/ci.sh
```

## Review Focus

1. **Switching an existing end-grain checkerboard to face grain, and a bookmatch back to edge
   grain:** the confirmation appears, the pattern becomes stripes with the woods carried over, one
   undo step restores both mode and pattern. Test:
   `GrainSwitchTest.faceToEdgeFromBookmatchSwitchesToStripesAndUndoes` (Task 7).
2. **A saved 3/4" edge-grain design switched to face grain and thinned to 1/2", then switched back
   to edge grain:** edge grain shows the 3/4" minimum error, not a crash or a silently clamped
   size. Test: `PatternFitValidationTest.halfInchValidOnlyForFaceGrain` (Task 1).
3. **Shop with no bandsaw (`resawMaxHeight = null`) and a saved bookmatch:** the editor shows
   "Bookmatching needs a bandsaw; add one in Shop.", the design is untouched, and adding the bandsaw
   clears it. Test: `BookmatchBuilderTest.noBandsawFailsWithReason` (Task 4) and
   `DesignCompilerTest.removingBandsawMakesBookmatchUnbuildable` (Task 4).
4. **An odd width that doesn't halve to 1/64"** (bookmatch `W` = 11-1/64", no seam): both halves
   equal, the finished board exactly `W`, edge trims differ by at most 1/128". Test:
   `BookmatchBuilderTest.oddWidthRoundsHalvesUpAndTrimsEvenly` (Task 4).
5. **An older app's shop file** (no bandsaw keys) opened by this version: defaults fill in, nothing
   is renamed unreadable. Test: `ShopProfileJsonTest.missingBandsawKeysTakeDefaults` (Task 3).

## Worked examples (used by several tasks)

The design's examples G, H, I and J, with the default shop profile plus the bandsaw defaults. They
go in `core/src/commonTest/.../Examples.kt` beside A to F; the design gives every number. In short:

- **G** face-grain stripes 16 × 11 × 3/4, walnut 3 / maple 5 / walnut 3: milled 3-1/8, 5, 3-1/8
  by 13/16 by 18, all 4/4; one panel 11-1/4; hearts down, up, down.
- **H** bookmatch 16 × 11 × 3/4, walnut, maple seam 1/4: `h` 5-1/2, blank 5-1/2 × 1-3/4 × 18 from
  8/4, seam 1/4 × 13/16 × 18, fence 27/32, halves 27/32 planed to 13/16, panel 11-1/4. Fails at
  `T` 7/8 (blank 2") and `W` 14 (`h` 7").
- **I** face-grain stripes 16 × 11 × 1-3/4: fails, `T + a` 1-13/16 over 1-3/4.
- **J** bookmatch 16 × 10 × 1/2, cherry: `h` 5-1/8, blank 1-1/4 from 6/4, fence 19/32, halves
  19/32 planed to 9/16, panel 10-1/4. Fails at 7/16 (thickness range).

## File map

| File | Change |
|---|---|
| `core/.../design/BoardDesign.kt` | `GrainMode.FACE_GRAIN` |
| `core/.../design/PatternKind.kt` | `BOOKMATCH`; `modes` replaces `endGrainOnly` |
| `core/.../design/PatternSpec.kt` | `Bookmatch` |
| `core/.../design/PatternConversions.kt` | woods into and out of bookmatch |
| `core/.../recipe/Recipe.kt` | `View.FACE_GRAIN_TOP`, `SourceStrip.heartUp`, `Step.Resaw`, `ArrangeRule.BOOK_OPENED` |
| `core/.../recipe/RecipeEngine.kt` | applies `Resaw` |
| `core/.../patterns/StripesBuilder.kt` | `writeFaceGrain` |
| `core/.../patterns/BookmatchBuilder.kt` | new |
| `core/.../patterns/PanelRecipe.kt` | `StripSpec.heartUp` |
| `core/.../fabrication/PatternFitValidation.kt`, `CompileError` | thickness by mode, face-grain and bookmatch errors |
| `core/.../fabrication/RecipeCutList.kt`, `CutList.kt` | three-way orientation |
| `core/.../layout/Layout.kt`, `RecipeLayout.kt` | `FaceFrame` on `Piece`, face-grain pieces |
| `core/.../texture/GrainTexture.kt` | cathedral figure |
| `core/.../shop/ShopProfile.kt` | bandsaw settings |
| `core/.../audit/WoodAuditor.kt` (or a new `FaceGrainAuditor.kt`) | ratings by mode, two warnings |
| `core/.../palette/SuggestWoods.kt` | rating by mode |
| `core/.../guide/StepStages.kt`, `PieceStages.kt`, `StageDiagrams.kt` | resaw, book opening, ring arcs |
| `app/.../ui/preview/PreparedBoard.kt` | face frame into `TextureSpec` and the cache key |
| `app/.../ui/editor/DesignPane.kt`, `PatternChoice.kt`, `PatternPickerDialog.kt`, `EditorViewModel.kt` | three grains, groups, switch confirmation |
| `app/.../ui/library/NewDesignDialog.kt`, `NewDesignDefaults.kt` | three grains, bookmatch default |
| `app/.../ui/editor/PatternParams.kt` | `BookmatchParams` |
| `app/.../ui/shop/ShopScreen.kt`, `ShopFields.kt`, `ShopViewModel.kt` | Bandsaw section |

---

## Task 1: Face-grain mode and face-grain stripes (core)

**Status:** done as version 0.83. The library and the shop packet also name a face-grain board
"face grain".

**Files:**
- Modify: `design/BoardDesign.kt`, `design/PatternKind.kt`, `recipe/Recipe.kt`,
  `patterns/PanelRecipe.kt`, `patterns/StripesBuilder.kt`, `fabrication/PatternFitValidation.kt`
  (and `CompileError`/`message`), `fabrication/RecipeCutList.kt`, `fabrication/CutList.kt`,
  `layout/Layout.kt`, `layout/RecipeLayout.kt`, `compile/DesignCompiler.kt` (`finishedRect`),
  `audit/WoodAuditor.kt` (rating by mode), `palette/SuggestWoods.kt`, and the app call sites of
  `endGrainOnly` and of the rating (`PatternChoice.kt`, `NewDesignDialog.kt`, `PatternParams.kt`)
  so the build stays green (no UI change yet: face grain is not offered until Task 7).
- Test: `patterns/StripesBuilderTest.kt`, `fabrication/PatternFitValidationTest.kt`,
  `fabrication/CutListTest.kt`, `layout/RecipeLayoutTest.kt`, `Examples.kt`,
  `audit/WoodAuditorTest.kt`.

**Interfaces:**
- Produces:
  ```kotlin
  enum class GrainMode { EDGE_GRAIN, END_GRAIN, FACE_GRAIN }
  val PatternKind.modes: Set<GrainMode>  // STRIPES: all three; every other kind: END_GRAIN
  enum class View { END_GRAIN_FACE, EDGE_GRAIN_TOP, FACE_GRAIN_TOP }
  data class SourceStrip(..., val heartUp: Boolean? = null)   // +y in the strip's coordinates
  internal data class StripSpec(..., val heartUp: Boolean? = null)
  /** The visible face of a face-grain piece, in its source strip's coordinates (nm). */
  data class FaceFrame(val depth: Double, val stripWidth: Double, val stripHeight: Double,
                       val heartUp: Boolean)
  data class Piece(..., val face: FaceFrame? = null)
  fun GrainMode.rating(s: Suitability): GrainRating   // END → endGrain, else edgeGrain
  ```
  `CompileError.FaceGrainTooThick(thickness: Length, thickest: Length)` with message "A face-grain
  board ‹T› thick needs stock thicker than your thickest, ‹thickest›."
  The thickness range error for face grain names 1/2"–3".

- [ ] **Step 1: Write the failing tests:**
  - `Examples.exampleG`: milled parts (species, count, width, height 13/16, length 18, nominal
    4/4), one panel 11-1/4 flattened to 3/4 by the planer, trim keeps `x` 1/8..11-1/8, view
    `FACE_GRAIN_TOP`, `heartUp` false/true/false in strip order.
  - `Examples.exampleI`: `FaceGrainTooThick(1-13/16, 1-3/4)`.
  - `PatternFitValidationTest.halfInchValidOnlyForFaceGrain`: 1/2" passes for `FACE_GRAIN`,
    fails with the 3/4"–3" range for `EDGE_GRAIN` and `END_GRAIN`; 7/16" fails for face grain with
    the 1/2"–3" range.
  - `PatternFitValidationTest.patternKindsByMode`: `PatternKind.STRIPES.modes` is all three,
    `CHECKERBOARD.modes` is `{END_GRAIN}`; face grain with a checkerboard fails with the existing
    pattern-mode error.
  - `CutListTest.faceGrainStripsLieFlat`: a 5" × 13/16" face-grain part's height comes from the
    stock thickness (4/4), and a 1/4" × 13/16" face-grain strip also lies flat (4/4, ripped 1/4").
  - `RecipeLayoutTest.faceGrainPiecesCarryFaceFrame`: example G's three pieces each have
    `fibre == X`, `face.depth` equal to the strip's flattened top in strip coordinates, `heartUp`
    alternating, and polygons identical to the same widths built as edge grain.
  - `WoodAuditorTest.faceGrainUsesEdgeGrainRating`: a wood rated avoid for edge grain warns on a
    face-grain board with "face-grain" in the text.
- [ ] **Step 2: Run** `./gradlew :core:jvmTest`; expect the new tests to FAIL.
- [ ] **Step 3: Implement.** `writeFaceGrain` mirrors `writeEdgeGrain` (same split, flatten,
  trim) with strip height `T + a`, no lamination, `heartUp = (i % 2 == 1)`, view
  `FACE_GRAIN_TOP`. `RecipeLayout` treats `FACE_GRAIN_TOP` like `EDGE_GRAIN_TOP` and adds the
  `FaceFrame` (depth = the strip-coordinate `y` of the board's top edge through the inverse of
  `fromStrip`). The cut list's `edgeOn: Boolean` becomes an orientation enum
  (`EDGE_ON`, `FLAT`, `CHEAPEST`) chosen by view.
- [ ] **Step 4: Run** `./gradlew :core:allTests :app:desktopTest`; expect PASS, examples A–F
  unchanged.
- [ ] **Step 5: Commit** on bookmark `face-grain-core`.

## Task 2: Cathedral texture

**Status:** done as version 0.84. The figure's model is in `texture/CathedralFigure.kt`, beside
`GrainTexture.kt`.

**Files:**
- Modify: `core/.../texture/GrainTexture.kt`, `app/.../ui/preview/PreparedBoard.kt` (and the
  texture cache it uses).
- Test: `core/.../texture/GrainTextureTest.kt`, `app/.../ui/preview/TextureCacheTest.kt`.

**Interfaces:**
- Consumes: `FaceFrame`, `Piece.face` (Task 1).
- Produces: `TextureSpec(..., val face: FaceFrame? = null)`. With `fibre == X` and `face` set,
  `GrainTexture.render` draws cathedral figure in strip-across (x) by along-length (y) pixels;
  with `face == null` output is byte-for-byte unchanged.

- [ ] **Step 1: Write the failing tests** in `GrainTextureTest`:
  - `edgeGrainUnchangedWithoutFace`: a fixed seed's pixels match the current output (hash).
  - `faceTextureDependsOnDepthAndHeart`: changing `depth` or `heartUp` changes the pixels; same
    inputs give identical pixels (deterministic).
  - `bookmatchHalvesNearlyMirror`: two specs from one seed at depths 3/16" apart, the second
    rendered mirrored in x, differ much less (mean absolute channel difference under a third) than
    two specs from different seeds.
  - `cathedralArchesOverThePith`: along a column straight over the pith the ring index changes more
    slowly with length than along a column at the strip's edge (count ring crossings).
  In `TextureCacheTest`: `faceFrameIsPartOfTheKey`.
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement** the model in the design ("Texture: cathedral figure"): pith on the heart
  side 3"–8" beyond the strip's face and offset up to half the strip's width across, both seeded;
  ring index `(√((x − px)² + d²) − taper·z) · ringsPerInch`; the existing long-grain line noise and
  pores on top. `PreparedBoard.textureSpec` passes `piece.face` through.
- [ ] **Step 4: Run** `./gradlew :core:allTests :app:desktopTest verifyRoborazziDesktop`; expect
  PASS with no golden changes (no face-grain board has a golden yet).
- [ ] **Step 5: Commit** on bookmark `cathedral-texture`.

## Task 3: Bandsaw shop settings

**Status:** done as version 0.85. `LengthField` takes `enabled`, for the resaw height with no
bandsaw. No Shop golden changed.

**Files:**
- Modify: `core/.../shop/ShopProfile.kt`, `app/.../ui/shop/ShopScreen.kt`, `ShopFields.kt`,
  `ShopViewModel.kt`.
- Test: `core/.../shop/ShopProfileJsonTest.kt` (create if absent), `app/.../ui/shop/ShopScreenTest.kt`.
- Tags: `shop-resaw-height`, `shop-has-bandsaw`, `shop-bandsaw-kerf`, `shop-resaw-cleanup`.

**Interfaces:**
- Produces:
  ```kotlin
  val resawMaxHeight: Length? = Length.inches(6)
  val bandsawKerf: Length = Length.inches(0, 1, 16)
  val resawCleanup: Length = Length.inches(0, 1, 32)
  ```

- [ ] **Step 1: Write the failing tests:** `ShopProfileJsonTest.missingBandsawKeysTakeDefaults`
  (a profile JSON without the keys decodes to the three defaults and is not renamed),
  `bandsawRoundTrips`; `ShopScreenTest.bandsawSectionEditsProfile` (editing each field updates
  the saved profile; unticking `shop-has-bandsaw` saves `resawMaxHeight = null` and disables the
  height field).
- [ ] **Step 2: Run,** expect FAIL; **implement** the fields and a Bandsaw section laid out like
  the existing tool sections; run `./gradlew :core:allTests :app:desktopTest`; record the Shop
  goldens only, look at them, and expect PASS.
- [ ] **Step 3: Commit** on bookmark `bandsaw-settings`.

## Task 4: Resaw step and bookmatch (core)

**Status:** done as version 0.86. Differences from the steps: a bookmatch's halves are drawn as an
exact mirror (both at the resaw cut's centre line, `Part.sawnAt`), and the design says so; the
guide's resaw and planing are two stages (`RESAW`, `PLANE_SAWN_FACES`) and the book glue-up is
`OPEN_THE_BOOK`, in `guide/BookmatchStages.kt`; the fence, half and cleanup are shown to the 64th
(`UnitFormatter.formatFine`), since 27/32" rounded to 7/8" would leave no cleanup; the split test
uses a 6" planer (a 1-1/2" one fits no half: that is `NoValidSplit`); the pickers leave bookmatch
out (`offeredPatterns`) until Task 7 offers face grain.

**Files:**
- Create: `core/.../patterns/BookmatchBuilder.kt`.
- Modify: `design/PatternSpec.kt`, `design/PatternKind.kt`, `design/PatternConversions.kt`,
  `recipe/Recipe.kt`, `recipe/RecipeEngine.kt`, `patterns/PatternBuilder.kt` (`builderFor`),
  `fabrication/PatternFitValidation.kt` (seam range), `CompileError`/`message`,
  `guide/StepStages.kt` (resaw stage, `BOOK_OPENED` glue stage), `guide/PieceStages.kt` or
  `StageDiagrams.kt` (resaw and book-opening diagrams), and the app's `startingPattern` and
  exhaustive `when`s so the build stays green.
- Test: `patterns/BookmatchBuilderTest.kt`, `recipe/RecipeEngineTest.kt`,
  `design/PatternConversionsTest.kt`, `compile/DesignCompilerTest.kt`, `Examples.kt`.

**Interfaces:**
- Consumes: Task 1's mode, view and `heartUp`; Task 3's bandsaw settings.
- Produces:
  ```kotlin
  @Serializable @SerialName("bookmatch")
  data class Bookmatch(val speciesId: String, val seam: Strip? = null) : PatternSpec
  // PatternKind.BOOKMATCH, modes = {FACE_GRAIN}
  data class Resaw(val from: String, val names: List<String>, val kerf: Length,
                   val cleanup: Length) : Step          // names.size == 2: top half, bottom half
  // ArrangeRule.BOOK_OPENED
  ```
  Errors (messages verbatim from the design): `CompileError.ResawTooTall(half, capacity)`,
  `CompileError.BookmatchBlankTooThick(thickness, blank, thickest)`, `CompileError.NoBandsaw`.
  Roles: the wood `MAIN` ("Wood"), the seam `ACCENT` ("Seam").

- [ ] **Step 1: Write the failing tests:**
  - `RecipeEngineTest.resawSplitsThroughThicknessAndCleansSawnFaces`: a 1-3/4 blank resawn with
    kerf 1/16 and cleanup 1/32 gives two 13/16 halves, each part keeping its source strip and an
    accumulated transform; the top half's sawn face is its bottom.
  - `Examples.exampleH` and `exampleJ`: every number in the design's examples, including the
    fence distance the resaw stage shows (27/32, 19/32), the cut parts and nominals, the panel
    width, and the opened top half's transform being a 180° rotation (both halves' show faces from
    the blank's middle).
  - `BookmatchBuilderTest`: `tooThickFails` (H at 7/8), `tooWideForResawFails` (H at 14),
    `noBandsawFailsWithReason`, `seamOutOfRangeFails` (1/16 and 1-1/16),
    `oddWidthRoundsHalvesUpAndTrimsEvenly` (11-1/64, no seam), `wideBoardIsFlattenedAsHalves`
    (a 1-1/2"-planer shop variant forcing the split path: halves flattened before gluing).
  - `DesignCompilerTest.removingBandsawMakesBookmatchUnbuildable`.
  - `PatternConversionsTest.everyKindConvertsToEveryKind` still passes with `BOOKMATCH` (extend its
    kinds); stripes → bookmatch keeps the first wood and makes a seam from a narrow accent strip if
    there is one.
  - Guide: `StepStagesTest.bookmatchStagesInOrder` (mill, resaw, plane sawn faces, open the book
    and glue, flatten, trim, finishing).
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement** per the design's "Bookmatch" and "The recipe" sections. The resaw
  stage text says to stand the blank on edge and set the fence ‹(B − k) / 2› from the blade.
- [ ] **Step 4: Run** `./gradlew :core:allTests :app:desktopTest`; expect PASS.
- [ ] **Step 5: Commit** on bookmark `bookmatch-core`.

## Task 5: Face-grain warnings

**Status:** done as version 0.87. The warnings are in `audit/FaceGrainAuditor.kt`. There is one
cupping warning for each wood and width, with widths written to the 64th.

**Files:**
- Modify: `core/.../audit/WoodAuditor.kt` (or create `audit/FaceGrainAuditor.kt` wired where the
  other auditors are), `IssueCode`.
- Test: `core/.../audit/FaceGrainAuditorTest.kt`.

**Interfaces:**
- Produces: `IssueCode.FACE_GRAIN_WIDE_BOARD` (WARNING) and `IssueCode.FACE_GRAIN_KNIFE_MARKS`
  (INFO), with the design's exact text.

- [ ] **Step 1: Write the failing tests:** `wideBoardWarnsOverSixInches` (a 6-1/4" visible strip
  warns naming the wood and width; exactly 6" does not), `edgeTrimDoesNotCount` (a 6" outer strip
  milled 6-1/8" does not warn), `bookmatchHalvesNeverWarn`, `knifeMarksOnEveryFaceGrainBoard`,
  `noFaceGrainIssuesOnEdgeOrEndGrain`.
- [ ] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests`; expect PASS.
- [ ] **Step 3: Commit** on bookmark `face-grain-warnings`.

## Task 6: Ring direction in the build guide

**Status:** done as version 0.88. The ring arc is a new diagram element (`DiagramElement.Arc`), so
the SVG builder, the label placer and the app's canvas each draw or carry it; the shop packet needed
no change. The book glue-up diagram draws arcs as well as the stripes glue-up, and the stripes
glue-up also gets a sentence on laying the boards, and the book stage one on what the arcs show and
which way up the seam strip goes.

**Files:**
- Modify: `core/.../guide/StepStages.kt` (glue-up text for face-grain panels),
  `guide/StageDiagrams.kt` / `StageDiagramSvgBuilder.kt` (a ring arc on each board end in the
  face-grain glue-up diagram), `packet/ShopPacketExporter.kt` only if it needs the new diagram
  element.
- Test: `core/.../guide/FaceGrainGuideTest.kt`.

**Interfaces:**
- Consumes: `SourceStrip.heartUp` (Task 1), `ArrangeRule.BOOK_OPENED` (Task 4).

- [ ] **Step 1: Write the failing tests:** `stripesGlueUpSaysRingsAlternate` (example G's glue-up
  stage tells the reader to lay the boards with their end-grain rings alternating, arcs down, up,
  down), `diagramHasOneArcPerBoardMatchingHeartSide`, `bookmatchDiagramShowsMirroredArcs`,
  `edgeAndEndGrainGuidesUnchanged` (examples A–F stage text identical).
- [ ] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests`; expect PASS.
- [ ] **Step 3: Commit** on bookmark `face-grain-guide`.

## Task 7: Three grains in the app

**Status:** done as version 0.89. Confirming a grain switch makes the pattern stripes with
`convertPattern`, so the woods carry over (the edge-grain switch used to start from the default
stripes), and its button reads "Switch to ‹grain›". Both confirmations are one
`GrainSwitchDialog`. `offeredPatterns` is gone: the pickers list every `PatternKind`. The group tags
sit on each group, not its heading, so a test can check which group holds a card, and a test
checks that every kind is in exactly one group. The new-design dialog's custom thickness follows
core's new `thicknessRange(mode)`, so a 1/2" face-grain board can be created. Goldens: the
design-pane grain picker in every editor golden that shows it, the new-design dialog and the three
pattern-picker goldens; the bookmatch card in the picker shows why example A or B can't be
bookmatched.

**Files:**
- Modify: `app/.../ui/editor/DesignPane.kt` (`GrainPicker`), `EditorViewModel.kt`
  (`requestGrainMode`, `confirmGrainSwitch` take the target mode), `PatternChoice.kt` (switch
  dialog for any target grain), `PatternPickerDialog.kt` (groups), `app/.../ui/library/
  NewDesignDialog.kt` (three segments; patterns filtered by `modes`).
- Test: `app/.../ui/editor/GrainSwitchTest.kt`, `PatternPickerDialogTest.kt`,
  `library/NewDesignDialogTest.kt`; goldens.
- Tags: `grain-edge`, `grain-face`, `grain-end` (and `new-grain-face` beside the existing
  `new-grain-edge`/`new-grain-end`), `pattern-group-any`, `pattern-group-face`, `pattern-group-end`.

**Interfaces:**
- Consumes: `PatternKind.modes`.
- Produces: the switch dialog's title "Switch to ‹grain›?" and confirm button "Switch to ‹grain›",
  with "face grain", "edge grain", "end grain".

- [ ] **Step 1: Write the failing tests:**
  - `GrainSwitchTest.endToFaceWithCheckerboardAsksThenSwitchesToStripes`,
    `faceToEdgeFromBookmatchSwitchesToStripesAndUndoes` (one undo restores mode and pattern),
    `stripesSwitchBetweenAllThreeWithoutAsking`.
  - `PatternPickerDialogTest.groupsByGrain` (stripes under any, bookmatch under face, the rest
    under end) and `choosingBookmatchOnEndGrainAsksToSwitchToFace`.
  - `NewDesignDialogTest.faceGrainOffersStripesAndBookmatch`.
- [ ] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :app:desktopTest`; re-record
  only the design-pane, picker and new-design goldens, look at every changed PNG, and expect PASS.
- [ ] **Step 3: Commit** on bookmark `three-grains-ui`.

## Task 8: Bookmatch parameters and face-grain goldens

**Status:** done as version 0.90. The goldens are `editor_face_g_*`, `editor_face_h_*`,
`preview_face_g_oiled` and `preview_face_h_oiled`, since `editor_g_*` is the pixel grid's. A seam
width outside `SEAM_RANGE`, now public, is refused with its reason rather than clamped, through a
new `check` on `LengthField`. The editor's screenshot test is `FaceGrainScreenshotTest`.

**Files:**
- Modify: `app/.../ui/editor/PatternParams.kt` (`BookmatchParams`),
  `app/.../ui/library/NewDesignDefaults.kt` (bookmatch default: walnut, no seam).
- Test: `app/.../ui/editor/BookmatchParamsTest.kt`, `PatternParamsScreenshotTest.kt`,
  `testutil/PreviewExamples.kt` (examples G and H).
- Tags: `bm-wood`, `bm-seam`, `bm-seam-wood`, `bm-seam-width`.

- [ ] **Step 1: Write the failing tests:** `seamSwitchAddsAndRemovesSeam` (the switch sets
  `seam` to a 1/4" accent and back to null, one undo step each), `seamWidthClampsToRange`
  (typing 2" shows the range error, the design keeps its last valid seam), `woodChangeUpdatesPreview`.
- [ ] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :app:desktopTest`; record the
  new goldens `editor_g_light`, `editor_g_dark`, `editor_h_light`, `editor_h_dark` (and preview
  goldens for G and H if the preview tests keep their own), look at them (H's halves must visibly
  mirror), and expect PASS.
- [ ] **Step 3: Commit** on bookmark `bookmatch-ui`.

## Task 9: Docs and phase 2b status

**Status:** done on bookmark `face-grain-docs`. It changes only docs, so the version stays 0.90.
No code or golden changed, so the check run was `ktfmtCheck detekt`, not the whole of
`./scripts/ci.sh`.

**Files:** `docs/roadmap.md` (2b built), `AGENTS.md` (current state, `GrainMode` list),
`README.md` (what it does now), `docs/CODE-TOUR.md`, this plan's Status lines.

- [ ] **Step 1:** Update each file; check every link and name against the code.
- [ ] **Step 2:** Run `./scripts/ci.sh`; expect PASS.
- [ ] **Step 3: Commit** on bookmark `phase-2b-docs`.
