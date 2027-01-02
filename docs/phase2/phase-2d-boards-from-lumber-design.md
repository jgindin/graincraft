# Phase 2d and 2e design: boards from your lumber

Phase 2c lists every piece of lumber in the shop, but designs ignore it. This design joins the two:
the app plans a board from the pieces the owner has, says what is left to buy, and follows the board
from idea to finished while keeping the lumber list right. It covers phases 2d and 2e of the
[roadmap](../roadmap.md) together, because both rest on the same plan. It builds on the
[lumber rack design](phase-2c-lumber-rack-design.md).

"Piece" means a piece of lumber in the owner's list. "Strip" means one milled part of a board, one
of the cut list's quantity.

## Intent

The owner wants to use the lumber they have before buying more, and to know which boards they can
build now. Two questions lead here, from opposite ends:

- **From a design:** which of my pieces do I cut for this board, how, and what do I still buy?
- **From the lumber:** which of my designs can I build with what I have, and what are the others
  short of?

Both are the same work, matching strips to pieces, so they are designed together and built in steps.

## Goals

- For any design, which strips come from which piece, how to cut each piece, what is left of it, and
  what still has to be bought.
- A shopping list that also says how big the boards must be, not only board feet.
- **In progress:** starting a board claims its pieces, and every other design plans around them.
- **Recording the cuts** as they happen, so leftovers are back in the list the same day.
- **Built:** the board is finished and its claims are over.
- The library shows which designs can be built now and what the others are short of.
- Wood suggestions can favour woods the owner has.
- Starting a board and recording cuts work in the Android app too.

## Non-goals

- Changing a board to suit the lumber: other strip widths, or a long panel glued up as two shorter
  ones. That is phase 2f, below.
- Several strips out of one piece's thickness, such as two 3/4" strips from an 8/4 board turned on
  edge. A strip takes the full thickness of where it is cut.
- The best possible layout. See "What the plan promises".
- Gluing offcuts together to make one strip.
- Several copies of one design in progress at once.
- Defects inside a piece. A piece's length is already its sound length.

## Anti-goals

- A plan that can't be cut: a strip that does not fit once kerf and the rough edge are counted.
- A plan and a keep-or-toss check that disagree about how a strip may lie in a piece.
- One piece promised to two boards in progress.
- An ordinary design tying up lumber.
- The lumber list changing without the owner confirming it.
- The build guide saying "8/4 stock" for a strip the plan cuts from a 4/4 piece.

## Approaches

How strips are matched to pieces:

1. **Follow today's cut list,** which decides the stock thickness first, and look for pieces of that
   thickness. The smallest change, but it sends the owner shopping when a thicker offcut would do.
2. **Offer each strip to every piece of its wood (chosen).** Strips keep their exact sizes; any piece
   that can yield one counts, whatever its thickness. The cut list's stock rule applies only to what
   is left to buy.
3. **Change the board to suit the lumber.** Uses the most scrap, but every pattern needs its own way
   to adjust, and it changes a board already designed.

The owner chose 2, with a choice between 2 and 3 to follow as phase 2f.

How lumber is held:

1. **Every design holds its pieces.** Rejected: old ideas tie up lumber.
2. **Nothing is ever held.** Rejected: two started boards could count on one piece.
3. **Only a board in progress holds pieces (chosen, the owner's idea).**

Where a board in progress is kept: **with the lumber, in the rack file (chosen)**, not in the design.
The Android app never writes a design but does change the lumber list, so this lets the owner start a
board and record cuts in the shop. It also puts a claim and the piece it is on in one file, saved in
one write.

## A board's life

| The board is | Its lumber | How it gets there |
|---|---|---|
| A design | Holds nothing. Its plan is worked out fresh from unclaimed pieces and never saved. | |
| In progress | Claims each piece in its plan, whole, until that piece's cuts are recorded. | **Start board** |
| Built | Holds nothing. The record stays, with its date. | **Mark as built** |

- **Starting** shows the plan first. The owner can untick any piece, and the plan is worked out again
  without it. That is how a good board is saved for something else, or `WAL 9` is used in place of
  `WAL 14`.
- **A board can start before all its wood is there.** It claims what it can, and the rest stays on
  its shopping list. When a bought board is added to the lumber list, the board in progress offers
  to claim it for the strips it is still short of.
- **A claim covers the whole piece.** Until it is cut, its leftover is not a piece anyone can measure.
- **Stopping** a board returns it to a design. Pieces not yet cut are released. Pieces already cut
  stay cut, because they are.
- **Marking as built** with pieces still claimed asks about each one: record its cuts, or release it.
  Strips from boards that were bought and never added to the list need nothing.
- A built design can be started again, for a second board. *(My call: one at a time.)*

## Matching strips to pieces

The matching is one pure function in `core.stock`. It takes a compiled design's strips, the pieces it
may use and the shop profile, and returns the plan as data: strips placed in pieces, the leftovers,
and the strips not placed. The same inputs always give the same plan.

### Which pieces count

A piece is offered when it is in the rack, is not claimed by another board, and is the strip's wood.
Its usable size is phase 2c's: a rough piece has the shop's surfaced thickness for its grade and
loses the rough edge allowance off its width.

The keep-or-toss verdict does not filter pieces. A piece too short to be worth keeping is still used
if a strip fits.

### How a strip may lie

As the cut list says (`partOrientation`, already shared with the keep-or-toss check):

- **Edge grain:** the strip's width comes from the piece's thickness, and its height from the rip.
- **Face grain:** the strip's height comes from the piece's thickness, and its width from the rip.
- **End grain:** either way, a bevelled blank (tumbling cubes) included. Its bevels are cut on the
  finished blank, so how it lay in the board doesn't matter; `stockOnEdge` says how the blank stands
  at the saw.

A strip needs a thickness `n` and a rip `r`. It fits a piece of usable size `t × w × l` when
`n ≤ t`, `r ≤ w` and its length `≤ l`. The cap at the shop's thickest stock is for lumber still to
buy; a thicker piece in the rack may be used at its real thickness. A strip the cut list glues from
two boards is still two strips.

### How a piece is cut

The way rough lumber is broken down in a shop: **crosscut the piece into sections, plane each
section, then rip its strips.** *(My call.)* It keeps the rest of the piece whole.

- A section is as long as its first strip. Shorter strips may share it.
- Sections in a piece: `Σ section lengths + kerf × (sections − 1) ≤ l`.
- Strips across a section: `Σ rips + kerf × (strips − 1) ≤ w`.
- A section is planed to the thickest strip in it. A thinner strip in it is planed again after
  ripping.
- **Sections are cut from one end, either one.** The app never says where on a board to pencil its
  label, and it may be in the middle, so no step depends on it. The part left over keeps the label,
  and the last step has the owner check that it is still there. One under 1" has no room for a
  label, so nothing is checked or named there. *(The owner's correction.)*

### Which piece a strip takes

Strips are placed one at a time: longest first, then largest cross-section, then in cut-list order.
Each goes where it wastes least, with these tie-breaks in order:

1. The least waste, seen from the end of the board: `t × (r + kerf)`, less the strip's own
   cross-section. Length doesn't count here; the next two rules look after it. This prefers the thinnest
   piece that will do, and the way round that rips least off the width.
2. A section already started, over a new one; of those, the one closest in length.
3. The shortest piece, then the narrowest, so long and wide boards stay whole.
4. The lowest label, then the piece's id.

### What the plan promises

A strip the plan places does fit. A strip it does not place **might** still fit with a cleverer
layout, so the app says "Not planned from your lumber", never "impossible". Unticking a piece is the
way to try another layout.

### Leftovers

For each piece the plan gives:

- **The end:** `l − Σ section lengths − kerf × sections` long, at the piece's own thickness and full
  width. A rough piece stays rough.
- **An edge offcut per section:** `w − Σ rips − kerf × strips` wide, as long as the section, surfaced
  at the thickness the section was planed to.

A leftover with nothing left in a dimension, or below the smallest size a piece may have, is dropped.

### What is left to buy

Strips not placed go through today's cut list and board-feet rules unchanged, milling waste included.
Each wood and thickness also gets a **smallest board**: as wide as the widest rip plus the rough edge
allowance, and as long as the longest strip. Every strip in the line can be cut from a board that
size. A part wider than any board to be found, such as a brick board's mortar panel, keeps the
guide's advice to glue one up.

With no pieces in the rack the shopping list has the same board feet as today.

## Worked examples

Shop defaults: kerf 1/8", rough edge allowance 1/4", end trim 2", 8/4 surfaced 1-3/4". Each is a core
test. They continue phase 2c's letters.

The board in V, W and Y is example A, the end-grain walnut and maple checkerboard, 18" × 12" ×
1-1/2". Its walnut is one strip 1-5/8" × 1-9/16" × 23" and three strips 1-1/2" × 1-9/16" × 23".

### Example V: one long board

`WAL 14`, 8/4 rough, 6-1/4" × 50". Usable: 1-3/4" × 6" × 50".

- The large strip goes first. Taken 1-5/8" thick it rips 1-9/16", which wastes less than the other
  way round. It starts section 1, 23" long.
- Two of the others join it, 1-9/16" thick and ripped 1-1/2": 1-9/16 + 1-1/2 + 1-1/2 + 2 × 1/8 =
  4-13/16". A third would need 6-7/16", more than 6".
- The last starts section 2: 23 + 1/8 + 23 = 46-1/8" ≤ 50".
- Section 1 is planed to 1-5/8", section 2 to 1-9/16".
- Leftovers: the end, 50 − 46 − 2 × 1/8 = 3-3/4" long. An edge offcut 1-5/8" × 1-1/16" × 23" from
  section 1, and one 1-9/16" × 4-3/8" × 23" from section 2.
- Nothing walnut to buy.

### Example W: an offcut saves the long board

As V, with `WAL 9` too: surfaced, 1-3/4" × 1-3/4" × 24".

- Both pieces are 1-3/4" thick, so waste ties, and the large strip takes the shorter one, `WAL 9`.
- The other three share one section of `WAL 14`: 3 × 1-1/2 + 2 × 1/8 = 4-3/4" ≤ 6".
- Leftovers of `WAL 14`: the end, 50 − 23 − 1/8 = 26-7/8" long, still 8/4 rough and 6-1/4" wide, and
  an edge offcut 1-9/16" × 1-1/8" × 23".
- `WAL 9` leaves an end 7/8" long and an edge 1/16" wide.

### Example X: a thicker piece than the cut list asks for

Two edge-grain maple strips 3/4" × 1-5/16" × 18". The cut list says 4/4. The owner has only `MAP 3`,
8/4 rough, 4" × 20": usable 1-3/4" × 3-3/4" × 20".

- Edge grain, so 3/4" comes from the thickness and 1-5/16" from the rip: 2 × 1-5/16 + 1/8 = 2-3/4"
  ≤ 3-3/4". Both come from one 18" section, planed to 3/4".
- The guide says "plane `MAP 3` to 3/4"", not "plane 4/4 stock".

### Example Y: too short, and a shopping list

The only walnut is `WAL 20`, surfaced, 1-3/4" × 6" × 22", and there is no maple.

- Every strip is 23" long, so nothing is planned from `WAL 20`, though it is worth keeping.
- To buy, for each wood: 8/4, 2 × (1-9/16 + 1/8) × 23 / 144 + 3 × 2 × (1-1/2 + 1/8) × 23 / 144 =
  2.096 BF, × 1.3 = 2.725, shown 2.7 BF. Smallest board: 1-9/16 + 1/4 = 1-13/16" wide, 23" long,
  shown rounded up to the next 1/4" (5 mm in metric): 2" wide.

### Example Z: a claim

The rack of W, and two copies of example A's design, First and Second.

- Neither is started: both plan on `WAL 9` and `WAL 14`, and each says the other wants them.
- First is started and claims both. Second now has no walnut and says `WAL 9` and `WAL 14` are in use
  for First.
- First's cuts in `WAL 14` are recorded, its leftovers as predicted. Second is now offered the
  26-7/8" end, still `WAL 14`, usable 6" wide. All four of its strips need 6-7/16", so three fit
  across one section and one is left to buy.

## Recording cuts

Each claimed piece of a board in progress has **Record cuts**. It opens phase 2c's Cut dialog, filled
in from the plan:

- The end left over is the first row, the piece that keeps the pencil mark. With no end left, or one
  below the smallest size, the piece is marked used up.
- Each edge offcut is a further row. It becomes `WAL 14.1` and so on. A leftover the keep-or-toss
  check would not keep is listed but not ticked.
- Every size can be corrected, because real offcuts differ from planned ones.
- The strips the piece gave are listed, all ticked. Unticking a spoiled strip puts it back among the
  strips still needed.

Saving changes the pieces by 2c's Cut rules, releases the claim and marks the strips cut, in one
write. Pieces are recorded one at a time, since they may be cut on different days.

## When something changes after the start

A board in progress keeps the strip list it started with.

- **The design or the shop settings change** so that the strips differ: the board says its lumber
  plan is for the earlier version. **Plan again** keeps strips already cut that still match in wood
  and size, releases the pieces not yet cut, and plans the rest. Until then the claims stay.
- **A claimed piece is edited** so that its strips no longer fit, **or removed:** removing asks first.
  Those strips go back to being needed, and the board says so.
- **A claimed piece is cut** from the Lumber screen: that opens Record cuts.
- **The design is deleted:** the app says the board is in progress and that its pieces will be
  released.
- **The design vanished** some other way: the claim still names it, from the name kept in the record,
  and the piece's details offer Release.

## The file

`rack.json` gains a list `builds`, and its schema goes from 2 to 3. As 2c decided, an older app
refuses the newer file and asks for an update instead of dropping what it doesn't know. An older file
loads with no builds.

| Field | Notes |
|---|---|
| `id` | Random, never changes. |
| `designId`, `designName` | The name is for when the design is gone. |
| `startedAtMillis`, `builtAtMillis` | Built is null while in progress. |
| `strips` | The strip list as started: an id, the wood, sizes and how each may lie. |
| `pieces` | By piece id: its sections and their strips, when it was claimed, when its cuts were recorded, and why the claim was lost if it was. |

A strip is cut when a piece with recorded cuts holds it, so two devices can record different pieces
and both count. A claim is a build in progress with an uncut, unlost piece in `pieces`; there is no
second record of it on the piece. A piece gains two fields: when it was last cut, and whether its
leftovers need checking. A file where two builds claim one piece still loads, and is settled as below.

**Syncing.** Builds are combined by id and then field by field, as pieces are.

- **Two devices claim one piece while apart:** the board started first keeps it, then the lower id.
  The other's strips go back to being needed, and it says why.
- **Two devices start one design:** both records are kept only if both have recorded cuts; otherwise
  the one with cuts, or else the earlier, stays. Two kept records are two boards in progress, each
  with its own strips. *(My call.)*
- **Two devices record cuts in one piece:** no leftover is dropped, and the piece says it was cut on
  two devices and its leftovers need checking. *(My call.)*

The result does not depend on which device combines.

If the rack file is locked (newer or unreadable), nothing is planned, and designs show today's
shopping list.

## The app

Material 3 components and Material Symbols only. The words below are proposals for the owner.

### Lumber tab

```
 From your lumber                                     [Start board]
 ■ WAL 9    1 strip    bin 2                                    ▸
 ■ WAL 14   3 strips   top rack                                 ▾
   (cutting diagram)
   1. Crosscut 23" from one end.
   2. Joint one edge, and plane to 1-9/16".
   3. Rip 3 strips 1-1/2" wide: E, F and G.
   4. Check that WAL 14 is still on the 26-7/8" piece left over. Pencil it on
      again if your mark was on a part you cut off.
   Leaves 8/4 × 6-1/4" × 26-7/8", and 1-9/16" × 1-1/8" × 23"
   Cherry checkerboard also plans on this piece.

 Shopping list
 ■ Hard Maple, 8/4                                         2.7 BF
   Boards at least 2" wide and 23" long
 Cut list …
```

- Without any matching piece the first part is not shown.
- A piece another board has claimed, that this plan would have used, is named: "WAL 14 is in use for
  Walnut end grain."
- In progress, Start board becomes a menu with **Mark as built**, **Plan again** and **Stop**, and
  each piece shows **Record cuts** or that it is cut.
- The same tab is on the Android board screen, with the same actions.

### Start board

A dialog listing every piece that could give a strip, ticked, with what it gives or "Not needed".
Unticking one plans again at once. Below: what is still to buy. **Start** claims the pieces.

### Cutting diagram

One per piece used, drawn by the build guide's diagram code: the piece's wide face, its sections and
lettered strips, and the leftovers shaded. Strips are A to Z, then AA, AB and so on, across the
whole board: letters, because the glue-up tables number the strips by their place in the panel. I
and O are skipped because they read as 1 and 0, and M because it is the brick pattern's mortar
panel. Sections are numbered from the end they are cut from, at the left, when there are several.
The end left over, at the right, carries the piece's name and its own length, and the board's width
is measured beside it, where the board is still that wide. The jointed edge, and anything else too
small to keep, is outlined but not filled, so that every section is as wide as the board.

The steps go one operation at a time over all the sections, as a shop works: crosscut, joint,
plane, rip, then plane again and cut to length. Each strip is named where it is ripped, so no step
names one the reader hasn't met.

Across the board everything is in proportion, and stretched, at most four times, when the narrowest
strip is too narrow to hold its letters. Along it, a long board's longest stretches are shortened
with a break mark in each, so that the whole of it, with its measured width beside it, shows on a
360 dp phone without scrolling. *(The owner's choice, over a drawing to scale that scrolls.)* A
longer stretch is always drawn longer, and no section under 3". Beside longer sections that are
shortened, an end under 6" is drawn only as long as its texts need, and never longer than the order
of the lengths allows, with no break mark, so that it looks like the short one. Without room for
`5-1/2" left` under it, the end says only `5-1/2"`, and a number wider than the end starts where the
end does. The measurements give the true sizes. On strips thinner than about 1/4", letters may still
be outside, with a line to the strip. On such a phone four
sections with more than about 3" left over may still scroll a little, as may five sections, or three
in millimetres.

### Build guide and shop packet

The milling stage follows the plan. Each row names its strips and the piece they come from, and
points to that piece's steps under "From your lumber", the one place that says how to cut it, or
says what stock to buy. Rows are split where one size comes from both. The cut list's "Mill from"
names the pieces too, then the stock for the rest. The packet gains "From your lumber", with each
piece's diagram and steps, and the smaller shopping list, with the smallest board that will do for
each wood. With nothing left to buy it has no shopping list. When the board isn't started, the
packet says its pieces are not held for it.

### Designs library

- A card shows **In progress**, or **Built** with the date.
- Otherwise it shows "You have the lumber", or what is short: "Short 2.7 BF Hard Maple".
- A filter, **Can build now**, shows designs whose whole plan comes from unclaimed pieces.
- Plans are worked out off the main thread after the thumbnails, so cards appear as fast as today, and
  again when a design, the lumber or the shop changes.

### Lumber screen

A claimed piece's row says "In use for Walnut end grain", and its details link to the board.

### Suggest woods

A switch, **Only woods I have**, beside Include Caution woods. It limits suggestions to pinned woods
and woods with an unclaimed piece, and marks those the owner has all the lumber for.

## Testing

- **Core:** V to Z; each way a strip may lie; strips of two lengths sharing a
  section; a fit that is exact and one short by the smallest unit; kerf counted between and never
  after an exact fit; ties in label order; an empty rack giving today's lumber to the last digit.
- **Core, for every pattern:** no plan overlaps strips or leaves its piece, every strip is placed or
  bought exactly once, and strips plus leftovers never exceed the piece.
- **Core, agreement:** a piece the keep-or-toss check says no board can use never gets an edge- or
  face-grain strip, or an end-grain strip at least 1/4" both ways. (A thinner end-grain pinstripe can
  come from a stick the check calls useless, on purpose: 2c doesn't keep sticks for pinstripes.)
- **Core, builds:** start, record, spoil a strip, plan again, stop, build; combining in both orders.
- **App:** two designs and one piece; the locked rack; Android start and record; goldens of the Lumber
  tab, the diagram, the library and the dialog, in light and dark.
- **Speed:** 200 designs against 500 pieces, measured in the first step before the library uses it.

## Build order

Each step is one or more pull requests, and each leaves the app usable.

1. The matching, in core.
2. The Lumber tab, shopping list and cutting diagrams.
3. The build guide and shop packet.
4. The library and wood suggestions.
5. Boards in progress: the file, syncing, Start, Plan again and Stop.
6. Recording cuts and Mark as built.

The fixes to trim on shifted rows and to rounded strip widths (jgindin/graincraft#162 and
jgindin/graincraft#163), which the plan and the guide rest on, are merged. The tasks are in the
[implementation plan](phase-2d-implementation.md).

## Phase 2f, outlined

**Suit the board to the lumber.** The owner chooses, for a board that is short of lumber, between
keeping it as designed (this phase) and letting the app adjust it so more offcuts work. First, a long
end-grain panel made as two or more shorter ones, which leaves the finished size alone and uses short
pieces. Then small changes to strip widths. It always shows what changes and asks; nothing about a
design changes on its own. It feeds this phase's matching a different strip list, so the matching
does not change. It gets its own design.

## Left to the builder

- Names of types, functions and test tags.
- Icons, spacing, and how a long plan collapses.
- How plans are cached.
