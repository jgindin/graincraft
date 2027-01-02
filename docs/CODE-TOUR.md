# Code tour

A walk through the GrainCraft Studio code. Paths are relative to the repository root.

## 1. The shape of the project

```
graincraft/
├── core/              Kotlin Multiplatform library (JVM, Wasm, Android): the domain, no platform code
├── app/               Compose UI in commonMain, the desktop entry in desktopMain, Android's
│                      own parts in androidMain, the file storage of both in jvmSharedMain
├── androidApp/        The Android application around app/ (phase 5, unreleased)
├── config/detekt/     Static analysis settings (overrides only)
├── scripts/           ci.sh (everything CI runs), run-desktop.sh
├── docs/              Roadmap, per-phase design and plan, this tour
└── version.properties The one place the version lives
```

- [settings.gradle.kts](../settings.gradle.kts) includes `:core`, `:app` and
  `:androidApp`. Library and plugin
  versions are all in [gradle/libs.versions.toml](../gradle/libs.versions.toml).
- [core/.../units/Length.kt](../core/src/commonMain/kotlin/com/gindin/graincraft/core/units/Length.kt)
  is the one distance type: whole nanometres in a `Long`, so 1/64" is exact and sums never drift.
  Domain code never holds inches as a `Double`.

- [app/.../Main.kt](../app/src/desktopMain/kotlin/com/gindin/graincraft/app/Main.kt) opens the
  window and [App.kt](../app/src/commonMain/kotlin/com/gindin/graincraft/app/App.kt) is the root
  composable (section 13).

Every package, and the section that covers it:

| Package (under `com.gindin.graincraft`) | Section |
|---|---|
| `core.units` | 2 |
| `core.geometry` | 2a |
| `core.recipe` | 2b |
| `core.patterns` | 2c |
| `core.wood` | 3 |
| `core.design`, `core.shop` | 4 |
| `core.fabrication` | 5 |
| `core.layout` | 6 |
| `core.audit` | 7 |
| `core.guide`, `core.compile` | 8 |
| `core.texture` | 9 |
| `core.palette` | 9a |
| `core.stock` | 9b |
| `core.packet` | 10 |
| `core.sync` | 10a |
| `app.ui.theme` | 11 |
| `app.data` | 12 |
| `app.sync` | 12a, 12d |
| `app.sync.auth` | 12b |
| `app.sync.drive` | 12c |
| `app`, `app.platform`, `app.ui` (`LocalUnitFormatter`), `app.ui.settings` | 13, 19 |
| `app.ui.library` | 14 |
| `app.ui.woods`, `app.ui.shop`, `app.ui.components` | 15 |
| `app.ui.rack` | 15a |
| `app.ui.editor` | 16, 18, 19 |
| `app.ui.preview` | 17 |
| `app.ui.diagram` | 18 |
| `app.viewer` (the Android app's view-only shell) | 20 |

## 2. Lengths and units

All in [core/.../units/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/units/).

- `LengthParser.kt` turns typed text (`1-3/4`, `1 3/4"`, `¾`, `44,5 mm`) into a `Length` or an
  error with a reason the UI can show. Fractions are always inches; bare decimals use the
  user's default unit.
- `UnitFormatter.kt` is the only way a `Length` becomes text: inches at 1/16 or 1/32, or
  millimetres with one decimal. `formatPrecise` is for lengths that come from angles: the nearest
  1/64 plus three decimals (`55/64" (0.866")`), or millimetres as before. `formatFine` is for
  sizes finer than the user's precision, such as a resaw fence and the strips of a panel, whose
  roundings would add up: the nearest 1/64.
- `Nominal.kt` has the nominal thickness grades (4/4 to 8/4) and `boardFeet`, which prices on the
  nominal thickness.

## 2a. Geometry

All in [core/.../geometry/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/geometry/).

- `Geometry.kt` has `Vec2`, `Rect2`, `HalfPlane` and `Affine2`, a 2D transform in `Double`
  nanometres. Quarter turns and mirrors are built with exact 0 and ±1 entries.
- `Polygon.kt` is a convex counter-clockwise polygon: area, clipping by a half-plane, transforms
  (mirrors re-order the points), the area of overlap with another polygon, and its narrowest width
  across (`minWidth`).

## 2b. Recipes

All in [core/.../recipe/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/recipe/).

- `Recipe.kt` is the model: milled `SourceStrip`s, `Part`s (a shape plus `fromStrip`, the transform
  from its strip, kept so the preview can draw its rings), named `Assembly`s with a length along the
  fibres, and the `Step`s of the shop. Shop numbers are exact `Length`s. A recipe's `View` is the
  board's face: `END_GRAIN_FACE`, `EDGE_GRAIN_TOP` or `FACE_GRAIN_TOP`. A face-grain strip carries
  `heartUp`, the side that faced the pith (null for other grains). `Step.Resaw` saws an assembly
  through its thickness at the middle, less the bandsaw kerf and the cleanup on each sawn face, and
  `sawnHalf` gives each half off the saw (also the fence's distance from the blade); a resawn part
  keeps `sawnAt`, the middle of the kerf in its strip, where both halves' faces are drawn.
- `RecipeEngine.kt` runs the steps over a map of named assemblies: glue-ups transform parts, rips,
  resaws and flattening clip them, crosscuts copy them into slices. It fails on an overlap or a
  length mismatch in a glue-up, a gap in the finished board, or a step with more than `MAX_PARTS`
  parts. `RecipeError.kt` lists the failures, which are bugs caught by tests.

## 2c. Pattern recipe builders

All in [core/.../patterns/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/patterns/).

- `PatternBuilder.kt` is the interface: `builderFor(pattern).build(...)` fits the pattern to the
  target size and returns a `BuildResult` (the recipe, the size reached, fit notes and the woods
  the pattern asks for, as `WoodRole`s), or the `CompileError` that stops it.
- `StripesBuilder.kt`, `CheckerboardBuilder.kt` and `BrickBuilder.kt` hold each pattern's fitting
  and recipe, with phase 1's numbers. Edge-grain stripes are written in `StripesBuilder.kt`,
  laminating strips thicker than the thickest stock. Face-grain stripes (`writeFaceGrain`) are built
  the same way with every strip lying flat, `T` plus the allowance thick from the stock and never
  laminated (`FaceGrainTooThick` when the stock is too thin), their heart sides alternating down,
  up, down… from the first. `BookmatchBuilder.kt` resaws one blank and opens it like a book
  (`ArrangeRule.BOOK_OPENED`): halves `(W + 2e − s) / 2` wide rounded up to the 64th, a blank
  `2(T + a) + k + 2c` thick, the top half turned 180° about the seam, then flattened and trimmed as
  long-grain stripes are (`flattenJoinAndTrim` in `PanelRecipe.kt`). It fails with `NoBandsaw`,
  `ResawTooTall` or `BookmatchBlankTooThick`. Every end-grain board goes through `PanelRecipe.kt`,
  which mills, glues, splits, flattens and crosscuts panel 1 (and brick's mortar panel) and glues
  the slices into rows. A slice keeps panel 1's coordinates, so one transform places every sub-panel
  slice in a row, turned 180° or shifted as the pattern says.
- `BasketweaveBuilder.kt` is the first two-generation recipe. Panel 1 is one group of the cell's
  strips per cell, `c + k` apart (a cell's edge strips milled `k/2` wider beside each rip), split
  only for the flattening tool at cell boundaries and flattened to `c`; each sub-panel is ripped
  (`RipAssembly`) into sticks `c` square, which keep panel 1's coordinates. Panel 2 glues the
  sticks with every other one turned a quarter (`STICKS_ALTERNATE_TURNED`) and is not flattened;
  it is split at stick boundaries under `crosscutMaxWidth` (2A, 2B, …), crosscut into rows, each
  row a slice of every sub-panel, every other row shifted one cell (`ROWS_SHIFTED_BY_CELL`).
- `PixelGridBuilder.kt` builds a painted grid of cells `W / M` square. Each row's neighbouring
  cells of one species merge into one strip; rows with the same strips share a panel, and a row
  that is another reversed shares it turned 180°. Panels are named 1, 2, … in order of first use,
  all split at the same cell boundaries (a strip crossing one is milled as two), and each is
  crosscut into as many slices as rows use it, milled at least `minPanelLength` long. The rows are
  glued in painted order (`PAINTED_ROWS`); a grid that is one panel takes the phase 1 rule
  instead, so a painted checker is exactly the checkerboard's recipe. Strip seeds run on across
  the panels, so every strip has its own rings and a strip's cells share them.
- `ChaoticBuilder.kt` lays random-width strips left to right across
  `W1 = W + 2e + 2·maxShift`, so every shifted row still covers the trimmed width; the last strip
  takes the remainder, or joins its left neighbour when that is under the minimum (it may then be
  wider than the maximum). Rows are counted as for stripes; each is turned 180° or not and shifted
  as a whole (`RANDOM_FLIPS_AND_SHIFTS`), and the panel is centred before the shifts. Strip `i`
  draws from stream ("strip", i), its width in sixteenths then its species (never the previous
  one); row `j` from stream ("row", j), its turn then its shift. So a resized board keeps its
  existing strips and rows.
- `ChevronBuilder.kt` builds diagonal stripes in two generations. `ChevronFit` works out the
  sizes from the design's formulas: `K` (even) columns sharing `W`, the outer two `e` wider; `m`,
  the fewest stripe periods a row shifts that make the row `r = m·p / tan α` at least 1" (exactly
  `m·p` at 45°); `s = m·p`; `W1 = s + (Σ columns + (K + 1)·k) / cos α` rounded up to whole strips;
  `N` rows so each column runs `L + 2e` square past its angled end (`c_outer·tan α`) and its slide
  (under `p / sin α`); and each column's slide. Panel 1 is the period repeated, split at strip
  boundaries, flattened to `r` and crosscut into slices `T + 2Δf`; the slices are glued as a
  staircase (`STAIRCASE`, row `i` moved `(i·s, i·r)`), flattened on both faces (`bothFaces`,
  `Δf/2` a face) and ripped along the staircase (`RipAssembly`: the jointing cut, the rips between
  columns and the cut off the far stepped edge). The columns are glued along the board
  (`COLUMNS_MIRRORED_AND_SLID`), every other one turned over and each slid from its first end's
  tip so its stripe crossings meet the column before's at the seam; the ends are trimmed square
  from the middle of the length every column covers. The angle terms use the staircase's own
  direction (from `s` and the rounded `r`), and each one is rounded to the nanometre once.
- `TumblingCubesBuilder.kt` builds stacked cubes in one generation. `CubesFit` works out `N` rows
  `h = L/N` long (kept so the edge `a = 2h/3` stays within 1/2"–2"), `P = a·√3`, `n` periods so
  every row covers `W + 2e` once shifted, the parallelogram blanks (`a·sin 60°` thick,
  `n·a + (n + 1)·k/cos 30° + a/2` wide plus a 1" `FENCE_REMNANT` left against the fence, fence
  advance `a + k/cos 30°`) and the triangle blanks
  (`P` wide, `a/2 + Δp/2` thick, cut on edge); each angle-derived number is rounded once. The
  band is the extra up triangle, then per period a left and a right parallelogram, a down triangle
  (an up one turned end for end) and an up triangle, every piece a bevelled `MilledPart` strip
  (`BevelCut`, through `RecipeWriter.millBevelled`: one blank per side wood, one per triangle). It
  is split by period (`splitPanel` with a half-period `edge`, the first period half a period
  wider), flattened to `h`, crosscut, and the slices are glued with every other row shifted `P/2`
  (`BANDS_SHIFTED_HALF`), centred on the width every row covers.
- `SplitMix64.kt` is the pinned generator behind chaotic: SplitMix64 and `streamSeed` (FNV-1a 64
  of the stream name, mixed with the seed and index). It is part of the file format and never
  changes; `SplitMix64Test` pins its values on the JVM and on Wasm.
- `ShopLimits.kt` is `shopLimitError(recipe, profile)`: the first crosscut, rip or bevel the
  saw can't make (a tilt past `maxBladeTiltDegrees`, or a depth over `maxCutDepth` at that tilt;
  a bevel's `depth`, when set, is how high the blade rises, else the stock's thickness),
  as a `CompileError`; the builders end with `recipeWithinLimits`. Panel and mill lengths are
  raised to `minPanelLength` where they are set, so the extra counts in the lumber.
- `Splits.kt` splits strips into contiguous sub-panels under a width limit, splits mortar panels
  into equal parts, and names sub-panels `1A`, `1B`, ... The split (fewest groups, then the
  smallest widest, the widest narrowest and the leftmost boundaries) is found by binary searches
  over the widths and a feasibility table, not by trying every split, so a chevron's 60" panel of
  500 strips splits at once. An `edge` widens every group by the same amount, for pieces that meet
  along a zigzag (a cubes band's periods), so the split is the one under `limit − edge`.
- The builders check the design first with `PatternFitValidation.kt` (section 5) and read the
  flattening tool from `Flattening.kt` in `core.shop` (section 4).

## 3. The wood catalog

All in [core/.../wood/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/wood/).

- `WoodSpecies.kt` has the species type and its parts: `Rgb` (with WCAG luminance), `WoodTones`,
  `PoreType`, and `Rating`, which is ordered best to worst so the worst of several is the maximum.
- `WoodCatalog.kt` holds the 27 built-in species, from the design table, and `Woods`, which
  merges them with the user's custom species (a custom id never replaces a built-in);
  `withExtra` adds a design's embedded customs whose ids are not known yet.
- `CustomWoodRating.kt` rates a custom species by rule (soft, open pores, irritant, oily) and
  derives latewood and pore tones by darkening a base colour.

## 4. Designs and the shop profile

In [core/.../design/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/design/) and
[core/.../shop/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/shop/).

- `BoardDesign.kt` is a saved design: grain mode, finished size, a pattern and edge treatments.
  `GrainMode` is `EDGE_GRAIN`, `END_GRAIN` or `FACE_GRAIN`, and `GrainMode.rating` picks a wood's
  rating for it (face grain takes the edge-grain one). `PatternKind.kt` lists the pattern kinds and
  the grains each allows (`PatternKind.modes`).
- `PatternSpec.kt` is the sealed pattern type (`Stripes`, `Checkerboard`, `Brick`, `Basketweave`,
  `PixelGrid`, `Chaotic`, `Chevron`, `TumblingCubes`, `Bookmatch`), written to JSON with a `"type"`
  field. A pixel grid's `cells` are palette indices, row by row; a chaotic board saves its `seed`,
  from which every strip and row is drawn; a chevron saves its stripe period, target column and
  `angleDegrees`; tumbling cubes save their top, left and right woods and `targetEdge`; a bookmatch
  saves its wood and an optional `seam` strip (1/8" to 1", `SEAM_RANGE`).
- `EdgeTreatments.kt` holds the edge details and the end-grain `FlatteningMethod`;
  `JuiceGroove.fitsOn(length, width)` says whether a groove leaves wood inside it.
- `StripePresets.kt` fills a strip list (uniform, alternating, mirror, Fibonacci, pinstripe).
- `DesignJson.kt` encodes and decodes design files. It reads `schemaVersion` before anything else,
  so a file from a newer app is reported as such even if its shape has changed. It writes schema 2
  and reads 1 and 2 (a schema 1 file is saved as 2). `WorkspaceJson`
  holds the JSON settings every file shares.
- `ShopProfile.kt` has the tools, allowances and stock thicknesses the build math reads, and the
  saw's limits: blade tilt, cut depth and minimum panel length, and the bandsaw's resaw height
  (null means no bandsaw), kerf and resaw cleanup.
- `Flattening.kt` picks the tool that flattens a long-grain panel (planer, drum sander, or the
  profile's end-grain method) with its allowance and width limit, and `splitLimit` gives the width
  a sub-panel may reach (end-grain panels are also capped by the crosscut). A recipe's
  `FlattenLongGrain` step carries the tool chosen.

## 5. Validation, errors and the cut list

In [core/.../fabrication/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/fabrication/).

- `PatternFitValidation.kt` checks the size ranges and bounds every pattern element before a builder
  fits it (a board 3/4" to 3" thick, a face-grain one 1/2" to 3"; strips and mortar 1/32" to 36",
  cells, bricks and row heights 1/4" to 36"; a pattern only in the grains its `PatternKind.modes`
  allow), so a typo cannot build a board of millions of pieces or overflow the fitting arithmetic; a
  strip that scales below 1/32" fails too (`StripOutOfRange`). A pixel grid has 1 to 144 columns and
  rows, 1 to 8 woods, one palette index per cell, and cells of at least 1/4" (`CellError`s); the
  length its rows make is held to the 6"–36" board range (`OutOfRange("gridLength")`).
- `ChaoticValidation.kt` holds a chaotic board's bounds: 2 to 4 species (`SpeciesCount`), strip
  widths 1/4" to 2" with at least one whole sixteenth from the minimum to the maximum
  (`WidthRangeEmpty`), a shift of 0 to 2" and a row height as for stripes, and the width and shift
  ranges in sixteenths that the builder draws from.
- `ChevronValidation.kt` holds a chevron's bounds: 2 to 8 stripes (`StripeCount`) each 1/8" to
  36", a column of 1/2" to 4" and an angle of 30° to 60° in whole degrees (`AngleOutOfRange`), and
  `chevronStripsFit`, which says when a stripes board's strips carry over to a chevron (a period
  of at most 3"). `PatternFitValidation.kt` also holds the cube edge's bounds, `CUBE_EDGE`, and
  basketweave's: `BASKETWEAVE_CELL` and `BASKETWEAVE_STRIPS` (public, for the editor's buttons).
- `CompileError.kt` lists the reasons a design cannot be compiled. `RecipeFailed` wraps a
  `RecipeError` from a builder's recipe that did not run: a bug the tests catch, never a fault in
  the design.
- `RecipeCutList.kt` has `cutListOf(recipe, profile)`, the parts to mill read from a recipe's `Mill`
  step: each counted `MilledPart` is one row. On an edge-grain top every strip's width is the stock
  thickness (a lamination's two boards are separate parts); on a face-grain top every strip lies
  flat, so its height is; any other part takes whichever orientation needs fewer board feet
  (`PartOrientation` and `cutPart` in `CutList.kt`).
- `CutList.kt` has `CutPart`, `lumber`, which sums board feet per species, and per species and
  stock thickness (`byStock`, the shopping list), with kerf and milling waste (a part no stock fits
  is priced at its thickness rounded up to a quarter inch), and `formatBoardFeet`, which shows them
  to 0.1 BF. Each `CutPart` also keeps its `PartOrientation`, how it may lie in any stock.
- `CutListTable.kt` has `cutListTable(parts, woods, formatter, fromPieces)`, the one written form of
  the cut list (Wood, Qty, Size W × H × L, Mill from, Panels, and a legend). A laminated part says
  "glued from two boards" and a part no stock fits says to laminate or buy thicker stock. A bevelled
  blank's cross-section is shown to the 64th with its decimal. With a lumber plan, `fromPieces`
  (`LumberPlan.fromPieces`) has "Mill from" name the owner's pieces, then the stock for the rest.
  The Lumber tab and the shop packet both show these rows.

## 6. Layout of the finished board

In [core/.../layout/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/layout/).

- `Layout.kt` holds the finished board's face: `BoardLayout` and its `Piece`s, each a polygon in
  board coordinates (`x` along the length, `y` across the width) with species, `Fibre`, the milled
  strip it came from (`sourceStrip`), its texture seed (the panel-1 position), its slice row, its
  role and wood, and the transform from the strip to the board. A face-grain piece also has a
  `FaceFrame`: where the board's top lies in its strip (`depth`), the strip's milled size and its
  heart side, for the texture. `halfTurns` says which pieces lie a half turn from the first piece of
  their strip (a turned row), for the hatching in the arrangement diagram.
- `RecipeLayout.kt` has `layoutOf(run, finished)`, the layout read from a recipe run's board
  assembly, its pieces listed along the length, then across. An end-grain face shows each part's
  shape; an edge-grain or face-grain top shows each part reaching the top of the cross-section as a
  full-length piece across its x-range. Vertices snap to nanometres through one function (`snap`),
  so shared corners still meet, and slivers under a square micron are dropped. Each piece's panel is
  the sub-panel its strip was glued and split into.

## 7. Woodworking warnings

In [core/.../audit/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/audit/).

- `WoodAuditor.kt` holds `audit(mode, finished, run, woods, formatter)`, which returns `Issue`s
  sorted AVOID, WARNING, INFO. It reads the species from the recipe's milled strips and checks
  species suitability for the grain mode (`GrainMode.rating`: face grain takes the edge-grain
  rating, and the warning says "a face-grain board"), Janka spread, colour bleed, end-grain
  thickness and oily woods. A part on the board's face narrower than 1/8" across its whole shape (so
  a triangle's tips do not count) is a thin strip, or a thin mortar line when it is mortar; a part
  turned at an angle (a chevron's stripe, cut on the bias) is measured across its strip's profile
  instead, since glue lines and the trim cut it into slivers far narrower than the stripe;
  `stripIndices` are the parts' source strip ids. A part no wider than the engine's 1 µm tolerance
  is not counted, and on a board whose rows are shifted against its sides (brick, basketweave,
  chaotic, cubes) a part the side trim cut is left to the edge-sliver check. Unknown species ids are
  skipped. A recipe that rips a glued panel (`RipAssembly`) is built in two generations and gets the
  `TWO_GENERATION_CURE` Info. Painted rows from more than 10 distinct panels get the `MANY_PANELS`
  Info.
- `FaceGrainAuditor.kt` adds the warnings only a face-grain board gets: the
  `FACE_GRAIN_KNIFE_MARKS` Info on every one, and `FACE_GRAIN_WIDE_BOARD` for a board showing more
  than 6" wide after the trim, once for each wood and width. A resawn part (half of a bookmatch) is
  left out, since ripping it would undo the match.
- `EdgeSliverAuditor.kt` finds those trimmed side parts (`trimmedSideParts`: a part along a side
  that its strip, placed whole, would reach past) and gives the `EDGE_SLIVER` Info once for each
  kind: a chaotic board names the rows whose shift leaves less than 1/4" of a strip at a trimmed
  side, and any other trimmed piece under 1/8" across is reported as the trim's, its narrowest
  width to the 64th.
- `SanderAuditor.kt` warns of an end-grain glue-up wider than the shop's drum sander, measured
  before the trim and across its narrowest side. It is silent when the sander's width isn't set.
- `LumberWidthAuditor.kt` warns of end-grain parts over 12" wide in the cut list: tumbling cubes
  blanks and strips merged from cells of one wood.
- `EdgeAuditor.kt` holds `auditEdges(edges, finished, formatter)`: a juice groove that does not
  fit the board is a warning (the preview leaves it out). So are a groove deeper than half
  the thickness and an edge profile bigger than half of it.

## 8. Build guide and compiler

In [core/.../guide/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/guide/) and
[core/.../compile/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/compile/).

- `Diagram.kt` holds the guide's model: `Stage` (number, kind, title, steps, callouts, diagram),
  `StageStep` (a `Text` sentence or a `Table` of header and rows; `plainText()` flattens a step
  for tests), `Callout` (a safety `WARNING` or a `TIP`), and `Diagram`, plain shapes in inches
  (boxes, polygons, lines, ring arcs, text and dimensions) with its species `legend`
  (`LegendEntry`) kept outside the drawing. An `Arc` is the growth ring on a face-grain board's
  end, bowing by the board's heart side; its `curve()` is the one every renderer draws, in the ink
  that shows on the wood. Glue-up strip lists, the mill list, chaotic rows, chevron column slides
  and pixel grid panels are tables; a list of one item stays a sentence. Each glue-up carries its
  own dry-fit step, and a build with panels made from panels (basketweave, chevron) names the
  panel a stage cuts, flattens or glues and which panel it uses up.
- `LabelPlacer.kt` has `place(diagram, measure, limit)`: given a `LabelMeasure` (text size, gap,
  tick and ascent), it returns a `PlacedDiagram` of `PlacedLabel`s (an align, the owner it names
  and, when it had to move, a polyline leader that avoids wood, measurements and other labels),
  with bounds grown up and left as well as right and down. The shop packet SVG measures at a fixed
  11 px; the app measures each label once with Compose's `TextMeasurer`. The placer buckets the
  shapes and placed labels by area, so a label is checked only against what is near it.
- `StagePlanner.kt` has `planStages(design, run, ...)`: buying and milling, preparing, one stage
  per run of the recipe's shop steps, then edge details when chosen and the finish.
  `GuideContext` carries the design, the species and the shared wording (species names, panel
  names, tools).
- `RecipeStages.kt` walks a recipe's steps after milling: consecutive panel glue-ups and splits are
  one glue stage, consecutive flattens one flatten stage (a panel glue-up of nothing but flattened
  sub-panels joins them there, with the levelling step), consecutive crosscuts one crosscut stage
  and consecutive rips one rip stage; a glue-up of ripped sticks, a slice glue-up, the final flatten
  and a trim are a stage each. A resaw is two stages (resaw the blank, plane the sawn faces) and a
  book glue-up with its split is one (`BookmatchStages.kt`, with the resaw and opened-book
  diagrams). Stage kinds can repeat (basketweave glues panels twice), and the stages are numbered in
  order. It follows panels by name, and draws the arrangement by placing the run's slices as the
  slice glue-up places them.
- `StepStages.kt` holds one stage template per kind of step, reading plain descriptions
  (`GuidePanel`, `Flattened`, `Cut`, `Arrangement`, `TrimCut`): glue-up, flatten, crosscut,
  arrange and glue (worded by its `ArrangeRule`), the final flatten (always with the
  never-a-planer warning) and trim. A glue-up of several split panels describes each panel's
  sub-panels in turn, numbering strips within the panel; `GlueSteps.kt` words those strips (a
  table, or a sentence for one strip), the dry-fit against the table or tables, the mortar, and a
  face-grain glue-up's alternating heart sides (`ringStep`).
- `PanelRows.kt` reads painted rows from the slice glue-up (a row's slices share one transform; a
  row is turned when it is a half turn from its panel's first row) and words them as
  "Panel 2: rows 2, 3, 7, 8, with rows 3 and 8 turned 180° end for end." It also reads a chaotic
  board's rows (`RowDraw`: turned or not, and the shift from centred, read from the row's
  transform) and lists them one by one: "Row 2: turned 180°, shifted 15/16" left."
- `PieceStages.kt` holds the second generation: `RippedPieces` reads rips and the glue-up of the
  sticks they make from the run, and its templates rip the sticks (fence at the stick width, the
  riving-knife warning) and glue panel 2 (sticks turned in turn, glued flat with cauls and sanded
  flush, never flattened), with the stick-turn diagram.
- `ChevronStages.kt` holds a chevron's own stages, which `RecipeStages` asks for first:
  `ChevronPieces` reads the staircase glue-up, its flattening on both faces, its rip and the
  column glue-up and trim from the run, and the templates word them, every angle-derived number
  (shift, row depth, `W1`, fence settings, slides, the first trim cut) through `formatPrecise`.
  `ChevronDiagrams.kt` draws the staircase from above (with the rip's cuts dashed, for the rip)
  and the column glue-up with the turned-over columns hatched.
- `CubesStages.kt` holds tumbling cubes' own stages, which `RecipeStages` asks for next: a `Mill`
  with bevelled parts is the `RIP_BEVELS` stage (the tilt, each blank's offcut and fence advance,
  the closing check "after 8 strips, the band should measure …", and the triangles bevelled on
  edge), and the glue-up of bevelled pieces is the band (its sub-panels by period, measured at
  their widest, and registered as panels so the flatten and crosscut stages find them).
  `CubesDiagrams.kt` draws the blanks' cross-sections with the cuts dashed, and the band with its
  sub-panels drawn apart along their zigzag. The shifted rows are worded in `StepStages.kt`
  (`BANDS_SHIFTED_HALF`, the shift and the block's width through `formatPrecise`), and their
  ragged sides, like those of every pattern that shifts its rows, are trimmed "measured from the
  outermost tips" (`SideTrim`).
- `BoardStages.kt` writes the whole-board stages: buying and milling (a bevelled blank's sizes to
  the 64th), preparing, edge details (groove, corner radius, profile, grips) and finish (feet
  last).
- `StageDiagrams.kt` draws the glue-up cross-sections, the crosscut side view with one dashed line
  per slice, and the arrangement from above at the glue-up size, so shifted rows show ragged and
  rotated rows are hatched; a piece that is not a rectangle is drawn as a polygon. The stick-turn
  diagram is panel 2's cross-section with the turned sticks hatched. A face-grain board's end in
  the glue-up, and in the opened book, carries its ring arc (`GuideStrip.heartUp`).
- `PieceCuts.kt` is how one planned piece of rack lumber is broken down: `cuttingSteps`,
  `leavesText` and `cuttingDiagram`. The steps (`CuttingStep`, a line with lines under it) go one
  operation at a time over all the sections (`StepWriter`), and name each strip by its letter
  (`stripLetters`) where it is ripped. After the rips they name the label for each edge offcut worth
  keeping (`OffcutLabels.kt`), from `LabelledLeftovers`. The diagram is the piece's wide face:
  sections from the left, then the end left over, leftovers hatched and waste without a fill. Across
  the board, `Across` keeps everything in proportion and stretches it when strips are too narrow for
  their letters; along it, `Along` shortens the longest stretches of a long board, a longer one
  always drawn longer, and marks them broken. Strips' letters are at their left ends. `Room` is what
  the texts leave for the board and need on it. Nothing may assume where on the board its label is
  pencilled. It is here because it reads `core.stock`, which never reads the guide.
- `LumberGuide.kt` is `CompiledDesign.withLumber(plan, woods, profile, f)`: the same design, its
  milling stage naming the strips each piece gives ("Cut strips E, F and G from WAL 14, by its steps
  under "From your lumber"."), or what stock to buy. How to cut a piece is only in its own
  `cuttingSteps`, because parts may share a crosscut. A `MillRow` is copies of one part from one
  source, so a part is split where its copies come from different places, or where some of them are
  cut already: those rows only say so ("Strips E and F are already cut, from WAL 14."). A plan with
  no pieces gives the same design back.
- `StageDiagramSvgBuilder.kt` turns a `Diagram` into a self-contained SVG string, polygons as
  paths. Numbers are written by hand so the JVM and Wasm give identical text.
- `DesignCompiler.kt` runs the whole pipeline. It adds the design's embedded custom woods and
  checks every species id; the pattern's builder (`builderFor`) fits the pattern and writes its
  recipe (`BuildResult`); the engine runs that recipe once; and the layout (at the size reached),
  cut list, lumber, stages and warnings (wood and edge) are all read from that one `RecipeRun`.
  `CompiledDesign` holds the design, the build, the run and what was read from it; a design that
  cannot be built gives `CompileResult.Failed`. `CompileError.message` gives each error as one
  sentence in the user's units.

## 9. Grain textures

In [core/.../texture/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/texture/).

- `GrainTexture.kt` holds `TextureSpec`, `GrainTexture.render(spec, width, height)` (ARGB,
  row-major) and `textureSeed(speciesId, seedIndex, laminationIndex)`. End grain draws
  warped rings around a pith 2 to 6 inches off the piece, with pores for open and semi-ring woods;
  long grain draws wavy lines along X. A face-grain piece's spec carries its `FaceFrame`, and its
  long grain also shows the rings its face cuts (`CathedralFigure.kt`): cylinders about a pith on
  the strip's heart side, 3" to 8" beyond its face and up to half its width off centre, tapering
  along the length, so the rings spread into arches over the pith and bunch into lines at the
  edges. A strip under 1/2" wide shows plain long grain instead, as rings crossing it would look
  like butt joints. All but the depth and the heart side come from the seed, so a bookmatch's
  halves cut the same rings. Everything is hand-written hash noise, so JVM and Wasm agree. A
  turned piece's turn is applied by whoever draws the texture.

## 9a. Wood suggestions

In [core/.../palette/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/palette/).

- `Lab.kt`: `Rgb.toLab()` (sRGB gamma-decoded, XYZ under D65, CIELAB) and `Lab` with `chroma` and
  `hueDegrees`.
- `TouchWeights.kt`: `touchWeights(layout)` reads which wood roles touch from the compiled board, by
  overlapping collinear piece edges (collinear to 1 micrometre, grouped by direction then offset),
  and weights each `(min, max)` role pair by shared boundary length, normalised to sum 1.
- `Scoring.kt`: the thresholds and the clarity, harmony and score formulas, plus the reason and
  aging note texts. `Interchangeable.kt` finds roles that can swap woods (a checkerboard's two) so
  mirrored suggestions count once. `PairRules.kt`: the hard rules between two roles (touching woods
  differ, bleed, Janka spread, cube order, contrast floor).
- `SuggestWoods.kt`: `suggestWoods(SuggestRequest)` gives up to four `Suggestion`s per page. It is
  exhaustive for three roles or fewer and greedy above that, tries a looser tier when a stricter one
  finds nothing (low contrast, then pins only, which relaxes the rules only between two pinned
  roles), keeps suggestions apart by half the roles, and breaks ties by the joined wood ids, so it
  is deterministic. `SuggestRequest.only` limits the roles that are not pinned to some woods.

## 9b. The lumber rack

In [core/.../stock/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/stock/). The
owner's lumber, as the [phase 2c design](phase2/phase-2c-lumber-rack-design.md) describes, and the
matching of a design's strips to it, from the
[phase 2d design](phase2/phase-2d-boards-from-lumber-design.md), which a board's
Lumber tab shows (section 18).

- `StockPiece.kt`: `StockPiece` (a never-changing `id`, its pencil `label`, wood, `PieceSize`,
  location, price per board foot in hundredths, parent, removal), `PieceThickness` (`Rough` by grade
  or `Surfaced` as measured). The rough edge allowance and the shortest piece worth keeping are
  `ShopProfile` fields, edited in the Shop screen's Allowances. `PieceSize.usable` gives what can be
  milled: a rough piece at the profile's surfaced thickness for its grade, less the rough edge
  allowance on its width. `PieceSize.text` words a size. `boardFeet` has no milling waste (rough
  from the grade, surfaced from the measured thickness); `valueOf` rounds half up to a hundredth;
  `errors` holds the entry bounds.
- `PieceLabel.kt`: `PieceLabel`, a wood code and a number path written `WAL 14.1`, sorted by code
  then numerically; `WoodCodes`, the catalog's fixed three-letter codes (pinned by a test, since
  they are pencilled on boards) and the two- or four-letter rule for custom woods, so a later
  catalog code can't clash with one, with `propose` for a custom wood's first code.
- `Rack.kt`: `Rack`, every piece ever entered plus custom codes and the settings. Pieces are never
  deleted, only marked removed, and a new number is one more than the highest ever used, so no
  label is handed out twice; there is no stored counter. `add` (several alike, consecutive labels),
  `edit` (never the wood or label), `cut` (the marked piece keeps its label, leftovers become
  children `WAL 14.n`, nothing bigger than its parent), `nextChildren` (the labels those get, which
  the cutting steps name beforehand), `remove`, `restore`, `keepAnyway`;
  `relabelDone` once a new label is on the board; `handedOut` (every label a piece has or still has
  pencilled on it), `inRack`, `duplicateLabels` and `totals` (board feet and value per wood and in
  all, removed pieces left out). `cut` and `remove` refuse a piece a board holds, and `restore`
  brings a piece back free.
- `RackJson.kt`: `RACK_SCHEMA_VERSION` (bumped by every field change, so an older app refuses a
  newer rack instead of saving it back without the new fields) and `StockPieceSerializer`, which
  writes a piece's size fields flat beside the others. `Rack` refuses two pieces or two boards with
  one id, the only thing that makes a rack file unreadable; duplicate labels, missing parents, sizes
  outside the entry bounds, and boards naming pieces or strips that aren't there all load. A section
  with no strips is left out.
- `PieceCheck.kt`: the keep-or-toss check. `checkPiece` says, for edge, face and end grain in that
  order, what boards a piece can make (`KindFit.Fits`, with the wood's rating for that grain) or
  why it can't (`FitFailure`), then a `Verdict`. It reads the cut list's rules rather than copying
  them: `GrainMode.partOrientation()` (how a part lies in its stock, in `CutList.kt`),
  `GrainMode.thicknessRange`, `LENGTH_RANGE`, `BLOCK_RANGE` and `longGrainFlattening`, so a piece
  the check calls usable is one the cut list could cut from. A piece under
  `NARROWEST_WORTH_KEEPING` (3/4") is not worth keeping though a board could use it. The plan asks
  the same check which leftovers count as saved (`LeftoverRules.keeps`).
- `PieceCheckText.kt`: the verdict's headline and lines in the owner's units, and `KindFit.text`
  for one kind's line.
- `StripNeed.kt`: `StripNeed`, one copy of a cut list row, with `stripsOf` and `partsOf` between the
  two, and `fits`, whether lumber of a size can give the strip. How it may lie comes from the row's
  `PartOrientation`.
- `LumberPlan.kt`: `planLumber(strips, pieces, profile)`, a pure function giving a `LumberPlan`: the
  sections to crosscut from each piece, the strips to rip from each, and the strips not placed. The
  caller leaves out removed pieces. Each wood is laid out by itself: `BestLayout.kt` starts from
  `GreedyLayout.kt` (longest strips first, each where it wastes least) and has `LayoutSearch.kt` try
  the layouts of two pieces at a time. Then `LayoutTable.kt` finds the best of all, by how many
  strips of each size (`StripAmounts.kt`) a piece gives: `BoardCutter.kt` cuts one piece in every
  way worth it, in sections from `SectionChoices.kt`. With too many sizes `LayoutSearch.kt` tries
  what it can, and `PartialLayout.kt` is where it has got to. That is the `QUICK` search. Woods it
  doesn't settle are searched on, up to `LONG`: `WoodSearch.longer` has the table lay out afresh the
  strips of up to four pieces at a time. Both are bounded in steps, not time. `searchLumber` also
  says whether every layout was considered, for tests only. The search tells of each piece as it
  tries it (`PlanWatch`). Screens plan through the app's `LumberPlanner`, which stops when its
  callers are cancelled.
- The plans are tested on boards as owners make them: `RealDesigns.kt` in the tests has every
  pattern at every suggested size, custom sizes, changed patterns and other shops, and
  `RealRacks.kt` four racks for each. `RecordedPlans.kt` is a table of what each plan scores, which
  `RealDesignsTest` compares exactly, so a better plan fails it too. It says how to write it again
  on purpose. The few that take seconds are in `SlowPlansTest`, on the JVM only.
- `LayoutScore.kt`: `BEST_LAYOUT_FIRST`, the rules for the better of two layouts in one comparator,
  and `LeftoverRules`, how wood used up is measured. Reorder the rules there.
- `Leftovers.kt`: `leftovers(size, sections, profile)`, what a piece leaves once its sections are
  cut: the end, at the piece's own thickness and width, and an edge offcut per section, surfaced at
  the thickness the section was planed to. Anything below the smallest piece size is dropped.
  `Rack.leftoversOf` adds the labels (`LabelledLeftovers`) for a whole plan, by planned piece, or
  for one of them: the piece's own for an end of 1" or more, and the next children's, in the
  sections' order, for the offcuts that `LeftoverRules` keeps. `Rack.nextChildren` gives them, here
  and when `Rack.cut` hands them out. A cut already recorded has none for its offcuts, which are in
  the rack by then. A board's plan can have a piece more than once, so nothing goes by the piece's
  id.
- `Shopping.kt`: `shoppingFor(strips, profile)`, what to buy for the strips not placed: the cut
  list's board feet (`lumber`), and for each wood and thickness the smallest board that gives all of
  its strips. A rip wider than `WIDE_LUMBER` names no width, since that part is glued up.
  `boardText` says that board, rounded up to the next 1/4" or 5 mm (`formatAtLeast`).
- `CutListPlan.kt`: `planStripsQuickly` is `planStrips` without the longer search, and `isSettled`
  says when the longer one can't place more strips. `planStrips(strips, pieces, profile)` is the
  plan of all of a design's strips, or of those a board is missing, with what is left to buy. The
  Lumber tab, packet, library and wood suggestions all use it, so they agree about a board.
- `LumberText.kt`: what the Lumber tab and the packet both say of a board's lumber: `stripCount`,
  `canGiveText` and `notPlannedText`.
- `BoardBuild.kt`: `BoardBuild`, a board in progress or built, kept in `Rack.builds`: the strips it
  needs, a `BuildPiece` for each claim, live or lost (`LostReason`), and a `BuildCut` for each time
  a piece was cut for it. A cut keeps all that was sawn (`sections`), the strips as they were needed
  then, for its drawing and steps, and which were `spoiled`. Its `claimedAtMillis` is its claim's,
  which no other claim of the board on that piece has (`claimTime`). A claim's `pieceCutAtMillis` is
  its piece's `cutAtMillis` when it was claimed, and they differ once the piece has been cut since.
  A board can claim the end of a piece it has cut. Read with `buildOf` (a design's board), `claims`
  (which board holds a piece; the one started first, if two claim it), `unclaimed`, `missing`
  (strips held by no cut and in no live claim) and `planOf` (the plan a board is held to, where a
  piece is there once for each cut and once for a claim).
- `CutStrips.kt`: which strips a board has on the bench. `cutStrips` is every good one, also one it
  doesn't want now, `heldStrips` and `held` (of one cut) the wanted ones, and `numbered` gives a
  changed strip list the ids of the strips there are. A cut strip is held only if it serves for the
  board's strip by that id (`StripNeed.canLieAs`), since two devices can give one id to two strips.
- `Builds.kt`: what happens to a board: `start`, `claim`, `changeStrips`, `release`, `recordCuts`,
  `stop` (`stopAll` for a deleted design) and `markBuilt`. Each checks everything first and throws
  `IllegalArgumentException` rather than change part of the rack. Plan again is `changeStrips` and
  then `claim`, in one change, with a plan made on a copy of the rack before it. `changeStrips`
  releases the claims and keeps the cut strips that match in wood and size and could lie as they
  were cut, by their ids, so a strip's id is not its place in the cut list.
- `ClaimFit.kt`: whether claimed strips can still be cut. `releaseMisfits` looks only at the piece
  just edited or removed, and `claimsFit` at all that a board claims, in the shop as it is now.

## 10. Shop packet

In [core/.../packet/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/packet/).

- `ShopPacketExporter.kt`: `html(compiled, woods, profile, formatter, lumber)` returns one
  self-contained page (inline CSS with `@media print`, inline SVG): cover with a flat top-view board
  drawing in raw species colours (`BoardDrawing.kt`: a `<rect>` per rectangular piece, a `<polygon>`
  otherwise), issues, shopping list, cut list (from `cutListTable`), each stage with its diagram,
  and the shop settings, whose bandsaw rows are written to the 64th. `defaultFileName(name)` gives
  `"<name> - shop packet.html"`. All text is escaped.
- `PacketLumber.kt`: what the rack gives of the board. With a piece planned, the packet adds "From
  your lumber" (each piece's size, place, diagram, steps and leftovers) before a shopping list of
  only the rest, left out when that is nothing, and its guide names the pieces. Cuts that are made
  are left out. What free pieces could give a board in progress (`offer`) is named there and is not
  on the shopping list, which says what is on it although the owner has the wood (`notPlanned`).
  With no piece planned or offered it is otherwise the same packet as without lumber.

## 10a. Combining two devices' changes

In [core/.../sync/](../core/src/commonMain/kotlin/com/gindin/graincraft/core/sync/): pure functions
that take the version two devices last agreed on and what each has now. The sync
engine (12a) calls them. They give the same answer whichever device is asking.

- `FieldCombine.kt`: `combineFields` works on a file's JSON, field by field. An absent field is
  never a change, because an older app drops fields it does not know. `SHOP_TABLES` names the shop
  profile's fields combined entry by entry; a test fails if the profile gains a table that is not
  listed.
- `ListCombine.kt`: `combineItems` does the same for a list of objects with ids, such as custom
  woods.
- `RackCombine.kt`: `combineRacks` combines two racks piece by piece, then gives every piece a label
  of its own, parents before children: the piece added first keeps a label, the other gets one that
  neither side has handed out and remembers its pencil mark in `relabelFrom`. Codes of custom woods
  are settled the same way. A piece's labels and marks only go up, so an old copy never wins.
- `TwoCuts.kt`: what cuts say of a piece that both sides have. The later cut tells its size. If both
  cut it while apart, which shows in the times and in what the cuts left, it is flagged with
  `checkLeftovers` and stays in the rack while either side has some of it left. A flag is kept until
  a side that has seen every cut clears it. A side that has all that the other's cuts left knew of
  them (`knewOfBoth`), so nothing is flagged, and it also tells whether the piece is in the shop. A
  piece that one cut used up is in the shop if either side put it back. With nothing agreed, a side
  with the only cut is right.
- `BuildCombine.kt`: `combineBuilds` joins the boards: every cut is kept, a claim goes only when it
  was cut, and a board when it was stopped on one side, unless the other has since recorded a cut
  for it or marked it as built. `settled` then decides what two boards both want, the same on every
  device: one board for a design unless several have cuts, one board for a piece, one place for a
  strip, and why each other claim was lost. `combineRacks` applies it last. With three devices
  apart, which board holds a piece can depend on who syncs first, but never what was cut:
  `BuildCombineRandomTest` checks both. `TurnsRandomTest` has devices sync in turns and go on,
  now and then without hearing that an upload arrived, and checks that no piece cut apart loses its
  flag and none in the shop goes without one.
- `DesignCombine.kt`: `combineDesign` settles one design from where it is on each side (`Live`,
  `Trashed`, `Gone`) or keeps both boards. `sameBoard` ignores the save counters, and `copyName`
  names the copy for its device.

## 11. App theme

In [app/.../ui/theme/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/theme/).

- `GrainCraftTheme(dark, content)` applies the light or dark colour scheme (warm walnut and maple
  tones, every role set), `GrainCraftShapes` (4 / 8 / 12 / 16 / 28 dp), the type scale from
  `Type.kt` and `LocalRatingColors` (recommended, caution, not suitable, each with an on-colour).
  `ThemeChoice` is the System / Light / Dark setting. `Spacing` holds the 4 / 8 / 12 / 16 / 24 dp
  steps; `primaryButtonColors()` and `quietButtonColors()` style the two button weights.
- Fonts (Noto Sans Regular and Bold, with `OFL.txt`) are in
  [composeResources/font/](../app/src/commonMain/composeResources/font/); icons are Material Symbols
  vector drawables in [composeResources/drawable/](../app/src/commonMain/composeResources/drawable/)
  (`Res.drawable.ic_*`).
- `ThemeTest` fails on low contrast, small text, a missing bundled font, an icon that does not
  decode, or a `Color(0x`, named colour or `fontSize =` in any screen file outside `ui/theme/`,
  `ui/preview/` and `ui/diagram/`.

## 12. Workspace storage

In [app/.../data/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/data/) (interface,
`AppSettings`), the same folder under `jvmSharedMain` (`FileWorkspaceStore` and the files it is made
of, which the desktop and Android share) and under `desktopMain` (`AppDataRoot.kt`).

- `WorkspaceStore` is everything the app keeps on disk: designs, a 30-day trash, shop profile,
  custom woods and settings. `FileWorkspaceStore` keeps `designs/<id>.graincraft.json`,
  `trash/<id>.graincraft.json` (trash time is the file's modified time), `shop-profile.json`,
  `custom-woods.json`, `settings.json` (units and precision) and `device.json` (theme and window,
  which belong to this device; until it exists they are read from `settings.json`) under
  `appDataRoot(...)` (`%APPDATA%\GrainCraft Studio` on Windows, the XDG folder elsewhere). Each
  `SettingsFile` has its own schema version (the shop profile is at 2); an older file reads with
  defaults for new fields.
- Every write goes to `<name>.tmp` and is renamed over the target. A design file that does not
  parse, or was made by a newer version, is listed as `Unreadable` and never overwritten
  (a save of the same design first renames a damaged one to `<id>.unreadable-<millis>.json`); trash
  and restore refuse to replace an existing file. A design is identified by its file name: a file
  whose id does not match its name (a copy made by hand) is listed as `Unreadable`, and a save
  never replaces a file holding another design. `isValidDesignId` says whether an id can name a
  file.
- `SettingsFile.kt` (`jvmSharedMain`) writes the profile, settings and custom woods as
  `{"schemaVersion": 1, ...}` (custom woods under `"woods"`); a file without a version, or a bare
  woods list, is version 1. A file that cannot be read or was written by a newer version is
  renamed to `<name>.unreadable-<millis>.json` before defaults load, and a sentence for the user
  goes to the store's `StoreNotices`, which `App` shows once in a snackbar.
- The rack (`RackStore`, which `WorkspaceStore` extends, and `RackLoad`) is `rack.json` and is the
  exception to that rule: setting it aside would start an empty rack that hands out labels already
  pencilled on boards. `loadRack` gives `Ready`, `Newer` (never written, renamed or set aside) or
  `Unreadable` (left in place, so it stays locked across restarts); `saveRack` refuses either,
  combines with what a sync wrote meanwhile, and only `startNewRack`, which the owner chooses,
  renames an unreadable file to `rack.unreadable-<millis>.json`. `SettingsFile.isNewer` tells newer
  from unreadable. `Disk.write`, which every save and sync goes through, first copies a rack of an
  older schema to `rack.schema-<version>.json` (`keepOlderRack`), once, so that the owner can go
  back to the older app. An older rack also makes the rack last agreed with an account count no
  longer (`SyncState.beside`): when the sync state is loaded, and here before the older rack is
  replaced (`forgetNewerThan`).
- A sync may change a file while a screen holds an older version. `outsideChanges` counts what syncs
  have written, and every save can name the version it is `basedOn`. For the settings files the
  store then combines both changes and returns the result; `saveDesign` writes nothing and returns
  false.
- `StoredValue` is the shop profile, custom woods or settings in memory: read again after each
  outside change, saved in order, and never replaced under an edit that is still to be saved. One
  that can't be read or saved is told through `StoreNotices.attempt`, and an unsaved change is
  saved with the next one.

## 12a. Syncing

In [app/.../sync/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/sync/). Nothing starts
it yet; signing in and Google Drive come next.

- `SyncEngine` compares three things for each file: this device's (`SyncedFiles`), the provider's
  (`RemoteFiles`) and what both last agreed on (`SyncState`). `DesignSync` handles a design,
  wherever it is, and `SettingsSync` the app's own files. It applies a change here first, then
  uploads, then remembers, so a sync that is interrupted is picked up by the next one. The rack goes
  before the custom woods, because a wood deleted on one device stays while a piece in the rack is
  that wood.
- `RemoteFiles` is all a provider has to implement: list, read, write and delete.
- A provider that cannot refuse a write over a changed file gives each file a history of write ids.
  `Agreed.commonBase` uses it to notice that this device's upload was overwritten.
- If the folder or every board in it is gone, the engine changes nothing and says `FolderMissing`.
- `FileWorkspaceStore.synced` (`DiskSyncedFiles`) is the data folder as the engine sees it, under
  the store's own lock (`Disk`), which reading the library takes too: Windows refuses to replace a
  file that is open. The engine's memory is in `sync/`, one file per account.
- `SyncSchedule` says when: at the start, 5 s after the last save, every 5 minutes, after growing
  gaps while the provider cannot be reached, and for at most 5 s on closing. It first claims the
  folder (`claimFolder`, a lock on `sync/lock` that the system drops if the app crashes), so only
  one running copy of the app syncs it. `SyncScheduleTest` drives it with virtual time.
- The copy the engine makes of a board changed on two devices has an id made from its contents
  (`conflictCopyId`), so an open editor finds the copy of its own version and carries on with it.
- Tests use `InMemoryRemote`, which can fail at any call and run code between a write's check and
  its effect. `SyncRandomTest` mixes edits, deletions, failures and overlapping syncs on three
  devices.

## 12b. Signing in

In [app/.../sync/auth/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/sync/auth/) and the
same folder under `desktopMain`. The Storage card in Settings offers it.

- `BrowserSignIn` opens Google's page in the user's browser, waits up to five minutes for the answer
  on `LoopbackListener` (a port on `127.0.0.1`, which refuses an answer without the right state),
  and proves with PKCE that it is the one who asked. It stores nothing: the caller does, once it has
  read the Drive folder.
- `AccessTokens` gives each call a short-lived token and renews it from the stored sign-in. When
  Google no longer accepts that, it says `RemoteProblem.SIGN_IN` without asking anyone again.
- `SystemTokenStore` keeps the sign-in in the Secret Service (`SecretService`, through libsecret) or
  Windows' Credential Manager (`CredentialManager`), both called through JNA, or else in
  `sync/<digest>.sign-in`, which only the user can read. `RealPasswordStoreTest` uses the computer's
  own store, so it runs only with `GRAINCRAFT_TEST_PASSWORD_STORE=true`, as the Windows jobs do.
- A `Secret` never prints itself, and a `RemoteException` never holds what the provider answered.
- `CloudClients` is generated by `app/build.gradle.kts` from `GRAINCRAFT_GOOGLE_CLIENT_ID` and
  `_SECRET` in the environment or `local.properties`; `google` is null in a build without them.

## 12c. Google Drive

In [app/.../sync/drive/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/sync/drive/).
`desktopStorageHost` and `androidStorageHost` make the `GoogleDriveFiles` (section 12d).

- `GoogleDriveFiles` is the `RemoteFiles` of the app's folder. Drive never refuses a write over a
  changed file, so it looks at the file just before, and the engine checks the history afterwards.
- `DriveTree` turns Drive's items into paths. Folders are known by a mark in their `appProperties`
  and not by name. When two devices make the same folder or file at the same moment, the older
  counts, the contents move into it, and the spare goes to Drive's trash (a folder once it has been
  seen empty and is ten minutes old).
- `DriveApi` makes the calls. A refused token is renewed once. A busy Drive is asked again up to
  three times with growing pauses, but a change that failed on Google's side is left to the next
  sync, because it may have been made.
- `RemoteFilesContract` holds what the engine needs of every provider. It runs against
  `InMemoryRemote`, against `FakeDrive`, and as `RealDriveContractTest` against Google itself when
  `GRAINCRAFT_TEST_GOOGLE_CLIENT` names an OAuth client's JSON file and someone approves the
  sign-in.

## 12d. Choosing where data is kept

In `app.sync`, with the card in `ui/settings/`.

- `Storage` connects, leaves and names the device; its `state` is what the Storage card shows. The
  sign-in is kept only once the folder has been read and the owner has agreed to what
  `SyncEngine.previewJoin` found. It asks when both sides have boards or rack pieces, or the shop
  setups differ. An account this device joined before goes on without asking. Leaving deletes
  nothing but the sign-in.
- `Syncing` runs the engine and its schedule for one account at a time. `Main.kt` starts `Storage`
  before the window opens and awaits `syncing.finish()` when it closes.
- A change `Storage` or `Syncing` can't save is told through `StorageHost.notices`.
- `StorageHost` is what a computer provides: its files, password store, device settings (in
  `device.json`) and the `CloudProvider`, which is null in a build without Google's values.
  `StoreStorageHost` is the real one, made by `desktopStorageHost` or `androidStorageHost`, and
  `FakeStorageHost` the one in tests.
- `StorageCard`, `JoinDialog`, `StorageText`, `SyncNotice` and `FieldText` hold every word the owner
  reads. `fieldValues` shows two lengths fine enough to tell apart, whatever the chosen precision.
- `App.kt` turns each `SyncEvent` into a store notice, except a copy of the open board, which its
  editor announces.

## 13. App shell and Settings

In [app/.../app/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/) and
[ui/settings/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/settings/).

- `platform/Platform.kt` holds the platform interfaces: `FileDialogs` (open a design file's text,
  save text to a chosen path, returning a `SaveResult`: `Saved(path)`, `Cancelled` or
  `Failed(reason)`, never throwing), `ExternalBrowser` (open a file or folder with the desktop's
  apps) and `Clock`. `desktopMain/.../platform/DesktopPlatform.kt` implements them with FileKit and
  opens files with `xdg-open` on Linux and AWT's `Desktop.open` on Windows and macOS.
- `AppGraph` carries the store, dialogs, browser, clock, id source, the `ArgbImageFactory` for
  grain textures and `compute`, the dispatcher the library compiles on (tests pass an immediate
  one); `Main.kt` builds the real one, tests build one from `testutil/FakePlatform.kt`
  and `FakeWorkspaceStore.kt`.
- `App(graph)` creates the `SettingsViewModel`, picks light or dark from the theme setting,
  provides `LocalUnitFormatter` (in `ui/LocalUnitFormatter.kt`) and shows `AppScaffold`: the
  `NavigationRail` with the five `Destination`s (`Destination.kt`, with their icons and test-tag
  names) and the current screen beside it. Each screen brings its own top bar.
  `ShellNavigation` holds the last 20 places visited (a `Place` is a destination, or a design in its
  editor) and the shortcut requests, and makes every way out of the editor await its `finish()`
  first, which keeps it open while a change can't be written. Choosing Designs from another page
  returns to the design left open there; choosing it in a design goes to the list. `AsLeft` keeps
  each place's `rememberSaveable` state (the results tab, the open pieces, the scrolling) while the
  app runs. `back()` and `forward()` skip a design that is gone, and give way to anything asked for
  while they read the disk. Nothing else is followed while the open design is being written; that
  the design has gone is kept, and acted on afterwards. They and the shortcuts for a new design and
  the wood search do nothing while a dialog or menu is open, which `Overlays` learns from the
  window's navigation events.
- `SettingsViewModel` loads `AppSettings` once and saves every change in order. `SettingsScreen`
  shows units, precision (disabled for metric), theme, the Storage card (section 12d), and About.
  `AppInfo.VERSION` is generated from `version.properties` by the `generateAppInfo` Gradle task.
- `Main.kt` restores the window's position and size from `AppSettings.window` (ignored when it is
  on no screen, see `restorablePlacement`). Closing the window runs
  `AppController.prepareToClose` (section 19) before it exits.
- Screenshot goldens live in [app/screenshots/](../app/screenshots/); `ShellScreenshotTest` renders
  `AppShell` at 1280 × 800 with a fixed version so goldens do not change with releases.

## 14. Designs library

In [ui/library/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/library/) and
[ui/preview/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/preview/).

- `LibraryViewModel` lists the store's designs, compiles each with `DesignCompiler` for its
  thumbnail and summary, and offers `create`, `rename`, `duplicate`, `delete` / `endUndo`,
  `importFile` (a clashing id gets a new id and " (imported)", an id that cannot name a file gets
  a new id) and `exportFile`. `LibraryWork` runs the actions one at a time, turns any failure into
  "Couldn't <action>: <reason>" in `LibraryState.message`, and compiles the list on
  `AppGraph.compute`, off the main thread. `inputsChanged()` (called by `App` when the woods,
  profile or units change) waits 300 ms for the changes to stop and skips the rebuild when they end
  where they began.
- `PatternKind` (`PatternKind.kt`) and `defaultPattern(kind, woods)` live in `core.design`
  (`PatternConversions.kt`, with `convertPattern` and `PatternSpec.woodIds()`;
  `BookmatchConversion.kt` makes stripes' first wood a bookmatch and a narrow accent its seam);
  `NewDesign.kt` has `startingPattern(kind)`, which gives `defaultPattern` the woods a new
  design starts with (the editor reuses it). Default tumbling cubes take the distinct woods from
  lightest to darkest by their catalog colour, and a cubes band (one and a half edges) carries
  across as a row size.
- `LibraryScreen` is the card grid (`LazyVerticalGrid`) with the card menu, rename dialog, the empty
  state and the Undo snackbar; `NewDesignDialog` asks for name, grain (edge, face or end), pattern
  and size; core's `suggestedSizes(mode)` (`NewDesign.kt`), which `sizePresets` offers with a custom
  one, gives face grain its own, thinner sizes, which the default shop can stripe or bookmatch; a
  grain enables only the patterns whose `modes` include it, and picking one that can't make the
  chosen pattern moves the choice to stripes. The custom thickness follows core's
  `thicknessRange(mode)` (`core.fabrication.ThicknessRange.kt`, which validation uses too), so face
  grain allows 1/2". Unreadable files show as "Can't open" cards.
- `LibraryPlanner` (`LibraryLumber.kt`) plans each listed design from the pieces no board holds, on
  `AppGraph.compute`, after the cards show, each as if it were the only one.
  `LibraryViewModel.lumber` has the results by design id, and a card says "You have the lumber" or
  what is short (`shortText`). The planner runs again when the designs, the rack or the shop profile
  change. Every design gets the quick search first. One that is short, though a longer search might
  place more, has no result until that is done, one design at a time, so a card never says "Short"
  of a board whose Lumber tab has everything. It uses the compiled designs it has, and drops what
  was planned for anything earlier at once; a design listed again with the same cut list keeps its
  result. The desktop's "Can build now" chip (`CanBuild.kt`) shows while the rack has lumber, and
  the planner keeps its choice. `alsoPlannedBy(id)` tells an open board which other designs plan on
  each piece. A design whose board is in progress (`LibraryPlanner.builds`) isn't planned: its card
  says "In progress", and it is not under Can build now. A built one is planned as any other,
  because it can be built again, and its card says "Built" with the date above whether there is
  lumber.
- Deleting a design whose board is in progress asks first (`LibraryDialogs.kt`), and releases the
  lumber once the design is in the trash. Undo brings back only the design.
- `ui/preview/FlatBoardDrawing.kt` draws a compiled layout from above in each species' raw colour;
  `DesignThumbnail` uses it; the editor uses `BoardPreview` beside it.
- `App` keeps the open design's id and shows the editor for it (see section 18), and purges the
  trash once at start.

## 15. Woods and Shop

In [ui/woods/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/woods/),
[ui/shop/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/shop/) and
[ui/components/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/components/).

- `AppShell` owns one `WoodsViewModel` and one `ShopViewModel`; their `woods` and `profile` flows
  feed the library and the editor, and the library refreshes when either
  changes so thumbnails follow.
- `WoodsViewModel` loads the custom woods, keeps the search text and `WoodFilter` set, exposes the
  narrowed `visible` list, and saves on `saveCustom` / `deleteCustom`. `deleteBlockedReason` refuses
  deleting a custom wood that pieces still in the rack use (or when the rack can't be read), because
  a piece keeps only its wood's id; the Woods screen's delete dialog shows the reason instead of
  Delete.
- `WoodsScreen` is a `LazyColumn` of expandable rows (swatches from `ui/preview/ColorSwatch`,
  rating chips in `LocalRatingColors`, flag icons with tooltips). `CustomWoodDialog` adds or edits a
  custom wood: hex fields with a live swatch, the rating computed by `rateCustomWood`, and an
  override switch that needs a reason.
- `ShopViewModel` loads and saves the `ShopProfile` on every change; `ShopScreen` is a form of cards
  with help text under each field (`ShopFields.kt` has the percentage and degrees fields beside
  `LengthField`), an "I have one" switch for the optional machines, and a Bandsaw card whose
  switch (`shop-has-bandsaw`) enables or disables the resaw height. "Reset to
  defaults" asks first.
- `Typing` and `Modifier.commitsTyping` hold a number field's text until it is committed, for
  `LengthField`, the percentage and degrees fields and the chevron angle: use them for any new one.
- `LengthField` keeps what the user types while editing and shows `parseLength`'s reason as an
  error; otherwise it shows the length with `LocalUnitFormatter`. It commits once, on losing focus
  or on Enter, never while typing ("1/16" passes through 1"). Escape, or leaving with text that is
  not a length, goes back to the value. Its optional `check` gives the reason a length can't be
  used: such a length is not committed, and a saved value with one shows it. So anything that reads
  the design or the profile without a click must clear focus first: the shortcuts do, and
  `AppController.commitTyping` does it for leaving the editor and closing the window.
- `ShopViewModel.update` takes a change, not a profile: a click elsewhere commits the typed length
  just before the click's own change, and both must land.
- `LabelledSwitch` (switch first) and `SwitchRow` (switch at the end of the row) are the app's only
  labelled switches. The row is one `toggleable` with the switch's role, so its words turn it too;
  its tag is on the row.
- Everything that scrolls up and down shows a scrollbar beside it, from
  `ui/components/ScrollIndicators.kt`: `ScrollingColumn` (a scrolling column with its bar, tagged
  `<name>-scrollbar`, and an optional `contentPadding` inside the scroll so a screen's bar sits at
  its edge) for Shop, Settings, the editor's design pane and Build, Lumber and Issues tabs, and the
  custom wood, pattern, pictures and suggest dialogs; `VerticalScrollIndicator` for a
  `ScrollState`, `LazyListState` (Woods, the rack) or `LazyGridState` (the library). The bar is
  sized to its column with `matchParentSize().wrapContentWidth(Alignment.End)`, never
  `fillMaxHeight`, which would stretch a dialog to the whole window. The pattern picker is 12 dp
  wider for the bar, so three options still fit a row. `ScreenScrollbarsTest` and
  `EditorScrollbarsTest` check each one.

## 15a. Lumber

In [ui/rack/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/rack/), on the rail
between Designs and Shop (`Destination.LUMBER`, the Material Symbols `ic_shelves` icon).

- [SharedRack](../app/src/commonMain/kotlin/com/gindin/graincraft/app/data/SharedRack.kt) is the
  one rack of the app, made by `AppShell` and by `rememberViewerModels`, so every screen sees a
  change at once. It follows the rack in `RackStore` (a `StoredValue`, so a sync's changes show and
  edits are combined with them). Every change goes through its `update`, which saves in order,
  never writes a rack that didn't load, and returns false for a change that was not made.
- `RackViewModel` turns it into `RackUiState`: `Loading`,
  `Newer` and `Unreadable` (both locked; only `startNewRack` leaves `Unreadable`, and the name the
  old file was kept under shows as `keptFile`), or `Ready` with the rows the search and Show
  removed leave, those rows as `WoodGroup`s (one per wood, with its total and Review count), the
  totals and the Review list. Each `RackRow`
  carries the piece's `checkPiece` result against the app's shop profile, worked out on
  `compute` whenever the rack, the woods or the profile change, and marks for a duplicate label or
  a parent no longer in the file. A wood no longer known shows as "Unknown wood (‹code›)" from the
  rack's codes.
- A piece with `relabelFrom` has a new label because two devices gave out the same one. Its row says
  what the board still says and has **Done**, and its wood's row counts such pieces. A dialog whose
  piece a sync removes, or resizes while it is being cut, closes, and saving an edit changes only
  the fields the owner touched.
- A piece that a board in progress holds has `RackRow.usedBy`, with the design's name now, from
  `LibraryViewModel.names`, or else the one it was started under. Its row says "In use for …", and
  its details have **Open board**, unless the design is gone, and **Release**. **Cut** opens
  the board's Record cuts for it (`RackViewModel.recorder`), and Review leaves it out. Removing it
  releases it, and an edit that no longer fits its strips does too (`releaseMisfits`). A piece with
  `checkLeftovers`, cut on two devices, says so until **Checked** is pressed.
- `RackScreen` lists one `WoodRow` per wood (swatch, name, pieces, board feet and value, a warning
  mark when Review lists any of its pieces), which opens in place to show its pieces as `PieceRow`s
  (label, size and location, a warning mark with the verdict as its tooltip, board feet and value);
  several can be open, and a search opens every wood it leaves. The grand total is under the list.
  `LocationField` offers the rack's earlier locations as the location is typed, and the size fields
  start blank (`LengthField`'s `blankWhenZero`). The top bar has Review, Check a piece and Add.
  `PieceDetails` is the selected piece's dialog: its fields, parent and leftovers, the check's
  headline and lines, and the board that holds it, to open or, when its design is gone, to stop
  (`StopBoardDialog`, which the Lumber tab uses too). `RackText.kt` formats sizes, prices and
  verdict labels.
- `PieceDialog` adds pieces (several alike at once, the button naming the labels it hands out;
  **Add another** keeps the fields) or edits one, never its wood or label. A custom wood's first
  piece asks for its code, proposed by `WoodCodes.propose`; `PieceEntry` checks the code, count,
  price and sizes (`SizeError.bound` names the limit). `CheckPieceDialog` is the wood and size
  fields with nothing added, and opens Add with what was typed. Both use `PieceSizeFields`
  (rough or surfaced, grade or thickness, width, length and the live verdict, which Add and Edit
  show only when the piece is not worth keeping: `VerdictInputs.warningsOnly`) and the editor's
  `SpeciesDropdown`, which marks nothing when given no grain and, like every wood menu, has a
  search field at the top. The rack list and the rack dialogs scroll with a scrollbar beside them
  (`VerticalScrollIndicator` and `ScrollingColumn` in `ui/components/ScrollIndicators.kt`,
  desktop's `VerticalScrollbar` in the theme's colours), and Show removed's label toggles its box.
  Every change goes through
  `RackChanges`, the view model's `update`, clock and ids.
- A piece's details (`PieceActions`) open **Edit**, **Cut** and **Remove**, toggle **Keep
  anyway** for a piece the check doesn't call worth keeping, and **Restore** a removed piece.
  `CutDialog` keeps the pencil-marked piece (its new size, or used up) and adds leftovers as its
  children through `Rack.cut`; a leftover bigger than the piece in any dimension (`fitsIn`) can't
  be saved. Its form, `CutForm` in `CutFormDialog`, is also that of a board's Record cuts, where the
  plan fills it in. `RemoveDialog` asks the reason and a note. `ReviewDialog` lists `Ready.review`,
  the pieces in the rack not worth keeping and not kept anyway, whatever the filters, each with
  **Remove** (as discarded) and **Keep anyway**; the top bar's Review button counts them.

## 16. Editor view model

In [ui/editor/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/editor/).

- `EditorViewModel` holds the open design and exposes `EditorState`: the design, the latest
  `CompileResult`, the woods the compiler sees (the user's plus the design's embedded customs),
  `SaveStatus`, the `Finish` (raw or oiled), undo and redo availability, and the grain a switch
  is waiting to be confirmed for (`pendingGrainSwitch`, null when none is).
- `edit` is one undo step (history of 100); edits in a row with the same `coalesceKey` (the
  name's keystrokes) share one step; undo and redo carry the current revision forward so a
  save never counts back. Compiling runs on `Dispatchers.Default` 150 ms after the last change, at
  once on open, and again when the shared `woods`, `profile` or formatter flows change.
- Autosave writes 1 s after the last change, bumping `revision` and `updatedAtMillis` and setting
  `embeddedCustomWoods` to the custom woods the pattern uses. `flush()` writes a pending change at
  once; the editor awaits it before closing. A failed write sets `SaveStatus.ERROR` and keeps the
  change pending for the next edit or flush.
- `EditorFile` knows which version on disk the open design came from. When a sync changes the file,
  an editor with nothing unsaved shows the new version and clears its undo steps (`EditHistory`).
  One with changes the other device has not seen carries on with them as "Name (from Laptop)",
  keeping its undo steps. A board deleted elsewhere closes, unless it has unsaved changes, which
  bring it back.
- The debounces run in an injectable scope and compile dispatcher, so `EditorViewModelTest` drives
  them with virtual time.
- `requestGrainMode(mode)` switches grain at once when the pattern's `modes` include it; otherwise
  it sets `pendingGrainSwitch` and the editor asks ("Switch to face grain?"), and
  `confirmGrainSwitch(mode)` switches grain and makes the pattern stripes with `convertPattern`, so
  the woods carry over, as one undo step.
- `viewModel.choosePattern(kind)` (an extension in `PatternChoice.kt`) is one `edit`:
  `convertPattern` keeps the woods, and a kind the board's grain can't make also switches the
  board to the grain it needs (`PatternKind.grainFor`: end grain for the end-grain-only kinds, face
  grain for a bookmatch), so grain and pattern come back with one undo. `PatternChoice` asks first
  when such a kind is chosen; cancelling changes nothing. Both confirmations are
  `GrainSwitchDialog` in `GrainSwitch.kt` ("Switch to ‹grain›?", tags `grain-switch-confirm` and
  `-cancel`), which also has the picker cards' held-back reasons. `GRAIN_SEGMENTS`
  (`GrainSegment.kt`) are the Edge, Face and End segments both grain pickers show (`grain-edge`,
  `grain-face`, `grain-end` in the design pane, `new-grain-*` in the new-design dialog).
- The design pane shows a `PatternCard` (thumbnail, name, Change). Change opens
  `PatternPickerDialog`: a card per `PatternKind` grouped by its `modes` into "Any grain"
  (stripes), "Face grain only" (bookmatch) and "End grain only" (the rest), tags
  `pattern-group-any`, `-face` and `-end` on each group, each with a thumbnail from
  `PatternThumbnails`, which compiles the design converted to every kind on the compile dispatcher
  (a kind the board's grain can't make is compiled in the grain it needs) and keeps the last
  result while the design, woods, profile and units are unchanged. A kind that does not compile
  shows its first error's message instead of a board. Adding a pattern means adding its title and
  description in `PatternCard.kt`; its group follows from its `modes`.
- Pictures for the pixel grid: `core.design.PixelPictures.kt` has `Motif` (a hand-drawn `X` and `.`
  picture, tiled or single), the `PixelPicture` entries (heart, hearts, Star of David, diamonds,
  anchor; the star also has a `finer` motif) and the
  pure `fitMotif`, which turns a motif, the board's `Dimensions` and the grid's woods into a
  `PatternSpec.PixelGrid`: for a single motif the fewest columns (cell at least 1/4") whose
  `Layout` fill, at most four fifths in its tighter direction, is within a twentieth of the best
  (`Fill`, exact, with `nearly`), among those whose board is within one cell of the length; for
  tiles cells near half an inch, shrunk until a tile fits; then a row count that centres the
  picture and keeps the length in range, and a second wood if the palette has only one.
  `fitMotif` requires `picturesFit(finished)`: a length and width inside the board size range.
  `motifFits(motif, finished)` says whether a motif fits as meant (cells of at least 1/4" holding
  it with margins in about the length asked for); a big motif on a small board does not, and
  `pieceCount(grid)` is the pieces a grid glues up, one per cell.
- Initials for the pixel grid: `core.design.PixelInitials.kt` has the 5 x 7 letter font,
  `initialsLetters` (upper-cases, keeps `A` to `Z`, truncates), `initialsMotif` (up to three
  letters, one background column between) and `initialsAndHeartMotif` (letter, heart, letter,
  19 x 7). Both return a single `Motif` for `fitMotif`, or null when a letter is missing.
- Painting the pixel grid: `core.design.PixelGridEditing.kt` has the pure operations (`paint`,
  `flood`, `mirrorCells`, `resized`, `paintedCellsLostBy`, `withoutPaletteEntry`, `panelCount`);
  `panelCount` reads `panelPlan()` in `PixelGridBuilder.kt`, the same row keys the builder uses. The
  view model's painting API is extensions in `ui/editor/`: `Painting.kt` (`beginStroke`,
  `paintCells`, `endStroke`, `fill`, `pick`), `PaintControls.kt` (`selectTool`,
  `selectPaletteEntry`, `setMirror`) and `GridStructure.kt` (`resizeGrid`, `paintedCellsLost`,
  `removePaletteEntry`, `addPaletteEntry`), all acting only on `paintableGrid` (a grid that passes
  `pixelGridError`, so no edit indexes a cell a damaged file lacks), with `PaintState` (tool,
  current entry, mirrors, painting) exposed as `viewModel.paintState`. A stroke's cells share the
  coalesce key `paint-<n>`, so it is one undo step, and the compile waits while `painting` is set,
  so a stroke compiles once after it ends; a stroke that changed nothing does not compile. Every
  design change keeps `current` within the palette. The mirrors mean the board as shown: the grid's
  rows lie along the length (left to right), so left-right reflects rows. The compiler is a
  constructor parameter (`compile`), which tests replace with a counting one.
- The centre pane (`Centre` in `EditorCentre.kt`, with `CentreMode` and `CentreState`; the
  panes are laid out by `EditorPanes` in `EditorScreen.kt`) of a pixel grid has a
  `Preview | Paint` switch (`CentreModeButtons` in `PaintToolbar.kt`; tags `centre-preview`,
  `centre-paint`). `PaintPane` in
  `PaintCanvas.kt` holds the toolbar (`PaintToolbar`: `paint-brush`, `paint-fill`, `paint-pick`,
  `paint-mirror-lr`, `paint-mirror-tb`, and `paint-pictures` at the far end; each wrapped in a
  `Hint` from `ui/components/Hint.kt`, a tooltip tagged `<tag>-tooltip` saying what the control
  does and its key), the canvas (`paint-canvas`) and a
  bottom band (`paint-band`) with the status (`paint-status`, "24 × 32 cells · 1/2" · 9 panels"),
  the hovered cell (`paint-hover`) and the preview's `ZoomButtons` (each with a `Hint` above it;
  the board's own hover tooltip has its own `MutatorMutex`, so a focused zoom button's tooltip
  does not hold it off). The canvas uses the preview's
  `PreviewView` for zoom and pan and draws each row's same-wood run as one rectangle, with grid
  lines from `PaintCanvasColors` (theme colours, like `BoardPreviewColors`); the hover ring is a
  layer of its own, so hovering does not redraw the cells. `PaintGestures.kt` has the pointer
  (primary button paints, others pan, wheel zooms), `PaintInput` (press, drag, release per tool) and
  `cellsBetween`, which fills the cells a fast drag skips. While the pane has focus it hands
  `paintKeys` its shortcuts (`AppAction.BRUSH`, `FILL`, `PICK`, `SPECIES_1`–`8`), which
  `EditorRoute` registers with the `AppController`; `shortcutAction` maps B, F, I and 1–8 alone to
  them, so outside the canvas the keys stay with the focused field.
- Starting from a picture: `Pictures.kt` has `EditorViewModel.applyMotif`, which sets the grid to
  `fitMotif(motif, design.finished, grid.palette)` through `editGrid` as one undo step (no
  coalesce key, so two pictures in a row are two steps). `PicturesDialog.kt` has
  `PicturesDialog` ("Start from a picture", `pictures-dialog`), opened by `grid-pictures` in the
  grid's settings and `paint-pictures` in the paint toolbar through `EditorPicturesDialog`; each
  of `GridFields` and `PaintPane` holds its own `showPictures`. A card per `PixelPicture`
  (`picture-<name>`, `PictureCard` in a `PictureCardFrame`) shows a `MotifThumbnail` of the
  fitted grid, flat cells in `cellColours` drawn a same-wood run at a time like the canvas, edges
  on whole pixels so small cells show no seams, fitted in `remember` on the main thread because
  fitting is pure and quick. The selection is a card key and its motif, so the
  `extraCards` slot can add cards that are selected before they have a motif; `pictures-apply`
  is enabled once the motif is not null, and `pictures-cancel` changes nothing. On a board outside
  the size range (`picturesFit` false, which a paintable grid can still be on) both buttons are
  disabled (`picturesFitBoard`), `applyMotif` does nothing, and an open dialog closes. A picture
  that `motifFits` rejects has its card disabled, showing the board blank, with `<key>-reason`;
  `applyMotif` ignores it too. `FittedPicture.kt` has `fitPicture` (a card's grids, null where a
  motif doesn't fit) and the Star of David's Finer switch (`picture-star_of_david-finer`), whose
  card selects and shows the finer star while it is on, with a pieces warning
  (`picture-star_of_david-warning`, `piecesToGlueUp`) or, disabled, the reason
  (`picture-star_of_david-finer-reason`). Each row of picture cards is as tall as its tallest.
  `InitialsCards.kt` fills that slot, below the pictures, from `EditorPicturesDialog`, so both
  buttons offer it: the Initials card (`picture-initials`, field `picture-initials-text`) and the
  Initials and a heart card (`picture-initials-heart`, fields `picture-heart-first` and
  `picture-heart-second`), side by side at half the width each with the fields beside a narrow
  thumbnail, so every field shows at 1280 x 800 without scrolling. Fields keep `initialsLetters`
  (a one-letter field the newest letter, `newestLetter`); typing in a card, or focusing a field,
  selects it with the motif so far (null until every letter is there). An empty card fits a blank
  motif of its picture's size, so its thumbnail keeps the shape the picture will have.
- `PixelGridParams.kt` has the grid's fields: `grid-columns` and `grid-rows` (applied on Enter or
  leaving the field; dropping paint asks, `resize-confirm`/`resize-cancel`), the palette chips
  (`palette-<i>`, choosing the wood to paint with), `palette-remove-<i>` (a used wood asks for its
  replacement, `replace-with-<i>`/`replace-cancel`), `palette-add` (menu items
  `palette-add-<id>`), Suggest woods, `grid-edit-picture` and `grid-pictures`. `PatternParams`
  takes it as the `pixelGrid` slot from `DesignPane`. A grid that is not paintable shows only its
  error (`grid-error`), and the centre pane then offers no `Preview | Paint` switch.
- `ChaoticParams.kt` has a chaotic board's fields: the species as wood dropdowns
  (`chaos-species-<i>`, `chaos-remove-<i>`, `chaos-add-species`, 2 to 4), Suggest woods,
  `chaos-min`, `chaos-max`, `chaos-shift` and `chaos-row` (each shows the compiler's error under
  it; an empty width range shows under `chaos-max`), and `chaos-reshuffle`, which calls
  `EditorViewModel.reshuffle()`: a new seed from the clock mixed with the old one (so two
  reshuffles in a millisecond differ), as one undo step. `PatternParams` takes the compile errors
  for it.
- `ChevronParams.kt` has a chevron's fields: `StripListBody` (the strip rows, `strip-add` and the
  presets, shared with `StripListEditor`, with the presets sized to the column), Suggest woods,
  `chevron-column`, and the angle as the field `chevron-angle` and the slider
  `chevron-angle-slider` (30 to 60, one degree a step). The field takes any whole number, so
  `AngleOutOfRange` shows under it (`chevron-angle-message`) while the slider rests at the nearest
  end; each follows the other. `chevron-strips-error` shows a refused strip count or width.
- `CubesParams.kt` has a tumbling cubes board's fields: the wood dropdowns `cubes-top`,
  `cubes-left` and `cubes-right` (with swatches), Suggest woods, and `cubes-edge` (an edge the
  compiler refuses shows under it). The woods are in role order, so a suggestion applies through
  `withWoods` and keeps the cubes' tops lightest and right faces darkest.
- A bookmatch's fields are `BookmatchParams` in `PatternParams.kt`: the wood dropdown `bm-wood`,
  the Seam strip switch `bm-seam` and, while it is on, `bm-seam-wood` and `bm-seam-width`, then
  Suggest woods (the wood is a main role, the seam an accent). Switching the seam on makes a 1/4"
  maple strip, or walnut on a maple board. A width outside core's `SEAM_RANGE` (1/8" to 1") shows
  why under the field and is not saved.

- `roleWoods()` (one wood per build role, repeats kept) and `withWoods(woods)` (in `core.design`,
  beside `woodIds`) sets a pattern's woods in role order and replaces a role's wood in every strip
  that has it. `viewModel.applyWoods(woods)` is one `edit` with it, so applying a suggestion is one
  undo step.
- A **Suggest woods** button (`SuggestWoods` in `SuggestWoodsDialog.kt`, passed into `PatternParams`
  as a slot and drawn under each pattern's wood fields) opens `SuggestWoodsDialog`.
  `viewModel.woodSuggester.suggest(pins, includeCaution, page, only)` runs `suggestWoods` on the
  compile dispatcher with the roles of the compiled build and `touchWeights` of its layout, read
  from `EditorState.suggestionBoard` (in `WoodSuggester.kt`): the compiled design only while its
  pattern and grain mode are the design's, so the button is disabled, and the dialog closes, while
  the design does not compile and right after an edit until the new compile lands.
  `viewModel.woodSuggester.previews(woods, pieces)` compiles the design in a suggestion's woods on
  the same dispatcher for the card's flat preview, with a spinner until it returns, and plans it
  from the rack as the library does, for "You have the lumber": when that takes the longer search,
  the card comes first and its mark when that is done. `SuggestInputs`
  is what the cards are made from (the board, shop profile and pieces): a change to any makes them
  again. `SuggestWoodsState` holds the pins (role index to wood), the Caution switch, the "Only
  woods I have" switch, the pages loaded so far and the chosen card. That switch shows while the
  rack has lumber, and limits the free roles to woods with a piece in it, whatever the size; with no
  lumber it is hidden and limits nothing. An empty result shows `suggest-empty` instead of cards,
  which names the switch or the pins, whichever could help (`emptyMessage`). Low contrast
  suggestions carry a chip. Tags: `suggest-woods`, `suggest-dialog`,
  `suggest-pin-<role>`, `suggest-caution`, `suggest-owned`, `suggest-card-<i>`,
  `suggest-have-lumber-<i>`, `suggest-low-contrast-<i>`,
  `suggest-more`, `suggest-apply`, `suggest-empty`.

## 17. Board preview

In [ui/preview/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/preview/).

- `BoardPreview` draws a `BoardLayout` with zoom buttons, wheel or pinch zoom, drag to
  pan, a `PlainTooltip` on hover or on press and hold (species, strip, slice) and an optional
  dimensions label. The zoom pill and the label sit in a band along the bottom, the label above the
  pill where they do not fit side by side, and the fitted board stays above the band. Chrome colours
  come in as `BoardPreviewColors` (from the theme by default); the board is coloured by its woods.
  Only pieces on screen get their textures rendered.
- `PreviewTransform` maps board inches to screen pixels: `fit` centres the board with a 5% margin,
  `zoomAt` keeps the point under the pointer still and clamps zoom to 0.25–8 times the fit.
  `PreviewView` (in `PreviewView.kt`, shared with the paint canvas) keeps the board fitted until
  the user zooms or pans.
- `PreparedBoard.kt` prepares each piece once per layout and finish (`prepareBoard`): its texture
  `TextureSpec` (with a face-grain piece's `face`) and how to draw it, read from the piece's
  `transform`. Texture x is the strip's x.
  An axis-aligned piece is drawn from a frame on the board under its own quarter turn or mirror
  (`imageToBoard` in `BoardDrawing.kt`), so each of the eight ways a cell can lie draws exactly;
  it is `transposed` when the strip's x runs across the board. An end-grain cell's frame is its
  strip's largest cell (by species, seed index and lamination), measured in the strip's axes, so
  every slice of a strip shows the same rings however it is turned and a cell trimmed more than
  the others shows part of the same frame. Any other piece (rotated by an angle) gets a
  `StripPlacement`: the part of its strip its pieces cover, drawn under the piece's transform.
  The tooltip label (`Piece.label`) says "mortar" for a mortar piece and "strip N" (its panel-1
  position) otherwise.
- `BoardDrawing.kt` draws the prepared pieces, clipped to their polygons, with the glue lines, the
  juice groove and the outline (`drawBoard`), and the hover highlight (`drawHover`) on a canvas of
  its own above the board's layer, so hovering never draws the pieces again. A juice groove that
  does not fit the board is not drawn, and corner radii are clamped to the board, so no live edit
  can make drawing throw.
- `TextureCache` renders `GrainTexture` pixels into bitmaps, keyed by `TextureKey` (species,
  seed index, lamination, fibre, finish, bucketed density and a face-grain piece's face) and
  size, one per strip however its pieces are turned, least recently used out past
  `TEXTURE_CACHE_PIXELS` (2^25 pixels), so a painted grid's thousands of textures stay cached at
  the fitted density. A wood whose colours changed is rendered again. `bucketPixelsPerInch`
  rounds the view density up to a power of two from 16 to 256 so zooming re-renders only when it
  doubles or halves.
- Common Compose has no fast pixels-to-bitmap call, so `ArgbImageFactory` is a platform service:
  `desktopMain/.../platform/SkiaArgbImageFactory.kt` copies the pixels into a Skia bitmap once.
  `AppShell` provides it as `LocalArgbImageFactory` from the `AppGraph`.
- `BoardPreviewScreenshotTest` records examples A, B and C (rebuilt with F in `PreviewExamples.kt`
  from the worked examples) in both finishes, stripes with a corner radius and groove, A with
  dimensions, and the face-grain `faceG` and `faceH` oiled.

## 18. Design editor

In [ui/editor/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/editor/),
[ui/diagram/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/diagram/) and
[AppController.kt](../app/src/commonMain/kotlin/com/gindin/graincraft/app/AppController.kt).

- `EditorScreen(viewModel, onBack, onExport, snackbars)` is a `Scaffold` whose top bar has back, the
  name (renamed as it is typed, so leaving never loses it), the save status, undo and redo (which
  clear focus first, which commits a length being typed, so undo takes that back), the Raw / Oiled
  segmented button and Export packet. Below it the layout follows the window's width
  (`LocalWindowInfo`, so the rail does not count): from 1200 dp, the design pane (360 dp), the
  preview and the results pane (380 dp); narrower, the design pane and a `PrimaryTabRow` of Preview,
  Build, Lumber and Issues (`EditorTab`).
- The centre shows `BoardPreview` with a Dimensions toggle and, when the design does not compile,
  a card of `CompileError.message`s above it. The preview keeps the last board that compiled.
- `DesignPane` has grain, size (`dim-*` length fields, with range errors as supporting text),
  the pattern card (it opens the picker dialog; edge grain allows only stripes, face grain stripes
  and a bookmatch), `PatternParams`
  and `EdgeDetailsSection`. Every control applies a transform to the design as it is when the edit
  lands, through a `PartUpdate`, as one undo step. Length fields and the
  chevron angle's field commit once per entry; the angle's slider passes a coalescing key, which
  makes a drag one step.
  `SpeciesDropdown.kt` has every wood menu (every wood with its swatch, unsuitable ones marked in
  the rating colour, under a search field that narrows the list). `PatternParams` holds the
  checkerboard and brick fields, and `BasketweaveParams` (the cell's strips as
  `bw-strip-<i>` dropdowns with `bw-remove-<i>`, `bw-add-strip`, which copies the strip before the
  last, and `bw-cell`; the buttons keep the count within core's `BASKETWEAVE_STRIPS`, 2 to 5);
  `StripListEditor` has the strip rows (tags count from 0), "Add strip", the presets menu over
  `StripePresets`, and the row height for end grain.
- `ResultsPane.kt` switches between `BuildTab` (a card per stage with steps, tables, callouts and
  `DiagramCanvas`), `LumberTab` (what comes from the rack, what to buy, and the cut list from core's
  `cutListTable`, the same rows the packet prints) and `IssuesTab` (compile errors, then issues
  with severity icons in rating colours, then fit notes). The editor opens on Build. The Issues
  tab label carries a badge (`tab-issues-badge`) from `issueCount`: the compile errors, else the
  warnings and avoid-rated issues, exactly what the tab lists. `shownCompile` is the compile
  results are read from: the latest one, once the design compiles; while errors stand Build and
  Lumber wait, and a pending compile leaves the previous result shown. Nothing is shown before the
  first compile.
- The board's plan from the rack is in
  [ui/lumber/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/lumber/). `BoardLumber` is
  a view model that `EditorRoute` and the phone's `BoardRoute` each keep beside their own; its
  `BoardLumberState` has the plan, the leftovers and the shopping list for one compile, made on
  `compute`, and is null while the rack loads or is locked. Its `guide` is that compile with the
  pieces named in its build guide. `BuildTab` and `LumberTab` use it only for the compile they show;
  until then the guide is the design's own. While the board is planned its state is
  `CheckingLumber`, which names the piece being tried once that has taken a third of a second, each
  name for 0.4 s; `CheckingRow` shows it on both tabs, and no plan or shopping list shows meanwhile.
  Only a plan of the same compile, after a change to the rack say, stays for that third of a second.
  `LumberPlanner`, one for the app in `AppGraph`, makes every plan. It remembers the last 50 by all
  they are made from, and callers who want the same one share a search. With no lumber to plan from,
  `LumberTab` lists everything to buy. `FromYourLumber` has a row per planned piece, which opens to
  its cutting diagram, steps and leftovers, and the other designs that plan on it; the screens keep
  which are open (`OpenPieces`). An open one starts with the piece's size and place. Those designs
  (`alsoPlannedBy`) come from the library and join the plan once it is made, so a change to another
  design plans nothing here again.
- A board not in progress is planned from the pieces no board holds (`Board.kt`), and `inUse` names
  those that others hold and it would have used. Start board opens `StartBoardDialog`, whose state
  is `StartBoard` in the view model: the pieces that could give a strip, those left out, and the
  plan without them, made again at every change. `BoardLumber.start` claims exactly the finished
  plan that is shown, or returns false and changes nothing.
- A board in progress shows what it holds at once (`Board.held`), then what else the rack could give
  of its missing strips (`offer`, taken by `claimOffer`). Until that is known the state is
  `looking`, and the tab shows neither a shopping list nor that nothing could be planned. Its
  `shopping` is for the strips that neither gives (`stripsToBuy`), and the shop packet takes its
  list from there too. `lost` are the claims that ended without the owner releasing them
  (`LostClaim.kt`). It is `stale` when the design needs other strips than the board was started for,
  or a claim no longer fits the shop's settings. While it is stale or planned again, the guide,
  packet and cut list have only its cuts that still serve (`sources`, from core's `cutsServing`),
  and the packet says so in place of a shopping list. `planAgain` (`PlanAgain.kt`) plans on a copy
  of the rack and changes the real one in one update at the end.
- What ends a board is about its record and the rack, not a plan, so it also works while the board
  is stale. `FinishBoard` holds whether it is being marked as built, and a `CutRecorder` the piece
  whose cuts are being recorded; the Lumber screen's view model has a `CutRecorder` of its own. What
  it asks is a `CutToRecord` (`Rack.cutToRecord`): the piece, the board's claim on it, and the
  dialog's `CutForm`, filled in from the plan the board was started with. The form is kept there
  because Android builds the screen afresh when the phone turns dark, say. `RecordCuts` shows the
  dialog with the labels that the rack would give now (`labelsIn`), and closes it when `standsIn`
  says that the piece or the claim is another. `CutRecorder.save` is given the labels shown and
  records nothing if the rack would give others. `MarkBuiltDialog` has each piece still held, to
  record or release first. `BoardDialogs` shows them, with the Start dialog, over the editor and the
  phone's board.
- `BoardActions.kt` has Start board, the In progress menu and these
  notices. `EditorScreen` and `BoardScreen` show the actions only when given the `BoardLumber`. All
  of this changes only the rack, so the phone has the same.
- `DiagramCanvas` draws a core `Diagram` (inches) from `LabelPlacer`'s `PlacedDiagram`
  (`placedFor`, `FittedDiagram`): labels are at the theme's small label size however the drawing
  is scaled, and the drawing is fitted to the pane but never below 15 dp an inch (unless it is at
  most 8 dp too wide there), so a wider one scrolls sideways under a `HorizontalScrollIndicator`
  (an expect/actual: a scrollbar on desktop, in theme colours). Labels are measured on the main
  thread and placed on `LocalDiagramDispatcher` (the graph's `compute`; tests pass an immediate
  one), so a large pixel grid's diagram never stalls the UI. Box fills are wood colours, hatched
  boxes get diagonal lines, and strokes use the theme's ink. `DiagramLegend` draws the diagram's
  legend as swatches and wrapping text under the drawing; the packet writes the same legend as HTML.
- Opening a design: `EditorRoute` reads it through `LibraryViewModel.load` (behind the library's
  lock, so a just-created design is found), and creates its `EditorViewModel` in a `ViewModelStore`
  of its own, cleared when the editor goes, so a design returned to is read again. `KeptUndo` gives
  it its undo steps back unless the board or the custom woods have changed. Every way out awaits
  `finish()` ([EditorClosing.kt](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/editor/EditorClosing.kt)),
  and a second click meanwhile is ignored. It writes edits made during the write too, and keeps the
  editor open when the disk fails. A file the store refuses to overwrite (`IllegalStateException`)
  lets it close, with a notice. The window awaits `AppController.flushOpenEditor()` and then closes
  whatever happened.
- Export packet: see section 19.
- Tests: `EditorScreenTest` drives a live editor (`EditorScreenHost.kt`): lumber following the
  width, an unsuitable wood raising an issue, the stage list, undo, the grain-switch dialog, metric
  display, the compile-error card and presets; `BasketweaveParamsTest` drives basketweave's fields
  on example F. `EditorNavigationTest` runs it in the app: the
  layout at window widths beside the rail, and leaving by back or the rail with typed edits saved.
  `DiagramCanvasTest` draws every stage
  diagram of A, B and C. `EditorScreenshotTest` records A, B and C in both themes at 1400 × 900,
  the collapsed layout at 1100 × 800, A's Build and Lumber tabs and an Issues tab with issues
  (each through `editorShot`); `PatternParamsScreenshotTest` records example F's editor in both
  themes; `BookmatchParamsTest` drives a bookmatch's fields and `FaceGrainScreenshotTest` records
  face-grain stripes and the bookmatch (`PreviewExamples.faceG` and `faceH`, the face-grain
  design's examples G and H) in both themes;
  `DiagramScreenshotTest` records A's stage diagrams alone.

## 19. Shop packet export, shortcuts and closing

In [ui/editor/ExportPacket.kt](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ui/editor/ExportPacket.kt),
[AppController.kt](../app/src/commonMain/kotlin/com/gindin/graincraft/app/AppController.kt),
[ShellNavigation.kt](../app/src/commonMain/kotlin/com/gindin/graincraft/app/ShellNavigation.kt)
and [desktopMain/.../Shortcuts.kt](../app/src/desktopMain/kotlin/com/gindin/graincraft/app/Shortcuts.kt).

- `exportPacket(compiled, rack, woods, profile, formatter, dialogs, compute, planner)` plans the
  board from the rack (`packetLumber`, which waits for the plan the Lumber tab shows), builds the
  packet with `ShopPacketExporter`, both on `compute`, and saves it through `FileDialogs.saveFile`
  as `<name> - shop packet` with extension `html` (the dialog adds the extension).
  `EditorViewModel.exportPacket(rack, dialogs)` calls it with the design as it is now, waiting for
  the rack to load and for the compile of a change just made, and the inputs the editor follows.
  `rememberPacketExport` is the button's action: the dialog, then a "Packet saved" snackbar whose
  "Open in browser" (`snackbar-open-packet`) hands the file to `ExternalBrowser.openFile`. A write
  that fails (`SaveResult.Failed`, from `writeFile` in `DesktopPlatform.kt` catching the
  `IOException`) shows "Couldn't save: <reason>" instead, here and in the library's Export file, and
  nothing else is disturbed. It returns a `PacketAction`, whose `isWaiting` is true once the packet
  has taken a third of a second (`PacketWait`) and until the dialog opens. The button is then
  disabled, with a `CircularProgressIndicator` for its icon.
- Shortcuts: `shortcutAction(key, ctrl, shift, alt, meta)` is the pure key → `AppAction` map
  (Ctrl+N, Ctrl+Z, Ctrl+Shift+Z or Ctrl+Y, Ctrl+P, Ctrl+F, Alt+Left and Alt+Right, which no text
  field uses on Linux or Windows, and, without Ctrl, B, F and I for the
  brush, fill and pick tools and 1 to 8 for the palette entry, which only the focused paint canvas
  takes), and `AppController.onKeyEvent` is what
  `Window(onPreviewKeyEvent = ...)` calls, so a shortcut works wherever the focus is. Screens
  register what each action does with `RegisterActions` while they are shown: the shell registers
  new design, find wood, back and forward (through `ShellNavigation`), `EditorRoute` registers undo,
  redo and export (each clears focus first, as clicking the button does). An action nobody
  registered returns false, so the key goes on to the focused field.
- The mouse's back and forward buttons:
  [MouseNavigation.kt](../app/src/desktopMain/kotlin/com/gindin/graincraft/app/MouseNavigation.kt)
  listens around the whole app and reads AWT's event, whose numbers are 6 and 7 on Linux and 4 and
  5 on Windows. On Linux Compose gives such a press the type `Unknown`, and 4 and 5 are a wheel
  moving sideways, so `PointerButton.Back` is not used.
- Closing: `AppController.prepareToClose(placement)` commits the field being typed in, awaits
  the open editor's `flush()` and `ShopViewModel.flush()` (`RegisterTyping` hands both over), then
  the custom woods' and the lumber rack's (`WoodsViewModel` and `SharedRack` are each given to
  `finishBeforeClosing` once, when they are made, since a save can outlast the screen it was made
  on), and then writes the window placement through `SettingsViewModel.saveWindow`, the same queue
  the Settings screen writes through (`RegisterSettings` hands it over). Each write gets 5 s
  (`CLOSE_TIMEOUT_MILLIS`) and runs apart from the caller, so a stuck disk delays the exit but
  cannot block it.
- Packaging: `app/build.gradle.kts` names the launcher "GrainCraft Studio" and the Debian package
  `graincraft-studio`, puts it in the Graphics menu, and uses
  [graincraft_studio.png](../app/src/commonMain/composeResources/drawable/graincraft_studio.png),
  a 256 px end-grain checker block that is also the window icon (`WindowIconTest`). The Windows
  MSI (`windows { }` there: per user, a fixed `upgradeUuid` so a newer MSI replaces the older one,
  a Start menu group and shortcut) uses `app/src/desktopMain/packaging/graincraft_studio.ico`, the
  same image at seven sizes. The installer is a wizard: the folder page comes from `dirChooser`,
  and the shortcut page from `--win-shortcut-prompt`, passed as an extra jpackage argument because
  Compose has no setting for it. `:app:packageMsi` only runs on Windows and builds for the
  processor it runs on; `release.yml` builds it on an x64 and an ARM64 runner, names each MSI for
  its processor, and runs [msi-add-open-app.ps1](../scripts/msi-add-open-app.ps1), which edits the
  MSI's tables to add a ticked "Open GrainCraft Studio" checkbox to the Finish page (a local
  `:app:packageMsi` has no checkbox).
- Tests: `ExportPacketTest` (default name and contents, cancel, Open in browser, disabled while the
  design fails), `ShortcutsTest` (the key map, and each shortcut pressed in the app through
  `openInApp`'s key routing), `BackAndForwardTest` and `MouseNavigationTest` (clicks sent as
  Compose's window sends them, by `clickAwtButton`), `ReturnToDesignTest` and
  `DesignChangedAwayTest` (what is found on return) and `AppControllerTest` (close writes the design
  and placement, keeps other settings, and gives up on a stuck disk).

## 20. The Android app's screens

In [viewer/](../app/src/commonMain/kotlin/com/gindin/graincraft/app/viewer/), in `commonMain` so
that the desktop tests and goldens cover it.

- `BoardViewModel` loads one design and compiles it again when the woods, shop profile or units
  change. It is given no way to save, so looking at a board cannot change it. Its `BoardUiState` is
  `Loading`, `Gone` (no such design, or an unreadable one) or `Ready`.
- `BoardScreen` has a `TopAppBar` with back (left out when the list shows beside the board) and
  print (disabled while the design does not compile), over the editor's own `ResultTabs`,
  `ResultContent`, `FinishPicker`, `DimensionsChip` and `BoardPreview`.
- `rememberPacketPrint` hands the board's shop packet, the same HTML the desktop exports and planned
  from the rack in the same way, to a `PacketPrinter` (in `app.platform`), one job at a time, and
  says why in a snackbar when it fails. Its `PacketAction` shows a wait as Export packet's does.
  `AndroidPacketPrinter` lays the packet out in a `WebView` that is never shown and opens Android's
  print screen, which also saves PDFs. It adds the half-inch page margins that a browser would,
  gives up on pages that are not laid out within 30 seconds, and keeps the view for a minute after
  the print screen closes, because `WebView` can still answer then.
- `ViewerApp` is the whole app: `NavigationSuiteScaffold` puts the destinations in a bar on a phone
  and a rail on a tablet, and `NavDisplay` shows the screen `ViewerNavigation` is at. Its
  `ListDetailSceneStrategy` puts an open board beside the designs in a window 840 dp wide or more.
  Lumber, Shop, Woods and Settings are the desktop's `RailScreen`.
- `ViewerNavigation` keeps the destination and the open board, and makes the back stack from them,
  so the board waits under another destination. Both survive turning the device and Android ending
  the app.
- In a window under 600 dp wide (`isNarrow()` in `ui/components/Narrow.kt`), Woods puts the ratings
  under the name and wraps its filters, and Lumber adds a piece with a floating button. The dialogs
  that set their own width use `wideDialog`, which keeps their buttons above an on-screen keyboard,
  and `commitsOnDone` makes that keyboard's Done key commit a number as Enter does.
- `DesignsScreen` is the library's `LibraryContent` without its `LibraryEdits`, which leaves out New
  and the cards' menus. Its cards say what the lumber is short of, or that the board is
  started or built, without the "Can build now" chip.
- `GrainCraftApplication` keeps the one `AppGraph`, which `androidAppGraph` builds: the files are in
  `workspace/` in the app's private folder, `AndroidFileDialogs` picks a file through FileKit, and
  `androidStorageHost` signs in to Google Drive through `GooglePlayGrants`. `MainActivity` shows
  `ViewerApp`.
- `ViewerHost.kt` in the tests shows the whole app on a `FakeDevice` that can be turned, go back and
  be left. `BoardScreenHost.kt` shows a design at 411 × 891, and `BoardScreenshotTest` records
  all four tabs on a phone and the preview in a tablet's detail pane.
