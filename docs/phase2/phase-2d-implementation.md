# Phase 2d and 2e Implementation Plan: boards from your lumber

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`)
> syntax for tracking. When a task is finished, add a **Status:** line under its heading saying what
> was done and where it differs from the steps.

**Goal:** Plan any board from the owner's lumber, claim pieces when it is started, put its leftovers
back in the list when they are cut, and mark it built.

**Architecture:** One pure function in `core.stock`, `planLumber`, matches strips to pieces. The
Lumber tab, build guide, packet, library and suggestions all read the `LumberPlan` it returns. Boards
in progress are `BoardBuild`s inside `Rack`, saved with the pieces they claim. In the app, one
`SharedRack` replaces the Lumber screen's private copy, so every screen sees the same lumber.

**Tech Stack:** as phase 6 (see `gradle/libs.versions.toml`). No new dependencies.

**Spec:** [phase-2d-boards-from-lumber-design.md](phase-2d-boards-from-lumber-design.md). Read it
first; where this plan and the design disagree, the design wins.

**Start after** the open code review fixes (jgindin/graincraft#164 to #168 and #173 to #179) are
merged. They change `StoredValue`, `RackViewModel`, `AppController`, `App.kt` and `ViewerApp.kt`,
which Task 4 builds on: `StoreNotices.attempt`, `StoredValue.flush` and `finishBeforeClosing`.

## Global Constraints

- Everything in `AGENTS.md` binds: `:core` pure (JVM and Wasm), no `java.*` in `commonMain`, Material
  3 components and Material Symbols only, no colour literals or `fontSize =` in screens, a `testTag`
  on every interactive element, no detekt suppressions, test first, every new test mutation-checked.
- **An empty rack changes nothing:** the same board feet to the last digit, the same guide and packet,
  and no existing golden changes. Fakes start with an empty rack, so `verifyRoborazziDesktop` proves
  it.
- Tests assert `Length` values, not displayed text, except in tests of the text.
- Matching, compiling and planning never run on the main thread: use `AppGraph.compute`.
- An ordinary design's plan is never saved. The rack changes only when the owner confirms.
- `rack.json` goes to schema 3 once, in Task 9. A newer or unreadable rack locks planning: every
  screen shows what it shows today.
- The words in quotes below are the design's proposals; put new ones in the PR for the owner.
- **Version control:** `jj`, one PR per task on its own bookmark, "Rebase and merge", merged by the
  owner. Each PR takes the next version (0.001 up), adds a `CHANGELOG.md` entry and updates
  `docs/CODE-TOUR.md`.
- Tests run with `./gradlew :core:jvmTest --tests '<Class>'` and
  `./gradlew :app:desktopTest --tests '*<Class>'`. Every task ends with `./scripts/ci.sh`.

## Review Focus

1. **A piece is added, cut or removed on the Lumber screen, then a board is opened or shown again:**
   its plan uses the new lumber without a restart. Test: `SharedRackTest.bothScreensSeeOneRack`
   (Task 4).
2. **The kerf or rough edge allowance is changed after a board is started:** the strips are the same
   but may no longer fit, so the board asks for Plan again. Test:
   `BoardLumberTest.aWiderKerfMakesTheClaimStale` (Task 11).
3. **A sync claims a piece while the Start dialog is open:** Start claims nothing that is taken; the
   dialog plans again. Test: `StartBoardDialogTest.aPieceTakenMeanwhileIsNotClaimed` (Task 11).
4. **Every strip from a piece is spoiled:** its leftovers are saved, and all its strips are needed
   again. Test: `BoardBuildTest.spoilingEveryStripStillCutsThePiece` (Task 9).
5. **The window closes right after Start or Record cuts:** the change is on disk. Test:
   `SharedRackTest.closingWaitsForTheLastChange` (Task 4).

## File map

| File | Change |
|---|---|
| `core/.../fabrication/CutList.kt` | `PartOrientation` public and serializable; `CutPart.orientation` |
| `core/.../stock/StripNeed.kt` | new: a strip to find lumber for, to and from `CutPart` |
| `core/.../stock/LumberPlan.kt` | new: `planLumber` and its result |
| `core/.../stock/Leftovers.kt`, `Shopping.kt` | new: what each piece leaves; what to buy |
| `core/.../guide/PieceCuts.kt` | new: cutting steps and diagram |
| `core/.../guide/LumberGuide.kt` | new: the milling stage from a plan |
| `core/.../stock/BoardBuild.kt`, `Builds.kt` | new: the record, and what `Rack` does with it |
| `core/.../sync/BuildCombine.kt`, `RackCombine.kt` | combining boards in progress |
| `app/.../data/SharedRack.kt` | new: the one rack the app edits |
| `app/.../ui/lumber/` | new: `BoardLumber`, Start and Record cuts dialogs, piece cards |
| `app/.../ui/editor/LumberTab.kt`, `viewer/BoardScreen.kt` | the tab, in both apps |
| `app/.../ui/library/`, `ui/rack/`, `ui/editor/Suggest*` | badges, filter, claims, woods I have |

Each task's tests sit in the matching test package. Examples V to Z go in
`core/src/commonTest/.../stock/PlanExamples.kt` as `wal14`, `wal9`, `map3`, `wal20` and the compiled
`Examples.a`, and later tasks use them.

---

## Task 1: Matching strips to pieces (core)

**Status:** Built as written, in `core.stock` (`StripNeed.kt`, `LumberPlan.kt`), with
`PartOrientation` public and `CutPart.orientation` as the file map says. Planning 200 designs against
500 random pieces on the JVM takes 0.29 s cold and 0.13 s warm, so pieces are only grouped by wood.
The order has no key for a tie between the two ways round: on one piece they tie only when they are
the same.

**Files:** Create `StripNeed.kt`, `LumberPlan.kt`. Modify `CutList.kt`, `RecipeCutList.kt`,
`Recipe.kt` (`BevelRip` becomes `@Serializable`). Test `StripNeedTest`, `LumberPlanTest`,
`PlanExamples.kt`.

**Produces:**

```kotlin
// CutPart gains: val orientation: PartOrientation   (what cutPart() was given)
@Serializable
data class StripNeed(
  val id: Int, val woodId: String, val width: Length, val height: Length, val length: Length,
  val orientation: PartOrientation, val panelNames: List<String>,
  val laminated: Boolean = false, val bevel: BevelRip? = null,
)
fun stripsOf(parts: List<CutPart>): List<StripNeed>          // one per copy; ids 0, 1, … in order
fun partsOf(strips: List<StripNeed>, profile: ShopProfile): List<CutPart>  // alike but for the id → one row

@Serializable data class PlacedStrip(val stripId: Int, val thickness: Length, val rip: Length)
@Serializable data class PlanSection(val length: Length, val strips: List<PlacedStrip>) {
  val planedTo: Length   // the thickest strip
}
data class PlannedPiece(val piece: StockPiece, val sections: List<PlanSection>, val cut: Boolean = false)
data class LumberPlan(val strips: List<StripNeed>, val pieces: List<PlannedPiece>,
                      val unplaced: List<StripNeed>)          // pieces by label, unplaced by id
fun planLumber(strips: List<StripNeed>, pieces: List<StockPiece>, profile: ShopProfile): LumberPlan
fun StripNeed.fits(size: UsableSize): Boolean                 // either way it may lie
```

`planLumber` takes strips by `length` descending, `width × height` descending, then `id`. For each it
picks the smallest candidate by this order, or leaves the strip unplaced:

```kotlin
compareBy<Candidate>(
  { it.usable.thickness.nanometres * (it.rip + kerf).nanometres }, // waste; the strip's own area is constant
  { it.section == null },                                          // a started section first
  { it.sectionLength - strip.length },
  { it.usable.length }, { it.usable.width },
  { it.piece.label }, { it.piece.id }, { it.sectionIndex },
)
```

A candidate is a (piece, section or new section, way round) that satisfies the design's three
inequalities. The caller filters removed and claimed pieces; `planLumber` matches the wood.

- [ ] **Step 1: Write the failing tests.**
  - `StripNeedTest.partsSurviveTheRoundTrip`: `partsOf(stripsOf(parts), profile) == parts` for every
    design in `Examples`.
  - `LumberPlanTest.exampleV` to `exampleY`: every section's length, `planedTo`, and each strip's
    thickness and rip, as the design gives them. For W:

    ```kotlin
    val plan = planLumber(walnutOf(Examples.a), listOf(wal14, wal9), ShopProfile())
    assertEquals(listOf("WAL 9", "WAL 14"), plan.pieces.map { it.piece.label.toString() })
    assertEquals(listOf(inch(23)), plan.pieces[1].sections.map { it.length })
    assertEquals(List(3) { inch(1, 1, 2) }, plan.pieces[1].sections[0].strips.map { it.rip })
    assertEquals(emptyList(), plan.unplaced)
    ```
  - `exactFitAndOneNanometreShort`: two strips and one kerf exactly fill a width, and then a length;
    1 nm less leaves one unplaced.
  - `edgeGrainNeverTurns`, `faceGrainNeverTurns`, `endGrainTurns`: a piece that fits only the other
    way round.
  - `aShorterStripSharesASection`; `tiesTakeTheLowestLabel`; `otherWoodsAreIgnored`;
    `anEmptyRackPlacesNothing`; `theOrderOfPiecesDoesNotMatter`.
  - `everyPatternPlansSoundly`: for every design in `Examples`, against 80 seeded random pieces of
    its woods: the design's inequalities hold, and each strip is placed or unplaced exactly once.
  - `agreesWithTheCheck`: over the same pieces, one whose `checkPiece(...).fits` has no `Fits` never
    gets an edge- or face-grain strip, or an end-grain strip at least 1/4" both ways.
- [ ] **Step 2:** Run both classes; they fail to compile.
- [ ] **Step 3:** Implement, one file per type as in the file map.
- [ ] **Step 4:** Run `./gradlew :core:allTests koverVerify`; all pass, `CutListTest` unchanged.
- [ ] **Step 5: Measure.** In a throwaway test, plan 200 designs (`Examples` repeated) against 500
  random pieces on the JVM, and write the time in this task's Status. Over 2 seconds: group pieces by
  wood once and skip pieces no strip fits before anything else, then measure again.
- [ ] **Step 6: Commit** (`plan-lumber`).

## Task 2: Leftovers and what to buy (core)

**Status:** Built as written, in `core.stock` (`Leftovers.kt`, `Shopping.kt`). `WIDE_LUMBER` is
declared in `fabrication/CutList.kt`, and `LumberWidthAuditor` uses it too.

**Files:** Create `Leftovers.kt`, `Shopping.kt`. Test `LeftoversTest`, `ShoppingTest`.

**Consumes:** Task 1.

**Produces:**

```kotlin
/** [edges] has one entry per section; null where nothing usable is left. */
data class Leftovers(val end: PieceSize?, val edges: List<PieceSize?>)
fun leftovers(size: PieceSize, sections: List<PlanSection>, profile: ShopProfile): Leftovers

data class ToBuy(val lumber: StockLumber, val minWidth: Length?, val minLength: Length)
data class Shopping(val lines: List<ToBuy>, val total: Double)
fun shoppingFor(strips: List<StripNeed>, profile: ShopProfile): Shopping
```

A leftover with `errors()` of `TOO_SMALL` is null. `end` keeps the piece's own thickness and full
entered width; an edge is `Surfaced(planedTo)` and usable-width based. `shoppingFor` is
`lumber(partsOf(strips), profile)`, with `minWidth` = widest rip + `roughEdgeAllowance` and
`minLength` = longest strip. `minWidth` is null when that rip is over `WIDE_LUMBER` (12", `internal`
in `fabrication/CutList.kt`, for the lumber width auditor to use too): the part is glued up.

- [ ] **Step 1: Write the failing tests.** `LeftoversTest`: V, both pieces of W (`WAL 9`: a 7/8" end
  and a 1/16" edge), a piece used to its exact length and width, one a kerf short of that.
  `ShoppingTest`: Y (8/4, 2.725 BF within 1e-3, 1-13/16", 23"); `nothingPlacedIsTodaysLumber`, which
  is `assertEquals(compiled.lumber.byStock, shopping.lines.map { it.lumber })` with no tolerance, and
  the same for `total`, for every design in `Examples`; `aPartWiderThan12InchesHasNoWidth`.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** `./gradlew :core:allTests`.
- [ ] **Step 5: Commit** (`plan-leftovers`).

## Task 3: Cutting steps and diagram (core)

**Status:** Built in `core.guide`, not `core.stock`: the guide may read the rack's types, never the
other way round. `cuttingDiagram` also takes the strips, for their lengths, and both it and
`cuttingSteps` take the shop profile, whose kerf and rough edge allowance place the strips and
leftovers. A strip's letter, in the diagram and the steps, comes from its id through `stripLetters`
in `StripNeed.kt` (A to Z without I, M and O, then AA, AB), so a wood's letters need not run on.
They are letters because the glue-up tables number the strips by their place in the panel. The owner
later chose to shorten long pieces with break marks (Task 8b says how), and had the steps and the
drawing changed after trying them; the table below is as they are now. Across the board
everything is in proportion, stretched by one factor, at most 4, when the narrowest strip is too
narrow to hold its letters.

**Files:** Create `core/.../guide/PieceCuts.kt`; move `PieceSize.text(f)` from the app's `RackText.kt` to
`StockPiece.kt`, public. Test `PieceCutsTest`, `LabelPlacerTest` (the new diagrams keep labels apart).

**Produces:**

```kotlin
fun cuttingSteps(
  planned: PlannedPiece, strips: List<StripNeed>, profile: ShopProfile, f: UnitFormatter,
): List<CuttingStep>                                                  // a line, and lines under it
fun leavesText(leftovers: Leftovers, f: UnitFormatter): String?      // null when nothing is left
fun cuttingDiagram(
  planned: PlannedPiece, strips: List<StripNeed>, woods: Woods, profile: ShopProfile,
  f: UnitFormatter,
): Diagram
```

Steps, one operation at a time over all the sections. With one section no step names it:

| When | Text |
|---|---|
| sections shorter than what is left of the piece, a step for each run of one length | `Crosscut 23" from one end.` or `Crosscut 4 lengths of 23" from one end: sections 1 to 4.`, later ones `from the same end`, and `The rest is section 4.` when the last takes all that is left |
| rough | `Joint one edge, and plane to 1-9/16".` or `Joint one edge of each section.` |
| rough with several sections, or surfaced and thicker than `planedTo` | `Plane to 1-9/16".`, `Plane each section to 9/16".` or `Plane sections 1, 2 and 3 to 9/16", and section 4 to 1/2".` |
| always, a step for each width and count | `Rip 2 strips 1-9/16" wide: L and N.`, `Rip 1 strip 1-9/16" wide from section 4: B.` or `Rip 3 strips 1-9/16" wide from each of sections 1, 2 and 3:`, a line under it for each section: `Section 3: AD, AE and A` |
| strips thinner than `planedTo`, a step for each thickness | `Plane strip A, from section 3, to 1/2" thick.` or `Plane these strips to 1/2" thick:` with a line for each section |
| strips shorter than the section, a step for each length | `Cut strips B and C to 18" long.`, by section as above |
| an end of 1" or more is left over | `Check that WAL 8 is still on the 3" piece left over. Pencil it on again if your mark was on a part you cut off.` |

Cross-sections use `formatFine`, lengths `format`. `leavesText` is
`Leaves 8/4 × 6-1/4" × 26-7/8", and 1-9/16" × 1-1/8" × 23"`.

The diagram is the piece's wide face, in proportion across the board, stretched when strips are
narrow, and with long stretches along it shortened by a break mark, its length across the page: the
label as `Text` above it, sections from the left, numbered when there are several, strips as filled
lettered `Box`es, leftovers `hatched`, the end left over named, waste without a fill, dashed `Line`s
at crosscuts, and a `Dimension` for each section, the end left over, the length and the width.

- [ ] **Step 1: Write the failing tests.** The exact steps for V (two sections), W's `WAL 14`
  (the design's three lines) and X; a surfaced piece already to thickness; a shared section with a
  shorter strip. For the diagram of V: 4 lettered boxes, 3 hatched ones, none overlapping or outside
  50 × 6-1/4.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** `./gradlew :core:allTests`.
- [ ] **Step 5: Commit** (`piece-cuts`).

## Task 4: One rack for the whole app

**Status:** Built as written, in `app.data.SharedRack`. The rack is now read when the app starts; a
newer or unreadable one is still only shown on the Lumber screen, with no notice. `RackViewModel`
has no `flush`, and the slow-save test moved from `AppControllerListsTest` to `SharedRackTest`.

Today the Lumber screen owns the only live copy, and the store reports only a sync's changes. A
second screen editing the rack would not be seen.

**Files:** Create `data/SharedRack.kt`. Modify `RackViewModel`, `App.kt`, `ViewerModels.kt`,
`ViewerApp.kt`. Test `SharedRackTest`, `RackViewModelTest`.

**Produces:**

```kotlin
class SharedRack(private val store: RackStore, private val clock: Clock, private val newId: () -> String) : ViewModel() {
  val load: StateFlow<RackLoad?>                  // null while loading
  fun update(change: (Rack) -> Rack): Boolean     // false: locked, or the change no longer applies
  fun now(): Long
  fun newId(): String
  suspend fun startNew(): String?                 // the name the old file was kept under
  suspend fun flush()
}
```

It takes over `RackViewModel`'s `StoredValue`, `save`, `update` and `startNewRack` unchanged.
`RackViewModel` takes a `SharedRack` in place of `store`, `clock` and `newId`. `AppShell` and
`rememberViewerModels` make one with `viewModel {}`; `AppShell` registers its `flush` with
`finishBeforeClosing`, replacing `onRackOpened`.

- [ ] **Step 1: Write the failing tests:** `bothScreensSeeOneRack` (a piece added through one
  `RackViewModel` is in a second one's rows), `closingWaitsForTheLastChange` (a slow save finishes
  before `prepareToClose` returns), `aLockedRackIsNeverWritten`, `aStaleChangeReturnsFalse`.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** Run the `ui.rack` and `viewer`
  tests; no expectation changes.
- [ ] **Step 5: Commit** (`shared-rack`).

## Task 5: The Lumber tab, in both apps

**Status:** Built, with these differences:

- `BoardLumber` is a view model, so its scope is optional and comes last. `EditorRoute`, which keeps
  the editor's, is in `AppController.kt`.
- `BoardLumberState` also has the profile and the pieces the plan was offered, and is not a data
  class: the tab uses a state only for the very compile it shows, so states are compared by identity.
- A rack with no pieces in it shows the tab as it was.
- The smallest board to buy is given to the 64th whatever the owner's precision, so that a coarse
  precision can't round it down to a board that is too small.
- `WAL 14` shows whole at both sizes, because its long stretches are drawn shortened with a break
  mark, as the owner decided (Task 3). A piece with many sections may still scroll sideways.
- Narrow strips are drawn taller, with the whole board in proportion, so that their letters fit inside
  them. Strips thinner than about 1/4" may still have their letters outside.
- Which pieces are open is kept by the screens, so it outlasts a visit to the preview, and an open
  piece shows nothing while its new cuts are worked out, never the last plan's.

**Files:** Create `ui/lumber/BoardLumber.kt`, `ui/lumber/FromYourLumber.kt`. Modify `LumberTab.kt`,
`ResultsPane.kt`, `EditorScreen.kt`, `BoardScreen.kt`, `App.kt`, `ViewerApp.kt`. Test
`BoardLumberTest`, `LumberTabTest`, `BoardScreenTest`, screenshots.

**Consumes:** Tasks 1 to 4.

**Produces:**

```kotlin
class BoardLumber(rack: SharedRack, compiled: Flow<CompiledDesign?>, profile: StateFlow<ShopProfile>,
                  compute: CoroutineDispatcher, scope: CoroutineScope? = null) : ViewModel() {
  val state: StateFlow<BoardLumberState?>         // null: loading, a locked rack, or no compiled design
}
class BoardLumberState(val compiled: CompiledDesign, val profile: ShopProfile,
                       val pieces: List<StockPiece>, val plan: LumberPlan,
                       val leftovers: Map<String, Leftovers>, val shopping: Shopping)
```

The editor's and the phone's board routes each make one beside their view model. `LumberTab` takes
`lumber: BoardLumberState?`; null, or one whose `compiled` isn't the design shown, shows today's
shopping list. Otherwise:

- "From your lumber", only when `plan.pieces` is not empty: a row per piece (tag `plan-piece-<id>`)
  with swatch, label, "3 strips" and location. It opens in place to the diagram, steps and leaves
  line.
- "Shopping list" from `shopping`, each line with "Boards at least 2" wide and 23" long", or
  "Glue up from narrower boards, at least 23" long". With nothing to buy: "Nothing to buy."
- When a piece of the board's woods exists but strips are unplaced: "Not planned from your lumber: 4
  Black Walnut strips."
- The cut list, unchanged.

- [ ] **Step 1: Write the failing tests:** `BoardLumberTest`: W's state; a piece removed plans again;
  a kerf change plans again; a newer rack gives null. `LumberTabTest`: the existing tests pass with
  `lumber = null` and with an empty rack; W shows both pieces, and maple alone to buy; Y shows its
  "Not planned" line. `BoardScreenTest`: the same tab on the phone.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement.
- [ ] **Step 4:** Record new goldens of W's tab with `WAL 14` open, light and dark, desktop and phone.
  Look at each. No existing golden changes.
- [ ] **Step 5: Commit** (`lumber-tab-plan`).

## Task 6: The build guide and shop packet

**Status:** Built, with these differences:

- `BoardLumberState.compiled` stays the design the plan was made for, which the screens compare by
  identity. A second property, `guide`, is that design with its pieces named, and the Build tab shows
  it. `BoardLumber` also takes the woods and the formatter, which the guide's text needs.
- The packet is planned for exactly the design it prints, off the main thread, with the rack and the
  shop of that moment, and waits for a rack still loading (`SharedRack.loaded`). It shares
  `BoardLumber`'s planning. `ShopPacketExporter.html` names the pieces in the guide itself, so its
  parts can't disagree.
- A row for strips from a piece names the strips and points to the piece's own steps, the one place
  that says how to cut it. Rows that said it themselves asked for a crosscut that two parts share
  twice.
- The cut list's "Mill from" names the pieces, then the stock for the rest, through `cutListTable`'s
  `fromPieces`, in the tab and the packet alike. The packet's shopping list has the tab's smallest
  board under each wood (`ToBuy.boardText`). Without a planned piece both are as they were.
- The owned pieces come first within each part, and the parts stay in cut-list order.
- One part from one source is a sentence, as before; any more rows are the table.

**Files:** Create `guide/LumberGuide.kt`. Modify `BoardStages.kt`, `ShopPacketExporter.kt`,
`BoardLumber.kt`, `ExportPacket.kt`, `BoardViewModel.kt`. Test `LumberGuideTest`,
`ShopPacketExporterTest`, `ExportPacketTest`, `PrintPacketTest`.

**Produces:**

```kotlin
/** The same design with its milling stage telling which piece each strip comes from. */
fun CompiledDesign.withLumber(plan: LumberPlan, woods: Woods, profile: ShopProfile, f: UnitFormatter): CompiledDesign
// ShopPacketExporter.html gains: lumber: PacketLumber? = null
data class PacketLumber(val plan: LumberPlan, val shopping: Shopping, val held: Boolean)
```

`mill` works on rows of a part, a count and a source, a piece or lumber to buy. Rows split by part and
source, in cut-list order, owned pieces first. "How" reads `Cut strips B, C and D from WAL 14, by its
steps under "From your lumber".`, the heading in both the Lumber tab and the packet, with the letters of
the piece's diagram; rows to buy keep today's text. With no pieces the same `CompiledDesign` comes back.
`BoardLumberState` gets `guide`, this design, beside `compiled`; the Build tab shows it when
`compiled` is the very design on screen, and that design's own guide otherwise.

The packet adds "From your lumber" before the shopping list: each piece's label, where it is,
diagram, steps and leaves line. When not `held` it says "These pieces are not held for this board."

- [ ] **Step 1: Write the failing tests:** W's rows (1 walnut from `WAL 9`, 3 from `WAL 14`, maple
  from 8/4 stock); X names `MAP 3` and never "4/4 stock"; an empty plan returns `assertSame`; the
  counts per part add up for every example, and the rows name the strips of the pieces' diagrams;
  the packet has the section and escapes a location with `<`; without `lumber` the packet is byte
  for byte today's.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** Run the guide, packet, export
  and print tests. Open one exported packet in a browser and look at its print preview.
- [ ] **Step 5: Commit** (`guide-from-lumber`).

## Task 7: What can I build now (library)

**Status:** Built, with these differences:

- `LibraryPlanner`, in `LibraryLumber.kt`, does the planning and keeps the filter's choice, and
  `LibraryViewModel.lumber` is its result. The view model takes the rack's `load`. A result is for
  one cut list, rack and shop profile, and goes at once when any of them changes, before its
  replacement is worked out.
- An amount that would round to 0.0 BF reads "some": "Short some Hard Maple", or "Short some of 3
  woods".
- `alsoPlannedBy` is a flow the library gives (`LibraryViewModel.alsoPlannedBy(id)`) and both board
  routes pass to `BoardLumber`, which adds it to the finished plan. `EditorRoute` takes the library
  in place of its `load`. Two designs or more read "First and Second also plan on this piece."
- The Android designs screen has the cards' texts and no filter, which neither the design nor this
  plan gives it.
- The chip, the empty state and the cards' line are in `ui/library/CanBuild.kt`.

**Files:** Create `ui/library/LibraryLumber.kt`. Modify `LibraryViewModel.kt`, `LibraryWork.kt`,
`LibraryScreen.kt`, `BoardLumber.kt`. Test `LibraryLumberTest`, `LibraryScreenTest`, `DesignsScreenTest`.

**Produces:**

```kotlin
data class DesignLumber(val pieceIds: Set<String>, val shopping: Shopping) { val canBuild: Boolean }
fun shortText(shopping: Shopping, woods: Woods): String
// LibraryViewModel(graph, rack: StateFlow<RackLoad?>, woods, profile, ...):
//   val lumber: StateFlow<Map<String, DesignLumber>>, by design id
fun LibraryViewModel.alsoPlannedBy(id: String): Flow<Map<String, List<String>>>
```

It is worked out on `graph.compute` after `items` are shown, and again when the items, the rack or
the shop change. It is empty while the rack is locked or has no pieces, and cards then look as today.
Cards show "You have the lumber" or `shortText`: "Short 2.7 BF Hard Maple", two woods joined by
"and", more as "Short 5.4 BF in 3 woods". A `FilterChip` "Can build now" (tag `library-can-build`)
shows only with lumber in the rack. `BoardLumberState` gains `alsoPlannedBy: Map<String, List<String>>`,
piece id to other designs' names, for "Cherry checkerboard also plans on this piece."

- [ ] **Step 1: Write the failing tests:** each text; the filter and its empty state ("No design can
  be built from your lumber yet."); a rack change updates a card without another compile (count the
  compiles); cards show before the plans do; Z's first bullet, each design naming the other.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** Goldens of the library with W's
  rack, light and dark; look at them.
- [ ] **Step 5: Commit** (`library-can-build`).

## Task 8: Suggest woods you have

**Status:** Built, with these differences:

- `planCutList` in `core.stock` (`CutListPlan.kt`) plans a cut list and its shopping. `BoardLumber`,
  the library and the suggestions all use it, so they can't disagree about a board.
- `WoodSuggester.preview(woods, pieces)` takes the rack's pieces, which the dialog has from
  `BoardLumberState`, and `suggest` takes `only` last.
- "Woods I have" are the woods of the pieces in the rack, whatever their size. With the rack
  loading, locked or empty the switch is hidden and limits nothing.
- The marks and the owned woods follow the rack, and the marks the shop profile, while the dialog
  is open.
- When the switch applies and no wood fits, the dialog says "Your woods don't make a board here.
  Turn off Only woods I have.", ending ", or unpin a wood." when one is pinned. Otherwise the
  message is the one from before.
- The dialog has goldens with lumber beside the ones without, which didn't change.

**Files:** Modify `SuggestWoods.kt`, `WoodSuggester.kt`, `SuggestWoodsDialog.kt`, `EditorScreen.kt`.
Test `SuggestWoodsTest`, `SuggestWoodsDialogTest`.

**Produces:** `SuggestRequest.only: Set<String>? = null`, which limits free roles and never a pin;
`WoodSuggester.preview(woods, pieces)` returns
`SuggestionPreview(val board: PatternThumbnail, val haveLumber: Boolean)`.

The switch "Only woods I have" (tag `suggest-owned`) sits under Include Caution woods, hidden with no
lumber. A suggestion whose plan leaves nothing unplaced shows "You have the lumber".

- [ ] **Step 1: Write the failing tests:** only owned woods come back; a pinned wood not owned stays;
  too few owned woods says to turn the switch off; turning it on starts again from page one; the
  mark shows only for a full plan.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** Run the suggestion tests and
  update that dialog's goldens only if the switch shows in them.
- [ ] **Step 5: Commit** (`suggest-owned-woods`).

## Task 8b: What the owner found when trying the Lumber tab

**Status:** Built. What the owner could not follow on two real boards, `CHE 3` and `WAL 8`:

- Nothing assumes where on a board its label is pencilled. Steps say "from one end", and the last one
  has the owner check that the piece left over still has its label.
- Steps go by operation instead of by section, and name each strip where it is ripped. A step is a
  `CuttingStep`: its text, and a line for each section under it when it is done to several.
- The drawing runs from section 1 at the left to the end left over at the right, which has the
  piece's name, its length and the board's width beside it. A long board is shortened until the
  drawing, that width included, shows whole on a 360 dp phone. A longer stretch is always drawn
  longer, with at most one break in each section and in the end.
- An opened piece has **Details**, the Lumber screen's own dialog over the design, in both apps.
- The smallest board to buy is rounded up to the next 1/4", or 5 mm; only its text is.
- The packet leaves the shopping list out when the plan leaves nothing to buy.
- Clicking the words of a labelled switch turns it, in every screen that has one (`LabelledSwitch`).

## Task 8d: The best layout of the strips

**Status:** Built. The owner asked for the best layout after `WAL 8`, where a 1/2" strip was ripped
from a 9/16" section and planed again, though the section planed to 1/2" had room for it.

- The order of the rules, how wood is measured and how the layouts are searched are in the design,
  under "Which piece a strip takes". The code is `LayoutScore.kt` (the rules), `LayoutTable.kt`
  (the best layout, by how many strips of each size a piece gives), `LayoutSearch.kt` (the layouts
  one by one) and `BestLayout.kt` (when each is used, and the budget).
- How often the plan is the best there is, as measured, is under "What the plan promises".
- A leftover narrower than 3/4" isn't saved wood, whatever the keep-or-toss check says
  (`NARROWEST_SAVED`). The owner is still to say what width is worth keeping.
- V's large strip has a section to itself, so tasks here that quote V's layout are out of date. The
  design's examples are right. W is as it was.
- One plan takes a few milliseconds on a desktop, and up to about 0.5 s for many strips of different
  sizes and a large rack. So `planLumber` can be stopped partway, and its callers stop it when their
  work is cancelled.

## Task 8c: Going back

**Status:** Built. The owner left a design's Lumber tab for the Lumber page to read about a board,
and found the list of designs when going back.

- Designs returns to the design left open there, on the same results tab with the same pieces open.
  Choosing Designs in a design, its back arrow and New design go to the list and forget it.
- The mouse's back and forward buttons, and Alt+Left and Alt+Right, go through the last 20 places.
  A design that is gone is skipped. With a dialog or menu open they go nowhere.
- The design is read from its file again on return, and if it is gone the list shows. Its undo steps
  are kept unless a sync changed the board or the custom woods changed (`KeptUndo`).
- A design whose last change can't be written stays open, with "Couldn't save; will retry", until it
  can. One whose file is never overwritten, such as a newer app's, closes and a notice says so.
- The other pages keep what was open too: the woods open on Woods and Lumber, and Lumber's search,
  which still filtered the list when its field had gone blank.
- Nothing of this is saved: the app starts at the list. Android's navigation is as it was.

## Task 8e: What the owner found in 0.148's Lumber tab

**Status:** Built. The owner found the letters on either side of the break inconsistent, took
**Details** for details of the steps, and asked when the other leftovers are labelled.

- Every strip's letters are at its left end, in every section, on the screen and in the packet. A
  `Box` or `Polygon` in a `Diagram` says so with `atLeft`; other labels stay in the middle.
- The texts above the board stand 0.3" further from it, as they start where the letters do.
- An open piece starts with its size, rough or surfaced, and its place. Its row no longer says the
  place, and **Details**, with the dialog it opened over the design, is gone from both apps.
- After the rips, a step names the label for each edge offcut worth keeping, and "Leaves" names the
  same ones (`Rack.leftoversOf`). `Rack.cut` takes its labels from the same place (`nextChildren`),
  so they can't differ. The Cut dialog needed no change: it labels leftovers in the order typed.
- An offcut narrower than 3/4" gets no label, as it isn't saved wood for the best layout either. The
  owner is still to say what width is worth keeping.

## Task 8f: Look longer for the best layout, say so, and test it on real designs

**Status:** Built. The owner is fine with a longer search as long as the app says which board it is
checking, and asked for tests with real designs that stay.

- `RealDesigns.kt` has 71 designs as the New design dialog and the editor make them, each planned
  from four racks. `RecordedPlans.kt` has what all 284 plans score. The sizes the app suggests are in
  `core.design` (`suggestedSizes`), so the tests and the dialog have one list.
- The longer search goes on only for woods the quick one doesn't settle. More steps in the quick
  search gained less than laying out the strips of up to four pieces afresh at a time, with the
  table there was. The design has the numbers under "What the plan promises".
- `planLumber` and `planCutList` are the full search. `planCutListQuickly` is for the library and
  the wood suggestions, which search on only where `CutListPlan.isSettled` is false.
- `BoardLumber.state` is a `LumberOfBoard`: `CheckingLumber` while the board is planned, then
  `BoardLumberState`. Tasks below that read the state get it through `beside(compiled)`.
- All plans come from `AppGraph.lumberPlanner`, which remembers them.
- The library's quick plan of a design it can build may cut other pieces than the design's own tab.
  Opening the board doesn't change that: the library plans a design again only when the rack, the
  shop profile or the design's cut list changes, and then uses the finished plan if there is one by
  then. Only "also plans on this piece" can tell.
- A `BoardLumberState` may be of the rack or shop profile from before a change for up to a third of a
  second. What acts on a plan, as starting the board does, checks it against the rack as it is then.

## Task 9: Boards in progress (core and the file)

**Status:** Built, in `core.stock` (`BoardBuild.kt` for the record and what is read from it,
`CutStrips.kt` for which cut strips it has, `Builds.kt` for the changes), with these differences:

- `recordCuts` takes the sizes and the spoiled strips as one `RecordedCuts`.
- Cuts are kept apart from claims, in `BoardBuild.cuts`, so a board can claim the end of a piece it
  has cut and cut it again. `planOf` then has that piece more than once.
- A cut keeps every strip that was sawn in its `sections`, those `strips` as they were needed then,
  and which were `spoiled`. What it holds is worked out (`held`, and `PlannedPiece.gives` in a
  plan): in the sections, not spoiled, and wanted now. A good strip that isn't wanted is kept, for a
  design that changes back.
- A cut has the `claimedAtMillis` of its claim. `claim` gives every claim of a board on one piece a
  later one than the last, whatever the clock says.
- A claim has the piece's `cutAtMillis` of that moment as `pieceCutAtMillis`. `Rack.cut` gives a
  piece a later one than its last, whatever the clock says, so the two are equal until it is cut.
- `releaseMisfits` looks at one piece, the one edited or removed. Claims that a changed kerf or shop
  setting breaks stay until Plan again.
- `LumberPlan.fromPieces` and the guide's milling rows find a part's strips by their places in the
  plan's `strips`. `cuttingDiagram` and `cuttingSteps` take a piece with no sections, and use a
  cut's own `strips`.
- Plan again is `changeStrips`, which needs no shop profile, and then `claim`. Between them the
  caller plans on a copy of the rack, off the main thread.
- `changeStrips` follows the design for cut strips: they match by wood and size, whatever their
  panel, when the new strip may lie the way they were cut. The ids it leaves are not the places in
  the cut list, but the strips are in cut-list order.
- `recordCuts` also ends another board's claim on the piece, as `CLAIMED_ELSEWHERE`, and `restore`
  ends any claim on a removed piece, as `REMOVED`.
- `Rack.leftoversOf` also takes one `PlannedPiece`, since a board's plan can have a piece more than
  once. Its labels are what `recordCuts` hands out, also for a second cut, and a recorded cut has
  none for its offcuts.
- `combineRacks` left builds out until Task 10.

**Files:** Create `BoardBuild.kt`, `CutStrips.kt`, `Builds.kt`. Modify `Rack.kt`, `StockPiece.kt`,
`RackJson.kt`. Test `BoardBuildTest`, `RackJsonTest`, `FileWorkspaceStoreRackTest`.

**Produces:**

```kotlin
enum class LostReason { RELEASED, CLAIMED_ELSEWHERE, CHANGED, REMOVED }
@Serializable data class BuildPiece(val sections: List<PlanSection>, val claimedAtMillis: Long,
                                    val pieceCutAtMillis: Long? = null,
                                    val lost: LostReason? = null)          // a claim, live or lost
@Serializable data class BuildCut(val id: String, val pieceId: String, val from: PieceSize,
                                  val sections: List<PlanSection>, val strips: List<StripNeed>,
                                  val claimedAtMillis: Long,
                                  val cutAtMillis: Long, val spoiled: Set<Int> = emptySet())
// PlannedPiece gains strips and notHeld, both for a cut, and gives.
@Serializable data class BoardBuild(val id: String, val designId: String, val designName: String,
                                    val startedAtMillis: Long, val builtAtMillis: Long? = null,
                                    val strips: List<StripNeed>, val pieces: Map<String, BuildPiece>,
                                    val cuts: List<BuildCut> = emptyList())
// Rack gains builds: List<BoardBuild> = emptyList(); two with one id make the file unreadable.
// StockPiece gains cutAtMillis: Long? = null, set by Rack.cut, and checkLeftovers: Boolean = false.

fun Rack.buildOf(designId: String): BoardBuild?            // in progress, else the last built
fun Rack.claims(): Map<String, BoardBuild>                 // piece id → the board holding it
fun Rack.unclaimed(): List<StockPiece>
fun BoardBuild.held(cut: BuildCut): Set<Int>               // not spoiled, and wanted now
fun BoardBuild.missing(): List<StripNeed>                  // in no live claim and no cut
fun Rack.planOf(build: BoardBuild): LumberPlan             // cuts have cut = true and the size cut from

fun Rack.start(id: String, design: BoardDesign, plan: LumberPlan, nowMillis: Long): Rack
fun Rack.claim(buildId: String, plan: LumberPlan, nowMillis: Long): Rack       // for strips still missing
fun Rack.changeStrips(buildId: String, strips: List<StripNeed>): Rack    // then claim the rest
fun Rack.release(buildId: String, pieceId: String, reason: LostReason): Rack
fun Rack.releaseMisfits(pieceId: String, profile: ShopProfile): Rack           // CHANGED or REMOVED
data class RecordedCuts(val marked: PieceSize?, val leftovers: List<PieceSize> = emptyList(),
                        val spoiled: Set<Int> = emptySet())
fun Rack.recordCuts(buildId: String, pieceId: String, cuts: RecordedCuts, newId: () -> String,
                    nowMillis: Long): Rack
fun Rack.stop(buildId: String): Rack                       // removes the record
fun Rack.markBuilt(buildId: String, nowMillis: Long): Rack
```

- `start` fails with `IllegalArgumentException` when the design is in progress or a piece is claimed
  or removed; `markBuilt` when a piece is still claimed. `SharedRack.update` turns that into false.
- `recordCuts` is `Rack.cut`, and the claim becomes a `BuildCut` with its strips and the spoiled
  ones. `Rack.cut` and `Rack.remove` refuse a claimed piece.
- `changeStrips` gives a new strip the id of a cut one of the same wood and size that isn't spoiled,
  wanted until now or not, then of an old uncut one that is equal but for the id. It numbers the
  rest from the highest id in `strips` and every cut up. Claims are released. `missing()` is then
  planned over `unclaimed()` and claimed.
- `RACK_SCHEMA_VERSION = 3`, with a comment naming the new fields as version 2's does.

- [ ] **Step 1: Write the failing tests:** Z, all three steps; `startRefusesAClaimedPiece`;
  `recordCuts` on W's `WAL 14`: it is 8/4 × 6-1/4" × 26-7/8" and `WAL 14.1` is 1-9/16" × 1-1/8" × 23";
  `spoilingEveryStripStillCutsThePiece`; used up; `planAgainKeepsMatchingCutStrips` and drops one of
  another width; stop frees uncut pieces and leaves cut ones; `markBuiltNeedsNoClaims`; a second start
  after built; a spoiled strip cut from the end of the same piece; `releaseMisfits` for a narrower
  piece and a removed one, leaving other claims alone under a wider kerf. `RackJsonTest`:
  a round trip; a schema 2 file loads with no builds; two builds claiming one piece load.
  `FileWorkspaceStoreRackTest`: schema 4 is newer and not written.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** `./gradlew :core:allTests` and the
  `data` tests.
- [ ] **Step 5: Commit** (`board-builds`).

## Task 10: Combining boards in progress (core)

**Status:** Done, after Tasks 11 and 12. With these differences:

- `combineBuilds` works on the boards themselves, not their JSON. Of one claim on both sides the lost
  one counts, and of two claims on one piece the later. Only the strip list and the name go by which
  side is newer. Built on either side is built, and then the board holds nothing.
- A rack that lacks a piece it once had was started afresh, as after an unreadable file, so the
  boards it lacks weren't stopped.
- A claim on a strip of another wood, or one that may not lie as planned, is lost as `CHANGED` too. A
  cut strip counts only if it serves for the board's strip by its id (`canLieAs`, used for both). A
  strip that is now shorter than its section still fits, so it ends no claim.
- A claim with none of its strips left to give is lost as `RELEASED`. A lost claim's reason is brought
  up to date, but not one that the owner released.
- `TwoCuts.kt` has what becomes of a piece cut on both sides. Its size is what the later cut left,
  and it stays in the rack unless both used it up. Its warning stays until a device that knows of
  every cut clears it. With nothing agreed, the side that knows of the only cut is right.
- A board that took a piece and was started first is named also when the record only says that the
  piece has changed.
- With three devices apart the cuts are the same in any order of combining, but who holds a piece may
  not be: a board can lose it to one that then gives way to a third. `ThreeDevicesTest` has the
  smallest case. Keeping the order out of it would need a record of every board that gave way.
- A board stopped on one device comes back only if another recorded a cut for it or marked it as
  built since, and then without the cuts that only the first device knew.
- A held piece's details offer **Stop** when its design is gone.

**Files:** Create `BuildCombine.kt`. Modify `RackCombine.kt`. Test `BuildCombineTest`, `RackCombineTest`,
`SyncRackTest`.

**Produces:** `internal fun combineBuilds(base: Rack?, a: RackSide, b: RackSide): List<BoardBuild>` and
`internal fun Rack.settled(): Rack`, which `combineRacks` applies last.

`combineBuilds` works as `combineItems`, with the build's `pieces` as a table so two devices' claims
are both kept. Its `cuts` are combined by their id, and both sides' are kept. Nothing in a cut
changes after it is recorded, its `strips` included, but `spoiled`, which only grows: of one cut on
both sides the two `spoiled` are joined. A live claim is spent, and goes, if and only if the same
build has a cut of that piece with the same `claimedAtMillis`, whichever side is newer, so two
devices' clocks are never compared; `settled` decides about any other claim.
`settled` then goes through the boards in progress by `startedAtMillis`, then `id`:

1. Of two for one design, keep both only if both have `cuts`; else the one with cuts, else the
   earlier.
2. A live claim is lost as `REMOVED` when its piece is removed or gone; as `CHANGED` when the
   piece's `cutAtMillis` is no longer equal to the claim's `pieceCutAtMillis`, or a section names a
   strip the build doesn't have or whose sizes differ; as `CLAIMED_ELSEWHERE` when an earlier board
   holds the piece.
3. A strip in two places stays in a cut that holds it before a claim, then in the lower piece id's
   claim. A strip in two cuts needs nothing done: `cutStrips` works out that the lower
   `cutAtMillis`, then the lower id, holds it, and both cuts stay as they are.

A piece both sides cut since `base`, at different times, gets `checkLeftovers = true`.

- [ ] **Step 1: Write the failing tests,** each in both orders and combined again with itself, through
  `RackCombineTest`'s existing helper: two pieces of one board cut on two devices; one piece claimed
  by two boards; one design started twice, for each of the three outcomes; one piece cut twice keeps
  all leftovers and is flagged; Plan again on one side while the other records cuts; the end of a
  cut piece claimed again on one side; stopped on one and cut on the other stays; a side with no
  builds changes nothing. `SyncRackTest`: two devices through the engine end the same.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** `./gradlew :core:allTests` and the
  `sync` tests, `SyncRandomTest` with builds among its random changes.
- [ ] **Step 5: Commit** (`combine-builds`).

## Task 11: Start, Plan again and Stop

**Status:** Done, before Task 10: the owner asked for the order 11, 12, 10. With these differences:

- The work is in files of its own beside `BoardActions.kt` and `StartBoardDialog.kt`: `Board.kt`
  (what a plan is made from, and the states), `StartBoard.kt` (the dialog's state), `PlanAgain.kt`,
  `LostClaim.kt`, `SayTrying.kt` and `ShoppingList.kt`.
- `BoardLumberState` also has `lost`, the claims that ended without the owner releasing them. They
  are told of only while the strips they were to give are missing.
- `start` claims the plan the dialog shows, so it is false when that isn't finished or was made with
  other pieces left out. The dialog closes when the board is started on another device meanwhile.
- A board in progress is shown at once, and its `offer` and `inUse` when they are found. Only Plan
  again shows `CheckingLumber`.
- While what else the rack could give is looked for, the state says so (`looking`), and the tab
  shows no shopping list and nothing of what isn't planned.
- While the plan is stale or made again, the guide, packet and cut list keep the cuts that still
  serve (`cutsServing`), and the packet has the notice in place of a shopping list.
- While the plan is stale its pieces are named but don't open, and there is no shopping list or
  offer.
- Leftovers go by `PlannedPiece`, and the planner is keyed by strips. A part's milling row, the
  guide and the cards say "already cut" of a cut that is made, and the packet leaves it out.
- The library plans nothing for a design that is started or built, so such a design is not among
  those that also plan on a piece.
- Review on the Lumber screen leaves out a piece that a board holds.
- Open board shows only while the design exists.

**Files:** Create `ui/lumber/StartBoardDialog.kt`, `ui/lumber/BoardActions.kt`. Modify `BoardLumber.kt`,
`FromYourLumber.kt`, the library and `ui/rack` screens. Test `BoardLumberTest`, `StartBoardDialogTest`,
`LibraryScreenTest`, `RackScreenTest`, `ViewerBoardTest`.

**Produces:** `BoardLumberState` gains `build: BoardBuild?`, `stale: Boolean`,
`inUse: List<Pair<StockPiece, String>>` (pieces the plan would use if unclaimed, with the board
holding each) and `offer: LumberPlan?` (unclaimed pieces for `build.missing()`). `BoardLumber` gains
`start(without: Set<String>): Boolean`, `claimOffer()`, `planAgain()` and `stop()`.

- In progress, `plan` is `planOf(build)` and `shopping` is for `missing()`. `stale` is true when the
  design's strips differ from the build's but for ids, or a claim no longer fits this shop. The
  guide and packet then follow the design without the lumber, and the tab says "This lumber plan is
  for an earlier version of the board." with **Plan again**. A piece can be in `plan` more than
  once, for each cut and a new claim, so `leftovers`, the cards' keys and test tags, and which are
  open can't go by the piece's id alone: `leftovers`, in `PacketLumber` too, is to come from
  `Rack.leftoversOf(planned, profile)` for each one. Neither the packet nor the build guide may tell
  the owner to make a cut that is done: `millRows` (`LumberGuide.kt`) has to carry `cut`, and
  `pieceHow` (`BoardStages.kt`) says "Cut strip A from WAL 14, by its steps ..." for it today.
- `planAgain()` takes a copy of the rack, and off the main thread, where it can be cancelled, does
  `changeStrips` and then `planLumber` for `missing()` over `unclaimed()`, which can take seconds,
  so the state is `CheckingLumber` meanwhile and `checkStopped` ends it as in `planWhileWanted`. One
  `SharedRack.update` then does `changeStrips` and `claim` with that plan. When it is false, because
  the rack has changed in between, it plans once more. `update` never plans itself.
- Every plan for a board not in progress is over `unclaimed()` in place of `inRack()`: in
  `BoardLumber` (`planning` and `plan`), `LibraryLumber`, `WoodSuggester` and wherever else a caller
  gives `LumberPlanner` its pieces. The planner remembers plans by the pieces it is given, so a
  claim then changes what it looks up and no plan from before it comes back. It is keyed by a whole
  cut list, so a plan for `missing()` goes through it only once its key has the strips instead.
  `LumberOfBoard?.beside` is null without pieces, and `hasLumber` false: neither may hide a board
  in progress that holds all there are.
- **Start board** (tag `board-start`) shows in the tab whenever there is a state and nothing is in
  progress. Its dialog lists each unclaimed piece of the board's woods that `fits` a strip, ticked,
  with "3 strips" or "Not needed"; unticking plans again. Below is the shopping list. **Start** calls
  `start`; when that is false the dialog plans again and stays open.
- In progress it is a menu: **Mark as built** (Task 12), **Plan again**, **Stop**. Stop confirms:
  "Its lumber is released. Pieces already cut stay cut."
- "WAL 14 is in use for Walnut end grain." for each of `inUse`. For an `offer`: "WAL 21 can give 1
  strip." with **Use it**. For a claim lost other than `RELEASED`, one line: "WAL 14 went to Cherry
  checkerboard, which was started first.", "WAL 14 has changed, and its strips no longer fit.", or
  "WAL 14 is no longer in your lumber."
- Library cards show "In progress" or "Built" with the date in place of the lumber line, and such a
  design is not under Can build now. Deleting one in progress asks first: "Walnut end grain is in
  progress. Its lumber will be released." and calls `stop`; Undo brings back only the design.
- The Lumber screen's row and details say "In use for Walnut end grain", with **Open board** and
  **Release**. Removing a claimed piece confirms and releases it as `REMOVED`; an edit is followed by
  `releaseMisfits` for that piece. A `checkLeftovers` piece says "Cut on two devices. Check its
  leftovers." with **Checked**. In this task Cut is disabled on a claimed piece.

- [ ] **Step 1: Write the failing tests:** each bullet, plus `aWiderKerfMakesTheClaimStale` and
  `aPieceTakenMeanwhileIsNotClaimed`; starting without `WAL 9` uses V's plan; a board starts with
  strips still to buy; starting on the phone saves no design (`FakeWorkspaceStore` counts saves).
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** Goldens of the dialog, the tab in
  progress and stale, the library and the Lumber screen, light and dark; the phone's tab.
- [ ] **Step 5: Commit** (`start-board`).

## Task 12: Record cuts and Mark as built

**Status:** Done, before Task 10. With these differences:

- `CutForm`'s `planned` is `LabelledLeftovers`, and a leftover is ticked when the cutting steps give
  it a label. `checkPiece` alone also keeps slivers that the steps don't label. The ticked ones show
  the labels that saving gives them.
- `BoardLumber` has no `record`. `CutRecorder.kt` holds the piece being recorded, with what the owner
  has entered (`CutToRecord.kt`), and saves it only under the labels the dialog shows. The editor, the
  phone and the Lumber screen all use it. `FinishBoard.kt` has whether the board is being marked as
  built, and `BoardDialogs.kt` shows these dialogs in the editor and on the phone.
- `Rack.cut` takes `RecordedCuts`, which also says how thick the piece counts in the shop, so that an
  offcut the plan offers can always be saved.
- Mark as built always asks, also with no piece left to settle, because nothing takes it back. A
  claimed piece that is no longer in the file can only be released.
- Step 6 is `BoardOnDiskTest`: the whole app over files in a temporary folder, restarted once.

**Files:** Create `ui/lumber/RecordCutsDialog.kt`, `ui/lumber/MarkBuiltDialog.kt`. Modify
`CutDialog.kt`, `BoardLumber.kt`, `RackScreen.kt`, `README.md`, `AGENTS.md`, `docs/roadmap.md`. Test
`RecordCutsDialogTest`, `MarkBuiltDialogTest`, `CutDialogTest`, `SyncedDialogTest`, `ViewerBoardTest`.

**Produces:** `CutForm(piece, planned: Leftovers? = null, strips: List<StripNeed> = emptyList())`, each
leftover with a `kept` tick and each strip with a `good` tick. `BoardLumber` gains
`record(pieceId, marked, leftovers, spoiled): Boolean` and `markBuilt(): Boolean`.

- The dialog is `CutDialog`'s form filled in: the end is the marked piece, or Used up without one;
  each edge is a leftover, ticked when `checkPiece` says `WORTH_KEEPING`. Under them, "Strips you got
  from it", each by its letter from the cutting diagram (`stripLetters`), all ticked, with "Untick a spoiled strip to plan it again." Only ticked leftovers are
  saved. With `planned = null` the plain Cut dialog is as today.
- **Record cuts** is on each claimed piece in the tab, an end claimed again included, and is what
  Cut opens on the Lumber screen for a claimed piece.
- **Mark as built** with claims left lists each piece with **Record cuts** and **Release**, and its
  button is enabled when none is left. Strips never found in the list don't stop it.

- [ ] **Step 1: Write the failing tests:** W's `WAL 14` recorded as offered gives the pieces of Task
  9's test, and Z's second board is then offered the 26-7/8" end; `WAL 9`'s 1/16" edge is not ticked;
  a corrected size is saved; a leftover bigger than its piece can't be; a spoiled strip is back under
  the shopping list, or is offered from the end of the same piece; a sync that takes the piece
  closes the dialog; built shows its date and offers **Start board** again; the whole path on the
  phone.
- [ ] **Step 2:** Run; they fail. **Step 3:** Implement. **Step 4:** Goldens of both dialogs, light and
  dark, and on the phone.
- [ ] **Step 5:** Update the documents: 2d and 2e done in the roadmap, what the app does in `README.md`,
  the packages in `AGENTS.md`.
- [ ] **Step 6: Try it by hand** with a copy of a data folder: start example A on W's rack, record
  both pieces, mark it built, restart the app, and check the lumber list.
- [ ] **Step 7: Commit** (`record-cuts`).

## Before releasing

Schema 3 locks the lumber list in any older version sharing the same Google Drive, so update every
device. The change log for Task 9 says so.
