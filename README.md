# GrainCraft Studio

A cutting board designer and shop planner. Pick the woods, the pattern and the finished size;
GrainCraft Studio shows what the board will look like, warns about woods that are bad for a cutting
board, and works backwards to a shop plan: lumber to buy, cuts to make, glue-up order, and
allowances for kerf, trimming and flattening, based on the tools in your shop.

It is built with Kotlin Multiplatform and Compose Multiplatform. The first app is a native desktop
app for Linux and Windows; Android and a web version follow from the same code.

## Download

Each new version is on the [Releases page](https://github.com/jgindin/graincraft/releases), with
the Linux `.deb` and two Windows `.msi` files: `-x64.msi` for most PCs, and `-arm64.msi` for
Windows on ARM (Settings → System → About shows "ARM-based processor"). A merge that changes only docs keeps the version and makes
no release.

Install the downloaded `.deb` with `sudo apt install ./graincraft-studio_*.deb`.

The Windows installer is not signed, so SmartScreen shows "Windows protected your PC": choose
More info, then Run anyway. The installer asks where to install (your own folder under
`%LOCALAPPDATA%` unless you change it) and whether to add the desktop and Start menu shortcuts,
and its last page can open the app. It installs for the current user with no administrator prompt,
so choose a folder you can write to, not `C:\Program Files`. It upgrades an older install in place
and keeps your designs in `%APPDATA%\GrainCraft Studio`. To uninstall it, use Settings → Apps;
your designs stay in `%APPDATA%`.

## What it does now

Phases 1, 2a, 2b, 2c (the lumber rack), 6 (a choice of storage) and 9 (see
[the roadmap](docs/roadmap.md),
[the phase 1 design](docs/phase1/phase-1-design.md),
[the phase 2 design](docs/phase2/phase-2-patterns-design.md),
[the face grain design](docs/phase2/phase-2b-face-grain-design.md),
[the lumber rack design](docs/phase2/phase-2c-lumber-rack-design.md) and
[the storage design](docs/phase6/phase-6-storage-design.md)):

- **Designs:** edge-grain stripes; face-grain stripes and bookmatch; and end-grain stripes,
  checkerboard, brick, basketweave, pixel grid, chaotic, chevron (30° to 60°) and tumbling cubes.
  A pattern card in the editor opens a picker, grouped by the grains each pattern allows, whose
  thumbnails are your own woods and size in each pattern. A library of cards with thumbnails;
  new, rename, duplicate, delete with undo, and import or export of `.graincraft.json` files.
  Everything saves itself.
- **Face grain:** boards with the wide face of the lumber up, 1/2" to 3" thick (edge and end
  grain are 3/4" to 3"). Stripes lay boards side by side with their heart sides alternating. A
  bookmatch resaws one board on the bandsaw and opens it like a book, with an optional seam strip
  1/8" to 1" wide. The preview draws cathedral figure from where each part sits in its stock, so
  the two halves of a bookmatch mirror each other; the build guide shows each board's ring
  direction; and a board showing wider than 6" is warned that it will cup.
- **Editor:** size, pattern, woods and edge details on the left; a preview of the finished board
  in the centre, with grain textures in raw or oiled tones; and the results on the right as three
  tabs: Build (the step-by-step build guide, which opens first), Lumber (what comes from your own
  lumber, board feet to buy in each thickness, and the cut list) and Issues, whose badge counts the
  warnings and errors so one is seen while another tab is open. The guide lists strips, parts and
  rows as tables, dry-fits each glue-up, names the panel each step works on, and draws diagrams
  whose labels keep clear of each other. Undo and redo.
- **Suggest woods:** under each pattern's woods, a dialog proposes combinations that keep touching
  pieces apart in lightness and in colour harmony. Pin the woods you want to keep, allow Caution
  woods if you like, and apply a suggestion as one undo step.
- **Painting a pixel grid:** the editor's `Preview | Paint` switch shows the grid as flat cells.
  Brush, Fill and Pick, left-right and top-bottom mirrors, zoom, and a live count of the panels the
  grid needs. Pictures… (in the grid's settings and the paint toolbar) starts the grid from a
  ready-made picture (a heart, hearts, a Star of David, with a finer version for bigger boards,
  diamonds, an anchor, typed initials, or two initials with a heart between them) fitted to the
  board in its woods. Chaotic has a Reshuffle button that
  draws the strips again.
- **Lumber:** every piece of lumber you have, offcuts included: wood, rough grade or surfaced
  size, location, price and a note, with board feet and value per wood. Each piece gets a short
  label to pencil on it (`WAL 14`), never handed out again. Each piece shows what it could still
  become with your shop (edge, face or end grain, and how big), or why no board can or should use
  it; Check a piece asks that without adding it. Cut a piece to record its leftovers as `WAL 14.1`
  and so on, remove it as used, discarded or a mistake (and restore it), and Review the pieces not
  worth keeping, to remove them or keep them anyway. If two of your devices gave two boards the same
  label while apart, the later one gets a new label and its row says which board to mark again.
- **Boards from your lumber:** a board's strips are planned from the pieces in your lumber list
  first, with a cutting diagram and numbered steps for each, and the shopping list has only the
  rest. **Start board** sets its pieces aside, and other designs plan around them. After sawing,
  **Record cuts** puts what is left of a piece back in the list, under the labels the steps told you
  to pencil on it, and a strip that was spoiled is planned again. **Mark as built** ends the board,
  and its card says when it was built. The phone does all of this too. What two
  devices do to a board before either has synced is combined: every cut is kept, and a piece that
  both gave to a board goes to the one started first, which the other board says.
- **Shop:** your saws, bandsaw, planer, sander and allowances, which the build math follows.
- **Woods:** 27 built-in species rated for edge- and end-grain boards (face grain uses the
  edge-grain rating), plus your own custom woods.
- **Shop packet:** Export packet saves one HTML page (cover, issues, shopping and cut lists, every
  stage with its diagram, and the shop settings) that you open in a browser to print or save as
  PDF.
- Inches at 1/16" or 1/32", or millimetres; light and dark themes.

Keyboard shortcuts: Ctrl+N new design, Ctrl+Z undo, Ctrl+Shift+Z or Ctrl+Y redo, Ctrl+P export the
shop packet, Ctrl+F search woods, Alt+Left back to where you were and Alt+Right forward again, as
the mouse's back and forward buttons do. While the paint canvas has focus: B brush, F fill, I pick,
and 1 to 8 choose the wood in the palette; pan with the right or middle mouse button.

Your designs and settings live in `~/.local/share/graincraft-studio/` (or
`$XDG_DATA_HOME/graincraft-studio/`) on Linux and in `%APPDATA%\GrainCraft Studio` on Windows.

## Run it

From a clone of this repository, with a JDK installed (Gradle fetches Java 25 itself):

```bash
./scripts/run-desktop.sh
```

## Install it on Ubuntu

Build the Debian package and install it:

```bash
./gradlew :app:packageDeb
sudo apt install ./app/build/compose/binaries/main/deb/graincraft-studio_*.deb
```

GrainCraft Studio then appears in the app menu under Graphics. Remove it with
`sudo apt remove graincraft-studio`; your designs stay in the data folder.

## Connect your own build to Google Drive

Settings can keep boards in Google Drive. A build from this repository cannot sign in to
Google by itself, because Google does not allow an app's registration in public source code. To
give your build one of your own:

1. In [Google Cloud Console](https://console.cloud.google.com), create a project and enable the
   Google Drive API.
2. Set the consent screen to External, leave it in Testing, and add yourself as a test user.
3. Create an OAuth client of the type "Desktop app".
4. Put its two values in `local.properties` in the repository root, which Git ignores, or in
   environment variables of the same names:

   ```properties
   GRAINCRAFT_GOOGLE_CLIENT_ID=...
   GRAINCRAFT_GOOGLE_CLIENT_SECRET=...
   ```

While the project is in Testing, Google asks you to sign in again every 7 days.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
