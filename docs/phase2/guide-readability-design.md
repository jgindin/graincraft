# Build guide readability: design

The owner read the basketweave guide end to end, as someone about to build the board would, and
found it hard to follow in places. This design makes the guide something you can work from at the
bench, for every pattern: the steps say what they refer to, lists read as tables, diagrams can be
read at any pane width, and the results tabs open on the guide.

## What the owner found, and what changes

1. **"Dry-fit every panel in order" names an order the guide never gives.** The order is the strip
   list in each glue-up. The general Prepare stage stops talking about order; every glue-up stage
   gets its own dry-fit step that points at its table ("Dry-fit the strips in the order of the
   table, …").
2. **Long lists are written as run-on sentences.** "Glue up sub-panel 1A from strips 1–15, left to
   right: Black Walnut 1/2", Hard Maple 1/2", …" becomes a sentence that introduces the sub-panel
   and a table under it:

   | Strip | Wood | Width |
   |---|---|---|
   | 1 | Black Walnut | 1/2" |
   | 2 | Hard Maple | 1/2" |

   The same goes for every list of like things in the guide, in every pattern:
   - the strips of each panel or sub-panel (checkerboard, stripes, brick and its mortar panel,
     chevron, basketweave, pixel grid, chaotic);
   - the parts to mill in Buy and mill stock (count, wood, size, panels, and how to mill them);
   - chaotic's rows (row, turned or not, shift and its direction);
   - chevron's column slides (column, slide);
   - the pixel grid's panels and the rows each one makes (panel, rows, turned rows).

   A list of one item stays a sentence. The shop packet prints the same tables as HTML tables.
3. **Diagram text overlaps** (the basketweave legend, the tumbling cubes blank). The cause is the
   same everywhere: diagrams are laid out in inches with text widths guessed at 0.1" a character,
   then drawn with real fonts at a size that follows the drawing's scale. So:
   - **Labels are drawn at one readable size** on screen (the theme's label style) and in the
     packet (11 px), whatever the drawing's scale; the drawing still scales to fit the pane.
   - **The species legend leaves the drawing.** A diagram carries its legend as data (swatch and
     name), and the app draws it as a row of swatches under the drawing that wraps in a narrow
     pane; the packet draws it as HTML under the SVG.
   - **Labels inside the drawing are placed, not guessed.** Each label (panel names, dimension
     values, notes such as "Fence") has a preferred spot and fallbacks. A shared placer in
     `:core`, given each label's measured size in the drawing's units, keeps the first spot that
     overlaps no other label and no shape it doesn't belong to: a dimension's value moves outside
     its extension lines, then down a tier with a leader line; a note moves above or below its
     shape. The app measures with Compose's text measurer, the SVG with a conservative per-font
     width table, so both lay out the same way.
4. **Panels that don't exist at the same time read as if they do.** Basketweave's panel 1 (1A, 1B)
   is ripped into sticks that become panel 2 (2A, 2B), which is what gets crosscut. The guide says
   so where it happens: the rip stage says the sub-panels are used up, the next glue-up says what
   it is made from ("Panel 2 is glued from the sticks of panel 1"), and every crosscut, rip and
   flatten step names the panel or sub-panels it acts on, including the stage title where there
   is more than one panel in the build ("Crosscut panel 2 into slices"). The same rule covers
   chevron's staircase and columns and tumbling cubes' band.
5. **Tab order.** The results pane's tabs are Build, Lumber, Issues, and the editor opens on Build.
   Issues keeps its count badge, so a warning is still seen.

## Not in this change

- **Finger grips and rubber feet** stay as they are (switches with one guide sentence) until the
  phase 3 3D viewer, which will give them dimensions, a way to see them and real routing steps.
- No change to any build number: every measurement, count and board foot figure stays exactly as
  it is. Tests that pin examples A to H keep their numbers; only wording and structure change.

## Approaches considered

- **Tables:** a step can be a table in `:core` (chosen), rendered by the app and the packet, so the
  table is built once; or tab-separated text that each renderer guesses at (rejected: a custom
  wood's name can break it).
- **Diagrams:** measured placement at a fixed readable text size with the legend outside the
  drawing (chosen); text that scales with the drawing (rejected: unreadable in a narrow pane); a
  fixed-size drawing that scrolls (rejected: you can't see the whole diagram).

## Left to the builder

- The exact table column headings and the wording of each changed sentence, keeping the guide's
  voice (plain, present tense, imperative).
- The placer's fallback order beyond what is stated, and the SVG width table's values, as long as
  no two labels overlap in any example A to H diagram at the app's narrowest results pane and in
  the packet.
- Screenshot goldens that show the guide are re-recorded once; every changed PNG is looked at.
