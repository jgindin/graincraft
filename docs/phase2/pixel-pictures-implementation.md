# Pixel grid pictures: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`)
> syntax for tracking.

**Goal:** A pixel grid can start from a ready-made picture (a heart, hearts, a star, stars, an
anchor, typed initials, or two initials with a heart between them), fitted to the board as it is
and painted in the grid's woods.

**Architecture:** Pictures are hand-drawn motifs kept as data in `core.design`. A pure function
`fitMotif` fits a motif to the board's `Dimensions` and the grid's palette and returns a
`PatternSpec.PixelGrid`. The app applies it as one undo step through a new `PicturesDialog`, which
opens from a button in the grid's settings and another in the paint toolbar.

**Tech Stack:** Kotlin Multiplatform (`:core` on JVM and Wasm), Compose Multiplatform Material 3
(`:app` desktop), kotlin.test, Compose UI tests, Roborazzi.

**Spec:** [pixel-presets-design.md](pixel-presets-design.md). Read it before your task. AGENTS.md
holds the repository's rules.

## Global Constraints

- `:core` stays pure Kotlin with no `java.*`. Use `assertTrue`, not `assert`, in common tests,
  because Wasm has no `assert`.
- The board size range is L 6"–36" and W 4"–24". A cell is at least 1/4" (`MIN_PIXEL_CELL`).
  Columns and rows are 1–144 (`GRID_SIZE`). The cell is `width / columns` in truncated nanometres,
  exactly as `pixelCellError` computes it.
- Pictures use two woods: 0 is the background, 1 is the motif.
- Material 3 components; theme colours, type and `Spacing` only; no colour literals and no
  `fontSize =`. A thumbnail's cells are wood colours, as on the paint canvas.
- ktfmt (Google style, 100 columns) and detekt with no suppressions. Comments say why, in the
  present tense.
- One jj commit per task on its own bookmark (named in the task), stacked on the previous task's
  bookmark. Local only: never push. Each commit bumps `version.properties` by one from the bookmark
  below it, adds a `CHANGELOG.md` entry under that version, updates `docs/CODE-TOUR.md` for what
  it adds, and ends its message "as version 0.NN" followed by the `Co-Authored-By:` trailer.
- Test first, see it fail, then implement. Mutation-check each new test: break the code once, see
  the test fail, restore.
- Before committing, run `./gradlew ktfmtFormat` and then `./scripts/ci.sh`, which must end with
  BUILD SUCCESSFUL.

## Review Focus

1. **Boards at the edges of the size range** (4" wide, 36" long, 24" × 6"): every picture must still
   pass `pixelGridError` and compile. Tasks 1 and 3 test this with a size sweep.
2. **Rounding near 36"**: `round(L / s) · s` can overshoot 36", and the parity nudge must not push
   the length past the range either. Task 1 tests this.
3. **A one-wood palette:** the grid gains a second default wood, so the motif isn't painted in the
   background wood. Task 1 tests the fit and Task 2 tests applying it.
4. **Applying over an existing painting with more than two woods:** the extra woods stay in the
   palette, and the current paint entry stays valid. Task 2 tests this.
5. **Initials input that isn't a letter** (digits, spaces, `é`, more than three characters): it is
   dropped or truncated, and an empty result can't be applied. Tasks 3 and 4 test this.

---

### Task 1: Picture motifs and fitting (core)

Bookmark `pixel-pictures-core`.

**Files:**
- Create: `core/src/commonMain/kotlin/com/jaygindin/graincraft/core/design/PixelPictures.kt`
- Modify: `core/.../design/PatternConversions.kt` (make `FALLBACK_WOODS` `internal`)
- Modify: `core/.../fabrication/PatternFitValidation.kt` (make `LENGTH_RANGE` `internal`;
  `MIN_PIXEL_CELL` is already internal)
- Test: `core/src/commonTest/kotlin/com/jaygindin/graincraft/core/design/PixelPicturesTest.kt`

**Interfaces:**
- Produces:
  - `class Motif(val rows: List<String>, val tiled: Boolean)`: `X` is the motif and `.` the
    background. It is drawn as the paint canvas shows the board, length left to right and width
    top to bottom. `val width: Int` (characters per row) and `val height: Int` (rows). The `init`
    block requires non-empty rows of equal length containing only `X` and `.`.
  - `enum class PixelPicture(val title: String, val motif: Motif)`, with entries `HEART` ("A
    heart"), `HEARTS` ("Hearts", tiled), `STAR` ("A star"), `STARS` ("Stars", tiled) and `ANCHOR`
    ("An anchor").
  - `fun fitMotif(motif: Motif, finished: Dimensions, palette: List<String>): PatternSpec.PixelGrid`

- [ ] **Step 1: Write the failing tests** in `PixelPicturesTest`:
  - `everyPictureFitsAndCompilesAcrossTheSizeRange`. For each `PixelPicture` and each board size
    (L × W) in 6×4, 36×4, 6×24, 36×24, 16×12, 13-1/16 × 7-3/8, 36 × 7-1/8 and 16-1/2 × 12, at
    thickness 1-1/2: fit with palette `["black-walnut", "hard-maple"]`, then assert
    `pixelGridError(grid) == null` and that
    `DesignCompiler.compile(Examples.design(END_GRAIN, size, grid), Woods(emptyList()), ShopProfile(), Examples.fmt)`
    is `CompileResult.Ok`.
  - `aHeartOnA16By12BoardIsAHalfInchGridWithTheHeartDoubledAndCentred`: `columns == 24`,
    `rows == 32`. Cell `(row 7, column 4)` through `(row 24, column 19)` bounds every motif cell:
    the motif cells' min and max row are 7 and 24, and their min and max column are 4 and 19. The
    count of cells equal to 1 is `4 ×` the number of `X` in the heart.
    As built, the single-motif rule in Step 4 makes this 10 columns of 1.2" and 13 rows, the
    heart unscaled at row 2, column 1 (`aHeartOnA16By12BoardFillsFourFifthsOfTheWidthInTenColumns`).
  - `aMotifShrinksTheCellRatherThanLengthenTheBoard`: `ANCHOR` (11 along) on 6 × 4 keeps
    `cell * rows` within one cell of 6".
  - `anOddLeftoverAlongTheLengthMovesOneRowTowardsTheShorterBoard`: heart on 16-1/2 × 12 gives
    `rows == 32` (33 would leave an odd 15; 32 and 34 are equally near, so the shorter wins).
    As built it is 13 rows of 1.2" (14 would leave an odd 5; 13 is nearer than 15).
  - `fittedLengthNeverPassesThirtySixInches`: for every picture at 36 × 7-1/8,
    `(7-1/8" / columns) * rows <= 36"`, using `Length.div(Int)` and `Length.times(Int)`.
  - `everyFittedBoardIsSymmetricEndToEnd`: for every picture and every size above, row `r` equals
    row `rows − 1 − r` (a row is `cells.subList(r * columns, (r + 1) * columns)`).
  - `aOneWoodPaletteGainsTheFirstDefaultWoodItLacks`: `["hard-maple"]` gives
    `["hard-maple", "black-walnut"]`, and `["black-walnut"]` gives
    `["black-walnut", "hard-maple"]`. Extra woods are kept: `["a", "b", "c"]` stays as it is.
  - `tilesRepeatWithAOneCellGap`: `HEARTS` on 16 × 12 has as many separate motif blocks as
    `floor((N − 1) / (w + 1)) × floor((M − 1) / (h + 1))` (count the cells equal to 1 and divide
    by the cells in one tile).
  - `everySingleMotifIsLeftRightSymmetric`: each row of each motif reads the same reversed.
  - `aMotifRejectsRaggedRowsAndOtherCharacters`: `assertFailsWith<IllegalArgumentException>`.

- [ ] **Step 2: Run them and see them fail.**
  Run: `./gradlew :core:jvmTest --tests 'PixelPicturesTest'`
  Expected: compilation fails on the unresolved `PixelPicture`, `Motif` and `fitMotif`.

- [ ] **Step 3: Add the motifs.** Use these starting drawings. The heart is 9 × 8, the star 11 × 9
  and the anchor 11 × 13 (wide × tall). The tiles are a heart 5 × 4 and a star 5 × 5. You may
  refine a drawing if it reads better, keeping it left-right symmetric and within those sizes.

  ```
  HEART        STAR           ANCHOR         HEARTS tile  STARS tile
  .XX...XX.    .....X.....    ....XXX....    XX.XX        ..X..
  XXXX.XXXX    .....X.....    ....X.X....    XXXXX        .XXX.
  XXXXXXXXX    ....XXX....    ....XXX....    .XXX.        XXXXX
  XXXXXXXXX    XXXXXXXXXXX    .....X.....    ..X..        .XXX.
  .XXXXXXX.    .XXXXXXXXX.    ..XXXXXXX..                 .X.X.
  ..XXXXX..    ..XXXXXXX..    .....X.....
  ...XXX...    ..XXXXXXX..    .....X.....
  ....X....    .XXX...XXX.    .....X.....
               .X.......X.    X....X....X
                              XX...X...XX
                              .XX..X..XX.
                              ..XXXXXXX..
                              ....XXX....
  ```

- [ ] **Step 4: Implement `fitMotif`** in `PixelPictures.kt`. Write `w = finished.width`,
  `L = finished.length`, `HALF = 1/2"`.
  1. Write `nMin = ceil(6" / cell)` and `nMax = min(144, floor(36" / cell))`, computed in whole
     nanometres so that `cell * n` is in `LENGTH_RANGE` exactly when `n` is in `nMin..nMax`. Write
     `n0 = round(L / cell)` clamped to `nMin..nMax`. For a tiled motif, start at `M = max(1, round(w / HALF))` and go
     up one at a time. Stop at the first `M` where `cell = w / M >= MIN_PIXEL_CELL`,
     `M >= motif.height + 2` and `n0 >= motif.width + 2`, so the cell shrinks until the motif fits
     in the length asked for. If the cell would drop under 1/4" first, use the largest `M` whose
     cell is at least 1/4" and `M >= motif.height + 2`: the board then grows longer in step 2. The
     size range guarantees that `M` exists; call `error()` if none does.

     **As built, a single motif chooses its cell instead.** Every `M` with a cell of at least
     1/4", `M >= motif.height + 2` and `n0 >= motif.width + 2` is a candidate; steps 2 and 3 give
     its `N` and `k`, and one where even `k = 1` breaks the four-fifths bound of step 3, or whose
     `N · cell` is more than one cell from `L`, is dropped. Its fill is `max(k · width / N, k · height / M)`. With `F` the best fill, the smallest `M`
     (largest cell) whose fill is at least `F − 1/20` wins, compared exactly as fractions. With no
     candidate, the smallest `M` holding the motif with margins is used, with `k = 1`.
  2. Using that `M`'s `n0`, try the candidates `n0`, then `n0 ± 1`,
     `n0 ± 2`, …, ordered by `|n · cell − L|` (ties to the smaller `n`), keeping only those in
     `nMin..nMax` and at least `motif.width + 2`. Take the first whose layout below leaves an even
     number of cells along the length.
  3. Layout for a given `N`:
     - A single motif scales by the largest `k >= 1` with `k · width <= 4N / 5` and
       `k · height <= 4M / 5` (integer arithmetic: `5 · k · width <= 4N`). If even `k = 1` breaks
       that, use `k = 1`. The block is `k·width × k·height`.
     - A tiled motif uses `k = 1`, with `tx = (N − 1) / (width + 1)` tiles along and
       `ty = (M − 1) / (height + 1)` across. The block is `tx·width + (tx − 1)` by
       `ty·height + (ty − 1)`.
     - The leftover along is `N − block width`, which must be even. Across, the offset is
       `(M − block height) / 2`, so an odd leftover puts the extra cell at the bottom.
  4. Drawing position `(x, y)` (x along, y across) becomes grid row `x` and column `y`:
     `cells[x * M + y]`. Motif cells are 1 and the rest 0.
  5. The palette is `palette` when it has 2 or more entries. Otherwise it is `palette` plus the
     first of `FALLBACK_WOODS` that is not already in it.

- [ ] **Step 5: Run the tests and see them pass,** on both targets.
  Run: `./gradlew :core:allTests`
  Expected: BUILD SUCCESSFUL, with `PixelPicturesTest` passing on JVM and Wasm.

- [ ] **Step 6: Mutation-check.** Break the parity search (take `n0` always) and the length range
  (`nMax` without the 36" bound) one at a time. See a test fail each time, then restore.

- [ ] **Step 7: Docs and version.** Bump `version.properties` and add a CHANGELOG entry ("Pixel
  grid pictures, in core: …"). In `docs/CODE-TOUR.md`, add a bullet near the
  `PixelGridEditing.kt` bullet in section 4 describing `PixelPictures.kt`.

- [ ] **Step 8: Commit.** Run `./gradlew ktfmtFormat` and then `./scripts/ci.sh`, then:
  `jj commit -m '<sentence>, as version 0.NN.' -m 'Co-Authored-By: …'` and
  `jj bookmark create pixel-pictures-core -r @-`

### Task 2: Pictures dialog and buttons (app)

Bookmark `pixel-pictures-app`, on top of `pixel-pictures-core`.

**Files:**
- Create: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/editor/Pictures.kt` (the view
  model operation)
- Create: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/editor/PicturesDialog.kt`
- Create: `app/src/commonMain/composeResources/drawable/ic_image.xml` (Material Symbols "image",
  the same format as `ic_grid_view.xml`)
- Modify: `PaintCanvas.kt` (make `cellColours` `internal` for the thumbnails; `PaintPane` opens
  the dialog), `PaintToolbar.kt` (an `onPictures` parameter and the button), and
  `PixelGridParams.kt` (the button beside Edit picture)
- Test: `app/src/desktopTest/.../ui/editor/PicturesModelTest.kt`, `PicturesDialogTest.kt` and
  `PicturesScreenshotTest.kt`

**Interfaces:**
- Consumes: `Motif`, `PixelPicture` and `fitMotif` from Task 1.
- Produces:
  - `fun EditorViewModel.applyMotif(motif: Motif)`: through `editGrid`, sets the grid to
    `fitMotif(motif, state.value.design.finished, grid.palette)` as one undo step (no coalesce
    key). A design that isn't a paintable grid is left alone.
  - `@Composable internal fun PicturesDialog(grid: PatternSpec.PixelGrid, finished: Dimensions,
    woods: Woods, finish: Finish, extraCards: @Composable (selectedKey: String?, onSelect: (key: String, motif: Motif?) -> Unit) -> Unit = { _, _ -> },
    onApply: (Motif) -> Unit, onDismiss: () -> Unit)`. Task 4 adds its Initials cards through
    `extraCards`. The dialog holds the selection as a card key (a picture's key is its tag,
    `picture-heart`) plus the selected card's motif; Apply is enabled only when that motif is not
    null, so an extra card can be selected while still incomplete.
  - `@Composable internal fun MotifThumbnail(grid: PatternSpec.PixelGrid, woods: Woods, finish: Finish, modifier: Modifier)`:
    flat cells drawn with `cellColours`, one rectangle per same-wood run in a row, as the canvas
    draws them.
  - Tags: `grid-pictures` (settings button), `paint-pictures` (toolbar button),
    `pictures-dialog`, `picture-<ENUM_NAME lower-case>` (for example `picture-heart`),
    `pictures-apply` and `pictures-cancel`.

- [ ] **Step 1: Write the failing model tests** in `PicturesModelTest`, using `painter(...)` from
  `testutil/Painting.kt`:
  - `applyingAPictureReplacesTheGridAsOneUndoStep`: on `painter("12", "21")`, after
    `applyMotif(PixelPicture.HEART.motif)` the grid equals
    `fitMotif(HEART.motif, design.finished, listOf("a", "b", "c"))`. One `undo()` restores
    `["12", "21"]`, and after that `canUndo` is false.
  - `applyingKeepsTheCurrentEntryWithinThePalette`: select entry 2 on palette `a, b, c`, apply,
    and `paintState.value.current` is in `0..2`. Also: a one-wood palette `["hard-maple"]`
    becomes two woods after applying.
  - `applyingToABrokenGridDoesNothing`: a grid failing `pixelGridError` stays unchanged.

- [ ] **Step 2: Run them and see them fail.**
  Run: `./gradlew :app:desktopTest --tests '*PicturesModelTest'`
  Expected: compilation fails on the unresolved `applyMotif`.

- [ ] **Step 3: Implement `applyMotif`** in `Pictures.kt`, then run Step 2's command again and
  expect it to pass.

- [ ] **Step 4: Write the failing UI tests** in `PicturesDialogTest`, using `withEditor` from
  `EditorScreenHost.kt` on a pixel grid design:
  - `thePicturesButtonInTheSettingsOpensTheDialogAndAppliesAPicture`: click `grid-pictures`,
    then `picture-anchor`, then `pictures-apply`. The dialog closes, and the design's grid equals
    `fitMotif(ANCHOR.motif, …)`.
  - `thePaintToolbarOpensTheSameDialog`: switch to `centre-paint`, click `paint-pictures`, and
    `pictures-dialog` exists, with a card for every `PixelPicture`.
  - `applyIsDisabledUntilACardIsChosenAndCancelChangesNothing`.
  - `theDialogSaysItReplacesThePainting`: the text contains "replaces".

- [ ] **Step 5: Run them and see them fail.**
  Run: `./gradlew :app:desktopTest --tests '*PicturesDialogTest'`

- [ ] **Step 6: Build the dialog and the buttons.**
  - Dialog: an `AlertDialog` titled "Start from a picture", with `usePlatformDefaultWidth = false`
    and a width like `PatternPickerDialog`'s.
  - The body is the line "Shown in your woods at this board's size. Applying replaces the
    current painting; you can paint over it, and Undo brings the painting back." followed by the
    cards in a `FlowRow`, scrollable.
  - Each card is an `OutlinedCard`, selected with a primary-coloured border, showing a
    `MotifThumbnail` of the fitted grid and the title. Fit each picture in `remember(grid,
    finished)`; fitting is pure and fast, so no background work is needed.
  - Cancel and Apply are `TextButton`s; Apply calls `onApply(selected)` and then `onDismiss`.
  - The settings button is an `OutlinedButton` "Pictures…" with `ic_image`, in the same column as
    Edit picture.
  - The toolbar button is an `IconButton` with `ic_image` and the content description
    "Pictures", after the mirror toggles.
  - Each of `GridFields` and `PaintPane` owns its own `var showPictures by remember`.

- [ ] **Step 7: Run the UI tests and see them pass.** Run Step 5's command.

- [ ] **Step 8: Screenshots.** In `PicturesScreenshotTest`, capture `pictures_dialog_light` and
  `pictures_dialog_dark` the way `SuggestWoodsScreenshotTest` does: open the dialog from
  `grid-pictures` on a 16 × 12 pixel grid in black walnut and hard maple, and select
  `picture-heart`. Run `./gradlew recordRoborazziDesktop`. Look at every new or changed PNG. Only
  the new two should appear: if an existing editor golden changed because the settings now show the
  button, look at it, keep it, and say so in the report.

- [ ] **Step 9: Mutation-check** `applyMotif`'s single undo step: use a coalesce key that merges
  it into the previous edit, and see the test fail. Then restore it.

- [ ] **Step 10: Docs, version, commit.** In `CODE-TOUR.md`, near the painting bullets, add the
  dialog, the two buttons and `applyMotif`. Add a CHANGELOG entry, bump the version, run
  `ktfmtFormat` and `ci.sh`, then commit and create the bookmark `pixel-pictures-app`.

### Task 3: Initials font and motifs (core)

Bookmark `pixel-initials-core`, on top of `pixel-pictures-app`.

**Files:**
- Create: `core/src/commonMain/kotlin/com/jaygindin/graincraft/core/design/PixelInitials.kt`
- Test: `core/src/commonTest/kotlin/com/jaygindin/graincraft/core/design/PixelInitialsTest.kt`

**Interfaces:**
- Consumes: `Motif` and `fitMotif` from Task 1.
- Produces:
  - `fun initialsLetters(text: String, max: Int): String`: upper-cases the text, keeps only
    `A`–`Z`, and truncates to `max`.
  - `fun initialsMotif(text: String): Motif?`: `initialsLetters(text, 3)` drawn in the font with
    one `.` column between letters. Returns null when no letters are left.
  - `fun initialsAndHeartMotif(first: String, second: String): Motif?`: one letter from each (via
    `initialsLetters(…, 1)`), laid out as letter, gap, heart, gap, letter (19 × 7). The heart is
    7 × 6, placed in rows 0–5 with row 6 blank. Returns null unless both letters are present.
  - Both motifs are single, not tiled.

- [ ] **Step 1: Write the failing tests:**
  - `everyLetterIsFiveBySevenAndNotBlank`;
  - `initialsDropOtherCharactersAndKeepThree`: `initialsLetters("j.g 2é", 3) == "JG"` and
    `initialsLetters("abcd", 3) == "ABC"`;
  - `emptyInitialsAreNull`: `initialsMotif("12")` and `initialsAndHeartMotif("J", "")` are null;
  - `jgIsElevenBySevenWithAGapColumn`: `initialsMotif("JG")` has width 11 and height 7, and
    column 5 of every row is `.`;
  - `jHeartGIsNineteenBySeven`: the heart columns 6–12 of `initialsAndHeartMotif("j", "g")` equal
    the heart's drawing;
  - `initialsFitAndCompileAcrossTheSizeRange`: `"JG"`, `"WMW"` and J ♥ G at the same eight sizes
    as Task 1, each passing `pixelGridError` and compiling `Ok`. These motifs aren't left-right
    symmetric, so assert only that each fits and compiles.

- [ ] **Step 2: Run them and see them fail.**
  Run: `./gradlew :core:jvmTest --tests 'PixelInitialsTest'`

- [ ] **Step 3: Implement.** The font is a `Map<Char, List<String>>` of 26 hand-drawn 5 × 7
  letters in a plain blocky style, strokes one cell wide. The heart is:
  ```
  .XX.XX.
  XXXXXXX
  XXXXXXX
  .XXXXX.
  ..XXX..
  ...X...
  ```
  A 3-letter motif (17 wide) on a 4" × 6" board needs 19 cells along. Task 1's step 1 shrinks
  the cell to 4/13" (13 columns, 20 rows along 6") to fit it. Step 1's sweep test proves it at
  every size.

- [ ] **Step 4: Run `./gradlew :core:allTests`** and expect it to pass. Then mutation-check: drop
  the gap column and see `jgIsElevenBySevenWithAGapColumn` fail.

- [ ] **Step 5: Docs, version, commit** (bookmark `pixel-initials-core`).

### Task 4: Initials cards in the dialog (app)

Bookmark `pixel-initials-app`, on top of `pixel-initials-core`.

**Files:**
- Create: `app/src/commonMain/kotlin/com/jaygindin/graincraft/app/ui/editor/InitialsCards.kt`
- Modify: `PixelGridParams.kt` and `PaintCanvas.kt` (pass `extraCards = { s, on -> InitialsCards(…) }`
  to the dialog)
- Test: `InitialsCardsTest.kt`; add `pictures_initials_light` and `pictures_initials_dark` to
  `PicturesScreenshotTest`

**Interfaces:**
- Consumes: `initialsMotif`, `initialsAndHeartMotif`, `initialsLetters`, `PicturesDialog`'s
  `extraCards` and `MotifThumbnail`.
- Produces: tags `picture-initials` (card), `picture-initials-text` (field),
  `picture-initials-heart` (card), `picture-heart-first` and `picture-heart-second` (fields).

- [ ] **Step 1: Write the failing UI tests:**
  - `typingInitialsShowsThemAndAppliesThem`: type "jg" in `picture-initials-text`. The field
    shows "JG". Apply, and the grid equals `fitMotif(initialsMotif("JG")!!, …)`.
  - `initialsKeepOnlyThreeLetters`: type "ab1cd", and the field shows "ABC".
  - `theInitialsCardCannotBeAppliedEmpty`: with the Initials card selected and the field empty,
    `pictures-apply` is disabled.
  - `initialsAndAHeartNeedsBothLetters`: Apply is disabled with only the first letter. Typing
    "g" in the second field enables it, and applying gives `initialsAndHeartMotif("J", "G")`.

- [ ] **Step 2: Run them and see them fail.**
  Run: `./gradlew :app:desktopTest --tests '*InitialsCardsTest'`

- [ ] **Step 3: Implement `InitialsCards`.** There are two cards in the dialog's flow, the same
  size as the picture cards:
  - each card shows a thumbnail of the fitted motif, or the empty board when its motif is null,
    plus the title ("Initials", "Initials and a heart") and the field or fields;
  - each field filters through `initialsLetters`;
  - typing in a card selects it, and selecting or typing calls `onSelect(<its tag>, <its current motif>)`; the motif is null
    while incomplete, which keeps Apply disabled while the card still shows as selected.

- [ ] **Step 4: Run the tests and see them pass.** Then record the screenshots with "JG" typed and
  the Initials card selected, and look at every changed PNG.

- [ ] **Step 5: Mutation-check** the disabled Apply by letting a null motif enable it, and see
  the test fail. Then restore it.

- [ ] **Step 6: Docs, version, commit** (bookmark `pixel-initials-app`). Add a status note to
  `pixel-presets-design.md` saying the work is built.
