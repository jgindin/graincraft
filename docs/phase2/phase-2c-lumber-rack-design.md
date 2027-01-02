# Phase 2c design: the lumber rack

The [roadmap](../roadmap.md) had phase 2c as a scrap bin: an inventory of offcuts, and nesting
strips onto them. The owner widened it: the app should track **all** the lumber in the shop, with
scraps as one kind of piece, and should say whether a piece is worth keeping at all. That is now
three phases, each ending in something usable:

| Phase | What it adds |
|---|---|
| **2c. Lumber rack** (this design) | Every piece of lumber the owner has: wood, size, rough or surfaced, location, price. Totals, pencil labels that are never reused, cutting a piece into labelled leftovers, the keep-or-toss check, and a cleanup review of pieces no board can use. Designs are not touched. |
| 2d. Stock in designs | Outlined below: the Lumber tab plans parts from the rack before buying, a cutting diagram per piece, a shopping-trip list of minimum board sizes, "what can I build now" in the library, and wood suggestions that favour woods in the rack. |
| 2e. Built | Outlined below: "Mark as built" takes the pieces a design used out of the rack and puts its predicted leftovers back in, labelled from their parent. |

QR codes on labels are a later option, not in any of the three.

## Intent

The owner wants to know what lumber they have, where it is, and what it is good for, so that they
use what they own before buying more and stop keeping pieces nothing can use. The questions the
rack answers in 2c:

- What do I have, of which wood, and how much is it worth?
- Which piece is `WAL 14`, and where is it?
- I'm holding a piece of walnut this big: will it ever be useful for a board, and for what?
- Which pieces in the rack can no board use?

The owner may keep a piece the app calls useless ("it could be useful for *something*"), so the
check advises and never removes anything on its own.

The two rules that decide everything in the app hold here as well. The build math must be right:
the keep-or-toss check uses exactly the allowances the cut list uses, so it never calls a piece
useful that the build could not use, or the reverse. And files on disk are never lost: the rack is
the owner's record of real lumber, and its labels are pencilled on real boards.

## Goals

- A **Rack** screen in the navigation rail, between Woods and Shop.
- Pieces with wood, thickness (a nominal grade if rough, a measured thickness if surfaced), width,
  length, location, price per board foot and a note. Several identical boards are entered at once
  and each gets its own label.
- **Labels** short enough to pencil on a board end: `WAL 14`, and `WAL 14.1` for a piece cut from
  it. The app hands them out and never reuses one.
- **Cut a piece:** record what is left after cutting a piece outside the app, as labelled children.
- **Remove a piece** as used or discarded. It stays in the file as history, so its label stays
  taken.
- **Totals:** pieces, board feet and value per wood, and for the whole rack.
- **Check a piece:** type a wood and a size and get a verdict and what the piece is good for,
  without adding it; add it to the rack from the same dialog.
- **Review:** the pieces that no board can use or that are shorter than the owner keeps, with
  Remove and Keep anyway.
- `rack.json` beside the shop profile, under the files-never-lost rules.

## Non-goals

- Anything that changes a design's cut list, lumber, guide or packet (2d).
- Nesting parts onto pieces and cutting diagrams (2d).
- Consuming pieces when a design is built (2e).
- QR codes, photos of boards, moisture readings, defects marked on a board.
- Sync (phase 6). 2c only makes sure the rack can be synced: every piece has an id that never
  changes, and labels can be repaired after a merge (see "Labels").
- Non-rectangular pieces. A piece is a rectangular block; the owner enters its sound, usable size
  (see "Piece sizes").

## Anti-goals

- A label that points at two boards: reused after a piece is removed, handed out twice, or
  restarted at 1 because the rack file could not be read.
- A keep-or-toss verdict that disagrees with the build: "useful for edge grain" on a piece too
  narrow for the thinnest edge-grain board, or "useless" for one the cut list could use.
- The app throwing a piece away. Nothing leaves the rack without the owner choosing it.
- Losing the rack: an older app dropping fields it doesn't know, or a newer file overwritten.

## Approaches considered

1. **A stock domain in `:core` with a worked-out usefulness rule (chosen).** A `core.stock` package
   holds the piece, the rack, label numbering and the check. The check derives the smallest part
   each kind of board needs from the same rules and shop allowances the cut list uses, and compares
   the piece with it. It is fast, testable with hand-checked examples like the build math, and its
   reasons can name the exact limit that ruled a piece out. In 2d the same piece model and fit
   rules feed the nesting, and in 2e the parent and child labels.
2. **Usefulness by trial compile:** compile a set of sample designs and see whether any part fits.
   Truthful for the patterns tried, but slow, blind to designs outside the sample, and its only
   reason can be "nothing we tried fit". Rejected.
3. **The rack in the app layer only:** quicker for 2c, but 2d needs the rack in the compile, so it
   would move into `:core` later, and `:core`'s Wasm build is what keeps it ready for Android and
   web. Rejected.

The owner chose 1.

## Pieces

A `StockPiece`:

| Field | Type | Notes |
|---|---|---|
| `id` | String | Random, never changes, never shown. Identity for sync and for parent links. |
| `label` | `PieceLabel` | Code and number path; see "Labels". |
| `woodId` | String | A catalog or custom wood id. Fixed once the piece exists (the label's code comes from it). |
| `thickness` | `PieceThickness` | `Rough(nominal: Nominal)` or `Surfaced(thickness: Length)`. |
| `width` | Length | Edge to edge, as measured. |
| `length` | Length | The sound length: end to end, leaving out checked or split ends. |
| `location` | String | Free text, may be empty ("top rack", "offcut bin 2"). |
| `pricePerBoardFoot` | Long? | Hundredths of the owner's currency per board foot; null when not entered. |
| `note` | String | Free text, may be empty. |
| `addedAtMillis` | Long | When it was entered. |
| `parentId` | String? | The piece it was cut from (see "Cutting a piece"). |
| `keptAnyway` | Boolean | The owner chose Keep anyway in the review. |
| `removed` | `Removal?` | Null while the piece is in the rack. `Removal(atMillis, reason: USED / DISCARDED / MISTAKE, note)`. |

**Piece sizes.**

- **Thickness and width are not interchangeable.** Thickness is between the board's wide faces,
  width between its edges, as entered. They are never swapped, because which face shows edge
  grain and which face grain depends on them (see the check). A narrow rip from a 4/4 board is
  entered 13/16" thick and 1/2" wide, even though it is thicker than it is wide. The entry dialog
  says so under the fields.
- **Rough pieces** are entered by nominal grade (4/4, 5/4, 6/4, 8/4); their usable thickness is the
  shop profile's surfaced thickness for that grade, as the cut list assumes today. Their usable
  width is the entered width less the **rough edge allowance** (default 1/4": joint one edge, rip
  the other). Their length is used as entered, since the owner enters the sound length.
- **Surfaced pieces** are used at their entered size.
- Every entered dimension is at least 1/16"; length at most 20' (240"), width at most 24",
  surfaced thickness at most 4". *(My call: bounds keep a typo from making a nonsense piece.)*

**Board feet and value.** A rough piece is `quarters/4 × width × length / 144` from its nominal
thickness and entered width, as lumber is sold. A surfaced piece is `thickness × width × length /
144`. Neither adds milling waste: the rack measures what is there, not what to buy. Value is
board feet (unrounded) × price, rounded half up to the hundredth. Totals count pieces still in the
rack. Board feet are shown with the existing `formatBoardFeet`; value as a plain number with two
decimals and "/ BF" where a price is shown, with no currency symbol. *(My call: the app has no
currency setting and the owner knows their currency.)*

## Labels

A label is a **wood code** and a **number path**: `WAL 14`, `WAL 14.1`, `WAL 14.1.2`.

- **Codes.** Every catalog wood has a fixed three-letter code, pinned by a test so it never
  changes: hard maple `MAP`, ambrosia maple `AMB`, black walnut `WAL`, black cherry `CHE`,
  white oak `WOK`, red oak `ROK`, white ash `ASH`, hickory `HIC`, European beech `BEE`, yellow
  birch `BIR`, purpleheart `PUR`, African padauk `PAD`, yellowheart `YEL`, bloodwood `BLO`,
  zebrawood `ZEB`, wenge `WEN`, sapele `SAP`, jatoba `JAT`, teak `TEA`, bubinga `BUB`, osage
  orange `OSA`, bocote `BOC`, eastern white pine `PIN`, western red cedar `CED`, spalted maple
  `SPM`, cocobolo `COC`, poplar `POP`. Catalog codes are always exactly three letters; a wood added to the
  catalog later gets a three-letter code no catalog wood has used.
- A **custom wood** gets its code when its first piece is added: **two or four** letters A to Z,
  never three, so a future catalog code can never clash with a custom code the app can't see.
  It is proposed as its name's first four letters upper-cased (padded from the name's later
  letters, or with `X`, if the name is shorter), editable in that moment, and refused if another
  custom wood in the rack has it. *(Builder-check call.)* Once a piece uses it, the code is
  fixed. Custom codes live in the rack file (`codes: woodId → code`), so the custom woods file
  does not change.
- **Numbers.** A new top-level piece gets the next number for its code: one more than the highest
  top-level number any piece with that code has ever had, removed pieces included. Entering four
  identical boards gives four consecutive labels.
- **Never reused.** Pieces are never deleted from the file; removing a piece only marks it
  removed. *Mistake* is a removal reason for a piece entered in error, so even a mistaken label
  stays taken. *(My call: a label may already be pencilled before the mistake is noticed.)*
- **Children.** A piece cut from `WAL 14` gets `WAL 14.n`, with `n` one more than the highest
  child number `WAL 14` has ever had. Children of children nest the same way.
- **Written form.** The code, a space, the numbers joined by dots. Sorting is by code, then
  numerically by each number in the path (`WAL 2` before `WAL 10`, `WAL 14` before `WAL 14.1`).
- **After a sync (phase 6).** Two devices adding pieces offline can both hand out `WAL 15`. The id
  keeps them two pieces; phase 6 renumbers the newer one and tells the owner which board to
  relabel. 2c guarantees uniqueness within one rack file and that the labels are data, not
  identity; nothing in 2c relies on a label to find a piece.

## Cutting a piece

The owner cuts a rack piece for something outside the app (or the app's 2d plan, before 2e
exists) and records what is left:

- **Cut** on a piece opens a dialog with the piece's size and a list of leftovers to keep. The
  first row is **the piece that keeps the pencil mark**: its new size, or *Used up* if nothing
  with the mark is left. Further rows are other leftovers, each with a thickness, width and
  length (rough or surfaced as the parent, editable).
- Saving keeps the marked piece's label and id with its new size (or removes it as used), and
  adds each other leftover as a new piece labelled as a child of the cut piece, with its parent's
  wood, location and price, and `parentId` set.
- A leftover can't be larger than its parent in any dimension. *(My call: a cut never adds wood.)*

## The keep-or-toss check

The check answers, for one piece and the current shop profile: **which kinds of board can use it,
and how big**. Terms, all from the shop profile unless noted:

| Term | Meaning | Default |
|---|---|---|
| `t`, `w`, `l` | The piece's usable thickness, width and length (see "Piece sizes"). | |
| `M` | `minPanelLength`: every part is milled at least this long. | 12" |
| `endTrim` | Added to each strip's length for squaring. | 2" |
| `a` | `edgeGrainFlattenAllowance`, on long-grain boards' thickness. | 1/16" |
| `Δp` | The allowance the end-grain recipe adds to a panel strip's height: `longGrainFlattening(width, profile).allowance`, the same function the recipe calls. `panelFlattenAllowance` with a planer or drum sander; the end-grain method's allowance without one (1/8" for a router sled). | 1/16" |
| `r` | `roughEdgeAllowance`, the rough edge allowance. | 1/4" |
| `K` | `shortestWorthKeeping`, the shortest piece worth keeping. | 12" |
| `e₀` | The smallest end-grain element any pattern allows (`BLOCK_RANGE` start, the smallest square, brick or cell side). | 1/4" |

The board ranges are the app's own: length 6" to 36", thickness 3/4" to 3" for edge and end grain,
and 1/2" to 3" for face grain (phase 2b).

**Length.** Every part is milled `max(L + endTrim, M)` long, so a piece shorter than `M` can give
no part at all. If `l ≥ M`, edge- and face-grain boards up to `Lmax = min(l − endTrim, 36")` long
can use it, if `Lmax ≥ 6"`. End-grain panels need only `l ≥ M`.

**Edge grain.** An edge-grain strip stands on edge: its visible width comes from the piece's
thickness and its height `T + a` from the piece's width. So the piece gives strips up to `t` wide
for boards up to `Tmax = min(w − a, 3")` thick, and is usable if `Tmax ≥ 3/4"`. This is the cut
list's edge-on rule. The strip width shown is capped at the thickest surfaced stock in the
profile (`S`, 1-3/4" by default), because a wider edge-grain strip is glued up from two boards
today: "strips up to ‹min(t, S)› wide". *(Builder-check call: the lines describe what today's
build asks one piece for; 2d may lift the caps when a rack piece is thick enough.)*

**Face grain** (once 2b is built). A face-grain strip lies flat: its visible width comes from the
piece's width and its height `T + a` from the piece's thickness. The piece gives strips up to `w`
wide for boards up to `Tmax = min(t − a, S − a, 3")` thick, and is usable if `Tmax ≥ 1/2"`. The
`S − a` cap is 2b's rule that a face-grain board's `T + a` must fit the thickest stock, and lying
flat is 2b's rule for face-grain strips. If 2c is built before 2b, this line waits for 2b. *(Build order: 2b first, as
planned.)*

**End grain.** End-grain panel strips take whichever orientation is cheaper, so either dimension
can be the height. The piece is usable if its larger cross-section dimension is at least `e₀ + Δp`
and its smaller at least `e₀`, and gives strips up to `t × w`. *(My call: `e₀` is the smallest end
grain element; a 1/32" stripe strip exists in end-grain stripes, but a piece that thin is a veneer,
not a strip to mill, and calling a 1/8" stick useful for end grain would mislead.)*

**Wood ratings.** Size decides whether a kind of board *can* use the piece; the wood's
cutting-board rating for that kind decides whether it *should*. Edge and face grain read the
wood's edge-grain rating (face grain is a long-grain surface, as in 2b), end grain its end-grain
rating. A usable kind rated CAUTION or NOT_SUITABLE keeps its line, with the rating added: "End
grain: panel strips up to 13/16" × 6" — Red oak is not recommended for end grain" (NOT_SUITABLE)
or "— use Red oak with care for edge grain" (CAUTION), and the rating's first reason in the
piece's details. A kind is **recommendable** when it is usable and its rating is not
NOT_SUITABLE. *(Owner's choice: show the rating on each line, and let it decide only when nothing
else is left.)*

**The verdict** combines "some kind of board can use it" (usable), "some usable kind is
recommendable", and `l ≥ K`:

| Usable | Recommendable | `l ≥ K` | Verdict | Shown as |
|---|---|---|---|---|
| yes | yes | yes | **Worth keeping** | "Worth keeping. Good for:" and one line per usable kind. |
| yes | yes | no | **Short** | "Usable, but shorter than the ‹K› you keep. Good for:" and the lines. |
| yes | no | any | **Not for cutting boards** | "No cutting board should use it:" and the lines with their ratings. |
| no | — | yes | **No board can use it** | "No board can use it:" and one reason per kind. If the only reason is length, also "Lower Minimum panel length in Shop to use it." |
| no | — | no | **Not worth keeping** | "Not worth keeping:" and the reasons. |
| yes, but narrower than 3/4" | any | any | **Not worth keeping** | "Not worth keeping:" and "Narrower than 3/4"." |

**The narrowest piece worth keeping is 3/4" wide.** *(The owner's choice, from phase 2d.)* Without
it, any piece thick enough for a face-grain board would be worth keeping, down to a 1/8" sliver. It
is the width as entered, before the rough edge allowance, and it is the number by which the plan of
[phase 2d](phase-2d-boards-from-lumber-design.md) counts a leftover as saved. The verdict is not "No
board can use it", because the plan may still cut a strip from such a piece while it is in the rack.
One that no kind of board can use keeps its own reasons.

Review lists every verdict except Worth keeping, so "Not for cutting boards" pieces (pine, cedar,
spalted maple, cocobolo in the catalog today) are offered there too, and the owner may keep them
anyway. A piece whose wood is unknown (see "The rack file") is checked by size alone, with "Wood
unknown: rating not checked" on its lines.

The lines, with lengths in the owner's units:

- Edge grain: "Edge grain: strips up to ‹min(t, S)› wide, boards up to ‹Tmax› thick and ‹Lmax› long."
- Face grain: "Face grain: boards up to ‹Tmax› thick, strips up to ‹w› wide and ‹Lmax› long."
- End grain: "End grain: panel strips up to ‹t› × ‹w›."
- Too short (all kinds): "Too short: parts are milled at least ‹M› long."
- Edge grain too narrow: "Edge grain: too narrow. A strip stands on edge, so the thinnest board
  needs ‹3/4" + a› of width‹, after the rough edge allowance›."
- Face grain too thin: "Face grain: too thin. The thinnest board needs ‹1/2" + a› of thickness."
- End grain too small: "End grain: too small. The smallest end-grain strip is ‹e₀ + Δp› × ‹e₀›."
- Board length (only when `M ≤ l` but `Lmax < 6"`, possible only after lowering `M`): "Edge and face
  grain: too short for a 6" board after the ‹endTrim› end trim."

`K` and `M` are separate settings on purpose. `M` is how short the shop mills a part and changes
the build math; `K` is how short a piece the owner bothers to keep. When `K < M`, a piece between
them is "No board can use it" with the Shop hint, which is the truth: designs mill longer parts.

The check is a pure function in `core.stock`, `checkPiece(piece, wood: WoodSpecies?, profile):
PieceCheck`, with the verdict, the per-kind results (usable with sizes, or the reason) and the
sizes it used. 2d's nesting uses the same per-kind fit rules for each part, so the check and the
plan can never disagree; the shared rules live in one place (`core.stock`) and the cut list's
orientation rule calls them. *(My call on placement; the builder may put the shared orientation
rule in `core.fabrication` if that reads better, as long as there is one copy.)*

## Worked examples

Shop defaults throughout unless an example says otherwise: `M` = 12", `endTrim` = 2", `a` = 1/16",
a 13" planer so `Δp` = 1/16", 4/4 surfaced 13/16", 8/4 surfaced 1-3/4" so `S` = 1-3/4"; rack
defaults `r` = 1/4", `K` = 12". Each is a core test with hand-checked numbers in `Examples.kt`;
the face-grain lines are tested once 2b exists.

### Example K: a surfaced walnut offcut

13/16" × 2-1/2" × 20", surfaced.

- `l` = 20" ≥ 12". `Lmax` = min(20" − 2", 36") = 18".
- Edge grain: `Tmax` = min(2-1/2" − 1/16", 3") = 2-7/16" ≥ 3/4". Strips up to 13/16" wide.
- Face grain: `Tmax` = 13/16" − 1/16" = 3/4" ≥ 1/2". Strips up to 2-1/2" wide.
- End grain: 2-1/2" ≥ 5/16" and 13/16" ≥ 1/4". Strips up to 13/16" × 2-1/2".
- Worth keeping. Board feet 13/16 × 2.5 × 20 / 144 = 0.282, shown 0.3 BF.

### Example L: a rough cherry board with a price

4/4 rough, 6-1/4" × 30", 9.50 / BF.

- `t` = 13/16" (4/4 surfaced), `w` = 6-1/4" − 1/4" = 6", `l` = 30". `Lmax` = 28".
- Edge grain: `Tmax` = min(6" − 1/16", 3") = 3". Strips up to 13/16" wide.
- Face grain: `Tmax` = 3/4". Strips up to 6" wide.
- End grain: strips up to 13/16" × 6".
- Worth keeping. Board feet from nominal: 1 × 6.25 × 30 / 144 = 1.302, shown 1.3 BF. Value
  1.30208 × 9.50 = 12.37.

### Example M: a short walnut end

13/16" × 3" × 10", surfaced.

- `l` = 10" < `M` = 12": every kind is too short. `l` < `K` = 12": **Not worth keeping**, "Too
  short: parts are milled at least 12" long."
- With `K` = 8": **No board can use it**, with the Shop hint, since length is the only reason.
- With `K` = 8" and `M` lowered to 10" in Shop: `Lmax` = 8" ≥ 6". Edge grain `Tmax` = min(3" −
  1/16", 3") = 2-15/16"; face grain `Tmax` = 3/4". Worth keeping.

### Example N: a thin maple rip, lying flat

1/4" × 3" × 24", surfaced.

- `Lmax` = 22".
- Edge grain: `Tmax` = min(3" − 1/16", 3") = 2-15/16". Strips up to 1/4" wide: an accent strip.
- Face grain: `Tmax` = 1/4" − 1/16" = 3/16" < 1/2": too thin, needs 9/16".
- End grain: 3" ≥ 5/16", 1/4" ≥ 1/4": strips up to 1/4" × 3".
- Worth keeping, for edge and end grain.

### Example O: a narrow walnut rip

13/16" thick, 1/2" wide, 24" long, surfaced (ripped from 4/4).

- Edge grain: `Tmax` = 1/2" − 1/16" = 7/16" < 3/4": too narrow, needs 13/16" of width.
- Face grain: `Tmax` = 3/4". Strips up to 1/2" wide, boards up to 22" long.
- End grain: 13/16" ≥ 5/16", 1/2" ≥ 1/4": usable.
- **Not worth keeping:** narrower than 3/4". Entering it as 1/2" thick and 13/16" wide would
  give the opposite edge- and face-grain answers, which is why the fields are never swapped.

### Example P: a stick

1/8" × 1/8" × 30", surfaced.

- Edge grain: `Tmax` = 1/8" − 1/16" = 1/16" < 3/4". Face grain: 1/16" < 1/2". End grain: 1/8" <
  5/16".
- `l` ≥ `K`: **No board can use it**, with three reasons and no Shop hint.

### Example Q: rough 8/4 with the edge allowance and the length cap

8/4 rough, 1" × 40".

- `t` = 1-3/4", `w` = 1" − 1/4" = 3/4", `l` = 40". `Lmax` = min(38", 36") = 36".
- Edge grain: `Tmax` = 3/4" − 1/16" = 11/16" < 3/4": too narrow after the rough edge allowance.
- Face grain: `Tmax` = min(1-3/4" − 1/16", 3") = 1-11/16". Strips up to 3/4" wide, boards up to
  36" long.
- End grain: usable, strips up to 1-3/4" × 3/4".
- Board feet from nominal: 2 × 1 × 40 / 144 = 0.556, shown 0.6 BF.

### Example S: a thick surfaced block, and the stock caps

3" × 4" × 24", surfaced.

- Edge grain: `Tmax` = min(4" − 1/16", 3") = 3". Strips up to min(3", 1-3/4") = 1-3/4" wide.
- Face grain: `Tmax` = min(3" − 1/16", 1-3/4" − 1/16", 3") = 1-11/16". Strips up to 4" wide.
- End grain: strips up to 3" × 4".
- Worth keeping. Board feet 3 × 4 × 24 / 144 = 2.0 BF.

### Example T: a small stick in a shop without a planer

5/16" × 1/4" × 20", surfaced. Shop with no planer and no drum sander, router sled (1/8").

- `Δp` = 1/8", so the smallest end-grain strip is 3/8" × 1/4": 5/16" < 3/8", too small.
- Edge grain: `Tmax` = 1/4" − 1/16" = 3/16" < 3/4". Face grain: 5/16" − 1/16" = 1/4" < 1/2".
- No board can use it. With the default planer, `Δp` = 1/16": 5/16" ≥ 5/16" and 1/4" ≥ 1/4", so
  end grain can use it. It is still not worth keeping, at 1/4" wide.

### Example U: ratings

- Red oak, 4/4 rough, 6-1/4" × 30" (sizes as example L). The catalog rates its edge grain CAUTION
  and its end grain NOT_SUITABLE. All three kinds are usable; edge and face grain are
  recommendable, so **Worth keeping**, with the edge- and face-grain lines ending "— use Red oak
  with care for edge grain" (and "face grain") and the end-grain line "— Red oak is not
  recommended for end grain".
- Eastern white pine, same sizes. Both ratings NOT_SUITABLE: usable but nothing recommendable, so
  **Not for cutting boards**, listed in Review.
- Eastern white pine, 13/16" × 3" × 10" surfaced (sizes as example M): not usable at all, so
  **Not worth keeping**; the rating is not mentioned, since no line is usable.

### Example R: labels

The rack has `WAL 1`, `WAL 2` (removed, used) and `WAL 3`, and `CHE 1`.

- Adding three identical walnut boards gives `WAL 4`, `WAL 5`, `WAL 6`: the highest walnut number
  ever is 3, removed `WAL 2` included.
- Removing `WAL 6` as a mistake and adding one walnut board gives `WAL 7`.
- Cutting `WAL 4` and keeping the marked piece and one leftover gives `WAL 4` (new size) and
  `WAL 4.1`. Cutting `WAL 4` again with two leftovers gives `WAL 4.2` and `WAL 4.3`. Cutting
  `WAL 4.1` gives `WAL 4.1.1`.
- Adding a cherry board gives `CHE 2`. Sorted: `CHE 1`, `CHE 2`, `WAL 1`, `WAL 2`, `WAL 3`,
  `WAL 4`, `WAL 4.1`, `WAL 4.1.1`, `WAL 4.2`, ...

## The rack file

`rack.json` in the data folder beside `shop-profile.json`, written atomically like the other files:

```json
{
  "schemaVersion": 1,
  "pieces": [
    {
      "id": "…",
      "label": { "code": "WAL", "numbers": [14, 1] },
      "woodId": "black-walnut",
      "thickness": { "type": "surfaced", "thickness": 20637500 },
      "width": 63500000,
      "length": 508000000,
      "location": "offcut bin 2",
      "pricePerBoardFoot": 1450,
      "note": "",
      "addedAtMillis": 1798000000000,
      "parentId": "…",
      "keptAnyway": false,
      "removed": null
    }
  ],
  "codes": { "custom-olive": "OLV" }
}
```

- It is a new `SettingsFile` kind in `FileWorkspaceStore`, and `WorkspaceStore` gains `loadRack`
  and `saveRack`. The fakes gain the same.
- **Every change to the file's fields bumps `schemaVersion`**, unlike the shop profile's additive
  fields. An older app that reads the rack and saves it would otherwise drop the new fields of
  every piece. *(My call: a shop setting falling back to its default is a small loss; a field lost
  from every piece in the rack is not.)*
- **A newer rack file is not set aside.** The Rack screen shows "Your rack was saved by a newer
  version of GrainCraft Studio. Update the app to see and change it." and offers nothing else; the
  file is never written. Setting it aside, as the settings files are, would start an empty rack
  whose labels restart at 1 and collide with boards already pencilled.
- **An unreadable rack file** (not JSON, or not a rack) is **left in place** and the Rack screen
  says so and stays empty and locked, across restarts, until the owner chooses **Start a new
  rack**. Only then is it renamed `rack.unreadable-<millis>.json`, as the other files are, and a
  new rack begins. The confirmation says that labels in the new rack start again and may repeat
  ones already on boards, and names the kept file so it can be repaired by hand. *(Builder-check
  call: renaming at load would make the next launch look like a new rack and restart labels with
  no warning.)*
- **A file that decodes but breaks the rules** (two pieces with one label, as a hand edit or a
  phase 6 merge could leave; a `parentId` that names no piece; a size outside the entry bounds;
  a custom wood with pieces but no code) **is readable.** It loads as it is; nothing is repaired
  silently. Duplicate labels show a mark on each row ("Another piece has this label; relabel
  one"), a missing parent shows as "cut from a piece no longer in the file", and new labels are
  still one more than the highest ever, so no new clash is made. Only a duplicate id is
  unreadable, since ids are identity. *(Builder-check call.)*
- **Custom woods and the rack.** The Woods screen refuses to delete a custom wood that a piece
  still in the rack uses ("N pieces in your rack are this wood"). A piece whose wood is missing
  (removed pieces of a deleted wood, or the custom woods file set aside) shows "Unknown wood
  (‹code›)" from the rack's own `codes`, and its check still works, since the check needs only
  sizes and the shop profile. *(Builder-check call: a copy of the wood in the rack, as designs
  keep, would be a second place to edit a custom wood.)*
- The rack's two settings, the rough edge allowance and the shortest piece worth keeping, are
  fields of `ShopProfile`, edited in the Shop screen's Allowances beside the other allowances.
  They have defaults, so the profile's schema version stays the same and an older build still
  reads the file.
- Phase 6 syncs `rack.json` with the other files. Its conflict rule, keep both copies, is safe for
  the rack because pieces have ids: phase 6 can merge two racks by id and renumber clashing
  labels.

## The app

### Rack screen

A rail destination, **Rack**, between Woods and Shop, with the `Destination` enum, icon and test
tag like the others.

```
 Lumber Rack                            [Review (1)] [Check a piece] [+ Add]
 [Search label, wood, location…]    [ ] Show removed
 ■ Black Cherry   1 piece              1.3 BF 12.37   ▸
 ■ Black Walnut      2 pieces          ⚠  0.5 BF         ▾
     WAL 4    13/16" × 2-1/2" × 20" · offcut bin 2       0.3 BF
     WAL 4.1  13/16" × 3" × 10" · offcut bin 2        ⚠  0.2 BF
 Totals   All 3 pieces 1.8 BF 12.37
```

- One row per wood, by name, with its pieces in the rack, board feet and value, and a mark when
  Review lists any of its pieces. A wood row opens in place to show its pieces, sorted by label;
  several can be open. The search matches label, wood name, location and note, and leaves only
  the woods with matching pieces, all open. Removed pieces are hidden unless **Show removed** is on; then they show
  greyed with the reason and date.
- A row whose verdict is not "Worth keeping" shows a small mark with the verdict as its tooltip
  (and, unless `keptAnyway`, counts in Review). Selecting a row opens the piece: its fields, the
  check's verdict and lines, its parent and children, and **Edit**, **Cut**, **Remove**.
- An empty rack says what the rack is for; the top bar's **Add** and **Check a piece** are there
  as always.

### Add and edit

A dialog: wood (the same picker as designs, catalog and custom woods), **Rough / Surfaced**, then
thickness (a grade menu when rough, a length field when surfaced), width, length, how many (add
only, 1 to 50), location, price per BF, note. The fields use the app's `LengthField`, so sizes are
typed as in designs. Under the size fields: "Thickness is between the wide faces, width between
the edges." Add and Edit show the check's verdict under the fields only when the piece is not
worth keeping, so a good piece's form stays short; what it is good for is Check a piece's to say.
**Add** shows the labels it will
hand out ("Adds WAL 15 to WAL 18"); **Add another** adds and keeps the dialog open with the same
values, for a stack of similar boards. Edit changes everything except the wood and the label. A
new custom wood's first piece shows its proposed code, editable, before Add.

### Check a piece

The add dialog's size fields and live verdict without the rest, opened from **Check a piece**. It
adds nothing; **Add to rack…** opens Add with the sizes filled in. This is the "I'm holding a
piece of walnut this big" question.

### Review

A dialog listing every piece in the rack whose verdict is anything but Worth keeping, and that
is not `keptAnyway`, with each piece's verdict and reasons. Each row has **Remove** (as
discarded) and **Keep anyway**. The rack screen's Review button shows the count and is disabled
at zero. Keep anyway is undone from the piece's details.

### Remove

**Remove** asks the reason (Used, Discarded, Entered by mistake) and an optional note, and says
the label stays retired. Removed pieces can be **Restored** from their details while shown.

## Testing

- Core: examples K to U as hand-checked worked examples; each reason text; `K` and `M` interplay;
  board feet and value rounding; label numbering with removed pieces, children and sorting; the
  code table pinned and free of duplicates; a custom code clash refused; cutting (marked piece
  kept or used up, children labelled, a leftover larger than its parent refused); rack JSON round
  trip.
- App data: rack file version 1 round trip; a newer file left untouched and the screen locked; an
  unreadable file renamed and the new rack started only on confirmation; a mistaken piece's label
  never reused across a save and reload.
- App UI: the Rack screen's wood rows, search and totals; add with a count and Add another;
  the live verdict; Check a piece and Add to rack; Cut; Remove and Restore; Review's Remove and
  Keep anyway; screenshot goldens of the Rack screen with pieces, light and dark.
- Every new test is mutation-checked, as AGENTS.md requires.

## Left to the builder

- The icon for Rack, column widths, and the exact wording of hints not fixed above.
- The random id's form (a UUID string is fine).
- Names of internal types and functions not fixed above.

## Later phases, outlined

These are outlines so 2c doesn't paint them into a corner. Both are now designed in
[phase-2d-boards-from-lumber-design.md](phase-2d-boards-from-lumber-design.md), which wins where they
differ.

**2d. Stock in designs.**

- `DesignCompiler.compile` takes the rack (optional). Each cut-list row is split between rack
  pieces and stock to buy: parts are nested onto rack pieces of their wood first, rip then
  crosscut, with kerf between parts, using the check's per-kind fit rules for each part's
  orientation. The Lumber tab and the shop packet show "From WAL 14: …" and buy only the rest;
  bought lumber keeps its milling waste, rack pieces do not.
- A cutting diagram per rack piece used: where each part comes from.
- The shopping-trip list: for each wood still to buy, the minimum board sizes to look for (width
  and length of the widest and longest parts, from which grade), beside the board feet.
- Library cards and the Designs list mark designs the rack can supply entirely, and say what the
  others are missing.
- Wood suggestions weight woods with enough board feet in the rack.
- Open questions for 2d: whether two open designs can plan from the same piece (reservations),
  which piece a part prefers (smallest that fits, to keep long boards whole), and rack pieces
  shorter than `M` once a design needs very short parts.

**2e. Built.**

- "Mark as built" on a design removes its rack pieces as Used (with the design's id in the note)
  and adds the leftovers the nesting predicts as children of each piece, using 2c's Cut rules;
  the owner confirms or edits their sizes first, because real offcuts differ from planned ones.

## Done for phase 2c

The Rack screen lists, adds, edits, cuts, removes and restores pieces with labels that are never
reused; Check a piece and Review give the keep-or-toss verdict with its reasons; examples K to U
pass; `rack.json` follows the rules above; CI is green.
