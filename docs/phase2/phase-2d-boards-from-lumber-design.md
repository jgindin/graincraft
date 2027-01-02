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
- A promise that the layout is the best possible. See "What the plan promises".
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
  to claim it for the strips it is still short of. Those strips are then not on the shopping list,
  as nobody should buy what is in the shop already. They are back on it once the piece is claimed by
  another board, cut or removed.
- **A claim covers the whole piece.** Until it is cut, its leftover is not a piece anyone can measure.
- **Stopping** a board returns it to a design. Pieces not yet cut are released. Pieces already cut
  stay cut, because they are. Starting it again plans every strip afresh, so when it has cuts, Stop
  says that strips already cut won't be counted.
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

The app looks for the best layout of all a wood's strips on all its pieces. *(The owner asked for
this after `WAL 8`, below.)* Two layouts are compared by these rules, and the first that tells them
apart decides. Wood comes before work.

1. **More strips placed.**
2. **Less wood used up:** what was in the pieces that are cut into, less the leftovers worth keeping
   by phase 2c's keep-or-toss check.
3. **Fewer pieces cut into.** Then shorter ones, then narrower ones, so long and wide boards stay
   whole when that wastes no more wood.
4. **Fewer crosscuts**, one for each section.
5. **Fewer strips planed again** after ripping. Then fewer thicknesses to set the planer to, counted
   for each piece; a surfaced piece already as thick as a strip needs no planing for it.
6. **The larger single leftover**, of those worth keeping.
7. Of layouts equal in all of that, the one found first. The search starts and goes on in a fixed
   order, with pieces by label, so equal boards are used lowest label first.

**How wood is measured.** In whole cubic nanometres, as it is in the rack: rough lumber at its
nominal thickness, or what the shop surfaces it to if that is more, and its full width. So the
strips, every kerf, the jointed edge, the ends of strips shorter than their section and the
leftovers not worth keeping are all used up. What is planed off an edge offcut is used up too: a
wide 6/4 board isn't planed to 1/2" for one strip when a short 4/4 board gives it. *(My call:)* each
offcut of a piece counts as if it were as thick as the piece's thickest section. By its own
thickness, a layout that puts a 1/2" strip beside 9/16" ones and planes it again would win, because
it leaves another offcut 1/16" thicker.

**Slivers aren't saved wood.** A piece narrower than 3/4" isn't worth keeping, so a leftover that
narrow counts as used up: nobody planes two strips again to save a 1/8" sliver. *(The owner's
choice.)* The keep-or-toss check says the same of a piece in the rack, by the same number, but the
plan still cuts a strip from one. The "Leaves" line lists slivers too, last, as scrap.

**How it is found.** Strips are first placed one at a time: longest first, then largest
cross-section, each where it wastes least. That quick layout is the one to beat. Then the strips of
every two pieces are laid out afresh, with those placed nowhere, until no two can do better.

Last comes a search for the best there is. Which of several equal strips goes where makes no
difference, so it only counts how many of each size a piece gives. It works out the best way to cut
each such set from each piece, then from the first two pieces together, the first three, and so on.
With many sizes of strip there are too many sets, and the layouts are tried one by one as far as the
count of steps allows.

That quick search settles nearly every board, in a few milliseconds. A wood whose layout isn't known to
be the best by then is searched for some seconds more: the strips of every one to four cut pieces are
laid out afresh, by the same counting, on those pieces and all that aren't cut. However many sizes of
strip a wood has, only a few are laid out at a time, and several pieces can still change for others
at once.

The search is bounded by a count of steps, never by time, so the same lumber gives the same plan on
every device and however often it is asked. The woods of a board share the steps, so for a board with
very many strips, a change to one wood's strips can change another wood's plan.

### What the plan promises

A strip the plan places does fit, and the plan is never worse, by the rules above, than placing the
strips one at a time. For most boards it is the best there is: of 284 plans of real designs, every
pattern at every suggested size, custom sizes and changed patterns from four racks each, 279 are
proven to be. The rest are as good as any plan known, which five times the steps don't improve. The
tests keep what each scores.

What decides it is how many strips of each size a wood has and how many pieces of it there are.
Measured with made-up racks, six of each kind, against the best plan known:

| Strips of one wood | Pieces | Quick search: more wood, on average and at most | Longer search | Proven best |
|---|---|---|---|---|
| 16, of six sizes | 5 | none | none | all |
| 12, all different | 60 | none | none | all |
| 14, all different and narrow | 40 to 80 | 0.3%, 0.8% | none | all |
| 16, all different | 60 | 1.2%, 2.9% | none | none |
| 16, of four sizes, narrow | 500 | 4.2%, 13.2% | none | all |
| 16, of six sizes | 500 | 3.2%, 5.5% | none | all |
| 36, of three sizes | 500 | 0.7%, 4.3% | none | 5 of 6 |
| 9, all different and narrow | 500 | 4.0%, 11.4% | none | all |
| 12, all different and narrow | 500 | 5.9%, 12.4% | 0.2%, 0.5% | none |
| 12, all different | 500 | 4.0%, 7.6% | none | all |
| 16, all different | 500 | 6.7%, 11.2% | none | none |
| 40, of 12 sizes | 200 | 9.9%, 16.5% | none | none |
| 14 to 30, of several lengths and ways to lie | 60 to 500 | 8.2%, 32.7% | under 0.1% | none |

"None" where nothing is proven means no better plan than these is known, not that there is none. On a
desktop the quick search takes up to about half a second. The longer one mostly takes 1 to 3 seconds;
the slowest of these took 3.7, and the slowest of 60 more woods, most with few pieces for many
strips, 5.6. A phone takes longer.
Ten times the steps in the quick search itself take up to 2 seconds and still leave up to 4.6% more.

The app can't tell the owner which plan is the best without explaining the search, so **nothing on
screen says "best" or "optimal"**. A strip that isn't placed **might** still fit in a layout that
wasn't tried, so the app says "Not planned from your lumber", never "impossible". Unticking a piece
is the way to try another layout.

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

- The large strip is taken 1-5/8" thick, which rips 1-9/16", and the others 1-9/16" thick, which
  rips 1-1/2". The other way round each takes more off the width.
- All four side by side need 1-9/16 + 3 × 1-1/2 + 3 × 1/8 = 6-7/16", more than 6". So there are two
  sections: 23 + 1/8 + 23 = 46-1/8" ≤ 50".
- However the four are shared out, the two edge offcuts are 2 × 6 − 6-1/16 − 4 × 1/8 = 5-7/16" wide
  together, and the end is too short to keep. So rules 1 to 4 don't decide.
- Rule 5 does. Beside the large strip a small one is planed again, so the large one has section 1 to
  itself, planed to 1-5/8", and the three small ones share section 2, planed to 1-9/16": 3 × 1-1/2 +
  2 × 1/8 = 4-3/4".
- Leftovers: the end, 50 − 46 − 2 × 1/8 = 3-3/4" long. An edge offcut 1-5/8" × 4-5/16" × 23" from
  section 1, and one 1-9/16" × 1-1/8" × 23" from section 2.
- Nothing walnut to buy.

### Example W: an offcut saves the long board

As V, with `WAL 9` too: surfaced, 1-3/4" × 1-3/4" × 24".

- `WAL 9` has room for one strip, and then the other three share one section of `WAL 14`. That keeps
  an end of 50 − 23 − 1/8 = 26-7/8", so less wood is used up than in V, which wastes 3-3/4" of it.
- Rule 2 also says which strip `WAL 9` gives. Its own edge is a sliver either way and not saved:
  1/16" beside the large strip, 1/8" beside a small one. So the edge of `WAL 14` decides, in square
  inches of its end: 1-1/8 × 1-9/16 = 1.76 beside the three small strips, and 1-1/16 × 1-5/8 = 1.73
  beside the large one and two small ones. `WAL 9` gives the large strip.
- The other three share one section of `WAL 14`: 3 × 1-1/2 + 2 × 1/8 = 4-3/4" ≤ 6". No strip is
  planed again.
- Leftovers of `WAL 14`: the end, 50 − 23 − 1/8 = 26-7/8" long, still 8/4 rough and 6-1/4" wide, and
  an edge offcut 1-9/16" × 1-1/8" × 23".
- `WAL 9` leaves an end 7/8" long and an edge 1/16" wide.

### Example X: a thicker piece than the cut list asks for

Two edge-grain maple strips 3/4" × 1-5/16" × 18". The cut list says 4/4. The owner has only `MAP 3`,
8/4 rough, 4" × 20": usable 1-3/4" × 3-3/4" × 20".

- Edge grain, so 3/4" comes from the thickness and 1-5/16" from the rip: 2 × 1-5/16 + 1/8 = 2-3/4"
  ≤ 3-3/4". Both come from one 18" section, planed to 3/4".
- The guide says "plane `MAP 3` to 3/4"", not "plane 4/4 stock".

### Example WAL 8: a strip among its own

The owner's board: `WAL 8`, 4/4 rough, 5-1/2" × 95-1/2", usable 13/16" × 5-1/4" × 95-1/2". Ten
edge-grain strips 1-9/16" high and 23" long: eight 9/16" wide and two 1/2" wide, A and B.

- Three go across a section: 3 × 1-9/16 + 2 × 1/8 = 4-15/16" ≤ 5-1/4". Four would need 6-5/8". So
  there are at least four sections: 4 × 23 + 3 × 1/8 = 92-3/8", and a fifth doesn't fit.
- Placed one at a time, the 9/16" strips fill two sections, and A joins the last two of them. B is
  alone in the fourth, planed to 1/2". A is planed again.
- With A beside B instead, no strip is planed again, and the crosscuts are the same four.
- Rule 2 decides for that. A full section leaves 5-1/4 − 4-11/16 − 3/8 = 3/16", a sliver that isn't
  saved. So the first layout saves one edge, 5-1/4 − 1-9/16 − 1/8 = 3-9/16" wide, and the second two
  of 5-1/4 − 3-1/8 − 1/4 = 1-7/8", 3-3/4" together.
- A and B could also be in sections 3 and 4 with a 9/16" strip each. That saves the same wood, but
  both are planed again, so rule 5 puts them together.
- Sections 1 and 2 have three 9/16" strips each, section 3 two, and section 4 A and B.
- Leftovers: the end, 95-1/2 − 92 − 4 × 1/8 = 3" long. Edges 9/16" × 3/16" × 23" from sections 1 and
  2, 9/16" × 1-7/8" × 23" from section 3 and 1/2" × 1-7/8" × 23" from section 4.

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
- Each edge offcut is a further row. It becomes `WAL 14.1` and so on. It is ticked when the
  cutting steps give it a label, and a narrower one is listed but not ticked. Each ticked one shows
  the label it will get, which moves up when one before it is unticked.
- Every size can be corrected, because real offcuts differ from planned ones.
- The strips the piece gave are listed, all ticked. Unticking a spoiled strip puts it back among the
  strips still needed.

Saving changes the pieces by 2c's Cut rules, releases the claim and marks the strips cut, in one
write. Pieces are recorded one at a time, since they may be cut on different days.

## When something changes after the start

A board in progress keeps the strip list it started with.

- **The design or the shop settings change** so that the strips differ: the board says its lumber
  plan is for the earlier version. **Plan again** keeps strips already cut that match in wood
  and size, releases the pieces not yet cut, and plans the rest. Until then the claims stay.
- **A claimed piece is edited** so that its strips no longer fit, **or removed:** removing asks first.
  Those strips go back to being needed, and the board says so.
- **A claimed piece is cut** from the Lumber screen: that opens Record cuts.
- **The design is deleted:** the app says the board is in progress and that its pieces will be
  released.
- **The design vanished** some other way: the claim still names it, from the name kept in the record,
  and the piece's details offer Release, and Stop in place of Open board. Nothing stops the board by
  itself, because the design may be in the trash or not synced yet.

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
| `pieces` | The claims, by piece id: its sections and their strips, when it was claimed, when the piece had last been cut then (`pieceCutAtMillis`, null for never), and why the claim was lost if it was. |
| `cuts` | One for each time a piece was cut for the board: a random id, the piece's id, the size it was cut from, the sections with every strip that was sawn, those `strips` as they were needed then, when, when the claim it came from was made (`claimedAtMillis`), and which strips were `spoiled`. |

A cut holds the strips in its sections that weren't spoiled and that the board wants, those whose id
is in the build's `strips`. A good strip that isn't wanted now is worked out the same way and never
stored. It stays on the bench, and Plan again takes it as soon as the design wants one of its wood
and size again. An id in `spoiled` that no section has means nothing.

What is recorded of a cut never changes, but for `spoiled` when two devices' records are combined.
Its drawing and steps use its own `strips`, so every strip has its true length, also one that isn't
wanted now. They use today's shop settings, so with another kerf, rough edge or surfaced thickness
they differ from what was sawn. The true leftovers are the pieces in the rack. A strip that was
spoiled or isn't wanted is drawn with its letter like the others, and the build guide doesn't name
it.

A strip is cut when one of the `cuts` holds it, so two devices can record different pieces and both
count. Recording cuts turns the claim into a cut, so the board can claim what is left of the same
piece and cut it again, as it must when a strip is spoiled. A claim is a build in progress with an
unlost piece in `pieces`; there is no second record of it on the piece. A piece gains two fields:
when it was last cut, and whether its leftovers need checking. A file where two builds claim one
piece still loads, and is settled as below.

A board never claims one piece twice with the same `claimedAtMillis`: where the clock has stood
still or gone back, the new claim is a millisecond after the last. So the time names the claim. In
the same way each cut of a piece is later than its last. So a piece was cut since it was claimed
when its time is no longer the claim's `pieceCutAtMillis`. An edit that keeps the claim, and
anything else that is no cut, leaves both as they are.

**The way back.** Any change to the lumber list, even with no board started, writes the new schema,
which locks the list in the version installed before. So the older file is first copied beside
itself, byte for byte, as `rack.schema-2.json`, whether the owner's change or a sync replaces it. It
is copied once: a copy that is there is never overwritten, and a rack whose copy can't be made isn't
written. Nothing lists, syncs or reads the copy. To go back: close the app, move `rack.json`
elsewhere, rename `rack.schema-2.json` to `rack.json`, and open the older version. What was changed
since isn't in it. This is for a computer, as a phone's data folder can't be reached. Renaming, not
copying, matters: the next update can then keep a copy of its own. A list synced through Google
Drive stays in the new schema there, so the older version works with its own file but doesn't sync
its lumber until it is updated. Once it is, its list has an older schema than the one the device
last agreed with the account, so that no longer counts as agreed. The two lists are combined as on
joining: cuts and boards recorded since stay, on every device, and pieces added in the older version
are added. Sizes, places, notes and removals by hand are as in the list that was saved later, so a
change made in the older version can undo those entered since; the sync lists each one. As on
joining, a piece that was removed as used up with no cut recorded is back in the list, to be
checked. Nothing else that is agreed is forgotten. This also holds when the list is changed,
and so written in the new schema, before the first sync.

**Syncing.** Builds are combined by id and then field by field, as pieces are. Cuts are combined by
their own id, and both sides' are kept. Of one cut on both sides, the strips that either has as
spoiled are spoiled. A live claim is spent if and only if the same board has a cut of that piece
with the same `claimedAtMillis`. Any other claim stands unless the piece was cut since, which shows
as the piece's time no longer being equal to the claim's. So two devices' clocks are never compared.
When two cuts have a good strip with the same id, the earlier cut holds it, or the one with the
lower id. This is worked out too, and neither cut is changed. The other strip is a good spare, which
Plan again doesn't match while its id is taken. Two devices that plan again while apart can also
give one id to two different strips, so a cut strip counts only if it serves for the board's strip
by that id: the same wood and size, lying a way it may. A claim is held to the same rule, but a
strip that is now shorter than its section still comes out of it, so the board keeps that claim.

- **Two devices claim one piece while apart:** the board started first keeps it, then the lower id.
  The other's strips go back to being needed, and it says why.
- **Two devices start one design:** both records are kept only if both have recorded cuts; otherwise
  the one with cuts, or else the earlier, stays. Two kept records are two boards in progress, each
  with its own strips. *(My call.)*
- **Two devices record cuts in one piece:** no leftover is dropped, and the piece says it was cut on
  two devices and its leftovers need checking. *(My call.)* Its size is what the later cut left. It
  stays in the list unless both used it up. The warning stays on every device until the owner
  presses **Checked**, also when the piece is cut again before it is seen. It comes back if another
  cut turns up that the device where **Checked** was pressed hadn't heard of.
- **An old copy of the list is joined, with nothing agreed:** if only one side knows of a cut, its
  word counts for the piece, so one that was used up or cut shorter stays so, whichever copy was
  saved later. An old copy that has a cut itself is often told apart by what the cuts left: if the
  other side has all its leftovers and recorded cuts, those of its last cut among them, it knew of
  both cuts and its word counts too. Otherwise, as when a cut left nothing but the piece, two
  different cuts count as made apart. If one side used the piece up without recording a cut, or cut
  it in an app from before cuts had a time, it stays in the list and its leftovers need checking.
  This last rule is not for a piece that was only added since the two last agreed. The rule on what
  was known also holds when a device never heard that its changes had arrived. So a piece that it
  used up, and that was then put back elsewhere and perhaps cut again, stays in the list. A piece
  taken away by hand after such a cut, and cut again elsewhere, stays to be checked.
- **A board is built on one device and changed on the other:** it is built, and holds nothing. Cuts
  recorded on either are kept.
- **A board is stopped on one device and changed on the other:** it is stopped, unless the other
  recorded a cut for it or marked it as built since the two last agreed. A claim made or lost there,
  or a new plan, gives way, so that a stopped board doesn't come back and take pieces from a board
  started since. A rack that was started afresh stops nothing.

The result does not depend on which device combines. With three devices apart, which board holds a
piece can depend on which two are combined first. What was cut never does.

If the rack file is locked (newer or unreadable), nothing is planned, and designs show today's
shopping list.

## The app

Material 3 components and Material Symbols only. The words below are proposals for the owner.

### Lumber tab

```
 From your lumber                                     [Start board]
 ■ WAL 9    1 strip                                             ▸
 ■ WAL 14   3 strips                                            ▾
   Size: 8/4 × 6-1/4" × 50" rough
   Where: top rack
   (cutting diagram)
   1. Crosscut 23" from one end.
   2. Joint one edge, and plane to 1-9/16".
   3. Rip 3 strips 1-1/2" wide: E, F and G.
   4. Pencil WAL 14.1 on the 1-1/8" × 23" offcut.
   5. Check that WAL 14 is still on the 26-7/8" piece left over. Pencil it on
      again if your mark was on a part you cut off.
   Leaves 8/4 × 6-1/4" × 26-7/8" (WAL 14), and 1-9/16" × 1-1/8" × 23" (WAL 14.1)
   Cherry checkerboard also plans on this piece.

 Shopping list
 ■ Hard Maple, 8/4                                         2.7 BF
   Boards at least 2" wide and 23" long
 Cut list …
```

- Without any matching piece the first part is not shown.
- A board that takes longer than a third of a second to plan shows a spinner and **Checking WAL 14**
  in place of the plan and the shopping list, and above the build guide. The name follows the piece
  being tried, through all of them, and stays for 0.4 s so it can be read. No plan shows until it is
  finished. Changing the board or leaving it stops the search, and an exported or printed packet
  waits for it: after the same third of a second its button is disabled, with a spinner in place of
  its icon, until the packet is there. When only the rack has changed, the plan there was stays on screen for that
  third of a second, as most new plans are ready by then. A finished plan is remembered until the app closes.
- In the library, a design that is short after the quick search says nothing until the longer one
  has been done for it, in the background.
- An open piece says its own size and place first, which is all the owner needs to find it. The
  Lumber screen has the rest. *(The owner's choice, over a button to its details.)*
- A piece another board has claimed, that this plan would have used, is named: "WAL 14 is in use for
  Walnut end grain."
- In progress, Start board becomes a menu with **Mark as built**, **Plan again** and **Stop**, and
  each piece shows **Record cuts** or that it is cut.
- When the board or the shop has changed since the start, the tab says "This lumber plan is for an
  earlier version of the board." with **Plan again**. Until then the pieces are named without how to
  cut them. The guide, the cut list and the packet keep only the strips that are cut already and
  still serve, and the packet says this sentence in place of a shopping list.
- What else the lumber could give a board in progress can take a while to find. Until then the tab
  shows neither a shopping list nor what isn't planned, and after a third of a second **Checking**
  with the piece being tried.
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

Every strip's letters are at its left end, in every section. *(The owner's choice.)* On a strip too
thin for them they are outside, and the line comes to whichever end of the strip is nearer.

The steps go one operation at a time over all the sections, as a shop works: crosscut, joint,
plane, rip, then plane again and cut to length. Each strip is named where it is ripped, so no step
names one the reader hasn't met.

After the rips, a step says which label to pencil on each edge offcut: "Pencil MAP 3.1 and MAP 3.2
on the two 1-5/8" × 23" offcuts." Neighbouring sections with offcuts alike share it, and it names
the sections when not all of them do. The labels are the ones the rack would hand out next, in the
sections' order, so offcuts recorded in the order of the steps get them. Nothing is handed out until
a cut is recorded. An offcut counts as worth keeping as it does for the best layout, by the
keep-or-toss check; the others get no label and no step. "Leaves" lists every leftover: first those
with a label, in the order of their labels, so that typing them in as listed gives the labels
pencilled on them, then the scrap. A second cut of a piece gets the numbers after the first's. Once
a cut is recorded its steps name no labels for its offcuts, which are in the lumber list with the
sizes they turned out to have.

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
piece's size, place, diagram and steps, and the smaller shopping list, with the smallest board that
will do for each wood. Over the list it says which strips are not planned although the owner has
their wood, as the Lumber tab does. With nothing left to buy it has no shopping list. When the board
isn't started, the packet says its pieces are not held for it. Strips that a free piece could give a
board in progress are on neither the packet's list nor the tab's: both name the piece and how many
it can give.

### Designs library

- A card shows **In progress**, or **Built** with the date. A built design can be built again, so its
  card also says whether there is lumber for it, as below. *(The owner's choice.)*
- Deleting a design in progress asks first, and releases its lumber. Undo brings back only the
  design.
- Unless it is in progress, it shows "You have the lumber", or what is short: "Short 2.7 BF Hard Maple".
- A filter, **Can build now**, shows designs whose whole plan comes from unclaimed pieces, built
  ones too.
- Plans are worked out off the main thread after the thumbnails, so cards appear as fast as today, and
  again when a design, the lumber or the shop changes.

### Lumber screen

A claimed piece's row says "In use for Walnut end grain", and its details have **Open board** and
**Release**. It can be edited or removed, which the board is told of. **Cut** opens Record cuts for
it, and Review leaves it out.

### Suggest woods

A switch, **Only woods I have**, beside Include Caution woods. It limits suggestions to pinned woods
and woods with an unclaimed piece, and marks those the owner has all the lumber for.

## Testing

- **Core:** V to Z and `WAL 8`; each rule by itself, in a case it alone decides; random small cases
  against trying every layout without shortcuts; random large ones never worse than one strip at a
  time, and the same in any order of strips and pieces; each way a strip may lie; strips of two
  lengths sharing a section; a fit that is exact and one short by the smallest unit; kerf counted
  between and never after an exact fit; ties in label order; an empty rack giving today's lumber to
  the last digit.
- **Core, for every pattern:** no plan overlaps strips or leaves its piece, every strip is placed or
  bought exactly once, and strips plus leftovers never exceed the piece.
- **Core, agreement:** a piece the keep-or-toss check says no board can use never gets an edge- or
  face-grain strip, or an end-grain strip at least 1/4" both ways. (A thinner end-grain pinstripe can
  come from a stick the check calls useless, on purpose: 2c doesn't keep sticks for pinstripes.)
- **Core, builds:** start, record, spoil a strip, plan again, stop, build; combining in both orders.
- **App:** two designs and one piece; the locked rack; Android start and record; goldens of the Lumber
  tab, the diagram, the library and the dialog, in light and dark.
- **Core, scoring:** the plans are judged by a second reading of the rules, in the tests, in shops
  with other kerfs, leftovers, edge allowances and surfaced thicknesses.
- **Speed:** on a desktop, 50 designs against 30 pieces within 1 s and against 500 within 1.5 s.
  Measured: 0.14 s and 0.8 s. One plan takes about half a second at the most. Planning stops when
  what it is made from has changed.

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
