# Phase 2b design: face grain

Phase 2 in the [roadmap](../roadmap.md) is three pieces of work: more end-grain patterns (2a,
built), face grain (this design) and the scrap bin (2c). This design adds face grain as a third
kind of board beside edge grain and end grain, with two patterns: face-grain stripes and a
bookmatch.

## Intent

Face-grain boards are the thinner, simpler boards woodworkers make most often: serving boards,
cheese boards, bread boards, and cutting boards where the wood's figure is the point. Their top is
the wide face of the lumber, so it shows the arched "cathedral" figure of flat-sawn wood instead of
the straight lines of edge grain or the rings of end grain.

The two things that matter most for the whole app hold here too:

- **The preview truly reflects what's built.** A face-grain top shows cathedral figure placed by
  where each board came from: two halves of a bookmatch mirror each other down the seam, and
  separate boards look different.
- **The build math is right.** Face grain changes which stock is bought (the stock's thickness is
  the board's thickness), adds a resaw for the bookmatch, and has its own limits (the bandsaw's
  resaw height, the thickest stock).

## Goals

- `GrainMode.FACE_GRAIN`, offered wherever edge and end grain are chosen today.
- **Face-grain stripes:** the existing stripes pattern, built face up: wide boards side by side,
  each its own wood and width.
- **Bookmatch:** one board resawn and opened like a book, so the halves mirror each other, with an
  optional accent strip at the seam.
- Cathedral figure in the preview, the pattern thumbnails and the library, drawn from each board's
  position in its source stock.
- A build guide, cut list and lumber list for both patterns, including the resaw, and the ring
  direction of each board in the glue-up.
- Warnings that matter for face grain: wide boards cup, and face grain shows knife marks.

## Non-goals

- Other face-grain patterns (slip match, four-way match, herringbone, parquetry). Herringbone and
  parquetry need end-to-end or mitred joints on a long-grain surface, which fail on a cutting
  board, so they are not planned at all.
- Non-rectangular boards (cheese-board shapes, handles). The board stays a rectangle; shapes wait
  for the 3D viewer (phase 3), which owns edge profiles.
- Choosing real boards' figure: the preview shows representative figure, not a photo of a
  particular board.
- Modelling lumber widths for sale. The lumber list names the width each board needs; finding a
  board that wide is the woodworker's job, as it is today for edge grain.
- The scrap bin (2c).

## Anti-goals

- A cathedral texture that ignores the recipe: bookmatched halves that don't mirror, or every board
  showing the same figure.
- A third grain mode bolted on beside the recipe. Face grain is a view of the same recipe engine,
  as edge grain is.
- A face-grain board the shop can't make: a bookmatch half taller than the bandsaw resaws, or a
  board thicker than the thickest stock, must fail with the reason, not produce a plan.

## Approaches considered

1. **Face grain as a third view of the recipe (chosen).** The recipe already describes edge grain
   in the plane across the length, with the finished face as the top edge of that cross-section.
   Face grain is the same plane with the boards lying flat: only the strip orientation, the cut
   list's stock rule and the texture differ. Bookmatch needs one new step (a resaw). Everything
   downstream (layout, cut list, guide, warnings, thumbnails) keeps reading one recipe run.
2. **A face-grain flag on the stripes pattern only.** Smallest, but it can't express the bookmatch,
   puts grain into a pattern's parameters when every other pattern reads it from the design, and
   leaves the picker and suitability rules special-cased.
3. **A separate face-grain model and layout builder.** Rejected outright: phase 2a removed the
   separate fabrication model so that every pattern is a recipe builder, and AGENTS.md forbids
   adding per-pattern layout or cut-list code.

## Domain rules

Terms: `L`, `W`, `T` are the finished length, width and thickness. `e` is the edge trim per side,
`a` the long-grain flatten allowance (`edgeGrainFlattenAllowance`), `endTrim` the end trim, all
from the shop profile.

### Face-grain boards

- A face-grain board is milled with its **thickness from the stock**: a board `w` wide is milled
  `w` by `T + a` by `max(L + endTrim, minPanelLength)`, from the thinnest nominal stock whose
  surfaced thickness is at least `T + a`. The cut list's orientation rule gets a third case: on a
  face-grain top every face-grain strip lies flat, so its height is the stock thickness.
- **Thickness range:** a face-grain board can be 1/2" to 3" thick, against 3/4" to 3" for edge
  and end grain, because serving and cheese boards are often 1/2" to 5/8". Validation of the
  thickness becomes mode-dependent, and the out-of-range message gives the face-grain range.
- Face-grain boards are never laminated in thickness. If `T + a` is more than the thickest
  surfaced stock, the design fails to compile: "A face-grain board ‹T› thick needs stock thicker
  than your thickest, ‹thickest›."
- **Ring direction.** Each face-grain source strip gets a heart side: the side that faced the
  tree's pith. Boards in a glue-up alternate, heart side down then up, starting from the first
  board, so the panel's cupping tends to cancel. The guide says so and its glue-up diagram draws
  each board's end with a ring arc, and the texture uses the same heart side, so the preview and
  the guide agree.
- The board's top in the preview is the top edge of the cross-section stretched along the length,
  as for edge grain; only the texture differs.

### Face-grain stripes

The stripes pattern (`PatternSpec.Stripes`) builds face grain exactly as it builds edge grain
(widths scaled to `W`, `e` added to the outer strips, one panel split into sub-panels when wider
than the flattening tool, flattened, trimmed), with two differences: strips lie flat (height
`T + a`, from the stock thickness, never laminated) and the board's view is `FACE_GRAIN_TOP`.
`rowHeight` is unused, as in edge grain. Narrow strips are allowed (a 1/4" accent strip between
wide boards is common). Every strip in a face-grain board lies flat, narrow ones included (for a
narrow strip that is also the cheaper way to rip it), so every strip has a heart side, counts in
the alternation and, from 1/2" wide, shows cathedral figure. *(Builder-check call: one rule for
all strips.)*

### Bookmatch

`PatternSpec.Bookmatch(speciesId: String, seam: Strip? = null)`: one wood, and an optional seam
strip (a species and a finished width from 1/8" to 1").

- **Half width** `h = (W + 2e − s) / 2`, where `s` is the seam width (0 without one), rounded up
  to 1/64". Both halves come from one blank, so they are always equal; any extra from the rounding
  is trimmed off with the edge trim, split evenly between the two edges. *(Builder-check call.)*
- **Blank:** one board `h` wide, `B = 2(T + a) + k + 2c` thick and `max(L + endTrim,
  minPanelLength)` long, where `k` is the bandsaw kerf and `c` the clean-up allowance on each
  sawn face (new shop settings, below). It comes from the thinnest stock at least `B` thick.
- **Resaw:** the blank stands on edge on the bandsaw, so `h` must not exceed the resaw height, and
  is sawn through its thickness at the middle. Each half is then planed on its sawn face to
  `T + a`.
- **Open the book:** the top half is turned over about its seam-side edge so its sawn face comes
  up; the bottom half's sawn face is already up. The two sawn faces were touching in the blank,
  so the figure mirrors across the seam. In the plane this is a 180° rotation of the top half
  about the seam point, then a translation; the recipe's accumulated transforms carry it to the
  texture.
- **Glue:** half, seam strip (milled `s` by `T + a`, lying flat like every face-grain strip),
  half. Then
  flatten to `T` and trim `e` from each outer edge and the ends to `L`, as for stripes. When the
  panel is wider than the flattening tool, the halves are flattened before gluing, as split
  edge-grain panels are.
- **Fails to compile** when `h` exceeds the resaw height ("Each half would be ‹h› wide; your
  bandsaw resaws up to ‹capacity›."), when `B` exceeds the thickest stock ("A bookmatched board
  ‹T› thick needs a blank ‹B› thick; your thickest stock is ‹thickest›."), or when the seam width
  is out of range.
- Bookmatch is face grain only. Stripes are offered in all three modes; every other pattern stays
  end grain only.

### New shop settings

`ShopProfile` gains a bandsaw:

| Setting | Default | Why |
|---|---|---|
| `resawMaxHeight: Length?` | 6" | A 14" bandsaw without a riser block. `null` means no bandsaw: a bookmatch then fails with "Bookmatching needs a bandsaw; add one in Shop." |
| `bandsawKerf: Length` | 1/16" | A typical resaw blade. |
| `resawCleanup: Length` | 1/32" | Planed off each sawn face. |

These are additive fields with defaults; the files' JSON reader already ignores unknown keys, so an
older app keeps reading a newer shop profile, and the shop file's `schemaVersion` does not change.
If an older app then saves the profile, the three bandsaw settings go back to their defaults and
nothing else changes. *(Builder-check call: bumping the version would instead make an older app
set the whole profile aside, which loses more.)*
The Shop screen shows them in a Bandsaw section.

### Wood ratings

Face grain is a long-grain surface, so it uses each wood's **edge-grain rating** and reasons
(`Suitability.edgeGrain`); the catalog and custom woods are unchanged. The warning text names the
mode: "… is not recommended for a face-grain board".

## Worked examples

Shop defaults throughout: `e` = 1/8", `endTrim` = 2", `a` = 1/16", planer 13", `minPanelLength`
12", 4/4 surfaced 13/16", 8/4 surfaced 1-3/4", bandsaw 6", kerf 1/16", clean-up 1/32". Each is a
core test with hand-checked numbers in `Examples.kt`.

### Example G: face-grain stripes

16" × 11" × 3/4", walnut 3", maple 5", walnut 3".

- Widths already sum to 11", so no scaling. Milled widths: 3-1/8", 5", 3-1/8" (outer strips get
  `e`).
- Height `T + a` = 13/16", so every board comes from 4/4 (surfaced 13/16" exactly). Length
  `max(18", 12")` = 18".
- Cut list: walnut 2 @ 3-1/8" × 13/16" × 18" from 4/4; maple 1 @ 5" × 13/16" × 18" from 4/4.
- Panel 11-1/4" wide, under the 13" planer: one panel, planed to 3/4", trimmed 1/8" from each
  edge and to 16" long.
- Rings: walnut heart down, maple heart up, walnut heart down.

### Example H: bookmatch with a seam strip

16" × 11" × 3/4", walnut, maple seam 1/4".

- `h` = (11" + 1/4" − 1/4") / 2 = 5-1/2", under the 6" resaw height.
- `B` = 2 × 13/16" + 1/16" + 2 × 1/32" = 1-3/4", so the blank is 8/4 (surfaced 1-3/4" exactly).
- Cut list: walnut 1 @ 5-1/2" × 1-3/4" × 18" from 8/4; maple 1 @ 1/4" × 13/16" × 18".
- Resaw down the middle with the fence 27/32" from the blade (half the blank, 7/8", less half the
  kerf): each half is (1-3/4" − 1/16") / 2 = 27/32", planed 1/32" on its sawn face to 13/16".
- Glue half, seam, half: 5-1/2" + 1/4" + 5-1/2" = 11-1/4", under 13": planed to 3/4", trimmed to
  11" × 16". The seam is at the centre, 5-3/8" from each finished edge.
- `T` = 7/8" fails: `B` = 2 × 15/16" + 1/16" + 1/16" = 2", over 1-3/4".
- `W` = 14" fails: `h` = (14" + 1/4" − 1/4") / 2 = 7", over 6".

### Example J: a 1/2" bookmatch

16" × 10" × 1/2", cherry, no seam.

- `h` = (10" + 1/4") / 2 = 5-1/8", under 6".
- `T + a` = 9/16". `B` = 2 × 9/16" + 1/16" + 2 × 1/32" = 1-1/4". 5/4 (surfaced 1-1/16") is too
  thin, so the blank is 6/4 (surfaced 1-5/16"), planed to 1-1/4".
- Resaw with the fence 19/32" from the blade (5/8" less 1/32"): each half is (1-1/4" − 1/16") / 2
  = 19/32", planed 1/32" to 9/16".
- Glue: 5-1/8" + 5-1/8" = 10-1/4", planed to 1/2", trimmed to 10" × 16".
- 7/16" thick fails with the face-grain thickness range message.

### Example I: face grain too thick

16" × 11" × 1-3/4" face-grain stripes: `T + a` = 1-13/16", over 1-3/4", fails with the
face-grain thickness message.

## The recipe

- `View.FACE_GRAIN_TOP`: the board's finished rect is `width × thickness`, as for
  `EDGE_GRAIN_TOP`; the layout reads each part's top edge.
- `SourceStrip` gains `heartUp: Boolean?` (null except for face-grain strips), set by the builder.
- `Step.Resaw(from, names, kerf, cleanup)`: splits an assembly through its thickness at the middle
  (a horizontal line in the plane), removes `kerf`, then clips `cleanup` off each sawn face. Its
  two pieces keep their parts' source strips and accumulated transforms, so both halves' textures
  come from one blank. The guide words it as a bandsaw resaw with the fence set to half the blank
  less half the kerf.
- `ArrangeRule.BOOK_OPENED` for the bookmatch glue-up, so the guide can say "open the halves like a
  book"; face-grain stripes use `PANEL`.
- The cut list's orientation (`edgeOn` today) becomes a three-way rule by view: edge on for an
  edge-grain top, flat for face-grain strips on a face-grain top, cheapest otherwise.
- `PatternKind` gains `BOOKMATCH`, and `endGrainOnly` is replaced by
  `PatternKind.modes: Set<GrainMode>` (stripes all three, bookmatch face, the rest end).
- Design JSON stays schema 2: `FACE_GRAIN` and `bookmatch` are additive. An older app can't decode a
  face-grain design and lists it as unreadable without touching it, which the existing rule
  already guarantees.

## Texture: cathedral figure

The preview draws a face-grain part from its **source strip's 3D frame**, so the figure follows
the recipe:

- A face-grain source strip's pith runs along its length, on its heart side, at a seeded distance
  of 3" to 8" beyond the strip's face and a seeded offset across the width of up to half the
  strip's width, so arches are off-centre as in real boards.
- The visible face of a part is a line in the plane (its top edge). Mapped back through the part's
  transform it is a line in the strip's own coordinates at some depth. The texture of that face is
  the intersection of the strip's growth rings (cylinders about the pith, tapering slightly along
  the length) with the plane at that depth: ring index `(√((x − px)² + d²) − taper·z) ·
  ringsPerInch`, plus the long-grain line noise and pores the edge-grain texture already uses.
- Where `√((x − px)² + d²)` changes slowly (straight over the pith) the rings spread into the
  cathedral's arches; towards the edges they bunch into near-straight lines, as on a real
  flat-sawn board.
- A strip under 1/2" wide keeps its heart side but draws edge grain's straight lines: its rings
  hardly curve across it, so they would look like butt joints.
- Mirrored parts (the opened half) draw the same texture mirrored, as end-grain cells do today.
- Each part's face depth is its own, except a bookmatch's halves: both are drawn at the resaw
  cut's centre line, so they are an exact mirror about the seam. Their real show faces end up
  `k + 2c` plus flattening apart in depth, but that 1/16" or so of difference isn't visible on a
  real board, and the user expects an open book. *(Builder-check call: an exact mirror over the
  truthful depth.)*
- The layout's pieces today keep only the across-the-board part of each transform; face-grain
  pieces also carry the face depth in strip coordinates and the heart side.
- The texture cache key gains the face depth and the heart side.

## Warnings (new)

| Code | Severity | When | Text |
|---|---|---|---|
| `FACE_GRAIN_WIDE_BOARD` | WARNING | any face-grain strip whose finished, visible width is over 6", except bookmatch halves (ripping them would undo the match) | "Wide face-grain boards cup. ‹Wood› at ‹w› is over 6"; rip it and glue it back with the rings alternating, or use narrower boards." |
| `FACE_GRAIN_KNIFE_MARKS` | INFO | every face-grain board | "Face grain shows knife marks sooner than edge or end grain. It suits serving and light cutting best." |

Existing warnings carry over by view (thin strips, oily woods, wood ratings).

## The app

- **Grain picker** (design pane and new-design dialog): three segments, Edge, Face, End. Switching
  to a mode the current pattern can't use asks first and switches to stripes, as switching to edge
  grain does today. New designs keep end grain as the default.
- **Pattern picker:** groups become "Any grain" (stripes), "Face grain only" (bookmatch) and "End
  grain only" (the rest). An unavailable card is greyed with its reason; choosing it asks to switch
  the board to that grain ("Switch to face grain?"), as choosing an end-grain pattern does today.
- **Bookmatch parameters:** the wood, a Seam strip switch, and when on, its wood and width. Wood
  roles for suggestions: the wood is a main role, the seam an accent.
- Thumbnails, the library, the shop packet and the Issues tab read the compiled design, so they
  pick up face grain without their own changes beyond the texture.

```
 Grain  [ Edge | Face | End ]

 ┌──────┐ Bookmatch                 [Change]
 │╭╮╭╮╭╮│ One board opened like a book
 └──────┘
 Wood        [ Walnut          ▾]
 Seam strip  [■]  [ Maple ▾]  [ 1/4" ]
```

## Build guide

- Face-grain stripes: mill the boards, lay them out with rings alternating (the diagram shows each
  board's end with its arc), glue, flatten, trim.
- Bookmatch: mill the blank, resaw it on the bandsaw (diagram: the blank on edge, the cut line, the
  fence distance), plane each sawn face, open the halves like a book (diagram: one half turning
  over), glue with the seam strip, flatten, trim.
- Both end with the finishing steps every board has.

## Testing

- Core: examples G, H, I and J as hand-checked worked examples; validation messages for each failure;
  the resaw step in the engine (pieces, kerf, clean-up, accumulated transforms); the cut list's
  three orientations; `heartUp` alternation; the two new warnings; texture tests that a bookmatch's
  halves render as mirror images and two separate boards differ.
- App: the three-segment grain picker and its switch confirmation; the picker's groups and the
  switch to face grain; bookmatch parameters; the Bandsaw section in Shop; screenshot goldens for
  a face-grain stripes board and a bookmatch, light and dark.
- Every new test is mutation-checked, as AGENTS.md requires.

## Left to the builder

- The exact taper, ring spacing and noise constants of the cathedral texture, tuned by eye against
  the screenshot goldens.
- How the ring arc is drawn on the guide's board-end diagrams.
- Names of internal types and functions not fixed above.

## Done for phase 2b

Face grain is a choice in the app; face-grain stripes and bookmatch compile, preview with
cathedral figure that follows the recipe, produce a cut list, lumber list and build guide, and
warn about wide boards; examples G, H, I and J pass; CI is green.
