# Phase 5 design: the Android app

The [roadmap](../roadmap.md) had phase 5 as the full app on Android. The owner narrowed it: boards
are designed on the desktop, and the phone or tablet is for the shop.

Calls marked *(My call)* were made while writing this up, not decided by the owner.

## Intent

The owner carries a phone in the shop, and would also use a tablet there. They build from
**printed** instructions, so the app is not something to follow step by step at the saw. It is for:

1. **The lumber.** Standing at the rack with a board in hand: look it up, add it, cut it into
   leftovers, or ask whether it is worth keeping.
2. **The boards.** Browse the designs, look at one, and choose one to build.
3. **Printing.** Print the chosen board's shop packet from the phone.

## Goals

- The Lumber, Shop, Woods and Settings screens in full.
- The designs, and for each its preview, build guide, lumber and issues, to look at.
- Printing the same shop packet the desktop makes.
- A layout for a phone held in one hand, and one for a tablet that shows a list and the selected
  board or piece side by side.
- The same boards, shop profile, woods and rack as the desktop, through
  [phase 6's storage](../phase6/phase-6-storage-design.md).

## Non-goals

- Creating or editing boards.
- Renaming, duplicating or deleting boards. *(My call: the phone then cannot change a design by
  accident.)*
- Shop extras for the guide, such as ticking off steps or keeping the screen on.
- Camera capture, which stays with phase 4.
- A board foot calculator and a fraction calculator. The owner wants these later; see "Later".
- Google Play.

## Anti-goals

- A second copy of the build math, or of a screen the desktop already has.
- Hand-made widgets, icons or gestures where Material 3 or Compose has one.
- A release whose cut sizes or pencil labels can disagree with the desktop's.
- A signing key, password or client id in the repository.

## When it is released

The first release **waits for phase 6**. The owner chose this: the build guide is worked out from
the shop profile, and labels are handed out from the rack, so an app with its own copies of both
would give wrong cut sizes and duplicate labels.

Until then the app is built and tested against files on the device. It can be tried by importing a
design file exported from the desktop. A design carries its own custom woods, but not the shop
profile, so in these trial builds the cut sizes follow the profile set on the phone.

## Approaches considered

1. **Shared screens in an Android layout of its own (chosen).** Lumber, Shop, Woods, Settings and the
   Build, Lumber and Issues tabs are the desktop's composables, made to fit narrow widths. Android
   has its own navigation and its own view-only board screen. A change to the rack reaches both
   apps, and the desktop's layout is left alone. The cost is two navigation shells, and shared
   screens that must work at both widths.
2. **One adaptive app everywhere.** One shell, with editing switched off on Android. It would
   rebuild a desktop layout that works while other changes to it are open, and "no editing" would
   become a switch every screen has to respect.
3. **Separate Android screens on `:core`.** Every screen written and changed twice.

The owner chose 1. It leaves 2 open for later.

## Screens

Everything below is a published Compose component. Icons are Material Symbols Outlined, as in the
rest of the app.

| What | Component |
|---|---|
| Destinations: Designs, Lumber, Shop, Woods, Settings | `NavigationSuiteScaffold`: a bar at the bottom on a phone, a rail on a tablet |
| Moving between screens, and back | Navigation 3's `NavDisplay` |
| List beside detail on a wide screen | `ListDetailSceneStrategy` (Material 3 Adaptive) |
| Screen frame | `Scaffold`, `TopAppBar`, `SnackbarHost` |
| A board's tabs | `PrimaryTabRow`, as in the desktop editor |
| Adding a piece | `FloatingActionButton` |

Side by side starts where Material 3 Adaptive starts it, at a window 840 dp wide. A narrower window,
such as a tablet held upright or in split screen, shows one screen at a time.

```
 Phone                          Tablet
┌──────────────────────────┐   ┌──────┬────────────────┬────────────────────────────┐
│ Designs         [Import] │   │ Dsgn │ Designs [Impt] │ Walnut end grain   [Print] │
├──────────────────────────┤   │ Lmbr │ ┌────────────┐ │ Preview Build Lumber Issues│
│ ┌──────────────────────┐ │   │ Shop │ │  picture   │ │ ───────                    │
│ │       picture        │ │   │ Wood │ │ Walnut...  │ │                            │
│ │ Walnut end grain     │ │   │ Sett │ └────────────┘ │         the board          │
│ │ 18 x 12 x 1-1/2      │ │   │      │ ┌────────────┐ │                            │
│ └──────────────────────┘ │   │      │ │  picture   │ │                            │
├──────────────────────────┤   │      │ │ Cherry...  │ │ [Dimensions]    [-][+][fit]│
│ Dsgn Lmbr Shop Wood Sett │   │      │ └────────────┘ │                            │
└──────────────────────────┘   └──────┴────────────────┴────────────────────────────┘
```

### Designs

The library's grid of cards, one column on a phone, without New design and without the cards' menu.
**Import** stays in the top bar and opens Android's file picker. The empty library's text drops
"Start a cutting board" and its New design button: "No designs yet", "Import a design file."

### A board

`TopAppBar` with back, the design's name and **Print**; then the tabs Preview, Build, Lumber and
Issues, with the count badge on Issues as on the desktop.

- **Preview** is the desktop's `BoardPreview` with its zoom buttons, Raw or Oiled, and the
  Dimensions chip. Two fingers zoom and one finger pans (Compose's own transform gestures). Pressing
  and holding a piece shows what hovering shows on the desktop, which is how Material tooltips work
  by touch.
- **Build, Lumber and Issues** are the desktop's tabs. Wide step tables and diagrams scroll
  sideways, as diagrams do today.
- Side by side, back is not shown, and the pane says "Choose a design" until one is chosen.
- A design that does not compile shows its errors as on the desktop, and Print is disabled.
- A design that disappears while open, for example trashed on another device, returns to the list.

The board screen reads a design and compiles it off the main thread. It has no way to save one.

### Printing

Print builds the packet with `ShopPacketExporter` and hands it to Android's print screen through a
[`WebView` print adapter](https://developer.android.com/training/printing/html-docs), which also
offers "Save as PDF". The packet has no scripts and loads nothing, so the `WebView` has JavaScript
and network access off.

Checked on an Android 15 emulator with a chevron board and a tumbling cubes board, each saved as a
PDF: every diagram and table is drawn, and a stage (`break-inside: avoid`) splits only when it is
longer than a page. Android adds no page margins as a browser does, so the Android printer adds half
an inch.

### Lumber

The phase 2c screen, with these changes when the window is under 600 dp wide:

- Search takes the full width, with the wood filter and Show removed under it.
- A row is a two-line `ListItem`: label and wood, then size, place and board feet, with the warning
  mark at the end.
- Add is a `FloatingActionButton`. Check a piece and Review are in the top bar.
- Add, Edit, Cut and Check a piece open as screens with the dialogs' own fields and texts, because
  nine fields and a keyboard do not fit in a dialog on a phone.

Selecting a piece opens its details as a screen, or beside the list on a wide window. The desktop
keeps its dialogs.

### Woods, Shop and Settings

The same screens. Fixed widths, such as Woods' 320 dp search field, become "at most" widths, and top
bar buttons that do not fit become icon buttons with the same names. Settings has no **Open
folder**, because Android keeps the app's files where no file manager can show them. Phase 6's
Storage card says "This device only" in place of "This computer only". *(My call.)*

### Android behaviour

- Content is drawn edge to edge, with the insets Material's components already apply.
- Rotating, resizing or splitting the window keeps the open screen, tab and typed text.
- Leaving the app while a field is being edited saves the field, as leaving the field does. Android
  can end an app in the background without warning.
- The colours are the app's own theme, not the phone's wallpaper colours. *(My call: the rating
  colours are chosen to go with it.)*

## The parts

| Part | Where | What it does |
|---|---|---|
| `:core` | Gains an Android target | Nothing changes in the code |
| Shared screens | `:app` `commonMain`, as today | Fit both widths |
| Viewer shell and board screen | `:app` `commonMain`, new `app.viewer` | Android's navigation and view-only board |
| File store | `:app`, a source set shared by desktop and Android | `FileWorkspaceStore`, moved out of `desktopMain` |
| Platform services | `:app` `androidMain` | File picker, printing, bitmaps |
| `:androidApp` | New module | The activity, manifest, icon, signing and packaging |

- The separate `:androidApp` module is [what current Android tooling
  requires](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html):
  from Android Gradle plugin 9, a multiplatform module cannot itself be the Android application. The
  shared modules use `com.android.kotlin.multiplatform.library`.
- The viewer is in `commonMain`, not `androidMain`, because every component it uses is also
  published for the desktop. Its phone and tablet layouts are then tested and photographed by the
  existing desktop test tools, without an emulator.
- The file store keeps its rules, and its files keep their names and formats, so phase 6 syncs them
  the same way. They live in the app's private folder.
- Android's own backup is on, without the sign-in and sync state, so a new phone does not begin from
  another device's idea of what is synced. *(My call.)*

### Versions

- Android Gradle plugin **9.4.1**, the newest that [Kotlin 2.5.0 lists as
  supported](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html).
- Material 3 Adaptive 1.3.0, its navigation suite 1.9.0 and Navigation 3 1.2.0, in JetBrains'
  builds, which Maven Central has for both Android and desktop. The suite stays at the version of
  the Material 3 that Compose Multiplatform brings, because a newer one raises it on the desktop.
- **Android 10 (API 29) or newer.** It covers devices from about 2019 on, and the owner's
  phone and tablet both run it.

## Getting it onto the phone

A **signed APK on each GitHub release**, beside the `.deb` and the MSIs. *(My call: it is how the
other packages are delivered.)* Google Play was not chosen: a new personal account must first run [a
closed test with at least 12 testers for 14
days](https://support.google.com/googleplay/android-developer/answer/14151465).

- **The signing key** is made and kept by the owner, with a copy in GitHub Actions secrets. Android
  only updates an app signed with the same key, and phase 6's Google sign-in is registered to it, so
  losing it means uninstalling and starting again. Pull requests are built with a debug key.
- **Developer verification.** Google is extending
  [developer verification](https://developer.android.com/developer-verification/guides) to all apps
  on certified Android devices in 2027, downloads included. Before the release the owner registers
  the app's name and key. A free account covers up to 50 devices, each approved by its user; a $25
  one has no such limit. Without either, installing needs Android's advanced steps or a cable.
- The application id is `com.gindin.graincraft`. It can never change after the first release.
- `versionCode` is `major × 1000 + minor` of `versionName`, so 0.95 is 95 and 1.0 is 1000.

## Testing

- **Viewer and shared screens:** UI tests and Roborazzi goldens on the desktop JVM at a phone size
  (411 × 891 dp) and a tablet size (1280 × 800 dp), light and dark. The existing desktop goldens do
  not change.
- **View-only:** a test that no control on the Designs or board screens saves, renames or trashes a
  design.
- **File store:** its existing tests run unchanged.
- **On Android:** a few tests on an emulator for what only Android can show: the app starts, a
  design is imported and survives a restart, rotation keeps the open board, and Print produces a
  document.
- **By hand, once, on the owner's phone and tablet:** print a board with tables and diagrams and
  compare it with the desktop's packet.

`./scripts/ci.sh`, and so the required `verify` check, also builds the debug APK and runs Android
lint. The emulator tests are a separate job that is not required, because emulators on CI runners
fail for reasons of their own. *(My call.)*

## Later

- **Shop calculators:** board feet, and arithmetic with fractions. Material allows at most five
  destinations in a navigation bar and all five are used, so these need a place inside one of them,
  most likely Shop. `Length`, its parser and board feet are already in `:core`.
- Camera capture (phase 4), QR labels for the rack, and boards made on a tablet.

## Left to the builder

- Names of internal types and files not fixed above.
- Which top bar buttons become icons on a phone, and which existing Material Symbols they use.
- The compile and target SDK versions: what Compose 1.13 and the Android Gradle plugin ask for.
