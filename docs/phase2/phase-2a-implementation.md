# Phase 2a Implementation Plan: more patterns

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use
> checkbox (`- [ ]`) syntax for tracking. When a task is finished, add a **Status:** line under its
> heading saying what was done and where it differs from the steps.

**Status (phase 2a):** done. All 24 tasks are built, in milestone order but with each pattern's core
task before its app task. Versions 0.31 to 0.59 in `CHANGELOG.md`. Each task's Status note below
says where it differs from its steps.

**Goal:** Five new end-grain patterns (basketweave, pixel grid with a painting editor, chaotic,
chevron at 30°–60°, tumbling cubes), a pattern picker and wood suggestions, all built on one general
shop-step recipe that the phase 1 patterns move onto first.

**Architecture:** A new `core.geometry` (convex polygons and 2D affine transforms in `Double`
nanometres) and `core.recipe` (shop steps applied to parts in the plane across the fibres) replace
phase 1's `Fabrication` model. Each pattern is a recipe builder that does its own fitting and
emits exact `Length` shop numbers. One engine runs any recipe and checks it. Generic readers turn a
run into the layout, cut list, stages and warnings. `core.palette` scores wood combinations from
CIELAB colours and the layout's touching parts. The app gains a pattern picker, a suggestions
dialog, one parameters panel per pattern and a paint canvas.

**Tech Stack:** as phase 1 (see `gradle/libs.versions.toml`). No new dependencies.

**Spec:** [phase-2-patterns-design.md](phase-2-patterns-design.md). Read it, and the
[phase 1 design](../phase1/phase-1-design.md) it builds on, before starting. This plan argues from
them.

## Global Constraints

- Everything in `AGENTS.md` still binds:
  - `:core` stays pure, built for JVM and Wasm;
  - no `java.*` in `commonMain`;
  - Material 3 throughout, with no colour literals or `fontSize =` outside `ui/theme`,
    `ui/preview` and `ui/diagram`;
  - a `testTag` on every interactive element;
  - ktfmt and detekt with no suppressions;
  - test first, and mutation-check every test.
- **Shop numbers are `Length`.** Each recipe builder computes them from formulas, rounding an
  irrational value to the nanometre **once**. Geometry is `Double` nanometres, snapped to
  nanometres only for the final layout. Tests assert `Length` values, never displayed text, except
  in formatting tests.
- **Phase 1 is unchanged by milestone 1** (Tasks 1–7):
  - examples A, B and C give identical numbers, cut parts, board feet, stage text and layouts;
  - texture seeds keep their phase 1 values;
  - `verifyRoborazziDesktop` passes with no golden re-recorded.
- **Milestone 2 re-records only the design-pane goldens,** in Task 10. Preview, Build and Lumber
  goldens never change for phase 1 boards.
- **Engine tolerance:** 1 µm (1,000 nm) for overlaps and coverage gaps. Guard: 500,000 parts across
  all assemblies of one run, because the largest bounded phase 1 board (1/32" stripes across 24",
  1/4" rows along 36") holds about 223,000 parts across its run.
- **New shop defaults:** `maxBladeTilt` 45° (range 0–45°), `maxCutDepth` 3", `minPanelLength` 12".
  The available depth at tilt `θ` is `maxCutDepth·cos θ`.
- **Bounds (core validation):**
  - basketweave: cell 3/4"–3", 2–5 strips, each strip at least 1/8";
  - chevron: column 1/2"–4", stripe strips at least 1/8", angle 30°–60° in whole degrees;
  - cubes: edge 1/2"–2";
  - chaotic: widths 1/4"–2", shift 0–2", 2–4 species;
  - pixel grid: cell at least 1/4", `M` and `N` 1–144, palette 1–8.
- **Angle-derived measurements** (bevel stock, fence advance, triangle base, column slides,
  staircase width) display through `UnitFormatter.formatPrecise`: the nearest 1/64" plus three
  decimals, `55/64" (0.866")`, or mm to 0.1.
- **Version control:** `jj`, one commit per task on its own bookmark, one PR per task, stacked,
  "Rebase and merge". Each PR bumps `version.properties` to `0.<PR number>`, adds a `CHANGELOG.md`
  entry, and updates `docs/CODE-TOUR.md`. Commit messages are a plain sentence plus the
  `Co-Authored-By:` trailer you were given.

```bash
./gradlew :core:allTests
./gradlew :core:jvmTest --tests '<Class>'
./gradlew :app:desktopTest --tests '<Class>'
./gradlew verifyRoborazziDesktop
./scripts/ci.sh
```

## Review Focus

1. **A long, fast drag on a 96 × 144 grid:** one undo step, one compile after the stroke, and no
   frame stalls from compiling per cell. Test: `PaintingTest.longDragIsOneUndoStepAndOneCompile`
   (Task 17).
2. **Switching patterns where the woods don't map:** an 8-wood pixel grid to cubes, cubes to
   checkerboard, chaotic with 4 woods to stripes. Every conversion gives a valid pattern with known
   species and never crashes. Test: `PatternConversionsTest.everyKindConvertsToEveryKind`
   (Task 9).
3. **A shop change that makes a saved design unbuildable** (lowering `maxCutDepth` or
   `maxBladeTilt`): the editor shows the typed error with the step named, the design is untouched,
   and fixing the shop clears it. Test: `DesignCompilerTest.shopChangeMakesDesignUnbuildable`
   (Task 8).
4. **Suggestions with pins that can't meet the contrast floor** (two light woods pinned on a
   checkerboard), or every role pinned: the dialog shows the best available, marked "Low
   contrast", never an empty list or a crash. Test: `SuggestWoodsTest.impossiblePinsReturnBestEffort`
   (Task 11).
5. **Extreme custom-wood colours** (`#000000`, `#FFFFFF`, two customs with identical colours):
   CIELAB stays finite, identical colours are never suggested touching each other, and the preview
   still draws. Tests: `LabTest.extremesAreFinite` and
   `SuggestWoodsTest.identicalColoursNeverTouch` (Task 11).

## Worked examples (used by several tasks)

The default shop profile as in phase 1, plus the new defaults above. Phase 1's examples A, B and C
are unchanged and stay in `Examples.kt`. Values below were computed and then checked by hand.

**D. Tumbling cubes,** 15 × 12 × 1-1/2, target edge 1", top Hard Maple, left Black Walnut, right
American Cherry.

- `N = 10`, `h = 1-1/2`, `a = 1`, `P = √3 = 43,994,091 nm` (1.7321"), `n = 8` periods.
- Band panel: 8 walnut and 8 cherry parallelograms, 8 down and 9 up maple triangles.
  - Full-height width `8P` = 13.856"; overall width `9P` = 15.588", so 2 sub-panels at the 12"
    limit, split between periods 4 and 5 by the phase 1 tie-break.
  - `H1 = 1-9/16`, flattened to 1-1/2. `t = 1-5/8`, `N_s = 10`, `L1 = 19-1/2`.
- **Parallelogram blank** (one per species): thickness `a·sin 60° = 21,997,045 nm` (0.8660"), from
  5/4. Width `8a + 9k/cos 30° + a/2 + r` = 10.7990" (274,295,568 nm), where `r` = 1" is the
  remnant left against the fence after the last cut (the strips come off the far side of a blade
  tilted away from the fence, so without it the last cut would need the blade at the fence). The
  first cut takes `a/2` off the far end of the table face. Fence advance
  `a + k/cos 30° = 29,066,174 nm` (1.1443"). Tilt 30°.
- **Triangle blanks:** 17 maple, each a pentagon blank `P` wide × `a/2 + Δp/2 = 17/32"` thick ×
  19-1/2, cut with two 30° bevels, stock on edge (one triangle per blank). Stock choice: 8/4 planed
  to 1.7321, ripped 17/32.
- Rows: every other row shifted `P/2` = 0.8660". The width every row covers is `(n − ½)P` =
  12.990". Sides trimmed to 12.
- **Lumber:**
  - walnut `1.25 × (10.7990 + 0.125) × 19.5 / 144 × 1.3 = 2.403857` → **2.4**;
  - cherry the same → **2.4**;
  - maple `17 × 2 × (0.53125 + 0.125) × 19.5 / 144 × 1.3 = 3.927930` → **3.9**;
  - total `8.735644` → **8.7**.

**E. Chevron at 45°,** 16 × 12 × 1-1/2, stripes Walnut 1/2 and Maple 1/2 (`p = 1`), target column
1-1/2.

- `K = 8`, `c = 1-1/2`, outer columns `1-5/8`. `m = 1`, `r = 1`, `s = 1`.
- Required `W1 = 1 + (12.25 + 9 × 0.125)/cos 45° = 19.9151"`. Every chevron rounds `W1` up to
  a whole number of stripe strips, which gives **40
  strips, `W1 = 20`** (W M W M …), split into 2 sub-panels of 20 strips (10").
- `H1 = 1-1/16`, flattened to 1. `t1 = T + 2Δf = 1-3/4`.
- `N = ceil((16.25 + 1.625 + 1.4142)·cos 45° / 1) = 14`. Column length `14·√2 = 19.799"`, which
  covers the 19.289" needed. `L1 = 14 × 1.875 + 2 = 28-1/4`.
- Strips 1/2 × 1-1/16 × 28-1/4, from 5/4 (thickness 1-1/16, rip 1/2): per species
  `20 × 1.25 × 0.625 × 28.25 / 144 × 1.3 = 3.984918` → **4.0**; total **8.0**.
- Each column's slide is in `[0, p·√2)` = `[0, 1.4142")`.

**E2. Chevron at 30°,** the same board and stripes.

- `m = 1`, `r = 1/tan 30° = 1.7321"` (rounded once to nm), `s = 1`.
- Required `W1 = 16.4441"`, rounded up to **33 strips, `W1 = 16-1/2`** (W first and last), split
  at the 12" limit.
- `H1 = r + 1/16 = 1.7946"`, which is over 8/4's 1-3/4, so the strips come from 4/4, 1/2 thick,
  ripped 1.7946.
- `N = ceil((16.25 + 1.625·tan 30° + 1/sin 30°)·cos 30° / r) = 10`. Column length
  `10·r/cos 30° = 20.000"`, which covers 19.188". `L1 = 10 × 1.875 + 2 = 20-3/4`.
- **Lumber:**
  - walnut 17 strips `17 × 1 × (1.7946 + 0.125) × 20.75 / 144 × 1.3 = 6.112890` → **6.1**;
  - maple 16 strips → `5.753308` → **5.8**;
  - total **11.9**.
- Each column's slide is in `[0, p/sin 30°)` = `[0, 2")`.

**F. Basketweave,** 15 × 12 × 1-1/2, cell Walnut, Maple, Walnut, target cell 1-1/2.

- `N = 10`, `c = 1-1/2`, `w = 1/2`, `m = ceil(13.75 / 1.5) = 10` sticks, `t = 1-5/8`,
  `L1 = 19-1/2`.
- **Panel 1:** 10 groups.
  - Split at group boundaries into 2 sub-panels of 5 groups, each `5 × 1.5 + 4 × 0.125 = 8"`.
  - In each sub-panel, the walnut strips beside an inner rip are milled 9/16 and the sub-panel's
    two outer walnut strips 1/2. Per sub-panel that's 8 walnut at 9/16, 2 walnut at 1/2 and 5
    maple at 1/2.
  - `H1 = 1-9/16`, flattened to 1-1/2. Rip depth 1-1/2 is within 3".
- **Panel 2:** 10 sticks, every other one turned 90°, not flattened. It is split at stick
  boundaries by the phase 1 rule under `crosscutMaxWidth`, because 15" is over the 12" crosscut:
  2A from 1A's 5 sticks and 2B from 1B's, each 7-1/2" wide, each crosscut into 10 slices (depth
  1-1/2). Each row is a slice of 2A beside a slice of 2B; every other row is shifted 1-1/2 as a
  whole.
- **Lumber** (all strips from 8/4, thickness 1-9/16, ripped to width):
  - walnut `(16 × 2 × 0.6875 + 4 × 2 × 0.625) × 19.5 / 144 × 1.3 = 4.753125` → **4.8**;
  - maple `10 × 2 × 0.625 × 19.5 / 144 × 1.3 = 2.200521` → **2.2**;
  - total **7.0**.

**G. Pixel grid,** 15 × 12 × 1-1/2, `M = 8`, `N = 10`, so `s = 1-1/2` and the length is exact.
Palette: 0 Maple, 1 Walnut, 2 Cherry. Rows 0–4, repeated as rows 5–9:

```
0: M M M M M M M M
1: M W W M M C C M
2: M C C M M W W M     (row 1 reversed)
3: W W W W W W W W
4: M M M M M M M M     (same as row 0)
```

- **Distinct panels:**
  - P1 (all maple) for rows 0, 4, 5, 9: 4 slices;
  - P2 (M, WW, MM, CC, M merged) for rows 1, 2 (rotated), 6, 7 (rotated): 4 slices;
  - P3 (all walnut) for rows 3, 8: 2 slices.
- Each panel is 12-1/4 wide (outer cells +1/8), `H1 = 1-9/16`, flattened to 1-1/2. Length
  `slices × 1.75 + 2` is 9, 9 and 5-1/2, all raised to **`minPanelLength` 12**.
- **Splits at cell boundaries** (12-1/4 over the 12" limit), after cell 4:
  - P1 is two maple boards 6-1/8 wide; P3 is two walnut boards 6-1/8.
  - P2's merged MM strip splits into two 1-1/2 maple strips: `P2A` = M 1-5/8, WW 3, M 1-1/2 and
    `P2B` = M 1-1/2, CC 3, M 1-5/8.
- **Lumber** (length 12):
  - maple 2 boards 6-1/8, plus 1-5/8 ×2 and 1-1/2 ×2 from 8/4: `4.143750` → **4.1**;
  - walnut 3, plus boards 6-1/8 ×2: `3.385417` → **3.4**;
  - cherry 3: `0.677083` → **0.7**;
  - total **8.2**.
- An 8 × 12 grid painted as a two-colour checker (Walnut and Maple, 18 × 12 board) compiles to
  example A's recipe exactly.

**H. Chaotic,** 12 × 12 × 1-1/2, Walnut, Maple and Cherry, widths 1/2–1-1/2, max shift 1, row
height 1-1/2, seed 42.

- `W1 = 12.25 + 2 = 14-1/4`, `N = 8`, `L1 = 8 × 1.75 + 2 = 16`.
- Strips cover exactly 14-1/4, each 1/2–1-1/2 in sixteenths (the last one may be merged), with no
  two neighbours the same species.
- Shifts are in `[−1, 1]` in sixteenths.
- The exact strip list and row draws are recorded in `Examples.kt` from the pinned generator in
  Task 18. The reviewer recomputes the first strip and the first row by hand from the SplitMix64
  reference value.

---

## Milestone 1: phase 1 on the recipe

### Task 1: Geometry primitives

**Status:** Built as written, in `core.geometry` (`Geometry.kt`, `Polygon.kt`), on bookmark
`geometry`.

**Files:**
- Create: `core/.../core/geometry/Geometry.kt` (`Vec2`, `Affine2`), `Polygon.kt`
- Test: `core/.../core/geometry/Affine2Test.kt`, `PolygonTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class Vec2(val x: Double, val y: Double)            // nanometres
  /** x' = a·x + b·y + tx, y' = c·x + d·y + ty. */
  data class Affine2(val a: Double, val b: Double, val c: Double, val d: Double,
    val tx: Double, val ty: Double) {
    operator fun times(other: Affine2): Affine2              // this after other
    fun apply(p: Vec2): Vec2
    fun inverse(): Affine2
    val mirrored: Boolean                                    // determinant < 0
    /** True when a, b, c, d are each 0 or ±1 (quarter turns and mirrors). */
    val axisAligned: Boolean
    companion object {
      val IDENTITY: Affine2
      fun translate(dx: Double, dy: Double): Affine2
      fun rotate(radians: Double): Affine2
      fun rotateQuarterTurns(n: Int): Affine2                // exact 0/±1 entries
      fun mirrorY(): Affine2                                 // y → −y
      fun swapXY(): Affine2                                  // (x, y) → (y, x)
    }
  }
  /** Keeps points with normal·p ≤ offset. */
  data class HalfPlane(val normal: Vec2, val offset: Double)
  class Polygon(val points: List<Vec2>) {                   // convex, counter-clockwise
    fun area(): Double
    fun clip(h: HalfPlane): Polygon?                         // null when nothing is left
    fun transformed(t: Affine2): Polygon                     // re-orders to CCW when mirrored
    fun intersectionArea(other: Polygon): Double
    fun bounds(): Rect2
    companion object { fun rect(x0: Double, y0: Double, x1: Double, y1: Double): Polygon }
  }
  data class Rect2(val x0: Double, val y0: Double, val x1: Double, val y1: Double)
  ```

- [x] **Step 1: Write the failing tests:**
  - `rotateQuarterTurnsIsExact`: `rotateQuarterTurns(1).apply(Vec2(1.0, 0.0)) == Vec2(0.0, 1.0)`
    exactly, and `axisAligned` is true.
  - `composeAndInverse`: `(t * t.inverse()).apply(p)` is within 1e-6 of `p` for a rotate-30°,
    translate and mirror combination.
  - `mirrorFlipsOrientation`: `mirrorY().mirrored` is true, and `rect(...).transformed(mirrorY())`
    keeps a positive area.
  - `clipRectByDiagonal`: the unit square (in nm units of 1e6) clipped by `x + y ≤ 1e6` has area
    5e11 ± 1.
  - `clipAwayEverything` gives null.
  - `intersectionAreaOfOffsetSquares`: two 2 × 2 squares offset by (1, 1) intersect with area 1
    (scaled).
  - `parallelogramArea`: sides `a = 1"` and 60° give `a²·sin 60°`.
- [x] **Step 2: Run** `./gradlew :core:jvmTest --tests '*Affine2Test' --tests '*PolygonTest'` and
  expect FAIL.
- [x] **Step 3: Implement.** Use Sutherland–Hodgman against one half-plane at a time, and compute
  `intersectionArea` by clipping one polygon by the other's edges.
- [x] **Step 4: Run** `./gradlew :core:allTests` and expect PASS (Wasm included).
- [x] **Step 5: Commit** on bookmark `geometry`.

### Task 2: Recipe model and engine

**Status:** Built as written, in `core.recipe` (`Recipe.kt`, `RecipeEngine.kt`, `RecipeError.kt`),
on bookmark `recipe-engine`.

**Files:**
- Create: `core/.../core/recipe/Recipe.kt` (model), `RecipeEngine.kt`, `RecipeError.kt`
- Test: `core/.../core/recipe/RecipeEngineTest.kt`

**Interfaces:**
- Consumes: Task 1 geometry; `Length`; `StripRole` (moves here from `fabrication.PatternFit`);
  `LongGrainFlattening`; `FlatteningMethod`.
- Produces:
  ```kotlin
  /** One milled strip. `profile` is in the strip's own coordinates; `seedIndex` feeds textureSeed. */
  data class SourceStrip(val id: Int, val speciesId: String, val profile: Polygon,
    val role: StripRole, val woodRole: Int, val seedIndex: Int, val laminationIndex: Int = 0)
  /** `fromStrip` maps strip coordinates to this assembly's coordinates. */
  data class Part(val strip: SourceStrip, val shape: Polygon, val fromStrip: Affine2,
    val sliceIndex: Int? = null)
  data class Assembly(val name: String, val parts: List<Part>, val length: Length)
  data class Placement(val assembly: String, val transform: Affine2)
  enum class ArrangeRule { PANEL, SAME_WAY, ALTERNATE_ROTATED, ALTERNATE_SHIFTED_WITH_MORTAR,
    STICKS_ALTERNATE_TURNED, ROWS_SHIFTED_BY_CELL, STAIRCASE, COLUMNS_MIRRORED_AND_SLID,
    PAINTED_ROWS, RANDOM_FLIPS_AND_SHIFTS, BANDS_SHIFTED_HALF }
  data class BevelRip(val tiltDegrees: Double, val fenceAdvance: Length, val stockOnEdge: Boolean)
  /** Counted milled parts; the cut list reads these. A bevelled part is a blank ripped into strips. */
  data class MilledPart(val speciesId: String, val count: Int, val width: Length,
    val height: Length, val length: Length, val strips: List<SourceStrip>, val panelNames: List<String>,
    val laminated: Boolean = false, val bevel: BevelRip? = null)
  sealed interface Step {
    data class Mill(val parts: List<MilledPart>) : Step                     // each strip → assembly "s<id>"
    data class Glue(val into: String, val placements: List<Placement>, val rule: ArrangeRule,
      val slides: List<Length> = emptyList()) : Step
    data class Split(val panel: String, val groups: List<List<Int>>, val names: List<String>) : Step
    data class FlattenLongGrain(val panel: String, val to: Length, val allowance: Length,
      val tool: LongGrainFlattening) : Step                                  // clips to [allowance/2, allowance/2 + to] in y, shifts to 0
    data class Crosscut(val from: String, val count: Int, val thickness: Length, val kerf: Length,
      val names: List<String>, val depth: Length) : Step                    // names.size == count
    data class RipAssembly(val from: String, val lines: List<RipLine>, val kerf: Length,
      val names: List<String>, val depth: Length) : Step
    data class FlattenEndGrain(val assembly: String, val method: FlatteningMethod,
      val allowance: Length, val bothFaces: Boolean = false) : Step
    data class Trim(val assembly: String, val keep: Rect2, val ends: Boolean) : Step
  }
  /** A cut along `point + t·direction`; pieces are named in order of increasing offset. */
  data class RipLine(val point: Vec2, val direction: Vec2)
  enum class View { END_GRAIN_FACE, EDGE_GRAIN_TOP }
  data class Recipe(val steps: List<Step>, val board: String, val view: View)
  data class RecipeRun(val recipe: Recipe, val assemblies: Map<String, Assembly>)
  sealed interface RecipeError { data class Overlap(val step: Int, val area: Double) : RecipeError
    data class Gap(val area: Double) : RecipeError; data class TooManyParts(val count: Int) : RecipeError
    data class TooShort(val step: Int, val needed: Length, val has: Length) : RecipeError
    data class UnknownAssembly(val step: Int, val name: String) : RecipeError }
  object RecipeEngine {
    const val TOLERANCE_NM = 1_000.0
    const val MAX_PARTS = 500_000
    fun run(recipe: Recipe, finished: Rect2): Result
    sealed interface Result { data class Ok(val run: RecipeRun) : Result
      data class Failed(val error: RecipeError) : Result }
  }
  ```

- [x] **Step 1: Write the failing tests** with small synthetic recipes:
  - `millMakesOneAssemblyPerStrip`;
  - `glueTransformsParts` (a strip placed rotated 90° lands where expected, and `fromStrip`
    composes);
  - `glueOverlapFails` (two strips overlapping 2 µm → `Overlap`);
  - `crosscutCopiesAndShortens` (3 slices of 1-5/8 from a 6-1/4 panel; `TooShort` when the panel
    is under `count·(t + k)`);
  - `flattenLongGrainRemovesHalfAllowanceEachFace`;
  - `ripAssemblyRemovesKerfBand` (a 4" square ripped along y = 2" with kerf 1/8 leaves two pieces,
    each 1.9375" wide);
  - `ripAtFortyFiveDegrees` (piece areas match the analytic value ± tolerance);
  - `trimClipsAndTranslates`;
  - `gapDetected` (a finished rect not fully covered → `Gap`);
  - `tooManyParts` (a glue-up of `MAX_PARTS + 1` parts → `TooManyParts`, without running the glue);
  - `endGrainFlattenBothFacesShortensTwice`.
- [x] **Step 2: Run** `./gradlew :core:jvmTest --tests '*RecipeEngineTest'` and expect FAIL.
- [x] **Step 3: Implement** the steps in order over a mutable name → `Assembly` map.
  - Overlap check: pairwise within a glue, with bounding boxes as a prefilter.
  - Coverage check on the board: the sum of the clipped part areas equals the rect area within
    `TOLERANCE_NM × perimeter`, and no overlaps.
  - Count parts before each step that multiplies them (`Crosscut`), and fail early.
- [x] **Step 4: Run** `./gradlew :core:allTests` and expect PASS.
- [x] **Step 5: Commit** on bookmark `recipe-engine`.

### Task 3: Phase 1 recipe builders

**Status:** done. The builders are in `core.patterns`, with the shared end-grain recipe (panel 1,
mortar panel, slices and rows) in `PanelRecipe.kt`; `PatternFit.kt` now calls their fitting, and
`PanelSplitter.kt` moved to `core.patterns/Splits.kt` with `splitEvenly(total, n)` beside it.
Edge-grain strips thicker than the thickest stock are two `SourceStrip`s (laminations 0 and 1)
in one laminated `MilledPart`. A split edge-grain board is joined by a `Glue` into `board` and
levelled by its `Trim` to `T`. `seedIndex` is the strip's position in panel 1, which for brick
differs from the fit column index (0 or 1) but is what phase 1's layout seeds textures with.

**Files:**
- Create: `core/.../core/patterns/PatternBuilder.kt` (interface, `BuildResult`), `StripesBuilder.kt`,
  `CheckerboardBuilder.kt`, `BrickBuilder.kt`, `Splits.kt`
- Modify: `fabrication/PanelSplitter.kt` (keep `splitPanel`, `splitEvenly`, `subPanelNames`;
  move them to `core.patterns`)
- Test: `core/.../core/patterns/StripesBuilderTest.kt`, `CheckerboardBuilderTest.kt`,
  `BrickBuilderTest.kt` (port every assertion from `PatternFitTest` and `FabricationCompilerTest`)

**Interfaces:**
- Consumes: Task 2 model; `ShopProfile`; `longGrainFlattening`, `splitLimit` (stay in
  `fabrication/Flattening.kt`); `UnitFormatter` for fit notes.
- Produces:
  ```kotlin
  data class FitNote(val text: String)
  data class WoodRole(val label: String, val kind: RoleKind)
  enum class RoleKind { MAIN, ACCENT, LIGHTEST, MIDDLE, DARKEST, CONTRAST }
  data class BuildResult(val recipe: Recipe, val actual: Dimensions, val notes: List<FitNote>,
    val roles: List<WoodRole>)
  sealed interface BuildOutcome { data class Ok(val result: BuildResult) : BuildOutcome
    data class Failed(val error: CompileError) : BuildOutcome }
  fun interface PatternBuilder {
    fun build(mode: GrainMode, target: Dimensions, profile: ShopProfile, formatter: UnitFormatter): BuildOutcome
  }
  fun builderFor(pattern: PatternSpec): PatternBuilder
  ```
  Roles: stripes have one `MAIN` role per distinct species in strip order, with strips under 1/2"
  `ACCENT`. Checkerboard has `CONTRAST` A and B. Brick has `MAIN` bricks and `CONTRAST` mortar.
  `SourceStrip.woodRole` indexes these.
- **Seeds:** `seedIndex` equals phase 1's `sourceStripIndex`: the fit column index, and
  `-1 - subPanelIndex` for mortar boards. Source strip `id`s are new and unique per recipe.

- [x] **Step 1: Port the tests.** For each of A, B and C, assert from the recipe's steps:
  - A: the `Mill` parts (3 + 1 per species with the stated sizes), `FlattenLongGrain` to 1-1/2
    with allowance 1/16, `Split` into `1A` = strips 0–3 and `1B` = 4–7, `Crosscut` 12 × 1-5/8 from
    each, and a `Glue` with `ALTERNATE_ROTATED` where odd rows take `1B` then `1A`, rotated 180°.
  - B: the strip heights 1-5/16, lengths 18 and outer widths 1-5/8; a `FlattenLongGrain` to
    1-1/4 with the planer; no `Crosscut`; `View.EDGE_GRAIN_TOP`.
  - C: the panel 1 strips, the `1A`/`1B` split (leftmost tie), the mortar panel `MA`/`MB` 8"
    each, and shifted rows of 1-5/8.
  - Every `PatternFitTest` case (stripe scaling and remainder, even checker `M`, actual length
    note, brick row fitting, every bound and error) through `builderFor(...).build(...)`.
- [x] **Step 2: Run** `./gradlew :core:jvmTest --tests '*BuilderTest'` and expect FAIL.
- [x] **Step 3: Implement the three builders,** moving the fitting logic from `PatternFit.kt` into
  them. Keep the old files compiling for now (Task 6 deletes them).
- [x] **Step 4: Run** `./gradlew :core:allTests`, expect PASS, and also run
  `RecipeEngine.run` on A, B and C in a test (`phase1RecipesRunClean`).
- [x] **Step 5: Commit** on bookmark `phase1-recipes`.

### Task 4: Layout and cut list from a recipe run

**Status:** Built as written: `layoutOf` and `cutListOf` (`RecipeLayout.kt`, `RecipeCutList.kt`), on
bookmark `recipe-readers`.

**Files:**
- Create: `core/.../core/layout/RecipeLayout.kt`, `core/.../core/fabrication/RecipeCutList.kt`
- Modify: `layout/Layout.kt` (`Piece`)
- Test: `core/.../core/layout/RecipeLayoutTest.kt`, `fabrication/RecipeCutListTest.kt`

**Interfaces:**
- Consumes: `RecipeRun`; `CutPart`, `lumber`, `formatBoardFeet` (unchanged).
- Produces:
  ```kotlin
  data class Piece(val polygon: List<Point>, val speciesId: String, val fibre: Fibre,
    val sourceStrip: Int, val seedIndex: Int, val laminationIndex: Int, val sliceIndex: Int?,
    val role: StripRole, val woodRole: Int, val transform: Affine2, val panelName: String)
  fun layoutOf(run: RecipeRun, finished: Dimensions): BoardLayout
  fun cutListOf(recipe: Recipe, profile: ShopProfile): List<CutPart>
  ```
  `layoutOf` reads the board assembly. For `END_GRAIN_FACE` it uses each part's shape as is
  (fibre `Z`). For `EDGE_GRAIN_TOP` it uses the parts whose shape touches the top `y = T`, as
  `[0, L] × [y-range]` rectangles (fibre `X`). Vertices are snapped to nanometres with one shared
  rounding function, and pieces under 1 µm² are dropped. `cutListOf` maps each `MilledPart` through
  phase 1's stock-orientation rule, with a bevelled part's blank as the part.

- [x] **Step 1: Port the tests.** `LayoutBuilderTest`'s A, B and C assertions now go through
  `layoutOf`: tiling, checker rotations (as `transform.mirrored == false` and a 180° rotation),
  brick shifts, `seedIndex` values and the fibre. `CutListTest`'s exact A, B and C parts and board
  feet go through `cutListOf`, along with `thinStripsAreRippedFromThickStock`, `tooThickBothWays`
  and `wideEdgeGrainStripIsTwoLaminations`.
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests` and expect PASS.
- [x] **Step 3: Commit** on bookmark `recipe-readers`.

### Task 5: Stages from steps, and polygon diagrams

**Status:** done. The recipe `planStages` sits beside phase 1's in `StagePlanner.kt`; both feed
the templates in `StepStages.kt` (step stages) and `BoardStages.kt` (buy, prepare, edges,
finish), so each sentence exists once. `RecipeStages.kt` walks the steps; a split edge-grain
board's joining `Glue` joins the flatten stage, which writes the gluing and levelling steps. The
arrangement diagram runs the engine up to the slice glue-up and lays it out with `layoutOf`.
Rules without phase 1 wording (and `RipAssembly`) write nothing yet. `DiagramCanvas` draws
polygons.

**Files:**
- Create: `core/.../core/guide/StepStages.kt` (one stage template per step kind and `ArrangeRule`)
- Modify: `guide/Diagram.kt` (`DiagramElement.Polygon`), `StageDiagramSvgBuilder.kt`,
  `StageDiagrams.kt`, `StagePlanner.kt`, `BoardStages.kt`
- Test: `guide/StagePlannerTest.kt` (unchanged expectations), `StageDiagramSvgBuilderTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class Polygon(val points: List<Pair<Double, Double>>, val fill: Rgb?, val label: String?,
    val hatched: Boolean = false) : DiagramElement           // inches, like Box
  fun planStages(design: BoardDesign, recipe: Recipe, parts: List<CutPart>, lumber: Lumber,
    woods: Woods, profile: ShopProfile, formatter: UnitFormatter): List<Stage>
  ```
- **Stage mapping:**
  - All `Mill` steps → `BUY_AND_MILL`. `PREPARE` as now.
  - Consecutive panel `Glue`s → `GLUE_PANELS`. `FlattenLongGrain` → `FLATTEN_PANELS`.
    `Crosscut` → `CROSSCUT`. A `Glue` of slices → `ARRANGE_AND_GLUE`, with wording chosen by
    `ArrangeRule`. `FlattenEndGrain` → `FLATTEN_BOARD`. `Trim` → `TRIM`. Then `EDGE_DETAILS` and
    `FINISH` as now.
  - A recipe with two generations repeats stage kinds, numbered in order. New kinds for later
    tasks: `RIP_BEVELS`, `RIP_ASSEMBLY`.
  - The text for the phase 1 rules is moved verbatim from `BoardStages.kt`.

- [x] **Step 1: Repoint `StagePlannerTest`** to build A, B and C through `builderFor` and
  `planStages(recipe, ...)`. Its expected stage lists and step strings stay the same. Add
  `polygonRendersAsSvgPath` to the SVG builder test.
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests` and expect PASS.
- [x] **Step 3: Commit** on bookmark `recipe-stages`.

### Task 6: Compiler on the recipe; delete the old model

**Status:** done. `DesignCompiler` builds through `builderFor`, runs the recipe once and passes
the `RecipeRun` to `layoutOf`, `audit` and `planStages`, which places the run's slices for the
arrangement diagram rather than running the engine again. `Fabrication`, `FabricationCompiler`,
`PatternFit`, `LayoutBuilder`, the old cut list and the phase 1 planner are deleted; `Flattening`
moved to `core.shop`, so `core.recipe` no longer depends on `core.fabrication`. The packets of A,
B and C and seven guide variations, and the layouts of A, B and C, were captured before the switch
under `commonTest/resources/` and are asserted equal (read on the JVM and on Node).
`layoutOf` lists pieces along the length, then across, as phase 1 did. `STRIP_TOO_THIN` measures
each face part's `Polygon.minWidth`; the app mirrors textures itself (`TextureCache`).

**Files:**
- Modify: `compile/DesignCompiler.kt`, `audit/WoodAuditor.kt`, `packet/ShopPacketExporter.kt`,
  `packet/BoardDrawing.kt`, `texture/GrainTexture.kt` (remove `TextureSpec.mirrored`)
- Delete: `fabrication/Fabrication.kt`, `FabricationCompiler.kt`, `PatternFit.kt` (fitting moved
  in Task 3), `layout/LayoutBuilder.kt`, the old `cutList(fabrication, …)`, the per-pattern
  branches in `StagePlanner.kt`, `BoardStages.kt` and `StageDiagrams.kt`, and their old tests
  (`FabricationCompilerTest`, `LayoutBuilderTest`, `PatternFitTest`), now ported.
- Test: `DesignCompilerTest`, `WoodAuditorTest`, `ShopPacketExporterTest`, `GrainTextureTest`

**Interfaces:**
- Produces:
  ```kotlin
  data class CompiledDesign(val design: BoardDesign, val build: BuildResult, val run: RecipeRun,
    val layout: BoardLayout, val cutList: List<CutPart>, val lumber: Lumber,
    val stages: List<Stage>, val issues: List<Issue>)
  fun audit(mode: GrainMode, finished: Dimensions, run: RecipeRun, woods: Woods,
    formatter: UnitFormatter): List<Issue>
  ```
  `STRIP_TOO_THIN` checks every part's narrowest width across the board face against 1/8".
  Triangle tips don't count, so it measures the width of each strip's profile rather than local
  tips. Its `stripIndices` are source strip ids. `CompileError` gains `RecipeFailed(error:
  RecipeError)`, an internal error. Tests assert it never happens for valid designs.

- [x] **Step 1: Update the tests:**
  - `DesignCompilerTest` asserts the same results for A, B and C via `build.actual`,
    `build.notes`, `cutList`, `lumber` and `stages`;
  - `ShopPacketExporterTest` renders the same HTML for A, B and C as before (assert equality with
    a string captured before the change, saved under `commonTest/resources/packets/`);
  - `GrainTextureTest` drops the mirrored case (mirroring is now the transform).
- [x] **Step 2: Run,** expect FAIL; **switch the compiler, delete the old files,** run
  `./gradlew :core:allTests koverVerify` and expect PASS with coverage at least 85%.
- [x] **Step 3: Verify the deletion:** `grep -rn "Fabrication\b\|FitRow\|FitStrip\|buildLayout"
  core/src` prints nothing.
- [x] **Step 4: Commit** on bookmark `recipe-compiler`.

### Task 7: App on the recipe

**Status:** done. `prepareBoard` (now in `ui/preview/PreparedBoard.kt`) reads each piece's
`transform`: an axis-aligned one is drawn from its frame as before, `transposed` when the strip's
x runs across the board and `mirrored` when it runs backwards (only the strip's x is flipped, as
phase 1 drew a turned row), so no golden changed; any other gets a `StripPlacement` and is drawn
under its matrix. `TextureCache` is keyed by `TextureKey` and size and re-renders when the spec
changes. `Piece.sourceStripIndex`, `flipped` and `shiftY` are removed; the arrangement diagram's
hatching uses `halfTurns(pieces)`. The editor files already read `compiled.build` (Task 6).

**Files:**
- Modify: `app/.../ui/preview/BoardDrawing.kt`, `BoardPreview.kt`, `TextureCache.kt`,
  `FlatBoardDrawing.kt`, and `ui/editor/IssuesTab.kt`, `LumberTab.kt`, `ResultsPane.kt`,
  `EditorScreen.kt`, `DesignPane.kt` (`compiled.fit` → `compiled.build`)
- Test: `ui/preview/BoardDrawingTest.kt`, `PreviewTransformTest.kt`, `ui/editor/LumberTabTest.kt`

**Interfaces:**
- Consumes: `Piece.transform`, `Piece.seedIndex`, `Piece.role`.
- **Drawing rule:** when `transform.axisAligned`, draw exactly as phase 1 does (frame rect, with
  mirroring as a horizontal or vertical image flip), so phase 1 pixels don't change. Otherwise,
  draw the strip's texture under `withTransform { transform(matrix of piece.transform) }`, clipped
  to the piece polygon. The texture cache key becomes `(speciesId, seedIndex, laminationIndex,
  fibre, finish, bucketed pixels per inch)`.
- The tooltip says "mortar" when `role == MORTAR`, and "strip N" otherwise.

- [x] **Step 1: Update `BoardDrawingTest`** for the new fields, and add
  `rotatedPieceUsesTransformPath` (a synthetic piece rotated 30° takes the matrix path; an
  axis-aligned one doesn't).
- [x] **Step 2: Run** `./gradlew :app:desktopTest`, expect FAIL; **implement;** run
  `./gradlew :app:desktopTest verifyRoborazziDesktop` and expect PASS with **no golden changes**.
- [x] **Step 3: Run** `./scripts/ci.sh` and expect exit 0.
- [x] **Step 4: Commit** on bookmark `recipe-app`. Milestone 1 is done.

## Milestone 2: shared additions

### Task 8: Shop limits: blade tilt, cut depth, minimum panel length

**Status:** Built as written: the three shop limits in `core.shop.ShopProfile` (shop profile file
schema 2) and `core.patterns.ShopLimits.kt`, on bookmark `shop-limits`.

**Files:**
- Modify: `shop/ShopProfile.kt` (fields, schema version +1), `ShopProfileJson` / store reader,
  `fabrication/CompileError.kt`, the three phase 1 builders, `recipe/Recipe.kt` (an `Angle`
  helper if used), `app/.../ui/shop/ShopScreen.kt`
- Test: `shop/ShopProfileTest.kt`, `patterns/*BuilderTest.kt`, `compile/DesignCompilerTest.kt`,
  `app/.../ui/shop/ShopScreenTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  // ShopProfile additions
  val maxBladeTiltDegrees: Double = 45.0,
  val maxCutDepth: Length = Length.inches(3),
  val minPanelLength: Length = Length.inches(12),
  // CompileError additions
  data class BladeTiltTooSteep(val step: String, val needed: Double, val max: Double) : CompileError
  data class CutTooDeep(val step: String, val depth: Length, val max: Length) : CompileError
  ```
  Builders check every `Crosscut.depth`, `RipAssembly.depth` and bevel against the profile, and
  raise every panel and `MilledPart` length to at least `minPanelLength`. Shop screen tags:
  `shop-max-tilt`, `shop-max-cut-depth`, `shop-min-panel-length`.

- [x] **Step 1: Write the failing tests:**
  - `oldProfileReadsWithDefaults` (a version-1 profile JSON gets 45°, 3" and 12");
  - examples A, B and C are unchanged (their depths are at most 1-9/16 and lengths at least 18);
  - `checkerCellOverCutDepthFails` (a 3-1/2" cell → `CutTooDeep` naming the crosscut);
  - `shortPanelIsLengthenedToMinimum` (a 3-row stripes board's panel 1 becomes 12");
  - Review Focus 3: `DesignCompilerTest.shopChangeMakesDesignUnbuildable` (a 2-1/2" checker cell
    compiles at 3", fails with `CutTooDeep` at 2", and compiles again at 3");
  - `ShopScreenTest.editsNewFields`.
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests :app:desktopTest`
  and expect PASS.
- [x] **Step 3: Commit** on bookmark `shop-limits`.

### Task 9: Design schema 2, pattern conversions, precise measurements

**Status:** Built as written: designs are written as schema 2 and schema 1 is still read;
`PatternKind` and the conversions are in `core.design`, and `formatPrecise` is in `UnitFormatter`.
Bookmark `schema-2`.

**Files:**
- Modify: `design/DesignJson.kt` (`SCHEMA_VERSION = 2`; reads 1 and 2), `units/UnitFormatter.kt`;
  in the app, delete `ui/library/PatternKind.kt` and the app's `defaultPattern` in
  `ui/library/NewDesignDefaults.kt`, and point their users at the core versions
- Create: `design/PatternConversions.kt`
- Test: `design/DesignJsonTest.kt`, `design/PatternConversionsTest.kt`, `units/UnitFormatterTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  enum class PatternKind { STRIPES, CHECKERBOARD, BRICK, BASKETWEAVE, PIXEL_GRID, CHAOTIC,
    CHEVRON, TUMBLING_CUBES }                                 // moves from app ui.library to core.design
  val PatternSpec.kind: PatternKind
  fun PatternSpec.woodIds(): List<String>                     // in role order, as PatternConversions uses
  fun convertPattern(from: PatternSpec, to: PatternKind): PatternSpec
  fun defaultPattern(kind: PatternKind, woods: List<String>): PatternSpec   // replaces the app's defaultPattern
  fun PatternKind.endGrainOnly: Boolean
  fun UnitFormatter.formatPrecise(length: Length): String
  ```
  `convertPattern` fills the target's roles from `from.woodIds()` in order, repeating the list
  when it's shorter, and keeps size parameters where the target has the same one (cell, row
  height). The new kinds are added to the enum here, and their `PatternSpec` classes arrive with
  their tasks, so until then `convertPattern` to them is not reachable from the UI. Each pattern
  task extends `convertPattern`, `defaultPattern` and the conversion test.

- [x] **Step 1: Write the failing tests:**
  - `savesSchemaTwo`, `readsSchemaOne`, `refusesSchemaThree`;
  - `formatPrecise` gives `55/64" (0.866")` for 21,997,045 nm and `22.0 mm` in metric;
  - `PatternConversionsTest.everyKindConvertsToEveryKind` (Review Focus 2) over the kinds that
    exist so far: the result's `woodIds()` are all from the source, and it compiles for a
    16 × 12 × 1-1/2 board;
  - `checkerToStripesKeepsBothWoods`.
- [x] **Step 2: Run,** expect FAIL; **implement;** run and expect PASS.
- [x] **Step 3: Commit** on bookmark `schema-2`.

### Task 10: Pattern picker

**Status:** Built as written: `PatternCard`, `PatternPickerDialog` and `PatternThumbnails` in
`ui/editor/`, on bookmark `pattern-picker`.

**Files:**
- Create: `app/.../ui/editor/PatternCard.kt`, `PatternPickerDialog.kt`, `PatternThumbnails.kt`
- Modify: `ui/editor/DesignPane.kt` (remove the `PatternPicker` chips), `EditorViewModel.kt`
  (`choosePattern(kind)`)
- Test: `ui/editor/PatternPickerTest.kt`; goldens

**Interfaces:**
- Consumes: `convertPattern`, `PatternKind.endGrainOnly`, `DesignCompiler.compile`,
  `AppGraph.compute`, `drawFlatBoard`.
- Produces:
  - `EditorViewModel.choosePattern(kind: PatternKind)`: one undo step; switches to end grain
    when needed.
  - `PatternThumbnails(graph): suspend fun thumbnails(design): Map<PatternKind, BoardLayout?>`,
    compiled on `graph.compute` and cached by `(design.id, design.revision)`.
  - **Tags:** `pattern-card`, `pattern-change`, `pattern-dialog`, `pattern-option-<kind>`,
    `pattern-choose`, `pattern-cancel`.
  - **Copy:** each card's description from the design (stripes "Parallel strips along the
    board", checkerboard "Alternating squares", brick "Offset bricks with mortar lines").
    Disabled reason: "End grain only: an edge-grain <name> needs end-to-end glue joints, which
    fail".

- [x] **Step 1: Write the failing tests:**
  - `cardShowsCurrentPattern`;
  - `dialogListsKindsGroupedByGrain`;
  - `endGrainKindsDisabledInEdgeGrainWithReason`;
  - `choosingEndGrainKindInEdgeGrainAsksToSwitch`;
  - `woodsCarryOverAndOneUndoStep`;
  - `thumbnailsAppearWhenCompiled` (with `FakePlatform`'s unconfined compute).
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :app:desktopTest` and expect
  PASS.
- [x] **Step 3: Re-record the goldens:**
  1. `./gradlew recordRoborazziDesktop`.
  2. Look at every changed PNG. Only the design pane may differ.
  3. `./gradlew verifyRoborazziDesktop` passes.
  4. Add goldens for the picker dialog, light and dark, and say so in the PR.
- [x] **Step 4: Commit** on bookmark `pattern-picker`.

### Task 11: Wood suggestion engine

**Status:** Built as written, in `core.palette`, on bookmark `palette`.

**Files:**
- Create: `core/.../core/palette/Lab.kt`, `TouchWeights.kt`, `Scoring.kt`, `SuggestWoods.kt`
- Test: `core/.../core/palette/LabTest.kt`, `TouchWeightsTest.kt`, `SuggestWoodsTest.kt`

**Interfaces:**
- Consumes: `WoodSpecies` oiled base `Rgb`, ratings, Janka, `bleedsColor`; `BoardLayout`;
  `BuildResult.roles`; `Piece` → `SourceStrip.woodRole` (keep `woodRole` on `Piece` too).
- Produces:
  ```kotlin
  data class Lab(val l: Double, val a: Double, val b: Double) { val chroma: Double; val hueDegrees: Double }
  fun Rgb.toLab(): Lab                                        // sRGB D65
  /** Shared boundary length between pieces of each role pair, normalised to sum 1. */
  fun touchWeights(layout: BoardLayout): Map<Pair<Int, Int>, Double>
  data class SuggestRequest(val roles: List<WoodRole>, val weights: Map<Pair<Int, Int>, Double>,
    val mode: GrainMode, val woods: Woods, val pins: Map<Int, String>, val includeCaution: Boolean,
    val page: Int)
  data class Suggestion(val woods: List<String>, val clarity: Double, val harmony: Double,
    val score: Double, val lowContrast: Boolean, val reason: String, val agingNote: String?)
  fun suggestWoods(request: SuggestRequest): List<Suggestion>  // up to 4 per page
  ```
- **Scoring:**
  - Significant pairs have weight at least 0.05. `clarity` is the minimum `ΔL*` over them (not capped; the score caps it at 40).
  - A candidate is rejected if `clarity < 20`. If no candidates pass, return the best by clarity
    with `lowContrast = true` (Review Focus 4).
  - `harmony` starts at 1. "Saturated" means `C* ≥ 45` or a hue outside 30° to 95° (at `C* ≥ 25`
    nearly every catalog wood counted as saturated). Two or more saturated woods whose hues span
    more than 30° cost −0.6. A mix of warm (`h < 50°`) and cool neutrals costs −0.1; neutrals with
    `C* < 5` are in neither group.
  - `score = 0.6·min(1, clarity/40) + 0.4·harmony`.
  - Cubes (`LIGHTEST`, `MIDDLE`, `DARKEST`) need `L*` decreasing by at least 10 per step, or the
    candidate is rejected.
  - `ACCENT` roles may be saturated without cost. A saturated wood in a `MAIN` role counts toward
    the two-saturated rule.
- **Hard rules:**
  - no `NOT_SUITABLE` for the mode;
  - `CAUTION` only when `includeCaution`;
  - Janka spread at most 1100;
  - no `bleedsColor` wood touching a wood more than 25 `L*` lighter;
  - no wood in two roles unless they don't touch;
  - identical `Lab` values never touch (Review Focus 5).
- **Search:**
  - At most three roles: exhaustive. More: greedy by descending role weight, with the top four
    first-role choices as seeds.
  - Order by score, then by the joined wood ids.
  - Each returned suggestion differs from every earlier one on the page sequence in at least
    `ceil(roles/2)` roles.
  - `page` skips `4·page` results.
- `reason` follows the scores, for example "Strong light–dark contrast; neutral woods with a
  padauk accent". `agingNote` comes from catalog notes that mention darkening or fading.

- [x] **Step 1: Write the failing tests:**
  - `LabTest`: the white, black and mid-grey values, and `#8B5A2B` against a reference to within
    0.5; `extremesAreFinite`.
  - `TouchWeightsTest`: a checkerboard's single pair has weight 1; a brick layout has a
    brick–mortar pair; a painted grid counts only real adjacencies.
  - `SuggestWoodsTest`:
    - `neverNotSuitable`, `cautionOnlyWhenAllowed`, `jankaSpreadRespected`,
      `bleedNotBesideLight`, `pinsRespected`, `cubesOrderedLightToDark`;
    - `farApartSaturatedRankedBelowNeutralPlusAccent` (purpleheart and yellowheart below walnut,
      maple and padauk on stripes);
    - `fourDistinctSuggestions`, `pagesDoNotRepeat`;
    - `impossiblePinsReturnBestEffort`, `identicalColoursNeverTouch`;
    - `rankingPinnedForCatalog` (the top four for example A's roles, recorded once and reviewed
      by eye);
    - `threeRolesUnder200ms` (JVM only).
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests` and expect PASS.
- [x] **Step 3: Commit** on bookmark `palette`.

### Task 12: Suggest woods dialog

**Status:** Built as written: `SuggestWoodsDialog.kt` and `WoodSuggester.kt` in `ui/editor/`, on
bookmark `suggest-woods`.

**Files:**
- Create: `app/.../ui/editor/SuggestWoodsDialog.kt`
- Modify: `ui/editor/PatternParams.kt` (a button under each pattern's woods), `EditorViewModel.kt`
  (`applyWoods(woods: List<String>)`, one undo step, through `PatternSpec` role order)
- Test: `ui/editor/SuggestWoodsDialogTest.kt`; goldens for the dialog

**Interfaces:**
- Consumes: `suggestWoods`, `touchWeights(state.compile.layout)`, `BuildResult.roles`, the flat
  board drawing for previews (compile each suggestion on `graph.compute`).
- **Tags:** `suggest-woods`, `suggest-dialog`, `suggest-pin-<role>`, `suggest-caution`,
  `suggest-card-<i>`, `suggest-more`, `suggest-apply`.
- **Dialog states:** "Low contrast" chip on low-contrast suggestions; a spinner until the
  previews are ready.

- [x] **Step 1: Write the failing tests:** `opensWithCurrentWoods`, `pinKeepsWood`,
  `moreShowsNextPage`, `applyIsOneUndoStep`, `cautionSwitchChangesResults`,
  `lowContrastChipShown`.
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :app:desktopTest` and expect
  PASS. Record the dialog goldens (light and dark), look at them, and verify.
- [x] **Step 3: Commit** on bookmark `suggest-woods`. Milestone 2 is done.

## Milestones 3–7: one pattern each

Each pattern's core task adds its `PatternSpec` class (`@SerialName` as given), its validation
bounds, its builder, its `convertPattern` and `defaultPattern` cases (each default chosen to look
good on a 16 × 12 board), its roles, and its worked example in `Examples.kt`. Each app task adds
its parameters panel, its picker card (description from the design), its editor goldens (Raw and
Oiled, light and dark), and the Build-tab golden for its new stage diagrams.

### Task 13: Basketweave (core)

**Files:**
- Create: `core/.../core/patterns/BasketweaveBuilder.kt`
- Modify: `design/PatternSpec.kt`, `fabrication/PatternFitValidation.kt` (or the builders'
  validation), `guide/StepStages.kt` (`STICKS_ALTERNATE_TURNED`, `ROWS_SHIFTED_BY_CELL`, the
  `RIP_ASSEMBLY` stage, the stick-turn diagram), `audit/WoodAuditor.kt`
- Test: `core/.../core/patterns/BasketweaveBuilderTest.kt`, `Examples.kt`

**Status:** done. `BasketweaveBuilder` writes the two generations: panel 1 split for the planer
only (it is ripped, never crosscut), `RipAssembly` into sticks a cell square, panel 2 glued with
every other stick turned a quarter and split for the crosscut (2A, 2B), never flattened, then
rows shifted by a cell. The guide gains the rip stage and the panel 2 stage with the stick-turn
diagram (`guide/PieceStages.kt`); a panel glue-up counts as a join only when every piece it places
was flattened. The cure Info's title ends with a period like every other issue title. Until Task
14 the editor shows only Suggest woods for basketweave, and the picker goldens show its card.

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable @SerialName("basketweave")
  data class Basketweave(val cellStrips: List<String>, val targetCell: Length) : PatternSpec
  ```
  `IssueCode.TWO_GENERATION_CURE` (Info: "Let the first glue-up cure fully before ripping it").
  Roles: one `MAIN` per distinct species in `cellStrips`, with the middle strip `CONTRAST` when
  there are three.

- [x] **Step 1: Write the failing tests** for **example F**: `N`, `c`, `w`, `m`, the two 8"
  sub-panels and their strip widths, `H1`, the `RipAssembly` into 10 sticks 1-1/2 wide (depth
  1-1/2), panel 2 with alternate 90° turns and no flatten step, 10 slices, rows shifted 1-1/2, the
  cut parts, the board feet (4.8, 2.2, 7.0), the stage kinds in order, and the cure Info. Also:
  - `layoutTiles`, and `turnedCellsShowTurnedTransform` (a quarter turn on alternating cells);
  - the bounds (cell 3/4–3, 2–5 strips, each at least 1/8);
  - `cellOverCutDepthFails` (cell 3 with `maxCutDepth` 2-1/2).
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests` and expect PASS.
- [x] **Step 3: Commit** on bookmark `basketweave`.

### Task 14: Basketweave (app)

**Files:** `ui/editor/PatternParams.kt` (`BasketweaveParams`: cell strip list with species
dropdowns, 2–5, and the target cell field), the picker card, goldens.
**Tags:** `bw-strip-<i>`, `bw-add-strip`, `bw-remove-<i>`, `bw-cell`.

**Status:** done. `BasketweaveParams` in `PatternParams.kt` lists the cell's strips as species
dropdowns (`bw-strip-<i>`) with Remove buttons (`bw-remove-<i>`), then `bw-add-strip` (a copy of
the strip before the last, so the alternation continues), Suggest woods and the cell size
(`bw-cell`). The buttons hold the count to core's `BASKETWEAVE_STRIPS` (2 to 5, now public). The
picker card and new-design chip came with Task 13. `BasketweaveParamsTest` has
`editingCellUpdatesPreviewAndLumber`, `stripCountLimited2to5` and a strip's wood changing only that
strip; the goldens `editor_f_light` and `editor_f_dark` are new, in `PatternParamsScreenshotTest`
(`EditorScreenshotTest` was at detekt's function limit, so both share `editorShot`).

- [x] **Step 1: Write the failing tests:** `editingCellUpdatesPreviewAndLumber`,
  `stripCountLimited2to5`.
- [x] **Step 2: Implement;** run `./gradlew :app:desktopTest`; record the new goldens only,
  look at them, verify, and expect PASS.
- [x] **Step 3: Commit** on bookmark `basketweave-ui`.

### Task 15: Pixel grid (core)

**Files:**
- Create: `core/.../core/patterns/PixelGridBuilder.kt`
- Modify: `design/PatternSpec.kt`, `guide/StepStages.kt` (`PAINTED_ROWS`, the panel-to-rows
  list), `audit/WoodAuditor.kt`
- Test: `core/.../core/patterns/PixelGridBuilderTest.kt`, `Examples.kt`

**Status:** done. `PixelGridBuilder` merges each row's same-species cells, shares a panel between
identical and reversed rows (turned 180°), splits every panel at the same cell boundaries (example
G's MM strip becomes two) and lays the rows with `PAINTED_ROWS`. The recipe names the panels 1, 2,
3 (so the guide's "Panel 2" and sub-panels 2A, 2B; the plan's P1, P2 are these), which lets the
painted checker equal example A's recipe exactly: a grid that is one panel takes the phase 1 rule
(`ALTERNATE_ROTATED` or `SAME_WAY`). The guide's glue stage describes each panel's sub-panels and
the arrange stage lists each panel's rows (`guide/PanelRows.kt`). Converting to a pixel grid gives
the default 12 × 16 diamond (a pixel grid has no cell size to carry). Until Task 17 the editor
shows only Suggest woods for it, and the picker goldens show its card.

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable @SerialName("pixelGrid")
  data class PixelGrid(val columns: Int, val rows: Int, val palette: List<String>,
    val cells: List<Int>) : PatternSpec                       // row-major palette indices
  ```
  - Rows across the width, painted top row = board row 0.
  - Merge adjacent same-species cells within a row.
  - A row's key is its merged strip list. A reversed row maps to the same panel, rotated 180°.
  - Panels are named `P1`, `P2`, … in order of first use. A sub-panel split may fall at any cell
    boundary, including inside a merged strip, which then becomes two strips.
  - The panel-to-rows text is "Panel 2: rows 2, 3, 7, 8" (1-based).
  - `IssueCode.MANY_PANELS` (Info) when there are more than 10 distinct panels.
  - Roles: one `MAIN` per palette entry.

- [x] **Step 1: Write the failing tests:**
  - **example G**: the panels, slice counts, rotations, minimum length 12, the splits including
    the split merged strip, the cut parts and the board feet (4.1, 3.4, 0.7, 8.2);
  - `paintedCheckerEqualsExampleA` (the recipe equals A's: same `Mill` parts, splits, slices and
    rows);
  - `manyPanelsInfo` (12 distinct rows);
  - the bounds (cell at least 1/4, `M` and `N` up to 144, palette 1–8, `cells.size == M·N`, every
    index in range);
  - `largestGridUnderGuardAndFast` (96 × 144 with random paint, seeded, compiles in under 2 s on
    the JVM).
- [x] **Step 2: Run,** expect FAIL; **implement;** run and expect PASS.
- [x] **Step 3: Commit** on bookmark `pixel-grid`.

### Task 16: Pixel grid editing model

**Files:**
- Create: `core/.../core/design/PixelGridEditing.kt`, `app/.../ui/editor/PaintState.kt`
- Modify: `ui/editor/EditorViewModel.kt` (`beginStroke()`, `paintCells(cells)`, `fill(at)`,
  `pick(at)`, `endStroke()`, `resizeGrid(columns, rows)`, `removePaletteEntry(index, replacement)`)
- Test: `core/.../core/design/PixelGridEditingTest.kt`, `app/.../ui/editor/PaintingModelTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class Cell(val column: Int, val row: Int)
  fun PixelGrid.paint(cells: Collection<Cell>, index: Int): PixelGrid
  fun PixelGrid.flood(at: Cell, index: Int): PixelGrid        // 4-connected
  fun mirrorCells(cell: Cell, columns: Int, rows: Int, leftRight: Boolean, topBottom: Boolean): Set<Cell>
  fun PixelGrid.resized(columns: Int, rows: Int): PixelGrid   // keeps top-left; new cells index 0
  fun PixelGrid.paintedCellsLostBy(columns: Int, rows: Int): Int
  fun PixelGrid.withoutPaletteEntry(index: Int, replacement: Int): PixelGrid
  fun PixelGrid.panelCount(): Int                             // the live count for the status line
  enum class PaintTool { BRUSH, FILL, PICK }
  data class PaintState(val tool: PaintTool, val current: Int, val mirrorLeftRight: Boolean,
    val mirrorTopBottom: Boolean, val painting: Boolean)
  ```
  A stroke is one undo step: `beginStroke` takes a new coalesce key `"paint-<n>"`, and every
  `paintCells` call until `endStroke` uses it. The compile debounce means a stroke compiles once
  after it ends.

- [x] **Step 1: Write the failing tests:** paint, flood (not across other species), each mirror
  combination, resize keeping paint and counting lost cells, palette removal with replacement,
  `panelCount` matching the builder for example G, and in the view model `strokeIsOneUndoStep`
  and `fillIsOneUndoStep`.
- [x] **Step 2: Run,** expect FAIL; **implement;** run `./gradlew :core:allTests :app:desktopTest`
  and expect PASS.
- [x] **Step 3: Commit** on bookmark `pixel-editing`.

**Status:** done. The operations are in `core.design.PixelGridEditing.kt`; `panelCount` shares
`panelPlan()` with the builder. The view model's painting API is extensions in `ui/editor/`:
`Painting.kt` (strokes, fill, pick), `PaintControls.kt` (tool, palette entry, mirrors) and
`GridStructure.kt` (resize, palette removal); the state lives in the view model, `PaintState` in
`PaintState.kt`. Resizing and palette removal do not ask: Task 17's screen uses `paintedCellsLost`.

### Task 17: Paint canvas and pixel grid parameters

**Files:**
- Create: `app/.../ui/editor/PaintCanvas.kt`, `PaintToolbar.kt`
- Modify: `ui/editor/EditorScreen.kt` (the `Preview | Paint` segmented button when the pattern is
  a pixel grid), `PatternParams.kt` (`PixelGridParams`: columns, rows, palette chips with add and
  remove, Edit picture), `app/.../Shortcuts.kt` (B, F, I and 1–8 while painting)
- Test: `ui/editor/PaintingTest.kt`; goldens

**Interfaces:**
- **Tags:** `centre-preview`, `centre-paint`, `paint-canvas`, `paint-brush`, `paint-fill`,
  `paint-pick`, `paint-mirror-lr`, `paint-mirror-tb`, `palette-<i>`, `palette-add`,
  `palette-remove-<i>`, `grid-columns`, `grid-rows`, `paint-status`.
- **Status text:** "24 × 32 cells · 1/2" · 9 panels".
- The canvas reuses the preview's zoom and pan (`PreviewView`), and draws flat cells with grid
  lines from theme colours passed in, like `BoardPreviewColors`.
- **Confirmations:** removing painted cells by resizing asks "Remove N painted cells?". Removing
  a palette species that cells use asks which species replaces it.

- [x] **Step 1: Write the failing tests:**
  - `brushPaintsDraggedCells`, `fillFloods`, `pickSetsCurrent`;
  - `mirrorPaintsBoth`;
  - `numberKeysChooseSpecies`, `toolKeys`;
  - `resizeAsksWhenLosingPaint`, `removingUsedSpeciesAsksForReplacement`;
  - `statusShowsPanelCount`;
  - Review Focus 1: `longDragIsOneUndoStepAndOneCompile` (a drag across 96 × 144 → one undo step
    and exactly one compile after release, counted with a fake compile counter).
- [x] **Step 2: Implement;** run `./gradlew :app:desktopTest`; record the paint-mode and
  pixel-grid editor goldens, look at them, verify, and expect PASS.
- [x] **Step 3: Commit** on bookmark `paint-canvas`.

**Status:** done. The canvas lays the grid as the preview lays the board (rows along the length,
left to right; core's layout puts row `r` at x and column `c` at y), so the canvas matches the
preview and the mirror toggles mean the screen (left-right reflects rows). The pixel grid's fields
are in their own `PixelGridParams.kt` (detekt's function count), reached from `PatternParams`
through a slot; `PaintPane` (toolbar, canvas, status band) is in `PaintCanvas.kt` and the pointer
handling in `PaintGestures.kt`. `PreviewView` moved to `ui/preview/PreviewView.kt` to be shared, and the centre pane to
`EditorCentre.kt` (detekt's method length for `EditorScreen`). The tests are `PaintingTest` (the
listed ones), `PaintModeTest`, `PaintCompileModelTest` and helpers in `PaintCanvasHost.kt`.
The painting keys are plain-key `AppAction`s registered only while the paint pane has focus, so a
number typed into a field stays the field's. Columns and rows apply on Enter or leaving the field.
Beyond the steps: the view model takes its compiler as a parameter (the tests' counter), a stroke
never compiles until it ends and one that changed nothing never compiles, `current` is kept in
the palette on every change, `addPaletteEntry` adds a wood, `GRID_SIZE` and `PALETTE_SIZE` are
public, and the painting test helpers are shared in `testutil/Painting.kt`. Goldens:
`editor_g_light`, `editor_g_dark`, `editor_g_paint_light`, `editor_g_paint_dark`.

### Task 18: Chaotic (core)

**Files:**
- Create: `core/.../core/patterns/SplitMix64.kt`, `ChaoticBuilder.kt`
- Modify: `design/PatternSpec.kt`, `guide/StepStages.kt` (`RANDOM_FLIPS_AND_SHIFTS`),
  `audit/WoodAuditor.kt`
- Test: `core/.../core/patterns/SplitMix64Test.kt`, `ChaoticBuilderTest.kt`, `Examples.kt`

**Status:** done. `SplitMix64` and `streamSeed` follow the algorithm below exactly; seed 0's first
two values (`e220a8397b1dcdaf`, `6e789e6aa1b965f4`) match the published sequence, and more values
are pinned from an independent arbitrary-precision computation, on the JVM and on Wasm.
`ChaoticBuilder` writes the panel through the end-grain writer (centred, raised to
`minPanelLength`, ending with the shop-limit check). Example H draws 13 strips (the last, 9/16,
takes the 3/16 left for a fourteenth) and its rows are recorded in `Examples.kt`; rows 2, 5, 6
and 7 leave a strip under 1/4" at a side, so it carries the `EDGE_SLIVER` Info. Validation adds
`SpeciesCount` and `WidthRangeEmpty` (no whole sixteenth between min and max) in
`ChaoticValidation.kt`; the sliver audit is `audit/EdgeSliverAuditor.kt`, and the row reading and
wording live in `guide/PanelRows.kt`. The default chaotic pattern uses seed 168, which on a 16 × 12
board in three woods has no edge sliver. Until Task 19 the editor shows only Suggest woods for it,
and the picker goldens show its card.

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable @SerialName("chaotic")
  data class Chaotic(val species: List<String>, val minWidth: Length, val maxWidth: Length,
    val maxShift: Length, val rowHeight: Length, val seed: Long) : PatternSpec
  class SplitMix64(seed: Long) { fun nextLong(): Long; fun nextDouble(): Double; fun nextInt(lo: Int, hi: Int): Int }
  fun streamSeed(seed: Long, name: String, index: Int): Long
  ```
- **Algorithm (part of the file format, never changed):**
  - `nextLong`: `state += 0x9E3779B97F4A7C15`, then `z = state`,
    `z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9`, `z = (z xor (z ushr 27)) * 0x94D049BB133111EB`,
    and return `z xor (z ushr 31)`.
  - `nextDouble = (nextLong() ushr 11) * 2⁻⁵³`. `nextInt(lo, hi)` (inclusive) is
    `lo + floor(nextDouble()·(hi − lo + 1))`.
  - `streamSeed`: FNV-1a 64 over the name's UTF-16 units, XOR the seed, XOR
    `index·0x9E3779B97F4A7C15`, then one `nextLong` of a fresh `SplitMix64` on that value.
  - Strip `i` uses stream `("strip", i)`: first the width in sixteenths
    `nextInt(min16, max16)`, then the species, `nextInt(0, n − 2)`, skipping the previous strip's
    species (for strip 0, `nextInt(0, n − 1)`; a draw `k` at or past the previous species' index
    takes `k + 1`). `min16` is `minWidth` in sixteenths rounded up and `max16` is `maxWidth` rounded
    down. Strips are added until they cover `W1`. The last strip is cut to the remainder, and merged
    into its left neighbour if that leaves it under `minWidth`.
  - Row `j` uses stream `("row", j)`: first the flip, `nextDouble() < 0.5`, then the shift
    `nextInt(−max16, max16)` sixteenths, where this `max16` is `maxShift` in sixteenths rounded
    down.
- `IssueCode.EDGE_SLIVER` (Info) when a row's shift leaves a strip under 1/4" at a trimmed edge.
- Roles: one `MAIN` per species.

- [x] **Step 1: Write the failing tests:**
  - `SplitMix64Test.referenceValue`: seed 0 gives a first `nextLong` of `0xE220A8397B1DCDAF`;
  - `sameSeedSameOutputOnEveryPlatform` (it runs on Wasm too);
  - **example H**: `W1`, `N`, `L1`, every width in range and in sixteenths, coverage exactly
    14-1/4, no neighbours the same, shifts in range; then record the exact strips and rows in
    `Examples.kt` and assert them;
  - `resizingKeepsExistingStripsAndRows` (W 12 → 13 keeps the first strips and every row draw);
  - `edgeSliverInfo`;
  - the bounds.
- [x] **Step 2: Run,** expect FAIL; **implement;** run and expect PASS.
- [x] **Step 3: Commit** on bookmark `chaotic`.

### Task 19: Chaotic (app)

**Status:** done. `ChaoticParams` (its own file, like `PixelGridParams`) shows the species as wood
dropdowns with Remove and Add species rather than chips, so a wood is chosen from the whole menu;
`EditorViewModel.reshuffle()` takes the new seed from the clock xor the old seed through
`SplitMix64`, so two reshuffles within one clock tick still differ. `minAboveMaxShowsError` uses
the core's `WidthRangeEmpty` message under `chaos-max`. The picker card and chip were done with the
core. Goldens `editor_h_light` and `editor_h_dark` use example H's seed, 42.

**Files:** `PatternParams.kt` (`ChaoticParams`: the species chips (2–4), min and max width, max
shift, row height, Reshuffle), `EditorViewModel.reshuffle()` (a new seed from the platform
`Clock`, one undo step), the picker card, goldens with a fixed seed.
**Tags:** `chaos-species-<i>`, `chaos-min`, `chaos-max`, `chaos-shift`, `chaos-row`,
`chaos-reshuffle`.

- [x] **Step 1: Write the failing tests:** `reshuffleChangesSeedAndIsUndoable`,
  `minAboveMaxShowsError`.
- [x] **Step 2: Implement;** run; record the new goldens, look at them, verify, and expect PASS.
- [x] **Step 3: Commit** on bookmark `chaotic-ui`.

### Task 20: Chevron (core)

**Status:** done, with one open question for the owner. `ChevronFit` and `ChevronBuilder` follow
the design's formulas, with the angle terms taken from the staircase as built (`s` exact, `r`
rounded once) and `W1` rounded up to whole strips; example E matches every number above. The
staircase is flattened on both faces with half the allowance from each (`bothFaces`, `Δf/2`), so
the slices are `T + 2Δf` and the board still ends at `T`; the rip depth is the staircase's
thickness then, `T + Δf`. The angled-end term is `c_outer·tan α` (the column's end is square to
the stripes, so across `c` it slants `c·tan α` along the column); it agrees with `c_outer / tan α`
only at 45°, and example E2 above uses it. Also: angled parts are measured across their strip's
profile for `STRIP_TOO_THIN` (the bias-cut fragments are slivers), `splitPanel` finds the same
split without trying every one (a 60" chevron panel took 30 s before), the errors are
`StripeCount` and `AngleOutOfRange` (`ChevronError`), and stripes carry their strips to a chevron
when the period is at most 3". The guide's chevron stages are in `guide/ChevronStages.kt` and
`ChevronDiagrams.kt`. The picker card and new-design chip are added, so the picker and new-design
goldens changed.

**Files:**
- Create: `core/.../core/patterns/ChevronBuilder.kt`
- Modify: `design/PatternSpec.kt`, `guide/StepStages.kt` (`STAIRCASE`,
  `COLUMNS_MIRRORED_AND_SLID`, the staircase and column-mirror diagrams, slide steps through
  `formatPrecise`)
- Test: `core/.../core/patterns/ChevronBuilderTest.kt`, `Examples.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable @SerialName("chevron")
  data class Chevron(val strips: List<Strip>, val targetColumn: Length, val angleDegrees: Int = 45) : PatternSpec
  ```
  Formulas are as in the design's Chevron "Sizes", with `W1` rounded up to whole stripe strips.
  Slides: column `j`'s slide is the offset in `[0, p/sin α)` that puts its first stripe crossing
  at the seam level of column `j − 1`'s mirrored crossing. Column 0's slide is 0. Compute it from
  the stripe phase at each column's start along the staircase. Roles: stripes as for Stripes.
  Panel 1 split as phase 1 (strip boundaries). The cure Info applies.

- [x] **Step 1: Write the failing tests:**
  - **example E** (45°) and **E2** (30°): `K`, `c`, `m`, `r`, `s`, `W1` strip counts, `H1`, the
    stock choice, `N`, column length, `L1`, the cut parts, the board feet (4.0 and 8.0; 6.1, 5.8
    and 11.9), the stage kinds, and every slide in range;
  - `stripesMeetAtEverySeam` (from the layout: at each seam, the stripe boundaries of the two
    columns meet within 1 µm);
  - `layoutTiles` at 30°, 45° and 60°;
  - `rowOverCutDepthFails` (a 3" period at 30°);
  - the bounds (angle 29° and 61° rejected).
- [x] **Step 2: Run,** expect FAIL; **implement;** run and expect PASS.
- [x] **Step 3: Commit** on bookmark `chevron`.

### Task 21: Chevron (app)

**Status:** done. `ChevronParams` has its own file; `StripListEditor`'s rows, Add strip and presets
moved into `StripListBody` so both patterns share them (the presets size strips to the board's
width for stripes and to the column for a chevron). The angle field takes any whole number and the
slider clamps to 30..60, so `AngleOutOfRange` shows under the field for 29 or 61. The picker card
was done with the core. New goldens `editor_e_*` (45°) and `editor_e2_*` (30°); examples E and E2
are in `PreviewExamples`.

**Files:** `PatternParams.kt` (`ChevronParams`: the stripe list reusing `StripListEditor` with
presets, target column, and an angle field plus slider from 30 to 60, step 1), the picker card,
goldens at 45° and 30°.
**Tags:** `chevron-column`, `chevron-angle`, `chevron-angle-slider`, plus `StripListEditor`'s
existing tags.

- [x] **Step 1: Write the failing tests:** `angleSliderAndFieldAgree`,
  `angleOutOfRangeShowsError`, `changingAngleUpdatesLumber`.
- [x] **Step 2: Implement;** run; record the new goldens, look at them, verify, and expect PASS.
- [x] **Step 3: Commit** on bookmark `chevron-ui`.

### Task 22: Tumbling cubes (core)

**Status:** done. `CubesFit` and `TumblingCubesBuilder` follow the design's formulas and example
D matches every number above, which were hand-checked again: `P = 43,994,091 nm`, blank
thickness `21,997,045 nm`, fence advance `29,066,174 nm`, blank width 10.7990", 2 sub-panels of
`5P` (with the extra up triangle) and `4.5P` split between periods 4 and 5, covered width
`7.5P` = 12.990", and 2.4, 2.4, 3.9 and 8.7 BF. The parallelogram blank was first sized
`n·a + (n + 1)·k/cos 30° + a/2` as planned, which leaves nothing against the fence for the last
cut; on review it gained a 1" fence-side remnant (`FENCE_REMNANT`; no shop setting gives this
size), so the side woods went from 2.2 to 2.4 BF and the total from 8.3 to 8.7. The guide says
the strips come off the far side of a blade tilted away from the fence, the first cut taking
`a/2` off the far end of the table face, and the diagram shows the fence, the first cut and the
remnant. Decisions the plan left open: period `j` is
`L_j`, `R_j`, `Down_j` and `Up_j` with `Up_j` to the right of the cube, so the zigzag between
periods runs up the side of an up triangle and then between a right and a left parallelogram
(the design's prose says "a down triangle's side", which no split with these groups can follow);
`splitPanel` takes an `edge` added to every group (`P/2` here, the first period `1.5P`), which
keeps the exact search; a triangle's bevel on edge rises only `P/2` through its blank, so
`BevelRip` gained an optional `depth` that the shop-limit check uses (with the whole width, the
largest bounded cubes, 2" edge, would fail a default shop's 3" saw at 30°); `N` is kept within the
range that holds the fitted edge to 1/2"–2" (round(L / 1.5·a) alone can give a 2.33" edge on a 7"
board); and the default cubes take the distinct woods from lightest to darkest by catalog colour.
The block before trimming is `(n + 1½)·P` = 16.454" wide, from the outermost triangle tips; the
design's "about 15" × 14.72"" is the full-height part only. The guide's cubes stages are in
`guide/CubesStages.kt` and `CubesDiagrams.kt`; the new-design chip is added, so the new-design
goldens changed (the picker's new card is below the fold, so its goldens did not).

**Files:**
- Create: `core/.../core/patterns/TumblingCubesBuilder.kt`
- Modify: `design/PatternSpec.kt`, `patterns/Splits.kt` (split by period widths, with zigzag
  sub-panel edges), `guide/StepStages.kt` (`RIP_BEVELS`, `BANDS_SHIFTED_HALF`, the bevel-rip and
  band diagrams, the closing-check sentence)
- Test: `core/.../core/patterns/TumblingCubesBuilderTest.kt`, `Examples.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable @SerialName("tumblingCubes")
  data class TumblingCubes(val top: String, val left: String, val right: String,
    val targetEdge: Length) : PatternSpec
  ```
- **Profiles** in band coordinates (y up, band from 0 to `h + Δp`):
  - left and right parallelograms with vertical sides `a`;
  - up pentagons with base `P` on `y = 0`, standing on a `Δp/2` band;
  - down pentagons with base `P` on `y = h + Δp`.
- **Split:** the candidate boundaries fall between periods. Each period's width is `P`, and the
  extra up triangle belongs to the first period. `splitPanel` chooses among them, and sub-panel
  part groups follow the zigzag (period `j` holds `L_j`, `R_j`, `Down_j` and `Up_j`).
- **Blank widths:**
  - parallelogram blank `n·a + (n + 1)·k/cos 30° + a/2 + r` (`r` = 1" left against the fence),
    bevel tilt 30°, fence advance `a + k/cos 30°`;
  - triangle blank `P` wide × `(a/2 + Δp/2)` thick, two 30° bevels, stock on edge.
- **Closing check:** "after 8 strips, the band should measure 13-55/64" (13.856"); set the fence
  from a test strip".
- **Roles:** `LIGHTEST` top, `MIDDLE` left, `DARKEST` right.

- [x] **Step 1: Write the failing tests:**
  - **example D**: every value in its list (`P` and the blank thickness to the nanometre, the
    fence advance to the nanometre, the part counts, `H1`, `t`, `L1`, the 2 sub-panels, the shift,
    the covered width 12.990" ± 1 µm, and the board feet 2.4, 2.4, 3.9 and 8.7, the 1" fence remnant included);
  - `topFaceHasGlueLineBetweenTwoMaplePieces` (the layout has two pieces from different source
    strips sharing each top rhombus's long diagonal);
  - `layoutTiles`;
  - `tiltOverMaxFails` (`maxBladeTilt` 20 → `BladeTiltTooSteep` naming the rip);
  - the bounds (edge 1/2–2);
  - `largestCubesUnderGuard`.
- [x] **Step 2: Run,** expect FAIL; **implement;** run and expect PASS.
- [x] **Step 3: Commit** on bookmark `cubes`.

### Task 23: Tumbling cubes (app)

**Status:** done. `CubesParams` has its own file with three `SpeciesDropdown`s (Top, Left face, Right
face) and the cube edge. The picker card was done with the core. `suggestKeepsLightToDarkOrder`
applies the first two suggestions and checks the palette's CIELAB `L*` falls from top to left to
right; the order comes from the core's role kinds, so the app adds no rule of its own. Goldens
`editor_d_light` and `editor_d_dark` (example D, added to `PreviewExamples`).

**Files:** `PatternParams.kt` (`CubesParams`: top, left and right species dropdowns with
swatches, target edge), the picker card, goldens.
**Tags:** `cubes-top`, `cubes-left`, `cubes-right`, `cubes-edge`.

- [x] **Step 1: Write the failing tests:** `editingEdgeUpdatesPreview`,
  `suggestKeepsLightToDarkOrder` (suggestions applied to cubes keep `L*` decreasing).
- [x] **Step 2: Implement;** run; record the new goldens, look at them, verify, and expect PASS.
- [x] **Step 3: Commit** on bookmark `cubes-ui`.

### Task 24: Docs and phase 2a status

**Status:** done. README, `AGENTS.md`, `docs/CODE-TOUR.md`, `CHANGELOG.md`, `NOTICE` and
`docs/roadmap.md` are updated, on bookmark `phase-2a-docs`.

**Files:** `README.md` (new patterns, picker, suggestions, painting keys), `AGENTS.md`
(packages: `core.geometry`, `core.recipe`, `core.patterns`, `core.palette`, and the removal of the
fabrication model), `docs/CODE-TOUR.md`, `CHANGELOG.md`, `docs/roadmap.md` (phase 2 split into
2a/2b/2c), and the Status lines in this plan.

- [x] **Step 1: Update the docs,** checking that every package and command they name exists.
- [x] **Step 2: Run** `./scripts/ci.sh` and expect exit 0.
- [x] **Step 3: Commit** on bookmark `phase-2a-docs`.

### Final review fixes

**Status:** done, on bookmark `phase-2a-review-fixes` (version 0.60). The whole-branch review's
four Important findings and its folded minors: Suggest woods reads only a compile of the design
as it is (`EditorState.suggestionBoard`); a piece the side trim cuts on a shifted board is an
edge sliver, not a thin strip, and nothing a micron wide or less is reported; the texture cache
holds 2^25 pixels and the hover highlight has its own layer; a damaged pixel grid offers no
painting or resizing; and the 0.36 CHANGELOG line, the tilt in whole degrees, the exhaustive
`LaterPatternParams` and one-strip sub-panel wording. No golden changed.
