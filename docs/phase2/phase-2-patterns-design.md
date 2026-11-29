# Phase 2a design: more patterns

Phase 2 in the [roadmap](../roadmap.md) is three separate pieces of work: more patterns, face-grain
boards, and a scrap bin. Each gets its own design, built in that order. This one covers the
patterns: **chevron, basketweave, tumbling cubes, chaotic and pixel grid**, with a painting editor
for the pixel grid. It assumes the [phase 1 design](../phase1/phase-1-design.md) and changes it only
where it says so.

## Intent

The owner wants the whole app built, starting with the extra patterns. The two rules from the
roadmap still decide everything:

- **The preview must truly reflect what's being built.** Every new pattern shows each piece's real
  species, end-grain rings from its real source strip, and every flip, turn and glue line the
  build produces.
- **The build math must be right.** The new patterns bring angled cuts (30° to 60°), bevelled
  strips and two rounds of glue-up. A wrong number wastes more lumber than in phase 1, because
  each board goes through more steps.

## Goals

- Five new end-grain patterns, each with a build guide, cut list, lumber, warnings, preview and
  shop packet as complete as phase 1's.
- One build model, a **recipe** of shop steps, that every pattern compiles to, including the
  phase 1 patterns.
- A painting editor for the pixel grid.
- A pattern picker with real thumbnails, replacing the filter chips.
- **Suggest woods:** palettes that make the selected pattern read clearly and look good together.
- Hand-checked worked examples for the build math of every new pattern.

## Non-goals

- Face grain and the scrap bin (the next two phase 2 designs).
- Chevron angles outside 30°–60°, and edge-grain chevron (see "Calls I made").
- Importing a picture into the pixel grid (phase 4 fills the same grid from a photo).
- Several boards from one glue-up, and saving a recipe the user edits by hand.

## Anti-goals

- A preview that shows a pattern the build can't produce, such as a seamless top rhombus on a
  tumbling cube when the build glues it from two triangles.
- Patterns written as one-off code paths that the cut list, the guide, the packet and later phases
  (the 3D exploded view, the scrap bin) each have to understand separately.
- Changing a phase 1 board's numbers. Examples A, B and C must come out to the nanometre.

## Approaches considered

- **A. Add each pattern on its own:** each pattern gets its own branch in the fitting, fabrication,
  layout and guide code. The first patterns ship soonest, but the angled geometry is written once
  per pattern, and every part of the app that reads a build learns each pattern separately.
- **B. A general build recipe (chosen):** every pattern becomes a short recipe of shop steps, and
  one engine turns any recipe into the board's pieces, cut list, guide and packet.
- **C. A mix:** a recipe for the rectangular patterns, with chevron and tumbling cubes written
  separately. Less up-front work than B, but two build models for every reader of a build to
  handle, and the angled patterns are where the shared geometry pays off most.

The owner chose B and asked whether some patterns still deserve their own code. Tumbling cubes was
the candidate: its strips are bevel-ripped, so their cross-sections aren't rectangles. It is worked
out below ("Tumbling cubes" and worked example D) and fits the recipe without special handling, so
no pattern is a separate case. The finishing steps that apply to any board (trim, final flatten,
juice groove, edges, finish) stay outside the recipe, as in phase 1.

## The recipe

### The key idea: everything happens in one plane

On an end-grain board, every glue line is vertical, and every piece's fibres run straight up (Z).
So every operation the shop does to a pattern can be described in **the plane across the
fibres**:

- milling a strip gives it a **profile** (a rectangle, or a polygon when it is bevel-ripped);
- gluing places profiles side by side in the plane;
- ripping, and planing a long-grain face, cut the plane along a line;
- turning a stick about its length, or flipping a slice over, is a rotation or mirror in the plane.

The only other dimension is each assembly's **length along the fibres**, which crosscutting
divides into slices and end-grain flattening shortens. On the finished end-grain board, the plane
*is* the board's face.

Edge-grain boards use the same plane, their cross-section across the length. The finished face is
then the top edge of that cross-section, stretched along the length (phase 1 edge-grain stripes,
and face grain next).

### Model (`core.recipe`)

- **Profile:** a convex polygon in the plane: a rectangle, a parallelogram, a triangle, or a
  pentagon (a triangle standing on a thin rectangle, for a flatten allowance).
- **Part:** one piece of wood in an assembly. It has a profile placed in the assembly by a 2D
  transform (rotation, mirror, translation), a species, and the id of the **source strip** it was
  cut from. The transform from the source strip to the part accumulates through every step, so the
  preview can draw a piece's rings exactly as they lie: same-strip cells match, flipped cells are
  mirrored, and turned sticks are turned.
- **Assembly:** a named set of parts with a length along the fibres. Strips, blanks, panels,
  slices, sticks, rows, columns and the board are all assemblies.
- **Step:** one shop operation, carrying the shop numbers a woodworker sets: fence distance, blade
  tilt, stop-block length, slice count. The steps are:
  - `MillBlank`: rough stock to a rectangular blank (the cut list reads these).
  - `RipStrips`: a blank into strips, with a rip width and a blade tilt (0° for square strips).
    It covers bevelled profiles and the offcut at the start of a bevel rip.
  - `Glue`: assemblies placed by transforms into one new assembly.
  - `FlattenLongGrain`: a long-grain panel down to a height, removing an allowance.
  - `Crosscut`: an assembly into `n` slices of thickness `t`, with kerf and end trim.
  - `Arrange`: slices or sticks laid out by transforms (flip, turn, shift, mirror), ready for a
    `Glue`.
  - `RipAssembly`: an assembly ripped along parallel lines into pieces, for chevron columns and
    basketweave sticks. Kerf removes a band along each cut.
  - `FlattenEndGrain`: an end-grain assembly's length down by the end-grain allowance.
  - `Trim`: cut to the finished rectangle (sides only, or sides and ends).
  - `Split` (sub-panels, as in phase 1): a panel divided along part boundaries. The boundary can
    zigzag along part edges when no straight line runs between parts (tumbling cubes).
- **Recipe:** an ordered list of steps, ending in the finished board assembly and a viewing rule
  (end-grain face, or edge-grain top).

### Exact numbers and decimal geometry

- **Shop numbers stay exact.** Each pattern's recipe builder works out the shop numbers in `Length`
  (nanometres) from formulas, rounding an irrational value once. For example, a cube's width
  `a·√3` is computed in full precision and rounded once to the nanometre. Fitting remainders go to
  one element, as in phase 1. The cut list, guide, packet and tests read these numbers, never the
  geometry.
- **Geometry runs in `Double`.** The engine applies the steps to the profiles in `Double` (polygon
  clipping for rips, kerf bands and trims) and snaps the final piece vertices to nanometres. Shared
  vertices snap the same way, so pieces still tile.
- **The engine checks every recipe as it runs.** Parts in a glue-up must not overlap by more than a
  small tolerance (1 µm), and the finished board must be covered with no gaps over that tolerance.
  A failed check is an internal error caught by tests, never shown to the user, like phase 1's
  fibre check.
- **`Layout` stays the same shape.** `BoardLayout.pieces` are polygons of `Point(Length, Length)`.
  `Piece` replaces `flipped` and `shiftY` with the accumulated `transform`. Its source strip and
  slice indices stay, so phase 1's tooltips and textures keep working.

### What reads a recipe

- **Layout:** the finished board assembly's parts, clipped to `[0, L] × [0, W]`, with zero-area
  slivers dropped.
- **Cut list and lumber:** one row per distinct `MillBlank`, plus the strips each blank is ripped
  into. Stock orientation and board feet follow phase 1's rules, applied to the blank.
- **Build guide:** stages are generated from the step sequence. Each step kind has a stage template
  with its diagram. Phase 1's ten stages are exactly what the phase 1 recipes generate.
- **Shop packet:** unchanged. It already reads the stages, cut list and layout.
- **Warnings:** unchanged rules plus the new ones below. They read species and dimensions from the
  recipe.

### Phase 1 patterns on the recipe

- **Edge-grain stripes:** `MillBlank`/`RipStrips` per strip, then `Glue`, `FlattenLongGrain` to
  `T` (or split, flatten and level), then `Trim` the ends and sides.
- **End-grain stripes, checkerboard and brick:** panel 1 (and brick's mortar panel) is
  `Glue`, `FlattenLongGrain` to `r`, then `Crosscut`, `Arrange` (all the same way, every other row
  rotated, or every other row shifted with mortar rows between), `Glue`, `FlattenEndGrain`, and
  `Trim` the sides. Splitting into sub-panels, whole-row flips and shifts, and the split tie-break
  rule are all unchanged.

**Acceptance:** worked examples A, B and C keep every number (`H1`, `t`, `N_s`, `L1`, `W1`, the
mortar panel, the cut list, board feet), their stage list and their layout. Their existing tests
pass with only type changes, and the Build-tab screenshot goldens don't change.

## Order of work

### Milestone 1: move phase 1 onto the recipe, and delete the old model

This milestone stands alone and changes nothing the user can see. Phase 1's build model assumes
strip panels, one round of square slices, and rows that are only flipped or shifted. That
assumption runs through about half of core. Carrying it alongside the recipe would mean two models
for every reader of a build, so it is replaced, not extended.

- **Built:**
  - the recipe engine (model, steps, geometry, checks);
  - recipe builders for stripes (edge and end grain), checkerboard and brick;
  - generic readers: layout, cut list and lumber, and a stage planner driven by step templates.
- **`Piece`:** `flipped` and `shiftY` become the accumulated transform. Mortar pieces get their own
  source strip ids instead of the negative `sourceStripIndex` (`-1 - subPanelIndex`).
- **`DiagramElement`:** gains `Polygon`. The existing diagrams are drawn through it where that's
  simpler, with the same output.
- **The preview's texture cache and drawing** move to per-source-strip textures mapped through each
  piece's transform.
- **Deleted, not left beside the new code:**
  - `Fabrication`, `Panel`, `PanelStrip`, `Row`, `RowKind`, `FabricationCompiler`, and the
    `FitStrip`/`FitRow` parts of `PatternFit` (fitting moves into each recipe builder);
  - `LayoutBuilder`;
  - the per-pattern branches in `StagePlanner`, `BoardStages` and `StageDiagrams`;
  - the mortar index workaround.
- **Kept and reused:**
  - lengths, units and formatting;
  - the wood catalog;
  - `ShopProfile`;
  - the warning rules;
  - board-feet math and the shared cut-list table;
  - the panel-split tie-break rule, generalised to split along part edges;
  - the texture generator;
  - the shop packet.
- **Done when:**
  - examples A, B and C produce identical numbers, cut lists, board feet, stage text and layouts
    (the existing tests, with only type changes);
  - no screenshot golden changes;
  - the deleted types are gone;
  - `scripts/ci.sh` passes.

### Milestone 2: shared additions

- `maxBladeTilt`, `maxCutDepth` and `minPanelLength` in the shop profile (with its schema bump),
  and the Shop screen fields.
- Design `schemaVersion` 2.
- The 1/64" with decimal display for angle-derived measurements.
- The new step diagrams (bevel rip, stick turn, column mirror).
- **The pattern picker** (see "Choosing a pattern"), which replaces the filter chips, showing the
  four phase 1 patterns.
- **Wood suggestions** (see "Suggesting woods"): the scoring engine and dialog, with the roles of
  the four phase 1 patterns.
- Examples A, B and C are still unchanged.

### Milestones 3 to 7: one pattern each

Each pattern is its own milestone: recipe builder, worked examples, parameters panel, its card in
the pattern picker, its wood roles for suggestions, warnings and goldens. They go in order of new
geometry, so each one adds one new thing:

3. **Basketweave:** two generations, all rectangular.
4. **Pixel grid and the painting editor:** row deduplication, and the largest UI.
5. **Chaotic:** seeded randomness.
6. **Chevron:** angled rips, the staircase, column slides, and angles from 30° to 60°.
7. **Tumbling cubes:** bevelled profiles and the zigzag split.

## The new patterns

Every new pattern is end grain only. Write `e`, `k`, `Δp` and `Δf` as in phase 1; `t = T + Δf`
unless a pattern says otherwise. All patterns check their sizes in core validation, as phase 1 does
(see "Bounds").

### Basketweave

Square cells, each holding `n` parallel strips, alternating between strips running along the
board and strips running across it, like a woven basket.

- **Parameters:** a strip sequence for one cell (2 to 5 strips, each a species, equal widths, for
  example walnut, maple, walnut) and a target cell size.
- **Fit:** `N = round(L / c_target)` rows, cell `c = L / N` (length exact, remainder to the last
  row). Strip width `w = c / n`. Width is filled by trimming.
- **Build:**
  1. **Panel 1:** repeating cell groups glued side by side, each group's outer strips milled
     `k/2` wider so that ripping between groups leaves each group exactly `c` wide. Then
     `FlattenLongGrain` to `c`.
  2. **Rip sticks:** `RipAssembly` panel 1 into sticks `c` wide, so each stick's cross-section is
     `c × c`.
  3. **Panel 2:** sticks glued side by side, every other stick turned 90° about its length. This
     is the weave.
  4. Panel 2 is **not flattened**. It is glued on a flat surface with cauls and its faces sanded
     flush. Flattening would make the turned cells less than square (see "Calls I made").
  5. `Crosscut` panel 2 into `N` slices `t` thick. `Arrange` every other row shifted across by
     one cell `c`, which swaps the weave. `Glue`, `FlattenEndGrain`, `Trim` the sides.
- **Sizes:** panel 2 needs `m = ceil((W + 2e + c) / c)` sticks to cover the width after the
  shift. Panel 1 holds `m` groups, with length `L1 = N·(t + k) + endTrim`.

### Chevron

Columns of diagonal stripes running along the board, every other column mirrored, so the stripes
form V's across the width.

- **Parameters:** a strip sequence for one stripe period (as in Stripes, 2 to 8 strips), a target
  column width, and the **stripe angle** `α`: the angle between the stripes and the column, a whole
  number of degrees from 30° to 60°, default 45°. The V's open at `2α`. Below 30° the columns
  get very long, and above 60° the V's are nearly flat.
- **Fit:** `K = round(W / c_target)` rounded to an **even** number of columns, so the V's are
  symmetrical, and column width `c = W / K` (width exact). The outer columns are ripped `c + e`
  wide. Length is trimmed at both ends by `e`, because the column ends are ragged.
- **Build, two generations:**
  1. **Panel 1:** the stripe sequence repeated across a width `W1`, `FlattenLongGrain` to a row
     height `r`. Each staircase row shifts across by `s = r·tan α`, and the stripes only line up
     across shifted rows if `s` is a whole number of stripe periods `p`. So `s = m·p` and
     `r = m·p / tan α`, with `m` the smallest whole number that makes `r` at least 1". At 45°
     that's `r = m·p`; at 30°, `r ≈ 1.732·m·p`; at 60°, `r ≈ 0.577·m·p`. An `r` over the shop's
     `maxCutDepth` is an error suggesting a narrower stripe period or a larger angle.
  2. `Crosscut` panel 1 into `N` slices `t1 = T + 2Δf` thick. The first board is flattened as
     well as the final one, so the slices carry two allowances.
  3. **First board, a staircase:** `Arrange` each slice shifted across by `s` from the one before
     it, `Glue`, then `FlattenEndGrain` both faces. The board runs at angle `α` and wastes only the
     small steps along its edges, where a rectangular first board cut on the angle would waste
     about half its wood.
  4. **Columns:** joint one stepped edge straight with a sled or straightedge jig, then
     `RipAssembly` along the staircase direction into `K` columns `c` wide (outer ones `c + e`).
     These are ordinary rips with the fence at any angle, since the cut runs along the board's long
     direction.
  5. **Final board:** turn each column to run along the length, mirror every other one, and
     **slide each column lengthwise so its stripes meet its neighbour's at the seam**. Then
     `Glue`, `FlattenEndGrain`, and `Trim` the sides and ends.
- **Lining up the V's:** neighbouring columns come from bands of the staircase `c + k` apart, and
  along a column edge the stripe crossings repeat every `p / sin α` (`p·√2` at 45°). For a
  column's stripes and its mirrored neighbour's to meet, each column slides lengthwise by an offset
  worked out mod `p / sin α`. Those offsets don't all come out zero, so every column needs up to
  `p / sin α` of extra length to slide within. The build guide gives each column's slide as a
  measurement from its end ("slide column 3 so its first stripe meets column 2's at 7/16" from the
  end").
- **Sizes.** Measured across the staircase direction, row `i` covers fully from its lower step to
  its upper step, so:
  - **Usable width** across the staircase: `(W1 − r·tan α)·cos α`. It must hold `K` columns plus
    kerfs and the jointing cut, so `W1 = r·tan α + (Σ column widths + (K + 1)·k) / cos α`.
  - **Column length** along the staircase: `N·r / cos α`.
  - **Angled end:** it costs `c_outer·tan α` of square length, because a column's end is square
    to the stripes, so across its width `c` it slants `c·tan α` along the column.
  - **Rows:** `N = ceil((L + 2e + c_outer·tan α + p / sin α)·cos α / r)`.
  - **Panel 1's length:** `L1 = N·(t1 + k) + endTrim`. Panel 1 is split into sub-panels when `W1`
    is over the limit, as in phase 1.
  - At 45° these reduce to `(W1 − r)/√2`, `N·r·√2`, `c_outer` and `p·√2`. Worked example E is at
    45°, and **worked example E2 is at 30°**, so the angle terms are hand-checked where they don't
    simplify.

### Tumbling cubes

Hexagons of three species (top, left and right faces) that read as stacked cubes.

**How it's built.** Rows (bands) of long-grain strips run across the width, each band
`h = 1.5·a` tall, where `a` is the cube's edge length. Each band holds, across the width, a repeat
of period `P = a·√3` (one cube's width):

- a **left-face parallelogram** and a **right-face parallelogram**, each with two vertical sides
  `a` long and two sides at 30°. They are ripped from stock `a·sin 60°` thick with the blade tilted
  30°.
- **top-face triangles:** an up-pointing triangle along the band's bottom and a down-pointing one
  along its top. Each has base `P` and height `a/2`, plus `Δp/2` of flatten allowance on its base,
  so its profile is a pentagon. They are ripped with the stock on edge and the blade tilted 30°.

Bands are sliced like phase 1 rows and stacked with every other row shifted by `P/2`. A down
triangle from one row then meets an up triangle from the next and forms a cube's top face. That
face has a glue line along its long diagonal between two pieces of the same species, and **the
preview shows that glue line and the rings that don't match across it**, because that is what the
build produces.

No straight line runs between the pieces of this tiling, so a band wider than the limit is split
into sub-panels along a zigzag of piece edges between periods (up the side of an up triangle, then
up the edge between a right and a left parallelogram, so each period keeps its left and right
parallelograms, its down triangle and the up triangle to its right). Sub-panels are chosen by the
phase 1 tie-break rule.

- **Parameters:** top, left and right species, and a target cube edge `a`.
- **Fit:** `N = round(L / (1.5·a_target))` rows, `h = L / N` (length exact, remainder to the last
  row), `a = 2h/3`. Width is filled by trimming.
- **Band panel:** `n = ceil((W + 2e + P/2) / P)` periods. That's `n` left and `n` right
  parallelograms, `n` down triangles and `n + 1` up triangles, the extra one filling the left end.
  Height `h + Δp`, flattened to `h`. The ends overhang by up to `P/2` and are trimmed off. Length
  `L1 = N·(t + k) + endTrim`.
- **Bevel rips:** the fence moves `a + k / cos 30°` per parallelogram. The strips come off the far
  side of a blade tilted away from the fence, and the first cut leaves an offcut
  `a·sin 60°·tan 30° = a/2` wide on the far end's table face. The blank also leaves a 1" remnant
  against the fence after its last cut. How the triangles nest in their blank (and so how wide
  the blank is) is settled in the implementation plan with a hand check.
- **Shop requirement:** a blade that tilts to 30°. The Shop gets **maximum blade tilt** (default
  45°). A pattern needing more is an error naming the tilt and the step.

**Worked example D** (to be hand-checked again in the implementation plan, with every number in
tests). Board 15" × 12" × 1-1/2", target edge 1", top hard maple, left black walnut, right cherry,
default shop:

| Quantity | Value |
|---|---|
| Rows `N = round(15 / 1.5)` | 10 |
| Band height `h = 15 / 10` | 1-1/2" |
| Cube edge `a = 2h/3` | 1" |
| Period `P = a·√3` | 1.7321" (43.994 mm) |
| Periods `n = ceil((12.25 + 0.8660) / 1.7321)` | 8 |
| Band panel parts | 8 walnut and 8 cherry parallelograms, 8 + 9 maple triangles |
| Band full-height width `n·P` | 13.856" |
| Band overall width `(n + 1)·P` | 15.588", over the 12" crosscut limit, so 2 sub-panels |
| Band milled height, flattened to | 1-9/16", 1-1/2" |
| Slice thickness `t = 1.5 + 1/8` | 1-5/8" |
| Band panel length `10·(1-5/8 + 1/8) + 2` | 19-1/2" |
| Parallelogram stock thickness `a·sin 60°` | 0.8660" (from 5/4) |
| Fence advance per parallelogram | 1.1443" |
| Triangle profile | base 1.7321", height 1/2" + 1/32" |
| Rows shifted | every other row by `P/2` = 0.8660" |
| Final glue-up width covered by every row, `(n − ½)·P` | 12.990" (at least `W + 2e` = 12-1/4") |
| Final glue-up overall, ragged ends, `(n + 1½)·P` from the outermost triangle tips | 15" × 16.454", sides trimmed to 12" |

### Chaotic

Random-width strips of two to four species, sliced, with each row randomly flipped and shifted.
It looks random but is fully determined by a saved seed.

- **Parameters:** species (2 to 4), strip width range (min and max, 1/4" to 2"), maximum row shift
  (0 to 2"), row height (as for stripes), and the seed. **Reshuffle** picks a new seed and is one
  undo step.
- **Random streams:** every strip and every row draws from a stream of its own, derived from the
  seed: strip `i` from `streamSeed(seed, "strip", i)` and row `j` from `streamSeed(seed, "row", j)`.
  Resizing the board then keeps the existing strips and the existing rows' flips and shifts, and
  only adds or drops at the ends. The plan's Task 18 algorithm is the definition (the generator,
  `streamSeed` and the draw order within each stream), pinned by tests as part of the file
  format.
- **Fit:** from the seed, strips are drawn with widths in the range snapped to 1/16", never the
  same species twice in a row, until they cover `W1 = W + 2e + 2·maxShift`. The last strip takes
  the remainder (and is merged into its neighbour if under the minimum). Rows: `N = round(L / r)`,
  as for stripes.
- **Build:** panel 1, `FlattenLongGrain` to `r`, `Crosscut` into `N` slices. For each row the seed
  draws a flip (rotate 180° or not) and a shift in `[−maxShift, +maxShift]` snapped to 1/16".
  Then `Glue`, `FlattenEndGrain`, `Trim` the sides.
- **The random generator is part of the format:** a small, fixed algorithm in core (a 64-bit
  SplitMix), so a seed gives the same board on every platform and in every later version. Tests
  pin it.

### Pixel grid

A grid of square end-grain cells, each painted with a species.

- **Parameters:** columns `M`, rows `N`, a palette of up to 8 species, and the cells (a row-major
  list of palette indices).
- **Fit:** cell `s = W / M` (width exact, like checkerboard), and actual length `N·s`, shown beside
  the target when it differs. The length field sets `N` as `round(L / s)` when the user changes it.
  The editor offers to add or remove rows at the bottom to match.
- **Build:**
  - Within each painted row, adjacent cells of the same species become one wider strip. There are
    fewer glue lines, and the preview shows one ring pattern across the merged cells, which is
    true to the build.
  - **Identical rows share one panel:** rows with the same strips get one panel. A row that is
    another row reversed uses the same panel, rotated 180°. So a two-colour checker painted in the
    grid compiles to exactly the same recipe as the checkerboard pattern, and **a test asserts
    that against example A**.
  - Each distinct panel gets `FlattenLongGrain` to `s` and `Crosscut` into as many slices as rows
    use it. Then `Arrange` the rows in painted order (rotated where reversed), `Glue`,
    `FlattenEndGrain`, `Trim` the sides.
  - The build guide lists each panel with the rows it makes ("Panel 2: rows 3, 4, 9, 10").
- **Panels:** one per distinct row, each `W + 2e` wide, with the outer strips `+e`. Each panel's
  length is `slices·(t + k) + endTrim`. Each panel is split by the phase 1 rule when too wide.

## Showing measurements that aren't round

Angled patterns produce shop numbers like 0.8660" and 1.1443". Rounded to the user's 1/16"
setting, 0.866" shows as 7/8". That error repeats across 16 parallelograms and the band wouldn't
close. So:

- Every shop number **that comes from an angle** (bevel stock thickness, fence advance, triangle
  base, column slide, staircase width) is shown to the nearest **1/64"** with the decimal beside
  it, for example `55/64" (0.866")`. In metric it is shown in millimetres to 0.1 mm, as now.
- The build guide adds, for each bevel rip, a check that catches accumulated error: "after 8
  strips, the assembled band should measure 13-55/64" (13.856"); set the fence from a test strip."
- Other numbers use the user's precision, as in phase 1. Tests assert the nanometre values, not
  the displayed text, plus one formatting test for the 1/64" with decimal display.

## Warnings (new)

- Blade tilt needed above the shop's maximum: an **error** (the design can't be built in this
  shop), naming the step.
- Any part narrower than 1/8" across after fitting (a triangle tip doesn't count): Warning, as for
  phase 1 strips.
- A pixel grid with more than 10 distinct panels: Info ("12 different rows means 12 panels to glue;
  repeating rows saves work").
- A chaotic board where a row shift exposes a strip under 1/4" at the trimmed edge: Info.
- Two-generation patterns (chevron, basketweave): Info that the first glue-up must be fully cured
  before ripping.

## Shop profile

New fields, with help text. `ShopProfile`'s schema version goes up by one, and an older file
without the fields reads with the defaults.

- **`maxBladeTilt`** (Saws card): an angle, default 45°, range 0–45°.
- **`maxCutDepth`** (Saws card): default 3", the table saw blade's height at 90°. A rip or
  crosscut deeper than this is an **error** naming the step. Examples are basketweave's panel 1 rip
  at a large cell, the chevron staircase rip on a thick board, and phase 1's panel 1 crosscut when
  the row height is over the limit. At a tilt `θ`, the available depth is `maxCutDepth·cos θ`.
  Phase 1 examples A, B and C are well inside the default, so they are unaffected.
- **`minPanelLength`** (Allowances card): default 12". Any long-grain panel or strip blank shorter
  than this is lengthened to it, because a short piece can't be jointed, planed or crosscut safely.
  The extra length is offcut, and is counted in the lumber. Pixel grids hit this often (a row used
  once needs only about 3-3/4"). The guide says to cut the slices and keep the rest. Phase 1
  examples A, B and C are all longer than 12", so they are unaffected.

## Designs and storage

- `PatternSpec` gains `Chevron`, `Basketweave`, `TumblingCubes`, `Chaotic` and `PixelGrid`.
- A design using a new pattern can't be read by the phase 1 app. `BoardDesign.schemaVersion` goes
  to 2 for every save, so a phase 1 app refuses the file instead of misreading it, and phase 1
  files (version 1) still open. This follows the existing rule that files are never lost to a newer
  version.
- **Bounds** (core validation, so no saved design can make a compile run away):
  - basketweave: cell 3/4"–3", 2–5 strips per cell, each strip at least 1/8";
  - chevron: column 1/2"–4", period strips each at least 1/8", angle 30°–60° in whole degrees;
  - cubes: edge 1/2"–2", so the parallelogram stock (`a·sin 60°`) is never thicker than 8/4.
    Laminated bevel blanks would put a glue line across every side face.
  - chaotic: widths 1/4"–2", shift 0–2";
  - pixel grid: cell at least 1/4", `M` and `N` at most 144 (the width limit already caps `M` at
    96).
  - **Engine guard:** the largest board within these bounds has about 14,000 finished pieces (a
    96 × 144 pixel grid), and about 45,000 parts counted across every assembly in its recipe. The
    engine refuses a recipe of more than **500,000 parts across all assemblies**. That is an
    internal guard that no valid design reaches: the largest bounded phase 1 board (1/32" stripes
    across 24", 1/4" rows along 36") holds about 223,000 parts across its run. A test builds the largest bounded design of each
    pattern and asserts it stays under the guard and compiles in under 2 seconds on CI.

## The app

### Choosing a pattern

Nine patterns, with face grain still to come, are too many for filter chips, and their names
don't say what they look like. The chips are replaced by a pattern picker.

- **In the design pane:** the current pattern is one card: a small thumbnail, its name, and a
  **Change** button.
- **Change opens a dialog** with a grid of pattern cards, grouped under Edge grain and End grain.
  Each card has:
  - a thumbnail that is a **real compiled board in the design's current woods and size**, drawn
    with the library's flat board drawing, so it shows what you'd actually get;
  - the name and a one-line description ("Columns of diagonal stripes that meet in V's").
- **Unavailable patterns:** in edge-grain mode the end-grain-only patterns are shown greyed out,
  with the reason ("End grain only: an edge-grain checkerboard needs end-to-end glue joints, which
  fail"). Choosing one asks to switch the board to end grain.
- **Woods carry over** where they map: the first woods fill the new pattern's roles in order (two
  woods become checkerboard's A and B, three become the cubes' top, left and right). A pattern with
  more roles than the old one fills the rest from the old woods, repeating as needed. The change is
  one undo step.
- **Thumbnails compile off the main thread** (`AppGraph.compute`), one per pattern, cached by
  design revision. A card shows a placeholder until its thumbnail is ready, and one that can't
  compile in the current size shows the reason instead.

```
┌ Choose a pattern ─────────────────────────────────────────────────────────┐
│ Edge grain                                                                │
│ ┌────────┐                                                                │
│ │▓▒▓▒▓▒▓▒│ Stripes                                                        │
│ └────────┘ Parallel strips along the board                                │
│ End grain                                                                 │
│ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐ │
│ │ ░░▓▓░░ │ │▓▒▓▒▓▒▓▒│ │▓▓▒▓▓▒▓▓│ │╲╲╱╱╲╲╱╱│ │▤▥▤▥▤▥▤▥│ │⬡⬡⬡⬡⬡⬡│ │▓▒░▓▒░▓│ … │
│ └────────┘ └────────┘ └────────┘ └────────┘ └────────┘ └────────┘ └────────┘ │
│  Stripes   Checker    Brick      Chevron    Basketweave Cubes     Chaotic   │
│                                                        [Cancel] [Choose] │
└───────────────────────────────────────────────────────────────────────────┘
```

### Pattern parameters (left pane)

Under the pattern card, each pattern shows its own parameters. The five new patterns are offered
only in end-grain mode (see "Choosing a pattern"):

- Basketweave: the cell's strip list (species per strip), target cell size.
- Chevron: the stripe list (as for Stripes, with presets), target column width, and stripe angle
  (a 30°–60° field with a slider, default 45°).
- Tumbling cubes: top, left and right species with swatches, target edge.
- Chaotic: species list, width range, maximum shift, row height, Reshuffle.
- Pixel grid: columns, rows, the palette (species chips; add from the catalog, up to 8), and
  **Edit picture**, which switches the centre pane to painting.

### Suggesting woods

The owner's goal: woods that **make the pattern read clearly** (light and dark contrast where the
pattern needs it) and **look good together** (colour harmony).

**In core (`core.palette`, pure and deterministic):**

- **Colour of each species:** its oiled base tone (boards are oiled, and the catalog has it)
  converted to CIELAB, giving lightness `L*`, chroma `C*` (how saturated) and hue angle `h`. Custom
  woods get the same from their entered colour.
- **Wood roles per pattern.** Each pattern's recipe builder declares its roles and what each pair
  of roles needs. The role pairs that matter are the ones that **touch in the compiled layout**,
  weighted by how much boundary they share. That's read from the layout, so it's true for any
  pattern, including a painted pixel grid. A pattern can add an ordering:
  - tumbling cubes: top lightest, left middle, right darkest, which is what makes the cubes look 3D;
  - stripes and chevron: an "accent" role for narrow strips, which may be the most saturated wood;
  - brick: the mortar contrasts with the bricks;
  - checkerboard: two woods with strong contrast;
  - chaotic and pixel grid: every touching pair should differ clearly.
- **Clarity score:** for each touching pair, the lightness difference `ΔL*`, with a floor
  (default 20) below which the pattern reads as mush. The weakest touching pair counts most, since
  one muddy pair spoils the pattern.
- **Harmony score,** from rules for natural wood colours:
  - Most woods are neutrals (maple, white oak, walnut, ash, cherry). A wood is **saturated** when
    its `C*` is at least 45 or its hue is outside 30° to 95°; every other wood is a neutral. (At
    `C*` 25 nearly every wood in the catalog counted as saturated.) Any number of neutrals
    harmonise.
  - One saturated **accent** (padauk, purpleheart, yellowheart, bloodwood) with neutrals
    harmonises.
  - Two or more saturated woods harmonise only if their hues are close (analogous, within about
    30°), for example padauk and bloodwood. Saturated hues far apart, such as purpleheart beside
    yellowheart, score low.
  - Warm (hue under 50°) and cool neutrals together are fine. A slight preference for one
    temperature across the board breaks ties; neutrals with `C*` under 5 are greys and count as
    neither.
- **Hard rules:**
  - never a wood rated Not suitable for the grain mode;
  - Caution woods only when the user turns them on;
  - the Janka spread under the existing 1100 lbf warning;
  - no colour-bleeding wood touching a much lighter one;
  - no wood repeated across roles unless the pattern allows it.
- **Search:** every assignment of catalog and custom woods to the roles (at most 26³ ≈ 17,600 for
  three roles; pixel grid and chaotic search their palette size with a greedy fill above three).
  Candidates are scored by clarity, then harmony. The top four are returned, each differing from
  the others in at least one role, so they aren't four near-copies. **More** returns the next four.
- **Pinned woods** stay fixed, and the search fills the other roles around them.
- **Each suggestion carries a short reason** built from its scores ("Strong light–dark contrast;
  walnut and maple neutrals with a padauk accent").
- **Colour changes over time:** cherry darkens, and purpleheart and padauk fade to brown. A
  suggestion that relies on a wood that changes notes it, from the catalog's notes. Aged tones come
  in phase 3.

**In the app:**

- **A "Suggest woods" button** under the pattern's wood fields opens a dialog:
  - a row of the pattern's roles, each with the current wood and a pin toggle;
  - an "Include Caution woods" switch;
  - four suggestion cards, each with a flat preview of **this board** in those woods (compiled off
    the main thread like the picker thumbnails), its woods with swatches, and its reason;
  - **More**, and **Apply**, which is one undo step.
- Issues for the applied woods appear as usual. Suggestions only avoid the warnings they can.

### Painting editor (centre pane, pixel grid only)

A **Preview | Paint** segmented button above the centre pane. Paint shows the grid as flat
species-coloured cells with thin grid lines. The canvas counts as the board drawing, so it may be
hand-drawn under the phase 1 rule.

```
┌────────────────────────────── Preview | [Paint] ────────────────────────────┐
│ [Brush][Fill][Pick]   Mirror: [↔][↕]   Palette: (1■Walnut)(2■Maple)(3■…) [+] │
│   ┌──┬──┬──┬──┬──┬──┬──┬──┬──┬──┬──┬──┐                                      │
│   │▓▓│▓▓│░░│░░│▓▓│▓▓│▓▓│▓▓│░░│░░│▓▓│▓▓│   row 3, col 5: Maple                │
│   ├──┼──┼──┼──┼──┼──┼──┼──┼──┼──┼──┼──┤                                      │
│   │▓▓│░░│░░│░░│░░│▓▓│▓▓│░░│░░│░░│░░│▓▓│                                      │
│   └──┴──┴──┴──┴──┴──┴──┴──┴──┴──┴──┴──┘                                      │
│   24 × 32 cells · 1/2" · 9 panels                                [－][＋][⤢] │
└──────────────────────────────────────────────────────────────────────────────┘
```

- **Tools:** Brush (click or drag paints cells), Fill (flood-fills connected cells of one species),
  Pick (eyedropper sets the current species). Keys: B, F, I, and 1–8 to choose a palette species.
- **Mirror toggles** (left-right, top-bottom) paint the mirrored cells too, since many boards are
  symmetrical.
- **Undo:** each stroke (press to release) or fill is one undo step in the editor's existing undo
  stack. Painting coalesces like typing does in phase 1.
- **The status line** shows the grid size, cell size and the live panel count, so the user sees
  the cost of each distinct row while painting.
- **Zoom and pan** work as in the preview. Hovering shows the cell's row, column and species.
- **Changing columns or rows** adds or removes at the right or bottom, filling new cells with
  palette species 1. Removing cells that hold paint asks first.
- **Removing a palette species** that cells use asks which species replaces it.

### Preview and textures

- Pieces are now arbitrary polygons with a transform from their source strip. The texture for a
  source strip is drawn in strip coordinates, then mapped through the piece's transform and clipped
  to its polygon. Same-strip cells still share rings, flipped ones are mirrored, and turned
  basketweave cells show their rings turned.
- The texture cache is keyed by source strip (species, seed, fibre, finish, pixel scale), not by
  piece.
- A pixel grid can have about 20,000 pieces at its bounds, so the preview must stay responsive.
  It draws through the cache and redraws only when the design changes, not on hover.

### Diagrams

`DiagramElement` gains `Polygon(points, fill, label, hatched)`. New stage diagrams:

- a bevel rip: the blank's cross-section with the cut lines, the tilt and the fence advance;
- a basketweave stick turn;
- the chevron staircase, with the jointing line and column rips;
- the column mirror arrangement;
- the cubes band cross-section, showing its sub-panel zigzag;
- the pixel-grid panel-to-rows table.

The SVG builder and the Compose canvas both draw polygons.

## Testing

- **Core:**
  - `RecipeEngineTest`: rips with kerf bands, bevel profiles, mirror and rotate transforms
    composing correctly, glue overlap detection, coverage gaps, nanometre vertex snapping keeping
    shared vertices shared, the 20,000-part guard.
  - **Phase 1 equivalence:** examples A, B and C give identical cut lists, board feet, stage lists
    and layouts through the recipe. These are the existing tests, unchanged.
  - **Worked examples D (tumbling cubes), E (chevron at 45°), E2 (chevron at 30°),
    F (basketweave), G (pixel grid) and H
    (chaotic, with a pinned seed),** each checked by hand in the implementation plan and asserted
    exactly: every shop number, the cut list, board feet, and the stage list.
  - **Pixel grid:** a painted checker equals example A's recipe; merging same-species cells;
    deduplicating identical and reversed rows; the panel-to-rows list.
  - **Chaotic:** SplitMix output pinned for a seed; the same seed gives the same layout on the JVM
    and on Wasm.
  - **Layout for every new pattern:** pieces tile the board within tolerance, transforms are
    consistent with source strips, and no piece is more than a sliver outside the board.
  - Bounds, the blade-tilt error, and the new warnings.
  - **Suggestions:**
    - the CIELAB conversion against known values;
    - the touching-pair weights read from layouts (cubes, brick, a painted grid);
    - never Not suitable, and Caution only when allowed;
    - the Janka and bleed rules;
    - pins respected;
    - cubes ordered light, middle, dark;
    - two far-apart saturated hues ranked below a neutral-plus-accent palette;
    - four suggestions that differ from each other;
    - the ranking pinned for a fixed catalog, so a scoring change is a deliberate test update;
    - the search for three roles finishing in under 200 ms on CI.
  - Serialization: the new patterns round trip, version 1 files open, version 2 files are refused
    by a version 1 reader (tested with the phase 1 reader logic).
- **App:**
  - Painting: brush, fill, pick, mirror, one undo step per stroke, resize with the confirmation,
    palette removal with replacement, number keys.
  - Each new pattern's parameter panel updates the preview, issues and lumber.
  - **Pattern picker:**
    - thumbnails appear;
    - end-grain patterns are greyed out in edge-grain mode, with the switch confirmation;
    - woods carry over;
    - one undo step.
  - **Suggest woods:** pin, More, Apply as one undo step, and the Caution switch.
- **Screenshots (Roborazzi):**
  - the editor for each new pattern in Raw and Oiled, light and dark;
  - paint mode with a small picture;
  - the pattern picker dialog and the suggestions dialog;
  - the new stage diagrams.
- **Golden changes by milestone:**
  - **Milestone 1 changes no golden,** which checks that the move to the recipe left phase 1 boards
    untouched.
  - **Milestone 2 deliberately re-records the phase 1 editor goldens,** because the pattern card
    replaces the filter chips. Only the design pane may differ; the preview, Build and Lumber
    goldens must not change.

## Done for phase 2a

- `scripts/ci.sh` passes, with examples A, B and C unchanged and D through H asserted.
- The owner can design each new pattern, paint a pixel grid, see a preview that matches the build
  (including the cubes' top-face glue line), and print a shop packet for each.
- `README.md`, `CHANGELOG.md`, `docs/CODE-TOUR.md` and `AGENTS.md` describe the recipe and the new
  patterns.

## Calls I made (for the owner to check)

- **Every new pattern is end grain only.** Edge-grain chevron is a popular board, but its
  neighbouring columns have fibres at 90° to each other, so the glue joints are cross-grain and
  prone to cracking. That's the same reason phase 1 offers no edge-grain checkerboard. It could be
  added later with an Avoid-level warning if the owner wants it.
- **Chevron stripe angles from 30° to 60°** in whole degrees, default 45°. The first board is
  built as a staircase to save about half its wood, with the row height chosen so the stripes line
  up across rows. It is flattened twice, so its slices carry two flatten allowances.
- **Basketweave's second panel isn't flattened.** It is glued with cauls and sanded flush, because
  flattening would make the turned cells `Δp` short of square. The guide says so.
- **The tumbling cubes build:** bands with straight edges, triangles that leave a same-species glue
  line across each top face, a zigzag sub-panel split, and 30° bevel rips with triangles cut
  stock-on-edge.
- **Chaotic:** one generation, with random strips, random flips and random shifts. A
  two-generation "re-cut" chaos board could come later.
- **Pixel grid:** square cells only, rows across the width only, adjacent same-species cells
  merged, reversed rows sharing a panel.
- Palette of up to 8 species, grids up to 144 × 144, and the other bounds above.
- **Chevron columns slide lengthwise** so their V's meet. Each column carries one stripe repeat
  (`p / sin α`) of extra length for it.
- **The refactor comes first, on its own.** Phase 1's fabrication model, layout builder and
  per-pattern guide branches are deleted, not kept beside the recipe. Nothing visible changes,
  which examples A, B and C and the unchanged goldens prove.
- **Pattern order:** basketweave, pixel grid, chaotic, chevron, tumbling cubes.
- **The pattern picker** replaces the filter chips, with thumbnails compiled from the current
  design.
- **Wood suggestions:**
  - scored on oiled colours in CIELAB;
  - a lightness-contrast floor of 20 `ΔL*` between touching woods;
  - harmony rules (neutrals with at most one saturated accent, unless the saturated woods are close
    in hue), where saturated means `C*` ≥ 45 or a hue outside 30° to 95° and warm means a neutral
    with hue under 50°, because at `C*` 25 nearly every catalog wood counted as saturated;
  - four suggestions at a time;
  - Caution woods off by default.
- **New shop settings:** `maxBladeTilt` 45°, `maxCutDepth` 3" (errors when exceeded), and
  `minPanelLength` 12" (short panels and blanks are lengthened, and the extra length counts in the
  lumber).
- Cube edge capped at 2" and basketweave cell at 3", so nothing needs laminated bevel stock or a
  cut deeper than a 10" saw makes.
- **Angle-derived measurements** are shown to 1/64" with the decimal, whatever the precision
  setting, with check measurements in the guide.
- **Chaotic randomness:** one stream per strip, ("strip", i), and one per row, ("row", j), as the
  plan's Task 18 algorithm defines them, so resizing keeps the look.
- Design schema version 2 for every save from now on.
- Each pattern's default parameters (left to the plan, chosen to give a good-looking 16" × 12"
  board).

## Left to the builder

- Package layout inside `core.recipe`, and how pattern recipe builders are organised.
- The polygon clipping implementation (convex profiles and half-plane cuts are enough).
- Diagram styling for the new stages, within the phase 1 style.
- Paint canvas details within the theme: grid line colour, hover highlight, cursor shapes.
- The triangle nesting in the tumbling cubes blank, with its hand check in the plan.
