# Build guide readability: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use
> checkbox (`- [ ]`) syntax for tracking. When a task is finished, add a **Status:** line under its
> heading saying what was done and where it differs from the steps.

**Status:** all nine tasks are built (versions 0.61 to 0.69), and the final review's fixes
(aligned table columns, one-panel wording, flatten titles, label placement off the main thread)
are in 0.70; each task notes where it differs from its steps.

**Goal:** Make the build guide something you can work from at the bench, for every pattern:
tables for lists, a dry-fit step in each glue-up, panels named where they are made and used,
diagrams whose text never overlaps, and the results tabs in the order Build, Lumber, Issues.

**Architecture:** A guide step becomes a sealed `StageStep` (a sentence or a table) in
`core.guide`, rendered by the app's Build tab and by the shop packet. A diagram carries its species
legend as data outside its elements. A pure label placer in `core.guide` takes each label's
measured size and returns non-overlapping positions; the app measures with Compose's
`TextMeasurer`, the SVG with a fixed per-character width, and both draw text at one readable size.

**Tech Stack:** as phase 2a (see `gradle/libs.versions.toml`). No new dependencies.

**Spec:** [guide-readability-design.md](guide-readability-design.md).

## Global Constraints

- Everything in `AGENTS.md` binds: `:core` pure (JVM and Wasm), no `java.*` in `commonMain`,
  Material 3 with no colour literals or `fontSize =` outside `ui/theme`, `ui/preview` and
  `ui/diagram`, a `testTag` on every interactive element, ktfmt and detekt with no suppressions,
  test first, mutation-check every test, comments in the present tense about why.
- **No build number changes.** Every measurement, count, board foot figure and warning for examples
  A to H stays exactly as it is; only the guide's wording and structure change. Existing tests'
  numbers are kept; a test that asserted a sentence is updated to the new wording or table.
- **A list of one item stays a sentence.** Tables are for two or more rows.
- Guide voice: plain, present tense, imperative; measurements through `GuideContext.f` / `fp` as
  today.
- Diagram text: one size whatever the drawing's scale — the theme's `labelSmall` on screen, 11 px in
  the SVG (`LABEL_PX`). No two labels overlap, and no label overlaps a filled shape other than its
  own, in any diagram of examples A to H, at the results pane's width (380 dp) and in the packet.
- Versions: each task bumps `version.properties` by 0.01 from 0.60 (Task 1 is 0.61) and adds a
  `CHANGELOG.md` entry for that version, in the file's existing style.
- jj only: one commit per task, `jj commit -m '...'` ending with the `Co-Authored-By:` trailer the
  controller gives, and a bookmark per task named in its heading. Tasks stack in order.
- Screenshot goldens: a task that changes how the guide, a diagram or the tabs look runs
  `./gradlew recordRoborazziDesktop`, looks at every changed PNG and lists them in its report; any
  other task must pass `verifyRoborazziDesktop` unchanged.

## Review Focus

1. A custom wood whose name contains a comma, a pipe or HTML (`<b>&`) — the table cell shows it
   verbatim on screen and escaped in the packet. Test in Task 1.
2. A very long wood name (40 characters) in a legend or label at 380 dp — wraps or moves, never
   overlaps. Test in Tasks 5 and 7.
3. A diagram with labels crowded in a small space (tumbling cubes' bevel-rip blank, example D) —
   every label placed apart, with a leader line where it had to move. Test in Task 6.
4. A board whose panel is not split (one sub-panel) and a board with one panel only (stripes,
   example B) — no "panel 1"/"panel 2" lineage sentences appear, and stage titles are unchanged.
   Test in Task 4.
5. The narrow window, where Preview is a tab beside the results tabs — the order is Preview, Build,
   Lumber, Issues and selecting Preview then widening the window lands on Build. Test in Task 8.

---

### Task 1: Guide steps can be tables (bookmark `guide-steps`)

**Status:** `StageStep` (`Text` | `Table`) and `plainText()` in `core.guide`; the app and the packet render tables; as planned.

**Files:**
- Modify: `core/src/commonMain/kotlin/com/jaygindin/graincraft/core/guide/Diagram.kt` (the
  `Stage` type), `StagePlanner.kt` (`stage(...)`), every stage builder in `core.guide` that passes
  `List<String>` (wrap as `StageStep.Text`), `core/packet/ShopPacketExporter.kt`
- Modify: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/editor/BuildTab.kt`
- Create: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/editor/StepTable.kt`
- Test: `core/src/commonTest/kotlin/com/jaygindin/graincraft/core/guide/StageStepTest.kt`,
  `core/src/commonTest/kotlin/com/jaygindin/graincraft/core/packet/ShopPacketExporterTest.kt`,
  `app/src/desktopTest/kotlin/com/jaygindin/graincraft/app/ui/editor/BuildTabTest.kt` (create if
  absent), and every test that reads `stage.steps` as strings

**Interfaces:**
- Produces, in `core.guide`:
  ```kotlin
  sealed interface StageStep {
    data class Text(val text: String) : StageStep
    /** `intro` is the sentence above the table; every row has one cell per column. */
    data class Table(val intro: String, val columns: List<String>, val rows: List<List<String>>) :
      StageStep
  }
  /** The step as one line of text: a table as its intro then "col: cell, …" per row, joined by "; ". */
  fun StageStep.plainText(): String
  ```
  `Stage.steps: List<StageStep>`. `stage(kind, title, steps: List<StageStep>, callouts, diagram)`
  plus an overload taking `List<String>` that wraps each as `Text`, so builders not touched by
  later tasks keep passing strings.
- Produces, in the app: `@Composable internal fun StepTable(table: StageStep.Table, modifier: Modifier)`
  with test tags `step-table` on the table and `step-table-row-<i>` on each row (0-based).

- [ ] **Step 1: Write the failing tests.**
  - `StageStepTest.tableRejectsRaggedRows`: `Table("x", listOf("A","B"), listOf(listOf("1")))`
    throws `IllegalArgumentException` (an `init` `require`).
  - `StageStepTest.plainTextOfTable`: `Table("Glue these.", listOf("Strip","Wood"),
    listOf(listOf("1","Maple"), listOf("2","Walnut"))).plainText()` ==
    `"Glue these. Strip: 1, Wood: Maple; Strip: 2, Wood: Walnut"`.
  - `ShopPacketExporterTest.tableStepIsAnHtmlTable`: a compiled design whose stage has a
    `Table` step (build one by copying a compiled example's stage with a table step) exports
    `<table>` with a `<th>` per column and the cell `Black &amp; &lt;b&gt;, Walnut | x` for a wood
    named `Black & <b>, Walnut | x`.
  - `BuildTabTest.tableStepShowsEveryCellVerbatim`: the Build tab for that stage shows the node
    `step-table` and the text `Black & <b>, Walnut | x` in `step-table-row-0`.
- [ ] **Step 2:** Run `./gradlew :core:jvmTest --tests 'StageStepTest' --tests 'ShopPacketExporterTest'`
  and `./gradlew :app:desktopTest --tests '*BuildTabTest'`; expect compile failures.
- [ ] **Step 3: Implement.** Change `Stage.steps`, wrap every existing builder's strings, render
  `Table` in the packet as `<p>intro</p><table><thead>…</thead><tbody>…</tbody></table>` inside the
  stage's list (close and reopen the `<ul>` around it) with a short CSS rule for borders and padding,
  and in the Build tab as the intro text then `StepTable`: a `Column` of `Row`s, a header row in
  `labelMedium`, cells in `bodySmall`, equal-weight columns except a column whose header is a
  number column ("Strip", "Row", "Column", "Panel", "Parts") which wraps its content, a
  `HorizontalDivider` between rows. Update tests that read `stage.steps` to use `plainText()`.
- [ ] **Step 4:** Run `./gradlew :core:allTests :app:desktopTest verifyRoborazziDesktop`; all pass
  with no golden change (no stage has a table yet).
- [ ] **Step 5:** `./gradlew ktfmtFormat ktfmtCheck detekt`, bump to 0.61 with a CHANGELOG entry,
  commit, bookmark `guide-steps`.

### Task 2: Glue-ups list their strips as tables and dry-fit them (bookmark `glue-tables`)

**Status:** Glue-up strip lists are tables (a one-strip panel stays a sentence), strips number on across sub-panels, and each glue-up has its own dry-fit step; as planned.

**Files:**
- Modify: `core/.../guide/StepStages.kt` (`glueSteps`, `mortarStep`, `gluePanels`),
  `BoardStages.kt` (`prepare`), `CubesStages.kt` (`glueBand`), `PieceStages.kt` (`glueSticks`),
  `ChevronStages.kt` (any glue-up that lists strips)
- Test: `core/src/commonTest/.../guide/StagePlannerTest.kt` and the builder tests that assert
  glue-up wording

**Interfaces:**
- Consumes: `StageStep.Table`, `stage(...)` from Task 1.

- [ ] **Step 1: Write the failing tests** (example A, `ShopProfile()`, `Examples.fmt`):
  - `prepareNoLongerMentionsOrder`: no step of stage `PREPARE` contains "in order"; its first step
    is "Have clamps and cauls ready before you open the glue."
  - `glueUpListsStripsAsTable`: stage `GLUE_PANELS` has a `Table` with intro
    `"Glue up sub-panel 1A from strips 1–4, left to right. It is 6-1/8\" wide, with strips 1-9/16\" tall and 23\" long."`,
    columns `["Strip", "Wood", "Width"]` and rows
    `[["1","Black Walnut","1-5/8\""],["2","Hard Maple","1-1/2\""],["3","Black Walnut","1-1/2\""],["4","Hard Maple","1-1/2\""]]`;
    1B's table numbers its rows 5 to 8.
  - `glueUpDryFitsFirst`: the `GLUE_PANELS` stage has, before the first table, the step
    "Dry-fit each panel's strips in the order of its table, with the clamps set, before you spread
    any glue."
  - `singleStripPanelStaysASentence`: example G's sub-panel 1A (one strip) is a `Text` step
    "Glue up sub-panel 1A from strip 1: Hard Maple 6-1/8\". It is …" (no table).
  - Brick (example C) lists its mortar panel's strips as a table too; basketweave (F) panel 1's
    sub-panels are tables with 15 rows each.
- [ ] **Step 2:** Run `./gradlew :core:jvmTest --tests 'StagePlannerTest'`; expect failures.
- [ ] **Step 3: Implement.** A panel with two or more strips becomes a `Table` (intro sentence as
  above, numbers continuing across sub-panels); one strip stays a sentence. Move the dry-fit out of
  `prepare` into each strip glue-up stage (long-grain panels, mortar, the cubes band says "Dry-fit
  each sub-panel's pieces …"; basketweave's stick glue-up says "Dry-fit the sticks …").
- [ ] **Step 4:** Run `./gradlew :core:allTests`; pass. The app's goldens that show a Build tab
  change: run `recordRoborazziDesktop`, look at each changed PNG.
- [ ] **Step 5:** Format, detekt, 0.62 with CHANGELOG, commit, bookmark `glue-tables`.

### Task 3: The other lists become tables (bookmark `list-tables`)

**Status:** The mill list, chaotic rows, chevron slides and pixel-grid panels are tables. It also emits a sentence for a one-row list, which the steps did not say.

**Files:**
- Modify: `core/.../guide/BoardStages.kt` (`buyAndMill`, `millStep`), `PanelRows.kt`
  (`paintedRowSteps`, `drawnRowSteps`), `ChevronStages.kt` (column slides)
- Test: `StagePlannerTest.kt`, `ChaoticBuilderTest.kt`, `ChevronBuilderTest.kt`,
  `PixelGridBuilderTest.kt`

- [ ] **Step 1: Write the failing tests:**
  - `millListIsATable` (example A): stage `BUY_AND_MILL` keeps its buy and total sentences, then a
    `Table` with intro "Mill these parts:" and columns `["Parts","Wood","Size","For","How"]`; its
    first row is `["1","Black Walnut","1-5/8\" × 1-9/16\" × 23\"","panel 1A","Plane 8/4 stock to 1-5/8\", then rip to 1-9/16\"."]`.
    A part with no stock thick enough says, in How, "No stock is that thick: laminate it from
    thinner boards or buy thicker stock."; a laminated part's How ends "Face-glue in pairs.". A
    single part stays a sentence.
  - `chaoticRowsAreATable` (example H): the arrange stage has a `Table` with columns
    `["Row","Turned","Shift"]`, row 1 `["1","No","1/2\" right"]`, row 2 `["2","Yes, 180°","15/16\" left"]`,
    8 rows, after the sentence beginning "Lay the rows in order from one end".
  - `chevronSlidesAreATable` (example E): columns `["Column","Slide"]`, first row
    `["2","43/64\" (0.672\")"]`, one row per column after the first, intro "Line up the tips of the
    columns' first ends, then slide each along its length, away from those ends, so its first
    stripe meets the column before's at the seam:".
  - `pixelPanelsAreATable` (example G): columns `["Panel","Rows","Turned 180°"]`, rows
    `["1","1, 5, 6, 10","—"]`, `["2","2, 3, 7, 8","3, 8"]`, `["3","4, 9","—"]`.
- [ ] **Step 2:** Run the four test classes; expect failures.
- [ ] **Step 3: Implement** with the same cell formatting the sentences use today.
- [ ] **Step 4:** `./gradlew :core:allTests`, then record and look at goldens.
- [ ] **Step 5:** Format, detekt, 0.63 with CHANGELOG, commit, bookmark `list-tables`.

### Task 4: Panels are named where they are made and used (bookmark `panel-lineage`)

**Status:** Panels are named where they are made and used in basketweave and chevron. It also renamed basketweave's rip stage "Rip panel 1 into sticks".

**Files:**
- Modify: `core/.../guide/PieceStages.kt` (`ripSticks`, `glueSticks`), `StepStages.kt`
  (`crosscut`, `flattenPanels`), `ChevronStages.kt` (staircase, rip columns), `CubesStages.kt`,
  `RecipeStages.kt` (what each stage is told about the panels it acts on)
- Test: `BasketweaveBuilderTest.kt`, `ChevronBuilderTest.kt`, `CubesStagesTest.kt`,
  `StagePlannerTest.kt`

**Rule:** a build has *generations* when a panel is glued from pieces cut from another panel
(basketweave's sticks, chevron's staircase and columns). Where it does, every stage that cuts,
flattens or glues a panel names it, the stage that cuts a panel into pieces that make the next one
says the old panel is used up, and the glue-up of the new panel says what it is made from. Builds
without generations keep today's wording.

- [ ] **Step 1: Write the failing tests:**
  - Example F, `RIP_ASSEMBLY`: last step "This uses up sub-panels 1A and 1B: their sticks are glued
    into panel 2 next."
  - Example F, the stick glue-up's first step: "Panel 2 is glued from the 10 sticks of panel 1."
  - Example F, `CROSSCUT`: title "Crosscut panel 2 into slices"; first step "Square one end of
    sub-panels 2A and 2B first, taking off as little as you can."
  - Example E: the crosscut title is "Crosscut panel 1 into slices"; the staircase glue-up says
    "This uses up panel 1's slices."; the column rip stage title is "Rip panel 2 into columns".
  - Examples A and B: stage titles and the crosscut's first step are unchanged
    ("Crosscut the slices", "Square one end of each panel first, taking off as little as you can.").
- [ ] **Step 2:** Run those classes; expect failures.
- [ ] **Step 3: Implement** by passing each stage the panel labels it acts on and whether the
  build has generations (`RecipeStages` knows: a `Glue` whose inputs come from a `Rip` or a
  `Crosscut`).
- [ ] **Step 4:** `./gradlew :core:allTests`; record and look at goldens.
- [ ] **Step 5:** Format, detekt, 0.64 with CHANGELOG, commit, bookmark `panel-lineage`.

### Task 5: The legend leaves the drawing (bookmark `diagram-legend`)

**Status:** `Diagram.legend` / `LegendEntry` carry the species legend; the app draws `DiagramLegend` and the packet writes a swatch line; as planned.

**Files:**
- Modify: `core/.../guide/Diagram.kt`, `StageDiagrams.kt` (`glueDiagram` and every diagram that
  draws a legend), `CubesDiagrams.kt` (`bandDiagram`), `StageDiagramSvgBuilder.kt`,
  `core/packet/ShopPacketExporter.kt`, `app/.../ui/diagram/DiagramCanvas.kt`,
  `app/.../ui/editor/BuildTab.kt`
- Create: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/diagram/DiagramLegend.kt`
- Test: `StageDiagramsTest.kt` (create if absent), `ShopPacketExporterTest.kt`,
  `app/src/desktopTest/.../ui/diagram/DiagramLegendTest.kt`

**Interfaces:**
- Produces: `data class LegendEntry(val fill: Rgb?, val name: String)` and
  `Diagram(width, height, elements, legend: List<LegendEntry> = emptyList())`;
  `@Composable fun DiagramLegend(legend: List<LegendEntry>, modifier: Modifier)` (a `FlowRow` of
  swatch + `labelSmall` name, tags `diagram-legend` and `legend-<i>`).

- [ ] **Step 1: Write the failing tests:**
  - `glueDiagramLegendIsData` (example A stage 3): `diagram.legend` ==
    `[LegendEntry(walnut base, "Black Walnut"), LegendEntry(maple base, "Hard Maple")]`, and no
    element is a `Text` with a species name; the diagram's height ends at the dimension line plus
    `MARGIN`.
  - Packet: each legend is a `<div class="legend">` after its `<svg>` with one swatch `<span>` per
    entry and the escaped name.
  - `DiagramLegendTest.wrapsLongNames`: at 380 dp wide, a legend of three entries named with 40
    characters each shows every name in full (`assertTextEquals`) and its nodes' bounds do not
    intersect.
- [ ] **Step 2:** Run; expect failures.
- [ ] **Step 3: Implement**: diagram builders stop emitting legend boxes and text; the Build tab
  draws `DiagramLegend` under the canvas; the packet writes the legend `div` with CSS for swatches.
- [ ] **Step 4:** All tests; record and look at goldens.
- [ ] **Step 5:** Format, detekt, 0.65 with CHANGELOG, commit, bookmark `diagram-legend`.

### Task 6: A label placer in the core, used by the SVG (bookmark `label-placer`)

**Status:** `LabelPlacer.kt` (`place`, `LabelMeasure`, `PlacedLabel`, `PlacedDiagram`) and the SVG use it. It also added align, gap and tick to the measure and grows the bounds up and left, which the steps did not say.

**Files:**
- Create: `core/src/commonMain/kotlin/com/jaygindin/graincraft/core/guide/LabelPlacer.kt`
- Modify: `StageDiagramSvgBuilder.kt` (draw from the placed diagram; leader lines as thin
  `<line>`s), `StageDiagrams.kt` / `CubesDiagrams.kt` only where a label's anchor is wrong
- Test: `core/src/commonTest/.../guide/LabelPlacerTest.kt`, `StageDiagramSvgBuilderTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  /** A label's width and height, in the diagram's inches at the scale it is drawn. */
  fun interface LabelMeasure { fun size(text: String): Pair<Double, Double> }

  data class PlacedLabel(
    val text: String,
    val x: Double, // top-left, inches
    val y: Double,
    val width: Double,
    val height: Double,
    val fill: Rgb?, // the shape the label sits on, for ink choice; null when it sits on the page
    val leader: DiagramElement.Line?, // from the label to what it names, when it had to move
  )

  /** The diagram's shapes and lines as given, its labels placed apart, and the grown bounds. */
  data class PlacedDiagram(
    val width: Double,
    val height: Double,
    val shapes: List<DiagramElement>, // every element with its label removed; no Text
    val labels: List<PlacedLabel>,
  )

  fun place(diagram: Diagram, measure: LabelMeasure): PlacedDiagram
  ```
- **Placement:** labels are placed in element order. Obstacles are the labels already placed and
  the bounding boxes of every filled `Box`/`Polygon` except the label's own shape. A label takes the
  first candidate that hits no obstacle and stays inside x ≥ 0:
  - a `Box`/`Polygon` label: centred inside its shape if it fits inside the shape's bounding box,
    else centred above the shape, else below, then the tiers below;
  - a `Dimension` label: centred above its line, then centred below, then past its right end, then
    past its left end, then the tiers below;
  - a `Text`: at its anchor (`x`, `y` is its baseline, as today), then above by its height, then
    below, then the tiers below.
  - **tiers below:** under the lowest shape or label so far, one label height plus 0.1" further
    each time, at the preferred x clamped to x ≥ 0, with a `leader` from the label's nearest edge
    to its anchor. A label always finds a place; the diagram's bounds grow to hold it.
- The SVG measures text as `width = length × 0.6 × LABEL_PX / ppi`, `height = 1.2 × LABEL_PX / ppi`
  inches, where `ppi` is the SVG's pixels per inch.

- [ ] **Step 1: Write the failing tests:**
  - `noOverlapInAnyExampleDiagram`: for every stage diagram of examples A to H, placed with the SVG
    measure at `STAGE_PIXELS_PER_INCH`, no two labels' rectangles intersect and no label intersects
    a filled shape's bounding box other than its own.
  - `crowdedDimensionsMoveToTiers`: two `Dimension`s 0.2" apart on one line, each with a label 1"
    wide, place the second label below the first's tier with a non-null `leader`.
  - `labelThatFitsStaysPut`: a `Box(0,0,4,1, fill, "1A")` with a 0.3"×0.2" label is centred at
    (1.85, 0.4), `leader == null`.
  - `boundsGrow`: when a label is pushed to a tier below the diagram, `height` > the input height.
  - Example D's bevel-rip diagram: every label ("Black Walnut blank", "Fence", the blank's three
    dimensions, "Hard Maple" and its two) is present and apart.
- [ ] **Step 2:** Run `./gradlew :core:jvmTest --tests 'LabelPlacerTest'`; expect failures.
- [ ] **Step 3: Implement** `place`, and draw the SVG from it at the fixed 11 px label size.
- [ ] **Step 4:** `./gradlew :core:allTests`, packet tests updated to the new SVG.
- [ ] **Step 5:** Format, detekt, 0.66 with CHANGELOG, commit, bookmark `label-placer`.

### Task 7: The app draws placed labels at a readable size (bookmark `canvas-labels`)

**Status:** `DiagramCanvas` draws placed labels at the small label size, fitted to the pane with a 15 dp/in floor and a desktop scrollbar (`HorizontalScrollIndicator`). It took four review rounds: stacked the cubes bevel-rip blanks, added the floor, the scrollbar and the label limit.

**Files:**
- Modify: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/diagram/DiagramCanvas.kt`
- Test: `app/src/desktopTest/.../ui/diagram/DiagramCanvasTest.kt` (create if absent), the diagram
  goldens

**Interfaces:**
- Consumes: `place`, `PlacedDiagram`, `LabelMeasure` from Task 6.

- [ ] **Step 1: Write the failing tests:**
  - `labelsKeepTheThemeSize`: at 380 dp and at 1000 dp, the canvas measures labels with the theme's
    `labelSmall` font size (expose an `internal fun placedFor(diagram, widthDp, measurer, style):
    PlacedDiagram` and assert every label's height in inches × scale equals the measured line
    height).
  - `noOverlapAt380dp`: for every stage diagram of examples A to H, `placedFor(…, 380.dp, …)` has
    no two intersecting labels.
- [ ] **Step 2:** Run; expect failures.
- [ ] **Step 3: Implement.** Keep the fit-to-width scale and the minimum scale with sideways
  scroll; measure labels with the `TextMeasurer` at `labelSmall` and convert to inches by the scale;
  call `place`; size the canvas to the placed bounds; draw labels at their positions (ink by the
  `fill` they sit on, as today) and leaders as thin lines in the theme's ink.
- [ ] **Step 4:** All app tests; `recordRoborazziDesktop`, look at every changed PNG.
- [ ] **Step 5:** Format, detekt, 0.67 with CHANGELOG, commit, bookmark `canvas-labels`.

### Task 8: Results tabs are Build, Lumber, Issues (bookmark `tab-order`)

**Status:** Tabs are Build, Lumber, Issues and the editor opens on Build. It also added the Issues badge (`tab-issues-badge`) that the design assumed already existed.

**Files:**
- Modify: `app/.../ui/editor/EditorTab.kt` (`RESULTS = listOf(BUILD, LUMBER, ISSUES)`),
  `EditorScreen.kt` (the tab shown when Preview was selected and the window widens: `BUILD`), the
  narrow layout's tab list (Preview, Build, Lumber, Issues), and the default selected results tab
  (`BUILD`)
- Test: `EditorNavigationTest.kt`, `EditorScreenTest.kt`

- [ ] **Step 1: Write the failing tests:** the results tabs' tags appear in the order
  `tab-build`, `tab-lumber`, `tab-issues`; a newly opened editor shows the Build tab's content; in
  a narrow window the tabs are `tab-preview`, `tab-build`, `tab-lumber`, `tab-issues`; with Preview
  selected, widening the window shows Build; the Issues tab still shows its count badge.
- [ ] **Step 2:** Run; expect failures.
- [ ] **Step 3: Implement.** Keyboard shortcuts that select tabs by number follow the new order;
  update their help text if any.
- [ ] **Step 4:** All app tests; record and look at goldens.
- [ ] **Step 5:** Format, detekt, 0.68 with CHANGELOG, commit, bookmark `tab-order`.

### Task 9: Docs (bookmark `guide-readability-docs`)

**Status:** README, CODE-TOUR, roadmap, AGENTS.md and these notes updated; `shownCompile`'s KDoc corrected.

**Files:** `README.md` (the Build tab and guide description), `docs/CODE-TOUR.md` (`StageStep`,
`LabelPlacer`, `DiagramLegend`), `docs/roadmap.md` (finger grips and feet wait for phase 3, with a
line on what they need: dimensions, a view, routing steps), this plan's Status notes.

- [ ] **Step 1:** Update the files; run `./scripts/ci.sh`; exit 0.
- [ ] **Step 2:** 0.69 with CHANGELOG, commit, bookmark `guide-readability-docs`.
