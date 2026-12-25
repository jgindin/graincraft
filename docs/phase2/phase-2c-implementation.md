# Phase 2c Implementation Plan: the lumber rack

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use
> checkbox (`- [ ]`) syntax for tracking. When a task is finished, add a **Status:** line under its
> heading saying what was done and where it differs from the steps.

**Goal:** A Rack screen that tracks every piece of lumber the owner has, with pencil labels that are
never reused, cutting a piece into labelled leftovers, totals, and a keep-or-toss check (Check a
piece, Review) that agrees with the build math and the woods' cutting-board ratings.

**Architecture:** A new pure package `core.stock` holds the piece and rack model, label numbering,
board feet and value, the keep-or-toss check and the rack's JSON form. The app stores `rack.json`
beside the other files with its own load states (ready, newer, unreadable) so a rack is never set
aside behind the owner's back, and a new rail destination, Rack, with its view model and dialogs.
Designs, the compile, the cut list and the packet do not change.

**Tech Stack:** as phase 2b (see `gradle/libs.versions.toml`). No new dependencies.

**Spec:** [phase-2c-lumber-rack-design.md](phase-2c-lumber-rack-design.md). Read it before
starting; this plan argues from it, and where they disagree the design wins.

**Depends on phase 2b.** Start only once 2b's Task 1 (`GrainMode.FACE_GRAIN`, the face-grain
thickness range and the cut list's orientation enum) is on `main`. If 2b is not complete, the
face-grain line of the check is still built and tested here, because it needs only Task 1.

## Global Constraints

- Everything in `AGENTS.md` binds: `:core` pure (JVM and Wasm), no `java.*` in `commonMain`,
  Material 3 with no colour literals or `fontSize =` outside `ui/theme`, `ui/preview` and
  `ui/diagram`, a `testTag` on every interactive element, ktfmt and detekt with no suppressions,
  test first, and every new test mutation-checked.
- **No existing board changes.** Examples A to J give identical numbers, and
  `verifyRoborazziDesktop` passes with no existing golden re-recorded except the shell goldens
  whose navigation rail gains Rack (Task 6).
- **Sizes are `Length`**; tests assert `Length` values, never displayed text, except in message
  and formatting tests.
- **Entry bounds:** every dimension at least 1/16"; length at most 240"; width at most 24";
  surfaced thickness at most 4".
- **Rack defaults:** rough edge allowance 1/4", shortest piece worth keeping 12".
- **Labels:** code, a space, numbers joined by dots. Catalog codes are exactly 3 letters (the
  table in the design, pinned by a test). Custom codes are exactly 2 or 4 letters A to Z. Numbers
  are one more than the highest ever used, removed pieces included; pieces are never deleted from
  the file.
- **Board feet** without milling waste: rough from `quarters/4` and the entered width, surfaced from
  the entered thickness. **Value** = unrounded board feet × price (hundredths), rounded half up to
  a hundredth; shown with two decimals and no currency symbol.
- **`rack.json` schema 1.** Every later field change bumps `schemaVersion`. A newer file locks the
  Rack screen and is never written or renamed. An unreadable file stays in place, locked, until
  **Start a new rack** renames it `rack.unreadable-<millis>.json`. A file that decodes is
  readable, unless two pieces share an id.
- **Verdict texts and line texts are the design's, word for word** ("The keep-or-toss check").
- **Version control:** `jj`, one commit per task on its own bookmark (names below), one PR per
  task, stacked, "Rebase and merge". Each PR bumps `versionName` in `version.properties` by 0.01
  from whatever `main` has when it is rebased, adds a `CHANGELOG.md` entry (newest first, "(not
  yet released)" as the existing ones), and updates `docs/CODE-TOUR.md`. Commit messages are a
  plain sentence plus the `Co-Authored-By:` trailer you were given.

```bash
./gradlew :core:allTests
./gradlew :core:jvmTest --tests '<Class>'
./gradlew :app:desktopTest --tests '<Class>'
./gradlew ktfmtCheck detekt
./gradlew verifyRoborazziDesktop
./scripts/ci.sh
```

## Review Focus

1. **The app is closed and reopened after an unreadable rack file was found, without choosing
   Start a new rack:** the screen is still locked and no label starts again at 1. Test:
   `FileWorkspaceStoreRackTest.unreadableRackStaysLockedAcrossLoads` (Task 5).
2. **A piece entered by mistake, removed as a mistake, and the rack saved and reloaded:** the next
   piece of that wood takes the following number, not the mistaken one's. Test:
   `FileWorkspaceStoreRackTest.mistakenLabelStaysRetiredAfterReload` (Task 5).
3. **A rough piece edited to surfaced (or a surfaced piece's size changed) in the piece details:**
   the verdict, board feet and totals update at once, and the label and id stay. Test:
   `RackViewModelTest.editingSizeRechecksAndKeepsLabel` (Task 7).
4. **The shop profile changes while the Rack screen is open** (planer removed, minimum panel
   length lowered): verdicts follow the new profile without a restart. Test:
   `RackViewModelTest.verdictsFollowShopProfile` (Task 6).
5. **A custom wood whose name has fewer than four letters** ("Ash 2" made custom, or "Yew"): the
   proposed code is still four letters A to Z and unique. Test:
   `WoodCodesTest.shortNamesPadToFourLetters` (Task 2).

## Worked examples (used by several tasks)

The design's examples K to U with the default shop profile and rack settings go in
`core/src/commonTest/.../Examples.kt` beside A to J (stock examples may live in a
`stock/StockExamples.kt` beside it if `Examples.kt` gets long). In short:

- **K** surfaced 13/16 × 2-1/2 × 20: edge strips ≤ 13/16, `Tmax` 2-7/16, `Lmax` 18; face `Tmax`
  3/4, strips ≤ 2-1/2; end ✓; worth keeping; 0.282 BF.
- **L** rough 4/4 × 6-1/4 × 30 at 9.50: usable 13/16 × 6 × 30; edge `Tmax` 3, face 3/4, `Lmax`
  28; 1.302 BF, value 1237.
- **M** surfaced 13/16 × 3 × 10: not worth keeping (too short); `K` 8" → no board can use it, with
  the Shop hint; `K` 8" and `M` 10" → worth keeping, `Lmax` 8.
- **N** surfaced 1/4 × 3 × 24: edge ✓ (strips ≤ 1/4, `Tmax` 2-15/16), face ✗ (needs 9/16), end ✓.
- **O** surfaced 13/16 × 1/2 × 24: edge ✗ (needs 13/16), face ✓ (`Tmax` 3/4, strips ≤ 1/2), end ✓.
- **P** surfaced 1/8 × 1/8 × 30: no board can use it, three reasons, no Shop hint.
- **Q** rough 8/4 × 1 × 40: edge ✗ after the rough allowance, face `Tmax` 1-11/16, `Lmax` 36;
  0.556 BF.
- **S** surfaced 3 × 4 × 24: edge strips ≤ 1-3/4 (capped at `S`), `Tmax` 3; face `Tmax` 1-11/16.
- **T** surfaced 5/16 × 1/4 × 20, no planer, router sled: end ✗ (needs 3/8 × 1/4); with the
  default planer, end ✓.
- **U** red oak as L: worth keeping, edge and face lines "use with care", end line "not
  recommended"; pine as L: not for cutting boards; pine as M: not worth keeping, no rating text.
- **R** labels: `WAL 1`, `WAL 2` (removed), `WAL 3`, `CHE 1` → three walnut get `WAL 4`–`WAL 6`;
  `WAL 6` removed as a mistake, next is `WAL 7`; cuts give `WAL 4.1`, then `WAL 4.2`, `WAL 4.3`,
  and `WAL 4.1.1`; sort order as the design.

## File map

| File | Change |
|---|---|
| `core/.../stock/StockPiece.kt` | new: `StockPiece`, `PieceThickness`, `Removal`, `RackSettings`, sizes, board feet, value, entry bounds |
| `core/.../stock/PieceLabel.kt` | new: `PieceLabel`, ordering, `WoodCodes` |
| `core/.../stock/Rack.kt` | new: `Rack`, add, edit, cut, remove, restore, keep anyway, totals, duplicate labels |
| `core/.../stock/PieceCheck.kt` | new: `checkPiece`, `KindFit`, `FitFailure`, `Verdict`, `PieceCheck` |
| `core/.../stock/PieceCheckText.kt` | new: the verdict and line texts |
| `core/.../stock/RackJson.kt` | new: serializers and the duplicate-id rule |
| `core/.../fabrication/CutList.kt` | `PartOrientation.fromStock` (the one copy of the orientation rule) |
| `app/.../data/WorkspaceStore.kt`, `RackLoad.kt` | `loadRack`, `saveRack`, `startNewRack` |
| `app/.../data/SettingsFile.kt`, `FileWorkspaceStore.kt` (desktopMain) | the rack file and its states |
| `app/.../Destination.kt`, `App.kt`, `AppGraph.kt` | Rack destination and its view model |
| `app/.../ui/rack/` | new: `RackScreen`, `RackViewModel`, `PieceDialog`, `CheckPieceDialog`, `CutDialog`, `RemoveDialog`, `ReviewDialog`, `PieceDetails` |
| `app/.../ui/woods/WoodsViewModel.kt`, `WoodsScreen.kt` | refuse deleting a custom wood the rack uses |
| `app/src/desktopTest/.../testutil/FakeWorkspaceStore.kt` | the rack |
| `docs/CODE-TOUR.md`, `README.md`, `AGENTS.md` | the rack, in Tasks 6 and 8 |

---

## After the tasks

**Status:** done (version 0.104). The rack's two settings are `ShopProfile` fields in the Shop
screen's Allowances, not a `RackSettings` in the rack file, so the task code below that names
`RackSettings` describes the first cut. The Rack screen's title is "Lumber Rack", the empty rack
no longer repeats the top bar's buttons, and every wood menu has a search field.

**Status:** done (version 0.105). The Rack screen lists one row per wood that opens in place to
show its pieces, replacing the flat list, the wood filter and the per-wood totals line. A new
piece's sizes start blank with a "0" placeholder, and the location offers earlier ones.

**Status:** done (version 0.106). Add and Edit show the verdict only when a piece is not worth
keeping, the rack list and dialogs have scrollbars, and Show removed's label toggles its box.

## Task 1: Pieces, sizes, board feet and value (core)

**Status:** done (version 0.96). Examples K, L and Q's sizes and board feet are tested in
`StockPieceTest` rather than `Examples.kt`; `RackSettings` lives in `StockPiece.kt`.

Bookmark `rack-pieces`.

**Files:**
- Create: `core/src/commonMain/.../core/stock/StockPiece.kt`
- Test: `core/src/commonTest/.../core/stock/StockPieceTest.kt`, `Examples.kt` (K, L, Q board feet)

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable sealed interface PieceThickness {
    @Serializable @SerialName("rough") data class Rough(val nominal: Nominal) : PieceThickness
    @Serializable @SerialName("surfaced") data class Surfaced(val thickness: Length) : PieceThickness
  }
  enum class RemovalReason { USED, DISCARDED, MISTAKE }
  @Serializable data class Removal(val atMillis: Long, val reason: RemovalReason, val note: String = "")
  @Serializable data class RackSettings(
    val roughEdgeAllowance: Length = Length.inches(0, 1, 4),
    val shortestWorthKeeping: Length = Length.inches(12),
  )
  /** The size fields shared by a new piece, a piece and a leftover. */
  @Serializable data class PieceSize(val thickness: PieceThickness, val width: Length, val length: Length)
  @Serializable data class StockPiece(
    val id: String, val label: PieceLabel, val woodId: String, val size: PieceSize,
    val location: String = "", val pricePerBoardFoot: Long? = null, val note: String = "",
    val addedAtMillis: Long, val parentId: String? = null, val keptAnyway: Boolean = false,
    val removed: Removal? = null,
  )
  data class UsableSize(val thickness: Length, val width: Length, val length: Length)
  fun PieceSize.usable(profile: ShopProfile, settings: RackSettings): UsableSize
  fun PieceSize.boardFeet(): Double
  fun PieceSize.thicknessLength(): Length   // nominal thickness when rough
  fun valueOf(boardFeet: Double, pricePerBoardFoot: Long): Long   // hundredths, half up
  enum class SizeError { TOO_SMALL, TOO_LONG, TOO_WIDE, TOO_THICK }
  fun PieceSize.errors(): Map<String, SizeError>   // keyed "thickness", "width", "length"
  ```
  `PieceLabel` is a placeholder data class in this task (`code: String, numbers: List<Int>`),
  finished in Task 2. *(The design's JSON flattens the size fields into the piece; `RackJson` in
  Task 4 writes them flat.)*

- [ ] **Step 1: Write the failing tests:**
  - `StockPieceTest.roughUsesSurfacedThicknessAndEdgeAllowance`: rough 4/4 × 6-1/4 × 30 →
    `UsableSize(13/16, 6, 30)`; surfaced 13/16 × 2-1/2 × 20 → unchanged.
  - `boardFeetRoughFromNominalSurfacedFromThickness`: L 1.302083… (±1e-9), K 0.282118…, Q
    0.555555…
  - `valueRoundsHalfUp`: L at 950 → 1237; 1.0 BF at 1 → 1; 0.5 BF at 1 → 1 (half up); 0.49 BF at 1
    → 0.
  - `sizeErrors`: 1/32 width → `TOO_SMALL`; 241" length → `TOO_LONG`; 25" width → `TOO_WIDE`;
    surfaced 4-1/16" → `TOO_THICK`; rough 8/4 → none; 1/16, 24, 240, 4 exactly → none.
- [ ] **Step 2: Run** `./gradlew :core:jvmTest --tests 'StockPieceTest'`; expect FAIL (no types).
- [ ] **Step 3: Implement** in `StockPiece.kt`. Rough thickness reads
  `profile.surfacedThickness[nominal]`; board feet reuse `boardFeet(nominal, …)` from `units` for
  rough.
- [ ] **Step 4: Run** `./gradlew :core:allTests`; expect PASS.
- [ ] **Step 5: Commit** "Rack pieces exist in core with their usable sizes, board feet and value."

## Task 2: Labels and the rack (core)

**Status:** done (version 0.97). `inRack`, `duplicateLabels` and `totals` are extension
functions beside `Rack` (detekt's function limit); callers read them the same way.

Bookmark `rack-labels`.

**Files:**
- Create: `core/.../stock/PieceLabel.kt`, `core/.../stock/Rack.kt`
- Test: `core/.../stock/PieceLabelTest.kt`, `WoodCodesTest.kt`, `RackTest.kt`, example R

**Interfaces:**
- Consumes: Task 1.
- Produces:
  ```kotlin
  @Serializable data class PieceLabel(val code: String, val numbers: List<Int>) : Comparable<PieceLabel> {
    override fun toString(): String          // "WAL 14.1"
    fun child(n: Int): PieceLabel
  }
  object WoodCodes {
    val catalog: Map<String, String>         // the design's 26 codes by catalog id
    fun isValidCustom(code: String): Boolean // exactly 2 or 4 letters A–Z
    fun propose(name: String, taken: Set<String>): String  // 4 letters
  }
  data class NewPiece(val woodId: String, val size: PieceSize, val location: String = "",
                      val pricePerBoardFoot: Long? = null, val note: String = "")
  @Serializable data class Rack(val pieces: List<StockPiece> = emptyList(),
                                val codes: Map<String, String> = emptyMap(),
                                val settings: RackSettings = RackSettings()) {
    fun codeFor(woodId: String): String?     // catalog, then codes
    fun withCustomCode(woodId: String, code: String): Rack  // require valid, unused, not yet fixed
    fun nextLabels(code: String, count: Int): List<PieceLabel>
    fun add(piece: NewPiece, count: Int, newId: () -> String, nowMillis: Long): Rack
    fun edit(id: String, size: PieceSize, location: String, pricePerBoardFoot: Long?, note: String): Rack
    fun cut(id: String, marked: PieceSize?, leftovers: List<PieceSize>, newId: () -> String, nowMillis: Long): Rack
    fun remove(id: String, reason: RemovalReason, note: String, nowMillis: Long): Rack
    fun restore(id: String): Rack
    fun keepAnyway(id: String, kept: Boolean): Rack
    fun duplicateLabels(): Set<PieceLabel>
    fun inRack(): List<StockPiece>           // not removed, sorted by label
    fun totals(): RackTotals
  }
  data class WoodTotal(val woodId: String?, val pieces: Int, val boardFeet: Double, val value: Long?)
  data class RackTotals(val byWood: List<WoodTotal>, val all: WoodTotal)  // all.woodId == null
  ```
  `add` requires `codeFor(woodId) != null` and `1 ≤ count ≤ 50`. `cut` requires every leftover's
  thickness (`thicknessLength()`), width and length ≤ the parent's; `marked == null` removes the
  parent as `USED`; leftovers are children with the parent's wood, location and price. A value
  total is the sum over priced pieces, null when none is priced.

- [ ] **Step 1: Write the failing tests:**
  - `WoodCodesTest.catalogCodesArePinned`: the 26 pairs from the design, exactly; every catalog
    wood in `WoodCatalog` has one; all distinct; all 3 letters.
  - `WoodCodesTest.customCodesAreTwoOrFourLetters`: `"OL"`, `"OLIV"` valid; `"OLV"`, `"O"`,
    `"OLIVE"`, `"ol"`, `"O1"` invalid.
  - `WoodCodesTest.shortNamesPadToFourLetters`: `propose("Olive", ∅)` = `"OLIV"`; `propose("Yew",
    ∅)` = `"YEWX"`; `propose("Ash 2", ∅)` = `"ASHX"`; `propose("Olive", {"OLIV"})` is 4 letters and
    not `"OLIV"`.
  - `PieceLabelTest.ordering`: the design's sort order from example R; `WAL 2` < `WAL 10`;
    `toString` gives `"WAL 4.1.1"`.
  - `RackTest.exampleR`: every step of example R.
  - `RackTest.customCodeRules`: `withCustomCode` refuses a 3-letter code, a code another custom
    wood has, and a change once a piece uses the code.
  - `RackTest.cutRules`: marked piece keeps id and label with the new size; `marked = null` removes
    it as `USED`; a leftover 1/16" longer than the parent throws `IllegalArgumentException`.
  - `RackTest.editKeepsWoodAndLabel`, `removeAndRestore`, `keepAnyway`.
  - `RackTest.totals`: the design's mockup rack (CHE 1 = L, WAL 4 = K, WAL 4.1 = M, cherry at 950):
    cherry 1 piece 1.302 BF 1237; walnut 2 pieces 0.451 BF null; all 3 pieces 1.753 BF 1237.
  - `RackTest.duplicateLabelsFound`: two pieces with `WAL 3` → `{WAL 3}`; next walnut is `WAL 4`.
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement.** Numbers come from scanning every piece, removed included; no
  counter is stored.
- [ ] **Step 4: Run** `./gradlew :core:allTests`; expect PASS.
- [ ] **Step 5: Commit** "The rack hands out pencil labels that are never reused and records cuts,
  removals and totals."

## Task 3: The keep-or-toss check (core)

**Status:** done (version 0.100), after Tasks 4 and 5, once phase 2b's Task 1 was on `main`. The
orientation rule's one copy is `GrainMode.partOrientation()` in `CutList.kt`, beside
`PartOrientation`, and the thickness ranges by grain are `GrainMode.thicknessRange`; the check's
size fields are `boardThickness` and `boardLength`. `lengthIsOnlyReason` is worked out from `fits`,
`headline` needs no wood name, and `KindFit.text` gives one kind's line on its own, so a piece's
details can say why a kind can't use it even when another kind can (`lines` lists only usable kinds
then, as the design says).

Bookmark `rack-check`.

**Files:**
- Create: `core/.../stock/PieceCheck.kt`, `core/.../stock/PieceCheckText.kt`
- Modify: `core/.../fabrication/CutList.kt` (and `RecipeCutList.kt`): the orientation rule's one
  copy
- Test: `core/.../stock/PieceCheckTest.kt`, `PieceCheckTextTest.kt`, examples K to U,
  `fabrication/CutListTest.kt` (unchanged results)

**Interfaces:**
- Consumes: Tasks 1–2; 2b's cut-list orientation enum (named `PartOrientation` here; use 2b's
  name) with `EDGE_ON`, `FLAT`, `CHEAPEST`; `longGrainFlattening`; `BLOCK_RANGE`;
  `GrainMode.rating(Suitability)` from 2b.
- Produces:
  ```kotlin
  /** Which piece dimension a part's visible width and its height come from. */
  fun PartOrientation.Companion.forMode(mode: GrainMode): PartOrientation  // EDGE→EDGE_ON, FACE→FLAT, END→CHEAPEST
  sealed interface FitFailure {
    data class TooShort(val minLength: Length) : FitFailure
    data class BoardTooShort(val endTrim: Length) : FitFailure
    data class EdgeTooNarrow(val needs: Length, val afterRoughAllowance: Boolean) : FitFailure
    data class FaceTooThin(val needs: Length) : FitFailure
    data class EndTooSmall(val larger: Length, val smaller: Length) : FitFailure
  }
  sealed interface KindFit {
    val mode: GrainMode
    data class Fits(override val mode: GrainMode, val stripWidth: Length, val stripHeight: Length?,
                    val maxThickness: Length?, val maxLength: Length?, val rating: Rating?) : KindFit
    data class Fails(override val mode: GrainMode, val reason: FitFailure) : KindFit
  }
  enum class Verdict { WORTH_KEEPING, SHORT, NOT_FOR_CUTTING_BOARDS, NO_BOARD_CAN_USE, NOT_WORTH_KEEPING }
  data class PieceCheck(val verdict: Verdict, val fits: List<KindFit>, val size: UsableSize,
                        val lengthIsOnlyReason: Boolean)
  // The design's checkPiece(piece, …) takes the piece's size, so Check a piece needs no piece.
  fun checkPiece(size: PieceSize, wood: WoodSpecies?, profile: ShopProfile, settings: RackSettings): PieceCheck
  fun PieceCheck.headline(woodName: String?, f: UnitFormatter): String
  fun PieceCheck.lines(woodName: String?, f: UnitFormatter): List<String>
  ```
  `fits` is always edge, face, end in that order. For end grain `stripWidth`/`stripHeight` are
  `t`/`w` and `maxThickness`, `maxLength` are null. `rating` is null when `wood` is null.
  `Δp` is `longGrainFlattening(w, profile).allowance`; `S` is the largest value in
  `profile.surfacedThickness`; `e₀` is `BLOCK_RANGE.start`.

- [ ] **Step 1: Write the failing tests:**
  - `PieceCheckTest.exampleK` … `exampleU`: the verdict, each `KindFit` with every `Length` from
    the design, and `lengthIsOnlyReason` (true only for M with `K` 8").
  - `PieceCheckTest.capsAtThickestStock`: example S's `stripWidth` 1-3/4 and face `maxThickness`
    1-11/16; with an 8/4 surfaced 2" profile, 2 and 1-15/16.
  - `PieceCheckTest.boardTooShortAfterEndTrim`: `M` lowered to 7", piece 7" long → edge and face
    `BoardTooShort(2")`, end fits.
  - `PieceCheckTest.unknownWoodChecksSizeOnly`: pine sizes as L with `wood = null` → worth keeping,
    ratings null.
  - `PieceCheckTextTest`: every headline and line text in the design for K, M (both `K`), N, O, P,
    Q ("after the rough edge allowance"), U and the unknown-wood suffix "Wood unknown: rating not
    checked", in inches with the existing formatter.
  - `CutListTest` passes unchanged after the orientation refactor (examples A–J).
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement** `checkPiece` from the design's rules, in order: length gate (`l ≥ M`,
  then `Lmax ≥ 6"`), then each kind's cross-section through `PartOrientation.forMode`, then
  ratings, then the verdict table. Move the cut list's choice of orientation by view onto
  `forMode` so there is one copy.
- [ ] **Step 4: Run** `./gradlew :core:allTests koverVerify`; expect PASS.
- [ ] **Step 5: Commit** "Core checks whether a piece of lumber can make any board, and how big,
  with the same allowances and orientation rule as the cut list and the wood's rating."

## Task 4: The rack's JSON (core)

**Status:** done (version 0.98), before Task 3, which waits for phase 2b's Task 1.

Bookmark `rack-json`.

**Files:**
- Create: `core/.../stock/RackJson.kt`
- Test: `core/.../stock/RackJsonTest.kt`

**Interfaces:**
- Consumes: Tasks 1–2; `WorkspaceJson`.
- Produces: `Rack` encodes exactly as the design's sample (piece size fields flat:
  `thickness`, `width`, `length`; thickness as `{"type": "rough", "nominal": "FOUR_QUARTER"}` or
  `{"type": "surfaced", "thickness": <nm>}`). `Rack`'s `init` requires distinct piece ids
  (`IllegalArgumentException`, which `SettingsFile.decode` already turns into "unreadable").
  `const val RACK_SCHEMA_VERSION = 1`.

- [ ] **Step 1: Write the failing tests:** `roundTripsEveryField` (removed, child, custom code,
  price null and set, both thickness types); `matchesDesignSample` (decode the design's sample with
  real ids); `duplicateIdsRefused`; `duplicateLabelsAccepted`; `danglingParentAccepted`;
  `outOfBoundsSizeAccepted` (a 30" wide piece decodes).
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement** with a surrogate serializer for `StockPiece` that flattens `size`.
- [ ] **Step 4: Run** `./gradlew :core:allTests`; expect PASS.
- [ ] **Step 5: Commit** "The rack has a JSON form, schema 1, that refuses only duplicate piece
  ids."

## Task 5: The rack file (app data)

**Status:** done (version 0.99). The three rack functions are in their own `RackStore` interface
(in `RackStore.kt`, beside `RackLoad`), which `WorkspaceStore` extends, to stay within detekt's
function limit; the Woods guard tests are in `WoodsRackGuardTest`, plus
`WoodsScreenTest.aCustomWoodInTheRackIsNotDeleted`.

Bookmark `rack-file`.

**Files:**
- Create: `app/src/commonMain/.../app/data/RackLoad.kt`
- Modify: `app/.../data/WorkspaceStore.kt`, `desktopMain/.../data/SettingsFile.kt`,
  `desktopMain/.../data/FileWorkspaceStore.kt`, `desktopTest/.../testutil/FakeWorkspaceStore.kt`,
  `app/.../ui/woods/WoodsViewModel.kt`, `WoodsScreen.kt`
- Test: `desktopTest/.../data/FileWorkspaceStoreRackTest.kt`, `ui/woods/WoodsViewModelTest.kt`

**Interfaces:**
- Consumes: Task 4.
- Produces:
  ```kotlin
  sealed interface RackLoad {
    data class Ready(val rack: Rack) : RackLoad
    data object Newer : RackLoad
    data class Unreadable(val fileName: String) : RackLoad
  }
  // WorkspaceStore
  suspend fun loadRack(): RackLoad          // no file → Ready(Rack())
  /** @throws IllegalStateException if rack.json on disk is newer or unreadable. */
  suspend fun saveRack(rack: Rack)
  /** Renames an unreadable rack.json aside and returns the kept file's name. */
  suspend fun startNewRack(): String
  // SettingsFile
  fun isNewer(text: String): Boolean
  // WoodsViewModel
  suspend fun deleteBlockedReason(id: String): String?   // null when the wood can be deleted
  ```

- [ ] **Step 1: Write the failing tests:**
  - `FileWorkspaceStoreRackTest.noFileIsAnEmptyRack`, `roundTrip` (atomic write, file named
    `rack.json`, `schemaVersion` 1).
  - `newerRackIsLockedAndUntouched`: a `schemaVersion` 2 file → `Newer`; `saveRack` throws; the
    file's bytes are unchanged and no `rack.unreadable-*` exists; no notice is added.
  - `unreadableRackStaysLockedAcrossLoads`: `"not json"` → `Unreadable("rack.json")` on two loads
    in a row; `saveRack` throws; `startNewRack` renames it `rack.unreadable-<clock>.json`, then
    `loadRack` is `Ready(Rack())`.
  - `duplicateIdIsUnreadable`; `duplicateLabelIsReady`.
  - `mistakenLabelStaysRetiredAfterReload`: add `WAL 1`, remove as `MISTAKE`, save, new store
    instance, load, add walnut → `WAL 2`.
  - `WoodsViewModelTest.cannotDeleteCustomWoodInRack`: a custom wood with one piece in the rack
    is not deleted and the reason says "1 piece in your rack is this wood"; with only removed
    pieces it deletes; with a `Newer` or `Unreadable` rack it is refused with "Your rack can't be
    read, so this wood can't be checked".
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement.** The rack does not go through `load(kind)`, which renames aside: it
  reads the text, returns `Newer` when `isNewer`, `Unreadable` when `decode` is null, and renames
  only in `startNewRack`. The Woods delete control shows the reason as its disabled tooltip.
- [ ] **Step 4: Run** `./gradlew :app:desktopTest`; expect PASS.
- [ ] **Step 5: Commit** "The rack is kept in rack.json, which is never overwritten when newer and
  stays locked when unreadable until the owner starts a new rack."

## Task 6: The Rack screen (list, totals, settings)

**Status:** done (version 0.101). The buttons for Add, Check a piece and Review come with the
dialogs they open (Tasks 7 and 8), so the screen has none of them yet, and the empty rack's Add and
Check a piece likewise. `RackUiState.Ready` carries the `Rack` itself (the dialogs need its codes
and next labels) and `keptFile`, the name an unreadable file was kept under. `RackRow` carries the
`WoodSpecies` (for its swatch) rather than a flag. The icon is Material Symbols `shelves`.

Bookmark `rack-screen`.

**Files:**
- Create: `app/.../ui/rack/RackScreen.kt`, `RackViewModel.kt`, `PieceDetails.kt`
- Modify: `app/.../Destination.kt` (`RACK("Rack")` between `WOODS` and `SHOP`, with an icon),
  `App.kt`/`AppGraph.kt` (the view model), the shell goldens
- Test: `desktopTest/.../ui/rack/RackViewModelTest.kt`, `RackScreenTest.kt`,
  `screenshots/RackScreenshotTest.kt`, `AppShellTest.kt`

**Interfaces:**
- Consumes: Tasks 1–5; the shop profile and woods flows the other screens use; `AppGraph.clock`,
  `AppGraph.newId`.
- Produces:
  ```kotlin
  class RackViewModel(store: WorkspaceStore, woods: StateFlow<Woods>, profile: StateFlow<ShopProfile>,
                      clock: Clock, newId: () -> String) : ViewModel {
    val state: StateFlow<RackUiState>
    fun search(q: String); fun filterWood(id: String?); fun showRemoved(on: Boolean)
    fun setSettings(s: RackSettings); fun startNewRack()
    fun update(change: (Rack) -> Rack)   // every later dialog saves through this
  }
  sealed interface RackUiState {
    data object Loading : RackUiState
    data object Newer : RackUiState
    data class Unreadable(val fileName: String) : RackUiState
    data class Ready(val rows: List<RackRow>, val totals: RackTotals, val settings: RackSettings,
                     val reviewCount: Int, val woodsInRack: List<String>) : RackUiState
  }
  data class RackRow(val piece: StockPiece, val woodName: String, val check: PieceCheck,
                     val duplicateLabel: Boolean, val missingParent: Boolean)
  ```
  Test tags: `rack-row-<label>` with spaces as `_`, `rack-search`, `rack-wood-filter`,
  `rack-show-removed`, `rack-total-<woodId>`, `rack-total-all`, `rack-review`, `rack-add`,
  `rack-check`, `rack-rough-allowance`, `rack-shortest-keep`, `rack-start-new`.

- [ ] **Step 1: Write the failing tests:**
  - `RackViewModelTest.rowsSortedAndChecked`: the mockup rack → rows `CHE 1`, `WAL 4`, `WAL 4.1`;
    `WAL 4.1` verdict `NOT_WORTH_KEEPING`; review count 1.
  - `verdictsFollowShopProfile`: lowering `minPanelLength` to 10" and `shortestWorthKeeping` to
    8" makes `WAL 4.1` worth keeping and review count 0, without reloading.
  - `searchAndFilter`: search "bin 2" → the two walnut rows; wood filter cherry → `CHE 1`;
    removed rows only with show removed.
  - `settingsSaved`: changing the rough edge allowance saves the rack and rechecks.
  - `lockedStates`: `Newer` shows the newer-version text and no Add; `Unreadable` shows the file
    name and **Start a new rack**, whose confirmation text is the design's.
  - `RackScreenTest`: the rows, the mark and tooltip on `WAL 4.1`, the totals texts ("1.3 BF",
    "12.37", "0.5 BF", "1.8 BF"), the empty-rack text with Add and Check a piece.
  - `unknownWoodShowsCode`: a piece whose custom wood is gone is named "Unknown wood (OLIV)" and
    its verdict has the "Wood unknown: rating not checked" line.
  - `duplicateAndMissingParentMarks`: two `WAL 3` rows each show "Another piece has this label;
    relabel one"; a child whose parent id is not in the file shows "cut from a piece no longer in
    the file".
  - `AppShellTest.railHasRack`: Rack between Woods and Shop.
  - `RackScreenshotTest`: the mockup rack, light and dark, 1280 × 800.
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement.** Checks run on `Dispatchers.Default` (a rack of a few hundred pieces is
  cheap, but the main thread never computes). Selecting a row opens `PieceDetails` (fields,
  verdict lines, parent and children labels, and Edit, Cut, Remove buttons, wired in Tasks 7–8).
- [ ] **Step 4: Run** `./gradlew :app:desktopTest`, then `./gradlew recordRoborazziDesktop`;
  look at every changed PNG (the new Rack goldens and the rail in existing shell goldens only);
  `verifyRoborazziDesktop` passes.
- [ ] **Step 5:** Update `docs/CODE-TOUR.md` (`core.stock`, `ui.rack`, the rack file) and the
  current-state line in `AGENTS.md`.
- [ ] **Step 6: Commit** "A Rack screen lists every piece of lumber with its label, verdict and
  totals, and its two settings."

## Task 7: Add, edit and check a piece

**Status:** done (version 0.102). Check a piece has the wood picker too, since the question is "a
piece of walnut this big" and the verdict's ratings need the wood. A new entry starts with no wood
(Add stays disabled until one is chosen) and rough 4/4, and empty size fields show no error until
something is typed. Size bound messages ("At most 24\"") come from core's `SizeError.bound`.
`SpeciesDropdown` takes a null grain mode and an `enabled` flag. The edit test is in
`PieceDialogTest`, through the dialog, rather than in `RackViewModelTest`. The Add dialog has
goldens, light and dark.

Bookmark `rack-add`.

**Files:**
- Create: `app/.../ui/rack/PieceDialog.kt`, `CheckPieceDialog.kt`, `PieceSizeFields.kt`
- Test: `desktopTest/.../ui/rack/PieceDialogTest.kt`, `CheckPieceDialogTest.kt`,
  `RackViewModelTest.kt`

**Interfaces:**
- Consumes: Tasks 1–6; `LengthField`; the wood picker the design pane uses.
- Produces: `PieceSizeFields` (rough/surfaced, grade menu or thickness, width, length, the
  "Thickness is between the wide faces, width between the edges." hint, and the live verdict),
  shared by Add, Edit, Check and Cut. Test tags `piece-wood`, `piece-rough`, `piece-grade`,
  `piece-thickness`, `piece-width`, `piece-length`, `piece-count`, `piece-location`,
  `piece-price`, `piece-note`, `piece-code`, `piece-add`, `piece-add-another`, `piece-save`,
  `piece-verdict`, `check-add-to-rack`.

- [ ] **Step 1: Write the failing tests:**
  - `PieceDialogTest.addFourGivesFourLabels`: walnut, count 4, on a rack with `WAL 1`–`WAL 3`;
    the button reads "Adds WAL 4 to WAL 7"; after Add the rack has them.
  - `addAnotherKeepsValues`: Add another adds one piece and leaves every field as typed.
  - `newCustomWoodAsksForCode`: first piece of custom "Olive" shows `piece-code` = "OLIV"; "OLV"
    is refused with "Two or four letters"; a taken code is refused.
  - `sizeErrorsBlockAdd`: width 25" shows the bound message and disables Add.
  - `liveVerdict`: typing example M's sizes shows "Not worth keeping"; changing length to 20"
    shows "Worth keeping".
  - `RackViewModelTest.editingSizeRechecksAndKeepsLabel`: edit `CHE 1` from rough 4/4 to
    surfaced 3/4": label and id unchanged, board feet and verdict recomputed; the wood field is
    read-only in Edit.
  - `CheckPieceDialogTest.checksWithoutAdding`: example O's sizes show its verdict and lines; the
    rack is unchanged; Add to rack… opens Add with the sizes filled.
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement.** Price is typed as a decimal ("9.50") and stored in hundredths.
- [ ] **Step 4: Run** `./gradlew :app:desktopTest`; expect PASS.
- [ ] **Step 5: Commit** "Pieces are added, several at once, edited and checked with a live
  keep-or-toss verdict, and a custom wood's first piece sets its code."

## Task 8: Cut, remove, restore and review

**Status:** done (version 0.103). Keep anyway is a checkbox in a piece's details, shown when the
check doesn't call the piece worth keeping or it is already kept anyway. Cut's leftovers start at
the piece's own size, and Save stays disabled until something changes. `fitsIn` is public in
`core.stock` so the dialog refuses an oversized leftover by the same rule `Rack.cut` enforces.
The Cut dialog has goldens too, and the top bar's Review count changes the Rack goldens.

Bookmark `rack-review`.

**Files:**
- Create: `app/.../ui/rack/CutDialog.kt`, `RemoveDialog.kt`, `ReviewDialog.kt`
- Modify: `PieceDetails.kt`, `README.md` (what the Rack does), `docs/CODE-TOUR.md`,
  `docs/roadmap.md` (2c built)
- Test: `desktopTest/.../ui/rack/CutDialogTest.kt`, `RemoveDialogTest.kt`,
  `ReviewDialogTest.kt`, `screenshots/RackScreenshotTest.kt` (Review dialog)

**Interfaces:**
- Consumes: Tasks 1–7. Test tags `cut-marked-*`, `cut-used-up`, `cut-add-leftover`,
  `cut-leftover-<i>-*`, `cut-save`, `remove-reason-<used|discarded|mistake>`, `remove-note`,
  `remove-confirm`, `piece-restore`, `piece-keep-anyway`, `review-row-<label>`,
  `review-remove-<label>`, `review-keep-<label>`.

- [ ] **Step 1: Write the failing tests:**
  - `CutDialogTest.cutKeepsMarkAndLabelsLeftovers`: cutting `WAL 4` to 10" with one leftover 8"
    gives `WAL 4` (10") and `WAL 4.1` (8") with the parent's location and price.
  - `usedUpRemovesMarked`: Used up plus one leftover → `WAL 4` removed as used, `WAL 4.1` in.
  - `leftoverLargerThanParentRefused`: Save disabled with "A leftover can't be bigger than the
    piece it was cut from."
  - `RemoveDialogTest.removeSaysLabelRetired` and `restore`.
  - `ReviewDialogTest.listsEveryVerdictButWorthKeeping`: a rack with examples K, M, P, pine L and
    one `keptAnyway` short piece lists M, P and pine L; Remove marks discarded; Keep anyway takes
    it off the list and the Review count falls; the button is disabled at zero.
  - `RackScreenshotTest.review`: the Review dialog, light and dark.
- [ ] **Step 2: Run,** expect FAIL.
- [ ] **Step 3: Implement** through `RackViewModel.update`.
- [ ] **Step 4: Run** `./scripts/ci.sh`; record and inspect the new goldens only.
- [ ] **Step 5:** Update `README.md`, `docs/CODE-TOUR.md`, `docs/roadmap.md` (2c row: built, with
  a link to this plan) and the status notes here.
- [ ] **Step 6: Commit** "Pieces can be cut into labelled leftovers, removed and restored, and
  Review offers the pieces no board can or should use."
