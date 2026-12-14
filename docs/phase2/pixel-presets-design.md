# Pixel grid pictures: design

The owner wants "a set of pre-selected 'images' when using the pixel pattern". Today a pixel grid
starts as a diamond, and anything else is painted cell by cell. A **picture** is a ready-made start
for the kind of board people make in end grain: simple, symmetrical motifs and initials. It assumes
the [phase 2 patterns design](phase-2-patterns-design.md) and changes it only where it says so.

**Status:** built, in versions 0.75 to 0.78: the five pictures with their fitting, the Pictures
dialog from both buttons, and the Initials and Initials and a heart cards. In 0.80 the star and
stars gave way to a Star of David (with a Finer option) and diamonds, at the owner's request. The
code names differ from this design's: `fitMotif` and `applyMotif` take a `Motif`, of which
`PixelPicture` and the initials functions are the sources.

## Intent

Someone who doesn't want to design pixel art should get a striking pixel grid board in a minute,
then paint over it if they like. The phase 2 rules still hold: the preview truly reflects what is
built, and no design can make a compile run away.

## Goals

- Five pictures, all simple and symmetrical: **A heart** (one large heart), **Hearts** (a field of
  small hearts), **A Star of David** (with a **Finer** option), **Diamonds** (a field of small
  diamonds) and **An anchor**. The first drafts had **A star** and **Stars** (five-pointed) instead.
- **Initials:** 1 to 3 typed letters, A to Z, drawn in a blocky 5 × 7 font. A second PR.
- **Initials and a heart:** two typed letters with a small heart between them ("J ♥ G"), in the
  same font. Also in the second PR.
- A picture fits the board as it is: the board keeps its width and length.
- A picture uses the grid's current woods.
- Every picture compiles to a buildable board at every board size the app allows, and tests
  prove it. The Star of David is the exception: its cells would be under 1/4" on the narrowest
  boards (and the finer star's on more), so there it is offered disabled, with the reason.

## Non-goals

- Importing a photo or any picture file (phase 4).
- Remembering which picture a grid came from, or re-fitting it automatically when the board's size
  changes.
- Pictures in three or more woods, digits, punctuation or lower-case letters.
- Offering pictures in the pattern picker: choosing Pixel grid there still gives the diamond.

## Anti-goals

- A picture that can't be built, or that fails validation, on some board the app lets you make.
- Changing the user's woods without asking.
- Losing the user's painting with no way back.

## Approaches

1. **Hand-drawn motifs fitted to the board when applied (chosen).** Each picture is a small piece of
   hand-drawn pixel art kept in core as data. A pure function fits it to the board's size: it
   chooses the cell, scales the motif up by a whole number, and centres or tiles it. Initials are
   one more motif source.
2. **Fixed full-size grids for a few board sizes.** Every cell is exactly as drawn, but there are
   many drawings to keep, none truly fits the board, and it doesn't extend to initials.
3. **Shapes drawn as curves and turned into cells at any size.** These fit any size, but come out
   ragged and lopsided at 12 to 20 cells across, where hand-drawn pixel art reads far better.

The owner chose 1, because the pictures always apply and initials fit the same mechanism.

## What the owner decided

- **The pictures:** hearts, a heart, stars, an anchor, and initials. All simple and symmetrical.
- **Initials** are typed letters in a pixel font, in a second PR on top of the pictures.
- **Initials and a heart** is one more picture: one letter, a heart, and one more letter.
- **Size:** the board keeps its width and length. A single motif is centred on a background of the
  first wood; Hearts and Stars (Diamonds from 0.80) are tiled across the board.
- **After a size change,** a picture is just painted cells. A new width scales the cells, and the
  picture keeps its shape. A new length keeps the rows, and the existing length note shows the
  difference. To fit the new size, the user applies the picture again.
- **Woods:** the picture's parts take the grid's woods in order. Wood 1 is the background and wood
  2 is the motif.
- **Where:** a **Pictures…** button both in the pixel grid's settings (beside Edit picture) and in
  the paint toolbar. Both open the same dialog.
- **Single pictures fill about 80% of the board** in their tighter direction: the owner found
  initials and a heart too small at half-inch cells (19 of 36 cells along the board). The largest
  cell within 0.05 of the best fill is taken, so pieces are not needlessly small.
- **Exact centring:** when centring along the length is one cell off, the length moves by one row
  so the picture sits exactly in the middle.
- **A Star of David, and diamonds for the tiles** (version 0.80): "drop the 5-pointed large star
  and use diamonds for tiles", and for a large six-pointed star: "Let's default to 19x21, but put
  an option (with a warning due to the number of glue ups) to allow 25x29". The star's card has a
  Finer switch; while it is on the card warns of the pieces to glue up (columns times rows,
  rounded), and where the finer star's cells would be under 1/4" the switch is disabled and the
  card says so. A board too small even for the 19 × 21 star (under 5 3/4" wide) disables its card.
- **Applying replaces the painting.** The dialog says so; there is no second confirmation, and one
  undo brings the old painting back.

## Core

### Motifs (`core.design`, new `PixelPictures.kt`)

- `PixelPicture` is an enum: `HEART`, `HEARTS`, `STAR_OF_DAVID`, `DIAMONDS`, `ANCHOR` (it began
  with `STAR` and `STARS`; `STAR_OF_DAVID` also has a `finer` motif). Each has a title and a
  motif: rows of text, `X` for the motif and `.` for the background, drawn **as the board is shown
  on the paint canvas** (length left to right, width top to bottom). Each is either **single**
  (centred and scaled) or **tiled** (repeated, not scaled).
- Starting drawings (the builder may refine them; each must stay left-right symmetrical):
  - heart 9 × 8, Star of David 19 × 21 (finer 25 × 29), anchor 11 × 13 (wide × tall);
  - the tiles are a small heart 5 × 4 and a small diamond 5 × 5.
- Pictures use two woods. The motif model allows only `X` and `.`; a third wood is out of scope.

### Fitting (`fitPicture`)

`fitPicture(picture, finished: Dimensions, palette: List<String>): PatternSpec.PixelGrid` is pure and
deterministic. It writes `w` for the board's width (across, the canvas's height) and `L` for its
length (along, the canvas's width).

1. **Cell.** For tiles, start from the cell nearest 1/2" that divides the width exactly: columns
   `M = round(w / 1/2")`, cell `s = w / M`. For a single motif, every column count `M` whose cell
   `s = w / M` is at least 1/4" and with `M ≥ motif height + 2` is a candidate; steps 2 to 5 are
   worked for each, and step 4 chooses among them.
2. **Rows.** `N = round(L / s)`, clamped so that `N·s` stays within the 6"–36" length range and `N`
   within 1–144. The clamp is needed because rounding near 36" can overshoot.
3. **Room for the motif.** For tiles, the motif plus a margin of at least one background cell on
   every side must fit in `N × M` (along × across). When it doesn't, `M` grows one at a time,
   which shrinks the cell, and `N` is recomputed, until the motif fits or the cell would go under
   1/4". The board's size range (width at least 4", length at least 6") guarantees the largest
   motif fits at 1/4", and a test proves it at the smallest board. A single motif's candidate must
   likewise hold the motif with margins in the length asked for.
4. **Scale and cell (single motifs).** The cell is the largest cell whose fill is within 0.05 of
   the best, so the picture fills about 80% of the board without needlessly small pieces; it is
   never under 1/4", and tiles keep the 1/2" cell. For each candidate `M` with its `N`, scale by
   the largest whole `k ≥ 1` with `k·width ≤ 0.8·N` and `k·height ≤ 0.8·M` (in integers,
   `5·k·width ≤ 4·N`); a candidate where even `k = 1` breaks either bound is dropped, and so is
   one whose built length `N·s` is more than one cell from `L` (in whole nanometres), so step
   5's promise holds. Its fill is `max(k·width / N, k·height / M)`, the tighter direction. With
   `F` the best fill of any candidate, the candidate with the largest cell whose fill is at least
   `F − 0.05` wins (compared exactly, as fractions). When no candidate is left (a board too
   narrow for the border at 1/4", such as the anchor on a 4" width), the largest cell that holds
   the motif with margins is used, with `k = 1`. Each motif cell becomes `k × k` cells. Scaling
   adds no glue-ups, because repeated rows share panels.
5. **Place, centred exactly along the length.** The motifs are left-right symmetric, so the board
   is too: when the cells left beside the motif (or the block of tiles) along the length are an
   odd number, `N` moves by one to the nearest count of the right parity that stays within the
   clamp of step 2. The built length then differs from the target by at most one cell, which the
   existing length note shows (the owner's choice). Across the width, an odd leftover puts the
   extra cell at the bottom. A single motif is centred. Tiles repeat with a gap
   of one background cell between them, as many whole tiles as fit with at least one margin cell.
   The block of tiles is centred the same way.
6. **Map to the grid.** The paint canvas draws grid row `r` at `x = r·s` and column `c` at
   `y = c·s`, with no reflection, so a drawing's column becomes the grid row and its row the grid
   column (`cells[row * columns + column]`), and the picture appears upright on the canvas as
   drawn. Motif cells take palette index 1 and the rest take 0.
7. **Woods.** The result's palette is the given palette. When it has one wood, the second is the
   first default wood not already in it (`FALLBACK_WOODS`, black walnut then hard maple). Extra
   woods are kept, unused.

The result passes `pixelGridError` and compiles, at every board size in range. The length clamp uses the same arithmetic as validation (`width / columns` in whole nanometres,
as `pixelCellError` does), and validation's length range and minimum cell are shared with
`core.design` rather than copied. Fitting is pure, so
it needs no main-thread care; compiling the result follows the editor's usual rule.

### Initials (second PR)

- `initialsMotif(text)` takes 1 to 3 letters A–Z. Lower case is made upper case and other
  characters are dropped. It builds a single motif from a 5 × 7 font, with one background column
  between letters (17 × 7 for three letters). Fitting is as above.
- `initialsAndHeartMotif(first, second)` takes two letters (cleaned the same way) and builds
  letter, gap, heart, gap, letter: a 7 × 6 heart that stands level with the letters' tops, in
  rows 0–5, with one background column each side (19 × 7). The heart's drawing is in core beside
  the font.
- The font is in core as data, one 5 × 7 drawing per letter, with a test that every letter is
  5 × 7 and none is blank.
- Letters read correctly on the canvas (they are never mirrored). The board's underside shows them
  reversed, as with any end-grain picture, and that is accepted.

## The app

- `EditorViewModel.applyPicture(picture)` replaces the grid with `fitPicture(picture,
  design.finished, grid.palette)` as one undo step, keeping the current paint entry within the
  palette. It acts only on a paintable grid, like the other painting operations.
- **Pictures…** buttons: one in `PixelGridParams` beside Edit picture (`grid-pictures`), and one in
  `PaintToolbar` (`paint-pictures`). Both open `PicturesDialog`.
- **`PicturesDialog`** (title "Start from a picture", tag `pictures-dialog`):
  - a line saying the picture is shown in the grid's woods at the board's size, replaces the
    current painting, and can be painted over;
  - one card per picture (`picture-<name>`), with a thumbnail of the fitted grid drawn as flat
    wood-coloured cells like the paint canvas (no compile, so it is instant) and the title. A card
    is selected by clicking it;
  - Cancel and Apply (`pictures-apply`), with Apply enabled once a card is selected.
  - In the second PR an **Initials** card holds a text field (`picture-initials-text`, up to 3
    letters). Its thumbnail follows the typing, and Apply is disabled while it is empty.
    An **Initials and a heart** card (`picture-initials-heart`) has two one-letter fields
    (`picture-heart-first`, `picture-heart-second`); Apply is disabled until both hold a
    letter.
- Material 3 throughout, with theme colours and type only. A long dialog body scrolls.
- The app version goes up with each PR.

## Tests

- **Core:**
  - every picture fitted at the corners and middle of the size range (4" × 6", 4" × 36", 24" × 6",
    24" × 36", 12" × 16", and odd sizes such as 7-3/8" × 13-1/16") passes `pixelGridError` and
    compiles with no errors, wherever `motifFits` says the picture fits (the Star of David misses
    only boards where its cells would be under 1/4");
  - hand-checked fitting examples: on a 16" × 12" board the heart gets 10 columns of 1.2" and
    13 rows, unscaled (9 × 8 cells) at 2 rows and 1 column from the corner, filling 8 of 10
    columns, the best (20, 30 and 40 columns match it with smaller cells); the Star of David there
    gets 27 columns of 4/9" and 35 rows, unscaled (21 of 27 across), and the finer star 37
    columns and 49 rows, 1,813 pieces; "J ♥ R" on an 18" × 12" board gets 17 columns of 12/17"
    and 25 rows, unscaled, filling 19 of 25 rows, within 0.05 of 38 of 48 doubled in 32 columns
    of 3/8";
    single pictures fill at most four fifths and at least three fifths across the size range;
  - the length clamp near 36"; every fitted board left-right symmetric (row `r` equals row
    `N − 1 − r`), including sizes where the length had to move by one row; a one-wood palette
    gaining the default second wood;
  - initials (second PR): the font's shape, the "JG" layout, and "J ♥ G" fitted and compiled
    across the size range like the pictures.
- **App:** the view model's `applyPicture` (one undo step, palette entry kept), a UI test that
  opens the dialog from each button and applies a picture, and Roborazzi screenshots of the dialog
  in light and dark.

## Left to the builder

- The final pixel drawings, within the symmetry and size rules.
- The dialog's card size and grid layout.
- Where `fitPicture` and the motifs live inside `core.design`, and their exact names.
