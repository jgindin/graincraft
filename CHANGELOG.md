# Changelog

Newest first. The version matches `version.properties`.

## 0.153 (not yet released)

- **Boards and cuts made on two devices come together.** Every cut counts, whichever device recorded
  it. If two boards claimed one piece, the one started first keeps it, and the other says why it is
  short. A design started on both is one board, unless both have cuts.
- **A piece cut on two devices says so:** "Cut on two devices. Check its leftovers." Compare the list
  with what is on your shelf, and press Checked.
- **Stop a board whose design is gone.** The details of a piece it holds have Stop.
- **Stop says what starting again means:** strips already cut won't be counted.
- **A piece narrower than 3/4" is not worth keeping,** and Check a piece says so. A board can still
  be cut from one.
- **A built design can be built again.** Its card still says when you built it, and now also whether
  you have the lumber. It is under Can build now when you do.
- **The shop packet says what the Lumber tab does:** each piece's size, which strips aren't planned
  though you have the wood, and, for a board in progress, what a free piece can give.
- **You aren't told to buy what you have.** When a free piece can give strips to a board in
  progress, they are not on its shopping list, in the Lumber tab or the shop packet. They are back on
  it when another board claims the piece, or you cut or remove it.
- **"Leaves" lists scrap last,** and calls it that, so the leftovers you type in, in order, get the
  labels you pencilled on.
- **The milling tip** asks for one machine setting for each size only where you can.

## 0.152 (not yet released)

- **Record the cuts of a piece, and its leftovers are back in your lumber list.** Record cuts, on
  each piece a board has claimed, starts filled in from the plan: what is left, the offcuts worth
  keeping with their labels, and the strips. Correct any size, and untick a strip you spoiled to have
  it planned again. Cut on the Lumber page opens the same for a claimed piece.
- **Mark a board as built.** It is in the board's In progress menu. Pieces not yet cut are recorded
  or released first. You can start the same design again to make another.
- **A leftover can be as thick as your shop surfaces the board,** where that is more than its nominal
  thickness.

## 0.151 (not yet released)

- **Start a board, and it claims its lumber.** Start board, in a design's Lumber tab, lists the
  pieces it would use. Untick any you would rather save, and it plans again. Other designs no longer
  count on the pieces a board has claimed, and say which board has them.
- **Plan again and Stop** are in the board's In progress menu. Plan again is for a design you have
  changed, and Stop releases its lumber.
- **The library and the Lumber page show what is in progress,** and which board holds each piece.
  Release it on the Lumber page to use it for something else.
- **Update the app on every device that shares your Google Drive.** The lumber list has a new
  format. An older version goes on with its own copy of the list, which isn't synced until it is
  updated.
- **You can go back to the version you had, on a computer.** The first change to your lumber keeps
  the list as it was in `rack.schema-2.json`, beside `rack.json` in the app's data folder. Close the
  app, move `rack.json` somewhere else, rename `rack.schema-2.json` to `rack.json`, and open the
  older version. What you changed since isn't in it. A phone's data folder can't be reached, so
  there is no way back there. If you use Google Drive, your lumber isn't synced while you use the
  older version. When you update again, your list is combined with the one in Google Drive, and the
  cuts and boards you recorded stay, on every device. If you changed the list in the older version,
  sizes, places, notes and removals you had entered by hand in the newer one may be as they were
  there; the app lists what differed. A piece you removed as used up without recording a cut may be
  back, marked to be checked.

## 0.150 (not yet released)

- **The app looks longer for the best way to cut your lumber.** When a quick look doesn't settle it,
  the search goes on for up to some seconds, and boards of many different strips from a large pile
  use less wood than before. Some designs will use other pieces than in 0.149.
- **While it looks, it says which piece it is checking,** in the Lumber tab and above the build
  guide. No plan is shown until it is finished, so you never cut from one that is about to change.
- **Export packet and Print show a spinner** while they wait for that plan.
- **The library no longer calls a board short of lumber** before the longer search has looked too.

## 0.149 (not yet released)

- **The Lumber tab says which board you are cutting.** An open piece starts with its size, rough or
  surfaced, and where you keep it, in place of the Details button.
- **Strip letters are always at the left end of the strip,** in every section of a cutting drawing.
- **The cutting steps say when to label the offcuts worth keeping,** and with which labels. Record
  them on the Lumber page in the order of the steps, and they get the same labels.

## 0.148 (not yet released)

- **Designs takes you back to the design you left,** on the same tab with the same pieces open, and
  undo still works. Choose Designs again, or the back arrow in the design, for the list. It is
  remembered until you close the app.
- **The mouse's back and forward buttons go through the places you visited,** and so do Alt+Left and
  Alt+Right. They do nothing while a dialog or a menu is open.
- **A change that can't be saved is no longer lost when you go to another page.** The design stays
  open until the save works. If it never can, for example because a newer version of the app wrote
  the file, you can still leave, and the app says what wasn't saved.

## 0.147 (not yet released)

- **The app looks for the best way to cut a board's strips from your lumber.** It compares layouts
  instead of placing the strips one at a time: first the most strips, then the least wood used up,
  then the fewest boards cut into, the fewest crosscuts and the least planing. A strip is no longer
  planed twice when another section already has its thickness. Some designs will use other pieces
  than before. With very many different strips, or hundreds of boards of one wood, it may not find
  the very best layout.

## 0.146 (not yet released)

- **The cutting drawings and steps are easier to follow.** Each part of the drawing is measured and
  labelled, sections are numbered, and the piece left over says which board it is. The steps go by
  operation: all the crosscuts, then jointing, planing and ripping, and each strip is named where it
  is ripped. They no longer assume where on the board you wrote its label.
- **Details of a piece open from a design's Lumber tab,** as they do on the Lumber page.
- **The sizes to buy are rounded up to the next 1/4",** and the shop packet leaves out the shopping
  list when there is nothing to buy.
- **Clicking a switch's words turns it on or off,** as clicking the switch does.

## 0.145 (not yet released)

- **Suggest woods can keep to the woods you have.** Turn on "Only woods I have" and it suggests only
  woods in your lumber list; a wood you pinned stays. With the switch on or off, a suggestion you
  have all the lumber for says "You have the lumber". With no lumber entered, it is as it was.

## 0.144 (not yet released)

- **Your designs say whether you have the lumber.** Each design shows "You have the lumber", or what
  it is short of, such as "Short 2.7 BF Hard Maple". On the desktop, "Can build now" shows only the
  designs you have all the lumber for. When another design plans on the same piece, the Lumber tab
  says so when you open that piece. With no lumber entered, the designs look as they did.

## 0.143 (not yet released)

- **The build guide and the shop packet name your lumber.** The milling steps say which strips to cut
  from which of your pieces, and the cut list names the pieces too. The packet has a drawing and the
  cutting steps for each piece, and its shopping list has only what is still to buy, with the
  smallest board that will do. Strips in the cutting drawings now have letters, so they can't be
  mistaken for the numbers in the glue-up tables. With no lumber entered, both are as they were.

## 0.142 (not yet released)

- **The Lumber tab plans a board from the lumber you have.** "From your lumber" lists the pieces a
  board's strips can be cut from. Open one for a drawing of the cuts, the steps, and what is left
  over. The shopping list then has only what is still to buy, with the smallest board that will do.
  With no lumber entered, the tab is as it was.

## 0.141 (not yet released)

- **A part wider than most lumber gets a warning.** A big tumbling cubes board could ask for blanks
  over 18" wide without a word, and so could a pixel grid for one wide strip in a shop whose planer
  and saw take wide panels. Issues now says how wide, and how to make it from narrower boards.

## 0.140 (not yet released)

- **Settings links to the privacy policy,** under About.

## 0.138 (not yet released)

- **A file that gets damaged while the app runs is kept.** Saving a design, the shop setup, your
  woods or the settings over a file that can't be read as one first renames it, and says where it
  went. If the file only can't be read for a moment, the save fails with a notice and is tried again;
  it could have disconnected Google Drive storage. An open design whose file is damaged stays open,
  where it closed as "deleted on another device".

## 0.137 (not yet released)

- **Closing the window waits for the lumber rack and your own woods.** A piece or a wood changed just
  before closing could be lost: only the open design, the shop setup and the window's place were
  waited for.

## 0.136 (not yet released)

- **A lumber price always has two decimals.** A third one can't be typed, and `9` becomes `9.00`
  when you leave the field. A price too long to count with is refused; it could turn negative, or
  close the dialog without saving the piece.

## 0.135 (not yet released)

- **The app says when a change to Google Drive storage can't be saved,** such as this device's name,
  disconnecting or uploading everything again. It could crash the Android app. Disconnecting now
  takes effect only once it is saved.
- **An open design keeps following changes from other devices** after its file couldn't be read once.

## 0.134 (not yet released)

- **Warnings for a juice groove or an edge profile too big for the board's thickness.** A groove
  deeper than half the board, or right through it, and a chamfer or roundover over half the
  thickness were accepted without a word.

## 0.133 (not yet released)

- **A warning when a glued board is too wide for your drum sander.** It shows when you flatten end
  grain on a drum sander and have set its width in Shop. The build guide used to send the board
  through it whatever its size.

## 0.132 (not yet released)

- **The app says when it can't save your shop setup, settings, custom woods or lumber rack,** and
  tries again with your next change. The change used to be lost without a word when the app closed,
  and could crash the Android app.

## 0.131 (not yet released)

- **The window closes even when the disk fails.** An error while saving the window's place left
  the app open, and its close button did nothing more.

## 0.130 (not yet released)

- **A design that was deleted and imported again can be deleted again.** This failed until the
  first copy left the trash, up to 30 days later.

## 0.129 (not yet released)

- **Strip sizes in the cut list and build guide add up to the panel.** They are shown to 1/64"
  where they need it. Rounded to 1/16", many narrow strips could leave the board too narrow.

## 0.128 (not yet released)

- **The build guide trims boards with shifted rows correctly.** Basketweave, brick and chaotic
  boards were told to cut too little off the sides, which could leave notches in the edge. The
  guide now gives the block's full width and measures each side's cut from its outermost tip.

## 0.127 (not yet released)

- **Wide edge- and face-grain boards can be built with a small flattening allowance.** A board
  glued up in parts failed with an error when the allowance in Shop was under 1/32".

## 0.126 (not yet released)

- **American Cherry is now called Black Cherry,** which is the same tree.
  Designs, lumber and `CHE` labels are unchanged.

## 0.125 (not yet released)

- **Poplar is a built-in wood,** with the label code `POP`. It is rated not suitable for cutting
  boards, because it is too soft.

## 0.124 (not yet released)

- **A length or price can start with the decimal point,** like .75, which was refused as not a
  length.

## 0.123 (not yet released)

- **On Android, searching for a wood opens the keyboard,** when adding lumber and wherever else a
  wood is picked. It never appeared before.
- **On Android, number fields open a number pad.** For lengths it is the phone's, with the slash for
  fractions behind its `*#` key.

## 0.122 (not yet released)

- **The New design dialog is easier to use.** The sizes sit side by side, a custom size is one row of
  fields, and in a short window the dialog scrolls instead of squashing the last field.

## 0.121 (not yet released)

- **The shopping list says how much to buy in each thickness.** A wood cut from both 4/4 and 8/4
  boards has a line for each, in the Lumber tab and in the shop packet, where it had one amount for
  both.
- **The build guide starts with milling.** Its first stage no longer repeats what to buy, which the
  Lumber tab has.

## 0.120 (not yet released)

- **The Rack screen is called Lumber.** Its pieces, labels and file are the same.
- **The navigation goes Designs, Lumber, Shop, Woods, Settings.**
- **The Android app has a new application id,** `com.gindin.graincraft`. An earlier test build is a
  separate app to Android: it keeps its own data, and can be uninstalled.

## 0.119 (not yet released)

- **The rack's forms take a size as you type it.** Add, Save and the check's verdict use the size on
  screen at once, where they waited until you left the field or pressed Enter.
- **On a phone, the rack's forms and a piece's details fill the screen, and on a tablet a piece's
  details are beside the list.** Turning the device keeps a half-filled form.

## 0.118 (not yet released)

- **The preview's zoom buttons never cover the board's size.** Where the two do not fit side by
  side, as in a narrow preview or when the size also names the target, the size moves above the
  buttons.
- **The preview works by touch.** On a touchscreen, pinch to zoom, drag with a finger to pan, and
  press and hold a piece to see its wood, strip and slice.
- **The Android app's board screen, not yet reachable.** It shows a board's preview, build guide,
  lumber and issues on a phone or tablet, and has no way to change the design.

## 0.117 (not yet released)

- **Your lumber rack syncs too.** With Google Drive chosen in Settings, the rack is the same on every
  device. Changes made on two devices are combined piece by piece, and no piece is ever lost. When two
  boards got the same label, the one added first keeps it and the other gets a new one: its row says
  "Relabel this board: WAL 15 is now WAL 17" on every device until you choose Done, and searching for
  either label finds it. A custom wood deleted on one device stays while a board of it is in the rack.
  Once this version has saved your rack, older versions can't open it.

## 0.116 (not yet released)

- **Syncing on Windows no longer trips over the boards the app is reading.** A sync that replaced a
  board at that moment failed, and the change from your other device came only with a later sync.

## 0.115 (not yet released)

- **Keep your boards in Google Drive.** Settings has a new Storage section. Choose Google Drive and
  sign in, and your boards, custom woods, shop setup, units and fraction precision are the same on
  every device you connect. Each device keeps a full copy, so everything works without a connection.
  When a second device joins, the app says what will be combined and asks which shop setup to keep.
  Going back to "This computer only" deletes nothing. The lumber rack does not sync yet, and Google
  Drive can be chosen only in builds that are registered with Google.

## 0.114 (not yet released)

- **The connection to Google Drive, ready but not yet offered.** Boards and settings will be kept in a
  "GrainCraft Studio" folder in your Drive, which you can rename or move. Files the app deletes go to
  Drive's trash. Nothing in the app connects yet.

## 0.113 (not yet released)

- **Signing in to Google, ready but not yet offered.** The app will ask in your own browser, for access
  only to the files GrainCraft makes, and keep the sign-in in your system's password store, or in a
  file only you can read on a Linux system without one. Nothing in the app opens it yet.

## 0.112 (not yet released)

- **When syncs run.** Nothing starts them yet. They will run when the app starts, five seconds after
  a save and every five minutes, wait for a connection when there is none, and send the last changes
  before the app closes. Two copies of the app open at once will not both sync.

## 0.111 (not yet released)

- **Open screens keep up with changes from another device.** Nothing syncs yet, so nothing looks
  different. An open board shows the newer version, or carries on as a copy when it was changed on
  both devices, and Shop, Woods and Settings keep changes made on both sides.

## 0.110 (not yet released)

- **The part that keeps two devices the same.** Nothing starts it yet; signing in and Google Drive
  come next. It copies boards, the trash, shop setup, units and custom woods both ways, notices when
  another device overwrote a change and repairs it, and stops to ask when the shared folder is gone.

## 0.109 (not yet released)

- **The rules for combining changes from two devices, in core.** Nothing uses them yet; they are for
  the choice of storage. Changes to different shop settings are both kept and the newer change to one
  setting wins, custom woods are combined wood by wood, and two versions of a board are both kept.

## 0.108 (not yet released)

- **The theme and window position are kept in their own file.** They belong to one computer, so they
  move from `settings.json` to `device.json`, which leaves units and fraction precision ready to be
  shared between devices later. Your current theme and window position carry over.

## 0.107 (not yet released)

- **Scrollbars everywhere.** The designs library, Woods, Shop, Settings, the editor's design pane
  and its Build, Lumber and Issues tabs, and the custom wood, pattern, pictures and suggest woods
  dialogs show a scrollbar when there is more than fits, so it's plain you can scroll.

## 0.106 (not yet released)

- **Shorter Add dialog.** Adding or editing a piece shows the keep-or-toss verdict only when the
  piece isn't worth keeping. Check a piece still says what a piece is good for.
- **Scrollbars.** The Lumber Rack's list and its dialogs show a scrollbar when there is more than
  fits, so it's plain you can scroll.
- **Show removed** toggles when you click its label, not only the box.

## 0.105 (not yet released)

- **The Lumber Rack lists woods.** Each wood is one row with its swatch, how many pieces you have,
  their board feet and value, and a warning mark when any of them needs review. Click a wood to
  open its pieces under it, and again to close them; a search opens every wood with a match. The
  grand total sits under the list, and the Wood filter is gone, since the rows do its job.
- **Faster entry.** A new piece's thickness, width and length start blank, so you type the size
  without clearing a 0 first, and Location offers the places you've used before as you type.

## 0.104 (not yet released)

- **The Lumber Rack's settings are in Shop.** The rough edge allowance and the shortest piece
  worth keeping are in the Shop screen's Allowances, beside the other allowances, and saved with
  the shop profile.
- **Wood menus search.** Every wood menu, in the editor and the Lumber Rack, has a search field at
  the top that narrows the list as you type.
- The Rack screen and its Add dialog are titled Lumber Rack, and an empty rack no longer repeats
  the top bar's Add and Check a piece buttons.

## 0.103 (not yet released)

- **Cut, remove and review pieces in the rack.** **Cut** records what is left after you cut a
  piece: the piece with the pencil mark keeps its label at its new size (or is marked used up),
  and each other leftover becomes a new piece labelled from it, `WAL 4.1`, `WAL 4.2`. **Remove**
  takes a piece out as used, discarded or entered by mistake, with a note; its label is never
  handed out again, and **Restore** brings it back. **Review** lists the pieces not worth keeping,
  no board can use or no cutting board should use, to remove or keep anyway; Keep anyway is undone
  from the piece's details. Phase 2c, task 8, which completes the lumber rack.

## 0.102 (not yet released)

- **Add, edit and check pieces in the rack.** **Add** enters a piece, or several alike at once, with
  its wood, rough grade or surfaced thickness, width, length, location, price per board foot and a
  note; the button says which labels it hands out ("Adds WAL 4 to WAL 7"), and **Add another** keeps
  everything as typed for the next board. A custom wood's first piece asks for its two- or
  four-letter code. The keep-or-toss verdict updates as each size is entered. **Edit** changes a
  piece's size and the rest but never its wood or label. **Check a piece** answers "is this piece
  worth keeping?" without adding it, and can open Add with what you typed. Phase 2c, task 7.

## 0.101 (not yet released)

- **The Rack screen.** A new Rack destination, between Woods and Shop, lists every piece of lumber
  in the rack with its label, wood, size, location, board feet and value, and marks the pieces
  that aren't worth keeping, with the reason as a tooltip. Search by label, wood, location or
  note, filter by wood, and show removed pieces. Selecting a piece shows its details and what it
  is good for. Totals per wood and in all, and the rough edge allowance and shortest piece worth
  keeping, are under the list. A rack from a newer version is locked; one that can't be read stays
  locked until you start a new rack. Phase 2c, task 6; adding, cutting and Review come next.

## 0.100 (not yet released)

- **Lumber rack, in core: keep or toss.** Core checks whether a piece of lumber can make any
  cutting board in this shop, and how big: edge-grain strips stand on edge, face-grain strips lie
  flat and end-grain strips take either way, with the cut list's own trims, allowances and board
  sizes, and the wood's rating for each. It says Worth keeping, Usable but short, Not for cutting
  boards, No board can use it or Not worth keeping, with a reason for each kind of board that
  can't use the piece. Phase 2c, task 3; there is no Rack screen yet.

## 0.99 (not yet released)

- **Lumber rack: its file.** The rack is kept in `rack.json` beside the shop profile. A rack saved
  by a newer version is never written over or moved; a rack file that can't be read stays where it
  is until the owner chooses to start a new rack, so labels never start again behind their back.
- **A custom wood in the rack can't be deleted.** The Woods screen says how many pieces in the
  rack use it, and offers OK instead of Delete. Phase 2c, task 5; there is no Rack screen yet.

## 0.98 (not yet released)

- **Lumber rack, in core: its file format.** The rack is written as JSON, schema 1. A rack with
  two pieces sharing an id is refused; duplicate labels, a piece cut from one no longer in the file
  and sizes outside the entry limits all load, so nothing in a rack is lost to a hand edit. Phase
  2c, task 4; nothing in the app shows it yet.

## 0.97 (not yet released)

- **Lumber rack, in core: labels.** The rack hands out pencil labels such as `WAL 14`, from a
  fixed three-letter code for each catalog wood and a two- or four-letter code the owner picks for
  a custom wood. A number is never handed out twice: removed pieces stay in the rack as history.
  Cutting a piece records its leftovers as `WAL 14.1`, `WAL 14.2`, and the rack totals board feet
  and value per wood. Phase 2c, task 2; nothing in the app shows it yet.

## 0.96 (not yet released)

- **Lumber rack, in core: pieces.** A piece of lumber has a wood, a rough grade or a surfaced
  thickness, a width and a sound length, and core works out what can be milled from it (a rough
  piece at the shop's surfaced thickness for its grade, less 1/4" off its width for jointing and
  ripping), its board feet without milling waste, and its value from a price per board foot. Phase
  2c, task 1; nothing in the app shows it yet.

## 0.95 (not yet released)

- **Dark mode is a little lighter and warmer.** The browns behind the page, side rail, cards and
  selected buttons are all lightened by the same step, so they stay as distinct from each other as
  before. Text and the caramel buttons keep their colors.

## 0.94 (not yet released)

- **Percentages and angles are saved when you finish typing them too.** Milling waste and blade
  tilt on the Shop screen, and a chevron's stripe angle, take their value when you press Enter or
  leave the field, as lengths do, so typing `52` no longer sets 5° on the way. Escape goes back to
  the last value. Each angle you type is one undo step; the slider still changes the board as you
  drag it.

## 0.93 (not yet released)

- **A length is saved when you finish typing it, not while you type.** Every length field, in the
  editor and on the Shop screen, takes its value when you press Enter or leave the field, so typing
  `1/16` no longer sets 1" on the way. Escape goes back to the last value, and a length that can't
  be used still says why as you type. Each length you enter is one undo step. Exporting a packet
  with Ctrl+P, leaving the editor and closing the window all take the length still being typed.

## 0.92 (not yet released)

- **Bandsaw in the shop packet.** The packet's shop settings list the bandsaw's resaw height (or
  "no bandsaw"), its kerf and the resaw cleanup, to the 64th. The edge-grain flatten allowance is
  now labelled "Edge- and face-grain flatten allowance", as it covers both.
- **Narrow face-grain strips look like one piece.** A strip under 1/2" wide, such as a bookmatch's
  seam, shows straight long grain; its cathedral figure used to look like a row of butt joints.
- **Exact flattening sizes.** The build guide gives the sizes for flattening edge- and face-grain
  boards to the 64th, so a 3/4" board made as sub-panels says to flatten them to 25/32", not 13/16".

## 0.91 (not yet released)

- **Face-grain sizes that build.** With Face chosen, the new-design dialog offers 18 × 11 × 3/4",
  16 × 10 × 3/4" and 12 × 8 × 5/8", which the default shop can both stripe and bookmatch. Edge and
  end grain keep their sizes.
- **Clearer bookmatch messages.** The sizes in "can't build" messages are no longer rounded down to
  the limit they are over, and a half too wide for the flattening tool suggests a narrower board or
  a wider tool.
- **Build guide for a split bookmatch.** A sub-panel that is a single piece is no longer described
  as something to glue up.

## 0.90 (not yet released)

- **Bookmatch settings in the editor.** A bookmatched board now has its own fields: the wood, a
  Seam strip switch and, when it is on, the seam's wood and width (1/8" to 1"; a width outside
  that says so and is not saved). Turning the seam on adds a 1/4" maple strip, or walnut on a maple
  board. Suggest woods works for a bookmatch too.

## 0.89 (not yet released)

- **Face-grain boards in the app.** This is the first version where you can make a face-grain
  board. The grain picker in the editor and in the new-design dialog has three choices, Edge, Face
  and End. Face grain offers stripes and a bookmatch; switching to a grain that can't make the
  board's pattern asks first ("Switch to face grain?") and makes it stripes in the same woods, and
  one undo brings back both. The pattern picker groups the patterns as "Any grain", "Face grain
  only" and "End grain only", and choosing a bookmatch on an edge- or end-grain board asks to switch
  it to face grain. A bookmatch has no settings of its own in the editor yet.

## 0.88 (not yet released)

- **Ring direction in the face-grain build guide, in core.** The glue-up of face-grain stripes says
  to lay the boards with the rings on their end grain alternating, heart side down, up, down, so
  their cupping tends to cancel, and its diagram draws a ring arc on each board's end. A
  bookmatch's book glue-up diagram draws the arcs too, so the turned half shows its rings the other
  way up from the half that lies as sawn, and the stage says what the arcs show and that a seam
  strip goes in heart side up. The app does not offer face grain yet.

## 0.87 (not yet released)

- **Face-grain warnings, in core.** A face-grain board whose visible width is over 6" warns that
  wide face-grain boards cup, naming the wood and the width; ripping it and gluing it back with the
  rings alternating, or using narrower boards, avoids it. A bookmatch's halves are left out, since
  ripping them would undo the match. Every face-grain board also carries a note that face grain
  shows knife marks sooner than edge or end grain and suits serving and light cutting best. The app
  does not offer face grain yet.

## 0.86 (not yet released)

- **Bookmatch, in core: one board resawn and opened like a book.** A bookmatched board is face
  grain: one blank is resawn on the bandsaw through its thickness, each half is planed on its sawn
  face, and the top half is turned over so the two halves' figure mirrors across the middle, with
  an optional seam strip 1/8" to 1" wide between them. The halves are each half the board's width
  plus the edge trim, rounded up to the 64th, and the blank is twice the board's thickness plus
  the flattening allowance, the kerf and the cleanup. A bookmatch fails with a message saying why
  when the shop has no bandsaw, when a half is taller than the bandsaw resaws, or when the blank is
  thicker than the thickest stock. The build guide resaws the blank (with the fence's distance from
  the blade, to the 64th), planes the sawn faces and opens the book. The two halves draw as an
  exact mirror of each other. The app does not offer bookmatching yet.

## 0.85 (not yet released)

- **The Shop screen has a Bandsaw section.** It has a switch for owning a bandsaw, the tallest
  board it resaws (6" to start), its kerf (1/16") and the cleanup left on each resawn face
  (1/32"). A bookmatched board, once the app offers one, will be resawn with these. Shop files
  from an earlier version open with the defaults filled in.

## 0.84 (not yet released)

- **Face grain has cathedral figure, in the texture.** When the app offers face grain, each
  face-grain board will show the arches of a flat-sawn board: the growth rings its face cuts,
  spreading into arches over the pith and bunching into near-straight lines towards the edges,
  with the long-grain lines and pores on top. The figure follows the recipe: it depends on how
  deep in its strip the face lies and which side faced the heart, and the two halves of a
  bookmatch show mirrored arches. Edge and end grain look exactly as before.

## 0.83 (not yet released)

- **Face grain, in core: a third kind of board, built as stripes.** `GrainMode.FACE_GRAIN` builds
  stripes with every strip lying flat, milled to the board's thickness plus the flattening
  allowance from the stock and never laminated, with heart sides alternating down, up, down
  across the board. A face-grain board can be 1/2" to 3" thick, and one too thick for the
  thickest stock fails with a message saying so. Face grain takes each wood's edge-grain rating,
  and the cut list lays its strips flat. `PatternKind.modes` says which grains a pattern allows,
  stripes all three and every other pattern end grain only, and a pattern a grain does not allow
  says which grain in its error. The shop packet and the library call a face-grain board face
  grain. The app does not offer face grain yet.

## 0.82 (not yet released)

- **The Windows installer is a wizard.** It asks where to install, a per-user folder under
  `%LOCALAPPDATA%` by default, and whether to add the desktop and Start menu shortcuts, and its
  Finish page has a ticked Open GrainCraft Studio checkbox.

## 0.81 (not yet released)

- **An ARM64 Windows installer.** Each release carries an ARM64 Windows MSI beside the x64 one,
  with `-x64` or `-arm64` in each MSI's name.

## 0.80 (not yet released)

- **A Star of David and diamonds.** "Start from a picture" drops the five-pointed star: Stars
  becomes Diamonds, a field of small diamonds, and A Star of David (19 × 21 cells) takes the star's
  place. Its Finer switch draws it in 25 × 29 smaller cells, with a warning of about how many
  pieces that is to glue up. On a board too small for its cells to stay 1/4" or more, the switch,
  or the whole card, is disabled and says why.

## 0.79 (not yet released)

- **Paint mode explains its controls.** Hovering Brush, Fill, Pick, the two mirrors, Pictures… or
  the zoom buttons shows a tooltip saying what it does, with the key for Brush (B), Fill (F) and
  Pick (I).

## 0.78 (not yet released)

- **A pixel grid can start from initials.** "Start from a picture" has two more cards: Initials,
  with a field for up to three letters, and Initials and a heart, with a field for each letter,
  side by side below the pictures. Each card's thumbnail follows the typing, fitted to the board in
  the grid's woods. The fields keep only the letters A to Z, upper-cased (a one-letter field takes
  the newest letter typed), and Apply waits until the card has every letter it needs. Picture
  thumbnails no longer show faint seams between small cells.

## 0.77

- **Initials pictures, in core: a letter font and two motifs.** `initialsMotif` draws up to three
  typed letters in a 5 x 7 blocky face, and `initialsAndHeartMotif` draws one letter, a heart and
  one letter, both as single motifs that `fitMotif` fits to the board. Anything that is not
  `A` to `Z` is dropped and extra letters are cut. Nothing in the app uses them yet.

## 0.76

- **A pixel grid can start from a picture.** A Pictures… button in the grid's settings, and a
  Pictures button in the paint toolbar, open "Start from a picture": a heart, hearts, a star, stars
  and an anchor, each shown in the grid's woods at the board's size. Applying one replaces the
  painting as one undo step, keeps every wood in the palette, and adds a second wood to a
  one-wood grid so the picture shows. While the board's size is outside the size range, the
  Pictures buttons are disabled; the size field says why.

## 0.75

- **Pixel grid pictures, in core: the motifs and their fitting.** A heart, hearts, a star, stars
  and an anchor are kept as hand-drawn motifs, and `fitMotif` fits one to a board's size and the
  grid's woods. A single picture gets the largest cell (never under a quarter inch) at which it
  fills within a twentieth of the most it can, up to four fifths of the board in its tighter
  direction, so it is large without needlessly small pieces; tiles keep cells near half an inch.
  The picture is centred with an even margin along the board, and the board's length stays inside
  its range. A grid with one wood gains a second so the picture shows. Nothing in the app uses it
  yet.

## 0.73

- **The window shows the GrainCraft icon.** The window and the taskbar no longer show the Java
  icon: the window uses the same end-grain board image as the .deb, kept as one compose resource.

## 0.72

- **The Issues tab has a badge whenever it lists anything to review.** It counts every card on the
  tab: errors, warnings, avoid issues, notes and the notes on how the pattern was fitted. The
  badge is red when an error, warning or avoid issue is among them and quiet when they are all
  notes.

## 0.71

- **A zoomed preview stays in its pane.** Zooming into the board no longer draws it, or its
  shadow, over the design pane beside it or past the window's edge.

## 0.70

- **Guide tables line up.** Each number column of a table (strip, row, panel, parts) is as wide
  as its widest cell in every row and the header, so every column starts at the same place all
  the way down, also past strip 9.
- **The guide speaks of one panel as one.** A narrow chevron or a small basketweave keeps "the
  slices of panel 1" in one stack without "each panel's" of a single panel; a small cubes band
  dry-fits "the band's pieces"; and a glue-up dry-fits against "the table" when it has one, or
  "the tables" beside panels of a single strip.
- **Flatten stages of basketweave and chevron name their panel**, as "Flatten panel 1".
- **Large diagrams no longer hold up the app.** Labels are placed off the main thread, and the
  placer checks each label only against what is near it, so a 96 × 144 pixel grid's glue-up is
  placed in about 20 ms instead of about 300 ms, each time the window is resized.
- **No scrollbar for a sliver.** A drawing only a few dp too wide at the smallest scale, such as
  A's arrangement in the Build tab, is fitted to the pane a little under that scale.

## 0.69 (not yet released)

- **The docs describe the readable build guide.** The README, the code tour, the roadmap (finger
  grips and rubber feet wait for the 3D viewer, since they need dimensions, a view and real routing
  steps) and the readability plan's status notes cover the tables, panel names, placed labels and
  the Build, Lumber, Issues tabs. No behaviour changes.

## 0.68 (not yet released)

- **The editor's results tabs are Build, Lumber, Issues, and the editor opens on Build.** The
  build guide is what most people come for, so it comes first, and a window too narrow for three
  panes lists Preview, Build, Lumber, Issues. The Issues tab shows a badge with the number of
  warnings and errors, so a warning is still seen while Build is open; notes about how the pattern
  was fitted are not counted.

## 0.67 (not yet released)

- **Build diagrams in the app are readable at the Build tab's width.** Their labels are drawn at
  the app's small label size however much the drawing is scaled down, instead of shrinking with
  it, and placed apart as the shop packet places them. The drawing is fitted to the pane, but
  never below 15 dp an inch, where the labels would dwarf the pieces; a wider drawing shows a
  scrollbar under it rather than being cut off.
- **The tumbling cubes bevel-rip drawing stacks its blanks.** The Hard Maple blank is drawn under
  the Black Walnut blank instead of beside it, with more room between the measurements, and
  "Cut 1" is written under the first cut's foot, so the drawing fits a narrow pane and every
  measurement sits right by its line, in the app and the shop packet.
- **Labels keep clear of more, in the app and the shop packet.** A label no longer sits on a
  measuring line, its end ticks or a cut line, keeps half a gap from the next label, and may sit
  above or left of the drawing, which grows to hold it. A label with no room beside what it names
  goes on a line above the drawing when that is in its top half, else below, and its thin leader
  keeps off the wood, other measurements and labels, sliding along that line or running round the
  drawing's side, so no leader reads as a cut. A caption under the drawing that moves takes no
  leader.

## 0.66 (not yet released)

- **Labels in the shop packet's drawings no longer land on top of each other.** Each label is
  measured at the size the packet draws it (a fixed 11 px) and placed apart from the other labels
  and from filled wood: a piece's name inside the piece when it fits, a measurement beside its
  line, and a note at its spot, moving above, below or past the end when that spot is taken, or
  onto a line under the drawing with a thin leader back to what it names. The drawing grows to hold
  them. A label on a dark wood is drawn in light ink. Long wood names in a drawing's legend now
  wrap.

## 0.65 (not yet released)

- **A diagram's species legend sits under the drawing in real text.** The glue-up and cubes band
  diagrams used to draw their legend inside the drawing at a guessed width per letter, so names
  could run into each other. The legend now travels with the diagram as data: the Build tab draws it
  as wrapping text under the drawing, and the shop packet writes it as a line of swatches after the
  drawing.

## 0.64 (not yet released)

- **The build guide says which panel each stage works on.** Where a panel is glued from pieces cut
  from another (basketweave's sticks, the chevron's staircase and columns), the crosscut is titled
  for the panel ("Crosscut panel 2 into slices") and squares its sub-panels by name, the flatten
  stages name the panels they flatten, the stage that cuts a panel up says it is used up and where
  its pieces go next ("This uses up sub-panels 1A and 1B: their sticks are glued into panel 2
  next."), and the glue-up says what the new panel is made from ("Panel 2 is glued from the 10
  sticks of panel 1."). The chevron's column rip is titled "Rip panel 2 into columns". Builds
  without panels made from panels read as before.

## 0.63 (not yet released)

- **The other long lists in the build guide are tables too.** Buy and mill lists the parts to mill
  as a table (count, wood, size, the panels it is for, and how to mill it, with "Face-glue in
  pairs." for a laminated part); one part stays a sentence. A chaotic board's rows are a table of
  row, turned and shift, a painted pixel grid's panels a table of panel, rows and turned rows, and
  the chevron's column slides a table of column and slide, with every measurement as before.

## 0.62 (not yet released)

- **Glue-ups list their strips as tables and dry-fit them.** A panel of two or more strips is a
  table (strip number, wood, width) under a sentence that gives its size, with strips numbered on
  across its sub-panels; a panel of one strip stays a sentence. Each glue-up stage now has its own
  dry-fit step pointing at its table (the tumbling cubes band and basketweave sticks have their
  own wording), and Prepare for glue-up no longer names an order: it starts "Have clamps and cauls
  ready before you open the glue." In the shop packet a numbered list that resumes after a table
  continues its numbering instead of restarting at 1.

## 0.61 (not yet released)

- **Guide steps can be tables.** A build stage's steps are now text or a table (an intro sentence,
  column headings and rows), shown in the Build tab as a ruled grid and in the shop packet as an
  HTML table, with every cell escaped and shown as written. No stage uses a table yet; the
  following changes turn the guide's lists into them.

## 0.60 (not yet released)

- **Suggest woods waits for the new pattern.** Right after a pattern or grain switch the last
  compile still had the old pattern's roles, so the dialog could pair them with the new pattern's
  woods and apply the wrong ones. The button is now disabled, and an open dialog closes, until the
  design as it is has compiled.
- **Trimmed side pieces are edge slivers, not thin strips.** On a board whose rows are shifted
  against its sides (brick, basketweave, chaotic, tumbling cubes), a piece the side trim cuts under
  1/8" is now an Info, "The trim leaves thin pieces at the board's sides.", with its width to the
  64th, instead of the warning "The narrowest strip is 0"". A chaotic board reports such a sliver
  once, by its rows, and a piece no wider than a micron is not reported at all. Examples A, B and
  C report what they did (nothing); a stripes board's thin outer strip still warns.
- **The preview keeps a painted grid's textures.** The texture cache holds up to 2^25 pixels
  instead of 256 textures, and the hover highlight is drawn on its own layer, so a hover no longer
  re-renders the thousands of textures a large grid has. On a 96 × 144 grid a redraw took
  130–260 ms, re-rendering all 10,465 textures; now a redraw renders none and a hover draws only
  the highlight.
- **A damaged pixel grid file no longer crashes the editor.** A grid whose cells do not match its
  size, or paint with a wood the palette lacks, shows why under Pattern and offers no Paint
  switch, grid size fields or Edit picture.
- Wording: a blade tilt reads "30°", not "30.0 degrees"; a sub-panel of one strip is glued "from
  strip 2", not "from strips 2–2" (sticks likewise). No golden changed.

## 0.59 (not yet released)

- **Phase 2a is complete.** Documentation only: the README, `AGENTS.md`, the code tour, the roadmap
  (phase 2 is now 2a, 2b and 2c) and the phase 2a plan's status notes describe the recipe engine,
  schema 2, the pattern picker, wood suggestions and the five new patterns (basketweave, pixel
  grid with its paint canvas, chaotic, chevron and tumbling cubes). `NOTICE` credits the Material
  Symbols icons. No golden changed.

## 0.58 (not yet released)

- **Tumbling cubes** has its own fields in the editor: the top, left face and right face as wood
  dropdowns with swatches (the lightest wood on top, the darkest on the right), Suggest woods, and
  the cube edge, with the compiler's message under it when the edge is out of range. Applying a
  suggestion keeps the three woods light to dark, top then left then right. New goldens:
  `editor_d_light` and `editor_d_dark` (example D); no other golden changed.

## 0.57 (not yet released)

- **Chevron** has its own fields in the editor: the stripe list as the stripes board has it (a wood
  and a width per strip, move, remove, Add strip and the presets, which size strips to the column),
  Suggest woods, the column width and the stripe angle as a field and a slider from 30° to 60°,
  one degree a step, that follow each other. An angle outside 30° to 60° shows why under the
  field and the slider rests at its nearest end; a strip count or width the compiler refuses shows
  under the strips. New goldens: `editor_e_light` and `editor_e_dark` (example E, 45°) and
  `editor_e2_light` and `editor_e2_dark` (example E at 30°); no other golden changed.

## 0.56 (not yet released)

- **Chaotic** has its own fields in the editor: the species as wood dropdowns with Remove and
  "Add species" (2 to 4), Suggest woods, the minimum and maximum strip width, the maximum row
  shift, the row height and **Reshuffle**, which draws the strips again with a new seed as one undo
  step (undo brings the old board back). A minimum above the maximum, or any value the compiler
  refuses, shows why under its field. New goldens: `editor_h_light` and `editor_h_dark` (example H,
  seed 42); no other golden changed.

## 0.55 (not yet released)

- **Painting a pixel grid.** A pixel grid's editor has a `Preview | Paint` switch above the centre
  pane (and Edit picture in its fields). Paint shows the grid as flat cells of each wood, laid as
  the preview lays the board, with Brush (click or drag), Fill and Pick, left-right and top-bottom
  mirrors, zoom and pan as in the preview (pan with the right or middle button), the hovered
  cell's row, column and wood, and a status line with the grid, cell size and live panel count.
  Keys B, F, I and 1 to 8 choose a tool or a wood while the canvas has focus. A stroke is one undo
  step and compiles once, when it ends, however long it takes.
- The pixel grid's fields: columns and rows (applied on Enter or leaving the field; dropping
  painted cells asks "Remove N painted cells?"; a hint under each says which way it runs, columns
  across the width and rows along the length), the palette as chips that choose the wood to paint
  with, Remove (a wood that cells use asks which wood replaces it) and Add wood (up to 8).
- Undo, redo or any palette change keeps the wood painted with inside the palette.
- New goldens: `editor_g_light`, `editor_g_dark`, `editor_g_paint_light` and
  `editor_g_paint_dark` (example G); no other golden changed.

## 0.54 (not yet released)

- **Basketweave** has its own fields in the editor: the cell's strips from first to last, each a
  wood dropdown with a Remove button, "Add strip" (which continues the alternation), Suggest woods
  and the cell size. A cell holds 2 to 5 strips, and the buttons stop there. New goldens:
  `editor_f_light` and `editor_f_dark` (example F, in their own `PatternParamsScreenshotTest`);
  no other golden changed.

## 0.53 (not yet released)

- The board preview draws every turned or mirrored cell exactly as the wood lies: a half-turned
  row of a checkerboard now shows its rings turned end for end, not mirrored, and every quarter
  turn and mirror of a cell draws its texture under that turn. End-grain cells of one strip share
  one texture frame however they are turned, so a quarter-turned cell shows the same rings as its
  strip's other cells. Each strip's texture is rendered once and drawn under each piece's turn.
  Goldens that changed, only by the turned rows' rings: `preview_a_raw`, `preview_a_oiled`,
  `preview_a_dimensions`, `editor_a_light`, `editor_a_dark`, `editor_a_build`,
  `editor_a_collapsed` and `editor_a_lumber`.

## 0.52 (not yet released)

- A new end-grain pattern, **Tumbling cubes**: rhombi of three woods (tops, left sides and right
  sides) that read as stacked cubes, with a cube edge from 1/2" to 2". It is built in one
  generation: the side woods are bevel-ripped at 30° from one blank each into parallelograms and
  the top wood into triangles, glued into a band that is flattened and crosscut, and every other
  row is shifted half a cube across so each row's triangles meet the next row's in the cubes' tops
  (with a glue line along each top, as the build makes it). A band too wide for the planer or the
  crosscut is split into sub-panels along a zigzag of piece edges. The build guide gives the tilt,
  the fence advance, the blanks' sizes and a closing check ("after 8 strips, the band should
  measure 13-55/64" (13.856")") to the 64th with the decimal, with diagrams of the blanks and the
  band; the cut list shows bevelled blanks the same way. The strips come off the far side of a
  blade tilted away from the fence, and each side wood's blank leaves 1" against the fence after
  its last cut, so the blade never meets the fence. The fit keeps the cube edge within its
  bounds on short boards, and a saw that tilts less than 30° is an error naming the rip. Tumbling
  cubes appears in the pattern picker and the new design dialog; for now its woods are set
  through Suggest woods (its own fields come next). Goldens that changed, only by the new chip:
  `new_design_light` and `new_design_dark` (the picker's new card is below the fold).

## 0.50 (not yet released)

- A new end-grain pattern, **Chevron**: columns of diagonal stripes, every other column turned
  over so the stripes meet in V's across the board, at an angle from 30° to 60°. It is built in
  two generations: the stripe panel's slices are glued as a staircase, each row shifted by whole
  stripe periods (which saves about half the wood of a rectangle cut on the angle), and the
  staircase is ripped along its length into columns that are glued along the board, each slid so
  its stripes meet its neighbour's. The build guide gives the staircase shift, row depth, fence
  settings, each column's slide and the end cuts to the 64th with the decimal, with diagrams of
  the staircase, the rip and the column glue-up. Chevron appears in the pattern picker and the new
  design dialog; for now its woods are set through Suggest woods (its stripes, column and angle
  fields come next). Splitting a wide panel into many sub-panels no longer tries every split, so a
  60" chevron panel splits at once; every split is unchanged. Goldens that changed, only by the
  new card and chip: `pattern_picker_light`, `pattern_picker_dark`,
  `pattern_picker_edge_light`, `new_design_light` and `new_design_dark`.

## 0.48 (not yet released)

- A new end-grain pattern, **Chaotic**: random-width strips of 2 to 4 woods (widths from 1/4" to
  2", drawn in sixteenths, never the same wood twice in a row), sliced into rows, each row turned
  180° or not and shifted up to 2" either way. The whole board follows from a saved seed through a
  fixed generator (SplitMix64), so a seed gives the same board on every platform and in every
  later version, and resizing a board keeps its existing strips and rows. The build guide lists
  each row's turn and shift, and the Issues tab notes rows whose shift leaves less than 1/4" of a
  strip at a trimmed side. Chaotic appears in the pattern picker; for now its woods are set
  through Suggest woods (its other fields and Reshuffle come next). Goldens that changed, only by
  the new picker card: `pattern_picker_light`, `pattern_picker_dark` and
  `pattern_picker_edge_light`.

## 0.46 (not yet released)

- The pixel grid's painting model, which the paint canvas will use: painting cells (with the
  left-right and top-bottom mirrors), flood fill, picking a species, resizing the grid (keeping the
  top-left), removing a palette species (its cells take another and keep their woods), and the live
  panel count. A drag is one undo step and so is a fill; picking changes no design. Nothing new
  shows on screen yet, and no golden changed.

## 0.45 (not yet released)

- A new end-grain pattern, **Pixel grid**: up to 144 × 144 square cells of at least 1/4",
  each painted with one of up to 8 woods, whose rows make a board 6" to 36" long. Neighbouring cells of one wood in a row are one strip,
  and rows painted alike (or as mirror images) share one panel, the mirrored rows turned 180°, so
  each distinct row is glued, flattened and crosscut once. A grid painted as a two-wood checker
  builds exactly like the checkerboard. The build guide lists the rows each panel makes ("Panel
  2: rows 2, 3, 7, 8, with rows 3 and 8 turned 180° end for end"), and the Issues tab notes a grid
  of more than 10 different panels. A new pixel grid starts as a walnut diamond on maple; Pixel
  grid appears in the pattern picker, and painting its cells comes later, so for now its palette
  is set through Suggest woods. The new-design dialog's pattern chips now wrap onto a second line
  and use the picker's names, so "Pixel grid" fits. Goldens that changed, only by the new picker
  card and the wrapped chips: `pattern_picker_light`, `pattern_picker_dark`,
  `pattern_picker_edge_light`, `new_design_light` and `new_design_dark`.

## 0.43 (not yet released)

- A new end-grain pattern, **Basketweave**: square cells of 2 to 5 strips (3/4" to 3" cells),
  every other cell turned so its strips run the other way. It is built in two generations: panel
  1 is glued from one group of strips per cell and ripped into sticks a cell square, then the
  sticks are glued into panel 2 with every other one turned 90° (in sub-panels narrow enough
  for your crosscut), sliced, and every other row shifted one cell. The build guide has a stage
  for ripping the sticks and one for gluing panel 2 flat with cauls and sanding it flush (it is
  never flattened, which would leave the turned cells short of square), with a diagram of the turned sticks, and the Issues tab reminds you to let
  the first glue-up cure fully before ripping it. A cut deeper than your saw's depth stops the
  build with the step named. Basketweave appears in the pattern picker; its parameter fields come
  later, so for now its woods are set through Suggest woods. Goldens that changed, only by the new
  picker card: `pattern_picker_light`, `pattern_picker_dark` and `pattern_picker_edge_light`.

## 0.42 (not yet released)

- A **Suggest woods** button under the pattern's wood fields (stripes, checkerboard and brick)
  opens a dialog with a row for each wood role showing its current wood and a **Pin** toggle, an
  **Include Caution woods** switch, and four suggested combinations. Each suggestion is a flat
  preview of your board in those woods, its woods with swatches, a short reason, and a note when a
  wood changes colour with age. A suggestion whose touching woods are too close in lightness is
  marked **Low contrast**. **More** adds the next four. **Apply** sets the woods and is one undo
  step. When the woods you pinned leave no wood that fits another role, the dialog says "No wood
  fits the woods you pinned" and asks you to unpin one. The button is disabled while the design
  cannot be built, since suggestions read the compiled board. The previews and the search run off
  the main thread. New goldens show the dialog in light and dark. Goldens that
  changed, only in the bottom of the design pane where the button now sits: `editor_a_light`,
  `editor_a_dark`, `editor_a_build`, `editor_a_lumber`, `editor_a_collapsed`, `editor_c_light`,
  `editor_c_dark`, `pattern_picker_light` and `pattern_picker_dark`; the preview, Build and Lumber
  areas are pixel-identical.

## 0.41 (not yet released)

- Internal: the engine behind a coming "Suggest woods" feature, in `core.palette`. It reads each
  wood's oiled colour as CIELAB, works out from the compiled board which wood roles touch and how
  much boundary they share, and proposes species per role that keep touching woods at least 20 L*
  apart and avoid clashing saturated hues, never offering a wood that is not suitable for the grain
  (or a Caution one unless allowed), a Janka spread over 1100 lbf, a colour-bleeding wood beside a
  much lighter one, or cubes out of light-to-dark order. Pinned woods are kept. There is no screen
  for it yet.

## 0.40 (not yet released)

- The pattern chips in the editor are replaced by a pattern card: a thumbnail of the board, the
  pattern's name and a **Change** button. Change opens a picker with a card for every pattern, each
  showing your design built in that pattern, in your woods and size, with a one-line description,
  grouped under "Edge or end grain" and "End grain only". On an edge-grain board the end-grain-only
  patterns are dimmed with the reason, and choosing one asks to switch the board to end grain.
  Your woods carry over to the new pattern, and the change (with the switch to end grain, if any)
  is one undo step. The cards are compiled off the main thread. The editor goldens changed only
  in the design pane (the chips became the card); the preview, Build and Lumber areas are
  pixel-identical. New goldens show the picker in light and dark.

## 0.39 (not yet released)

- Internal: designs are saved as schema 2. Schema 1 files still open and become 2 the next time
  they are saved; a file from a newer version is still refused and never overwritten. Patterns can
  be converted to each other keeping their woods and any size that means the same thing (checker
  cell, row height, brick height), ready for the pattern picker, and measurements that come from
  angles can be shown as the nearest 64th plus three decimals. Nothing you see changes yet.

## 0.38 (not yet released)

- The Shop screen has three new settings: the steepest blade tilt (45 degrees by default), the
  deepest cut your saw makes (3") and the minimum panel length (12"). A design that needs a cut
  deeper than the saw makes now says which step is too deep instead of giving a plan you can't
  cut, and panels shorter than the minimum are milled to it, the extra counting in the lumber you
  buy. Examples A, B and C are unaffected. An older shop profile file reads with the defaults.

## 0.37 (not yet released)

- Internal: the board preview draws from each piece's transform from its strip. Pieces that lie
  square to the board look exactly as before; a piece turned by any other angle is drawn from its
  strip's texture under its transform, ready for the patterns to come. Textures are cached by
  strip, finish and density. The layout's phase 1 leftovers (the strip index, turn flag and row
  shift) are gone.
- The preview's tooltip says "mortar" for every mortar piece, including the mortar between the
  bricks of a row, which it used to number as a strip.

## 0.36 (not yet released)

- Internal: the design compiler builds every board from its pattern's recipe. The pattern's
  builder fits it and writes the recipe, the engine runs it once, and the layout, cut list, lumber,
  build guide and warnings are all read from that run; phase 1's fabrication model and layout
  builder are gone. Examples A, B and C give exactly the same shop packet as before. The thin-strip
  warning now measures every piece on the board's face across its whole shape (triangle tips do
  not count) and names strips by their source strip, and the shop packet's board drawing draws a
  piece that is not a rectangle as its polygon. Phase 1's patterns look the same; the one change
  for them is that a brick board whose side trim leaves a piece under 1/8" now warns about it.

## 0.35 (not yet released)

- Internal: the build guide can be written from a recipe's shop steps: each run of steps becomes a
  stage (glue-ups, flattens, crosscuts, the arrangement by its rule, the final flatten and the
  trim), with exactly phase 1's stages, wording and diagrams for examples A, B and C. Both ways of
  planning share one copy of every sentence. Diagrams gain polygons, drawn in the app and in the
  shop packet's SVG, and the guide has stage kinds for ripping bevels and assemblies, unused so
  far. No visible change yet.

## 0.34 (not yet released)

- Internal: the domain gains generic readers of a recipe run: `layoutOf` lays out the finished
  board's face from the board assembly, and `cutListOf` lists the milled parts with the stock each
  is cut from. Both give exactly phase 1's layout, cut list and board feet for examples A, B and C.
  A layout piece also carries its source strip, texture seed, role and transform from the strip.
  No visible change yet.

## 0.33 (not yet released)

- Internal: the domain gains `core.patterns`, a recipe builder for each phase 1 pattern (stripes,
  checkerboard, brick) that fits it to the target size and writes its shop recipe with the same
  numbers as today's build. Panel splitting moves there too. The recipe engine's part guard rises
  to 500,000, above the largest board the pattern bounds allow. No visible change yet.

## 0.32 (not yet released)

- Internal: the domain gains `core.recipe`, a pattern described as shop steps (mill, glue, split,
  flatten, crosscut, rip, trim) on parts in the plane across the fibres, and the engine that runs
  them and checks every glue-up and the finished board. No visible change yet.

## 0.31 (not yet released)

- Internal: the domain gains `core.geometry`, convex polygons and 2D transforms in nanometres,
  the base for the phase 2a pattern recipes. No visible change yet.

## 0.25 (not yet released)

- Pattern sizes are bounded: strips and mortar 1/32" to 36", cells, bricks and row heights 1/4" to
  36". A typo such as a 1 mm cell or a 300" strip now shows an error instead of hanging the app or
  overflowing, and a design saved that way no longer stops the library from opening. A strip that
  scales below 1/32" to fit the width is an error too.
- A juice groove that does not fit the board is no longer drawn, and the Issues tab warns "The
  juice groove doesn't fit." Before, it closed the app; an oversized corner radius is clamped.
- A design file copied by hand in the designs folder shows as "Can't open" (its id does not match
  its file name) instead of crashing the library at start; import it to add it as a new design.
  A save never replaces a file holding another design.
- Library actions (new, rename, duplicate, delete, restore, import, export) that fail show
  "Couldn't <action>: <reason>" instead of closing the app, and an imported design whose id cannot
  name a file gets a new one.
- The library compiles its thumbnails off the main thread, and waits for typing in Shop (or other
  woods, profile and units changes) to stop before rebuilding them.
- The shop profile, settings and custom woods files carry `schemaVersion`. A damaged one, or one a
  newer version wrote, is kept as `<name>.unreadable-<time>.json` and you are told once, instead of
  being overwritten with defaults.
- The Lumber tab and the shop packet show the same cut list: Wood, Qty, Size (W × H × L), Mill
  from and Panels, with a legend for W, H and L. Laminated parts say "glued from two boards" and a
  part no stock fits says to laminate or buy thicker stock. The packet no longer calls a strip's
  height its thickness.

## 0.24 (not yet released)

- Export packet: saves the shop packet through a save dialog as `<design name> - shop packet.html`
  and then offers "Open in browser", from which you print it or save it as PDF.
- A file that cannot be written (a full disk, a read-only folder), from Export packet or the
  library's Export file, shows "Couldn't save" with the reason instead of stopping the app.
- Keyboard shortcuts: Ctrl+N new design (from anywhere), Ctrl+Z undo, Ctrl+Shift+Z or Ctrl+Y redo,
  Ctrl+P export the shop packet, and Ctrl+F to search woods.
- Closing the window writes the open design and the window's place first, giving each up to 5 s.
  The window's place is written through the same queue as Settings changes, so neither overwrites
  the other.
- The `.deb` installs "GrainCraft Studio" in the Graphics menu with its own icon, a maintainer and a
  description.
- README, AGENTS.md and the code tour describe the finished phase 1 app.

## 0.23 (not yet released)

- Design editor: opening a design shows its parameters on the left (grain, finished size, pattern
  with a strip list, presets and row height, checkerboard or brick woods and sizes, and edge
  details), the board preview in the centre with a dimensions toggle and an error card when the
  design can't be built, and Issues, Build and Lumber tabs on the right. Below 1200 dp the right
  pane becomes tabs beside the preview. The top bar renames the design and has the save status,
  undo and redo, Raw / Oiled and Export packet (export itself comes later).
- Build guide diagrams are drawn in the app, scaled to fit and scrolling sideways when that would
  make their labels too small to read.
- Leaving the editor (back or the rail) writes the last change first. Typing into a field is one
  undo step, however many keys were pressed.

## 0.22 (not yet released)

- Board preview (no editor screen yet): the finished board drawn piece by piece with each
  species' grain texture in raw or oiled tones, rounded corners, a juice groove, a soft shadow and
  glue lines. End-grain cells cut from the same strip show the same rings, mirrored in rotated
  rows. Zoom from 1/4 to 8 times with the scroll wheel or buttons, pan by dragging, fit to view,
  a hover tooltip with species, strip and slice, and a dimensions label with the target in
  brackets when it differs. Textures are cached at power-of-two densities.
- Grain textures: end-grain rings are much stronger and wider apart, with a crisp latewood band,
  a slightly lighter earlywood on dark woods and a pith just outside the piece, so rings read as
  clear arcs on a whole-board view. Latewood tones are now 0.68 of the base (pores 0.52).

## 0.21 (not yet released)

- Editor view model (no screen yet): edits with 100 steps of undo and redo, a compile 150 ms after
  the last change and whenever the woods, shop profile or units change, and an autosave 1 s after
  the last change that bumps the revision and embeds a copy of each custom wood the design uses.
  Switching a checkerboard or brick design to edge grain asks first and then starts from the
  default stripes. A failed save shows an error and is retried on the next edit or on close.

## 0.20 (not yet released)

- Woods screen: a searchable list of the 26 built-in and the custom species with raw and oiled
  swatches, Janka, pore type, Edge and End rating chips, flag icons for oily, bleeds and irritant,
  expandable reasons and notes, and the filters Recommended only, Hide not suitable and Custom.
- Custom woods: add, edit and delete with a computed rating (shown live), hex colours with a live
  swatch, and an override that needs a reason. Saved in `custom-woods.json`.
- Shop screen: every shop profile field in cards (Saws, Planer and sander, Flattening, Allowances,
  Lumber) with help text, saved at once, and "Reset to defaults" with a confirmation.
- Library thumbnails are rebuilt when the woods or the shop profile change.

## 0.19 (not yet released)

- Designs library: a grid of cards with a flat top-view thumbnail, name, size, pattern, grain and
  last edited date. New design dialog (name, grain, pattern, size presets or custom), Import and
  Export of `.graincraft.json` files, rename, duplicate, and delete with an Undo snackbar. Files
  that cannot be read show as "Can't open" cards. The trash is purged once at start. Opening a
  design shows a placeholder until the editor is built.

## 0.18 (not yet released)

- App shell: a navigation rail with Designs, Woods, Shop and Settings (the first three are
  placeholders for now), `AppGraph` for the platform services (`WorkspaceStore`, `FileDialogs`,
  `ExternalBrowser`, clock, id source), and `LocalUnitFormatter` for the chosen units.
- Settings: units (Imperial / Metric) with an example length, fraction precision (1/16" or 1/32"),
  theme (System / Light / Dark), the data folder with "Open folder", and About with the version
  generated from `version.properties`. Changes are saved to `settings.json` at once.
- The window opens at 1280 × 800 (minimum 1024 × 700) and remembers its position and size; a saved
  position that is on no current screen is ignored.
- Shop (saw) and Woods (tree) rail icons redrawn so they read clearly at 24 dp. Screenshot goldens
  for Settings in light and dark.

## 0.17 (not yet released)

- Workspace storage: `WorkspaceStore` with a file implementation under
  `$XDG_DATA_HOME/graincraft-studio/` (default `~/.local/share/graincraft-studio/`). Designs,
  a 30-day trash, shop profile, custom woods and `AppSettings` are written atomically (temp file,
  then rename). Unreadable or newer-version design files are listed with a reason and never
  overwritten, and trash and restore never replace an existing file.

## 0.16 (not yet released)

- App theme: `GrainCraftTheme(dark)` with warm wood-toned light and dark colour schemes (every
  role set), shapes, `Spacing`, a type scale in bundled Noto Sans (SIL OFL, licence beside the
  fonts), and rating colours through `LocalRatingColors`. Twenty-six Material Symbols vector
  icons. `ThemeTest` checks contrast, minimum text sizes, the bundled font, icon loading, and that
  screens use no colour or font-size literals.

## 0.15 (not yet released)

- Shop packet: `ShopPacketExporter` builds one self-contained, print-friendly HTML page with the
  board drawing in species colours, issues, shopping list, cut list, every build stage with its
  diagram, and the shop settings used. User text is escaped and every length goes through the
  unit formatter.

## 0.14 (not yet released)

- Grain textures: pixel textures for the 2D preview. End grain shows noise-warped growth rings
  around a pith outside the piece, with pore dots for ring-porous and semi-ring woods; long grain
  shows fine wavy lines along the board. Cells cut from one strip share a seed, so their rings
  match, and a mirrored render flips them left to right. Output is identical on every platform.

## 0.13 (not yet released)

- The build guide and the design compiler. A design compiles in one pure step into its fitted
  size, panels, layout, cut list, lumber, warnings and a numbered guide of the stages it needs:
  buying and milling, preparing (an acetone wipe for oily woods, prompt squeeze-out wiping for
  woods that bleed), gluing and flattening the panels, crosscutting, arranging and gluing the
  slices, flattening (always warning that end grain never goes through a planer), trimming, edge
  details in a safe order, and finishing, with feet last. Glue-up, crosscut and arrangement
  diagrams are drawn as plain SVG. A design that cannot be built lists every unknown wood, or the
  first other problem, as a plain sentence. A design's own custom woods are used even when they
  are missing from the woods list.

## 0.12 (not yet released)

- Woodworking warnings: species rated Caution or Not suitable for the board's grain, a Janka
  spread over 1100 lbf, oily woods, a colour-bleeding wood beside a lighter one, strips or mortar
  lines under 1/8", and end-grain boards thinner than 1-1/4". They are listed worst first and
  never block anything.

## 0.11 (not yet released)

- The cut list and lumber: every milled part with its species, count, size, the nominal stock it
  comes from, the thickness it is planed to and the width it is ripped to, with identical parts
  merged. Wide edge-grain strips are laminated from two boards, thin strips are ripped from thick
  stock when that takes less lumber, and parts too thick for any stock say so. Board feet per
  species include kerf and milling waste, shown to 0.1 BF with a total.

## 0.10 (not yet released)

- Laying out the finished board: every piece on its face as a rectangle in board coordinates, with
  its species, fibre direction, the panel-1 strip it came from, its slice row, and whether that row
  is rotated or shifted. Rows are centred on the board and trimmed to the finished size; wide
  edge-grain strips show as two laminated pieces.

## 0.9 (not yet released)

- Turning a fitted pattern into a build: the long-grain panels (edge-grain board, end-grain panel 1
  and the brick mortar panel) with milled strip widths, heights and lengths, split into sub-panels
  where a tool is too narrow; slice thickness and counts; and the rows of the final glue-up, with
  checkerboard rows rotated and brick rows shifted as whole rows.

## 0.8 (not yet released)

- Choosing the long-grain flattening tool (planer, drum sander, or the end-grain method) and
  splitting panels that are too wide into sub-panels at strip boundaries: fewest sub-panels, then
  the smallest widest, then the widest narrowest, then the leftmost boundaries. Mortar panels split
  into equal parts.

## 0.7 (not yet released)

- Fitting patterns to the target size: stripe widths scale to the board width with the rounding
  remainder on the widest strip, checkerboards keep square cells on an even column count and report
  the actual length, bricks fill the length exactly. Size and grain-mode checks return a
  `CompileError`.

## 0.6 (not yet released)

- Board designs and the shop tool profile: stripes, checkerboard and brick patterns, edge
  treatments, stripe presets (uniform, alternating, mirror, Fibonacci, pinstripe), and versioned
  JSON files that refuse a design from a newer schema.

## 0.5 (not yet released)

- The wood catalog: 26 built-in species with Janka hardness, raw and oiled tones, pore type, oily,
  colour-bleeding and irritant flags, and edge- and end-grain cutting-board ratings with reasons.
  Custom species are rated by rule, and the worst rule wins.

## 0.4 (not yet released)

- Lengths stored as exact nanometres, a forgiving length parser (`1-3/4`, `¾`, `44,5 mm`), the unit
  formatter for 1/16, 1/32 and millimetre display, and lumber nominal sizes with board feet.

## 0.3 (not yet released)

- The Gradle build: modules `:core` (JVM and Wasm) and `:app` (Compose Desktop), ktfmt, detekt with a
  ban on Java imports in shared code, Kover coverage gate, Roborazzi screenshot checks and a `.deb`
  package. The app opens an empty "GrainCraft Studio" window.
