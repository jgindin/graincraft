# Phase 5 Implementation Plan: the Android app

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`)
> syntax for tracking. When a task is finished, add a **Status:** line under its heading saying what
> was done and where it differs from the steps.

**Goal:** A phone and tablet app for the shop: the Woods, Rack, Shop and Settings screens in full,
and the designs to look at and print, without creating or editing boards.

**Architecture:** `:core` and `:app` gain an Android target; a new `:androidApp` module packages
them. A view-only shell and board screen live in `:app`'s `commonMain` (`app.viewer`), so the
desktop test tools cover them at phone and tablet sizes. The desktop keeps its own shell.

**Tech Stack:** as today, plus Android Gradle plugin 9.4.1, Material 3 Adaptive 1.3.0, the Material
3 adaptive navigation suite 1.9.0 and Navigation 3 1.2.0.

**Spec:** [phase-5-android-design.md](phase-5-android-design.md). Where they disagree the design
wins.

## Global Constraints

- Everything in `AGENTS.md` binds: no `java.*` in `commonMain`, Material 3 components and Material
  Symbols only, a `testTag` on every interactive element, ktfmt and detekt with no suppressions,
  test first, every new test mutation-checked.
- **The Android app never writes a design**, except one the user imports.
- **The desktop app does not change:** its existing goldens pass without being re-recorded.
- **No text is invented.** A screen uses the desktop's words, or the design's. Where a new sentence
  is needed that neither has, the PR lists it for the owner.
- **No keystore, password or client id is committed.** Pull requests build with the debug key.
- Application id `com.jaygindin.graincraft`; `minSdk` 29; `versionCode` = major × 1000 + minor.
- **Nothing is published to GitHub releases for Android before Task 8.**
- **Version control:** `jj`, one commit and one PR per task on its own bookmark, "Rebase and merge".
  A PR that changes a shipped app bumps `versionName` by 0.01 from `main` and adds a `CHANGELOG.md`
  entry; a PR that changes only the unreleased Android app or the build does not bump it.

## Review Focus

1. **Android ends the app while a saw kerf is half typed:** the kerf is saved. Test:
   `ViewerLifecycleTest.leavingTheAppSavesTheFieldBeingEdited` (Task 5).
2. **A finger rests on the preview and lifts:** the piece's tooltip does not stay stuck, as it would
   with the mouse code, which only hides it when the pointer leaves. Test:
   `BoardPreviewTouchTest.tooltipGoesAwayWhenTheFingerLifts` (Task 2).
3. **Print is pressed twice, or the board is closed while Android is still rendering it:** one print
   job, and no crash. Test: `PrintPacketTest.secondPressWhilePrintingDoesNothing` (Task 3).
4. **Android 10 runs a Java call added later** (`Files.readString` needs a newer Android): lint's
   `NewApi` check fails the build (Task 1), and an emulator test reads and writes files (Task 7).
5. **The tablet is turned while a board is open:** the same board and tab stay open. Test:
   `ViewerShellTest.boardStaysOpenWhenTheWindowChangesShape` (Task 5).

## Order and what blocks what

| Task | Needs |
|---|---|
| 1. Android build | Nothing |
| 2. View-only board | Task 1 |
| 3. Printing | Task 1 |
| 4. Shared file store | Phase 2c on `main`, which adds to the same file |
| 5. Shell and shared screens | Tasks 2 and 4, and the number field PRs (#116, #117) on `main` |
| 6. Rack on a phone | Task 5 |
| 7. Packaging and emulator tests | Tasks 3 and 5 |
| 8. Storage and the first release | Task 7 and phase 6 on `main`; the owner's keys |

---

### Task 1: The Android build (bookmark `android-build`)

**Status:** Done, in jgindin/graincraft#123. As planned, plus one thing the plan missed:
`androidResources { enable = true }` in `:app`, without which the app has no icons and crashes on
the first one it draws.

**Files:** modify `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts`,
`gradle.properties`, `core/build.gradle.kts`, `app/build.gradle.kts`, `scripts/ci.sh`, `AGENTS.md`,
`docs/CODE-TOUR.md`; create `androidApp/build.gradle.kts`, its `AndroidManifest.xml` and
`MainActivity.kt`, and in `app/src/androidMain/` `AndroidArgbImageFactory.kt` and
`ScrollIndicator.android.kt`.

**Interfaces (produced):** `object AndroidArgbImageFactory : ArgbImageFactory`; the Gradle tasks
`:androidApp:assembleDebug` and `:androidApp:lintDebug`.

- [ ] **Step 1:** add `com.android.application` and `com.android.kotlin.multiplatform.library` 9.4.1
  to the catalog. Give `:core` and `:app` an Android target (`namespace`
  `com.jaygindin.graincraft.core` and `.app`, `minSdk` 29, `compileSdk` as Compose 1.13 requires,
  JVM target 17 for Android only). The desktop stays on Java 25.
- [ ] **Step 2:** the Android versions of what `commonMain` expects: `HorizontalScrollIndicator`,
  which draws nothing because Android has no desktop scrollbar, and the bitmap factory
  (`Bitmap.createBitmap(argb, width, height, ARGB_8888)`).
- [ ] **Step 3:** `:androidApp` with one activity: `enableEdgeToEdge()` and `GrainCraftTheme` around
  the existing `PlaceholderScreen`, until Task 5.
- [ ] **Step 4:** `./gradlew :androidApp:assembleDebug :androidApp:lintDebug`, then install on an
  emulator and look at it.
- [ ] **Step 5:** add both tasks to `scripts/ci.sh`, and check that the Windows and Linux packaging
  jobs still configure. Run all of `./scripts/ci.sh`: every existing test and golden passes
  unchanged. Commit.

### Task 2: The view-only board (bookmark `board-viewer`)

**Status:** Done, in jgindin/graincraft#126. `BoardViewModel` takes a `load` that already knows its
design, so it has no `id`. The finish and Dimensions controls are in a row above the board, because
they covered it on a tablet. The size label moves above the zoom buttons where the two do not fit
side by side; that changes the desktop too, so the PR bumps the version.

**Files:** create in `app/src/commonMain/.../app/viewer/`: `BoardViewModel.kt`, `BoardScreen.kt`;
modify `ui/preview/BoardPreview.kt`, and `ui/editor/ResultsPane.kt`, whose functions stop needing
`EditorState`; tests in `app/src/desktopTest/.../app/viewer/`.

**Interfaces (produced):**

```kotlin
sealed interface BoardUiState {
  data object Loading : BoardUiState
  data object Gone : BoardUiState
  data class Ready(val design: BoardDesign, val compile: CompileResult, val woods: Woods) : BoardUiState
}
class BoardViewModel(
  id: String,
  load: suspend (String) -> BoardDesign?,
  woods: StateFlow<Woods>,
  profile: StateFlow<ShopProfile>,
  formatter: StateFlow<UnitFormatter>,
  compileDispatcher: CoroutineDispatcher,
) : ViewModel() { val state: StateFlow<BoardUiState> }

/** [onBack] is null when the list shows beside the board. */
@Composable fun BoardScreen(viewModel: BoardViewModel, onBack: (() -> Unit)?, onPrint: () -> Unit)
```

`BoardViewModel` is given a way to load a design and none to save one.

- [ ] **Step 1: `BoardViewModelTest`:** compiles off the main thread; compiles again when the woods,
  profile or units change; a missing design is `Gone`; a design that does not compile is `Ready`
  with its errors.
- [ ] **Step 2: `BoardPreviewTouchTest`:** a pinch zooms about its centre, one finger pans, press
  and hold shows the piece's tooltip, `tooltipGoesAwayWhenTheFingerLifts`. The existing mouse tests
  pass unchanged. Use `detectTransformGestures` and the tooltip's own touch behaviour.
- [ ] **Step 3: `BoardScreenTest`** at 411 × 891 dp: the four tabs, the Issues badge, Print disabled
  while the design does not compile, back shown only when given, no control that edits.
- [ ] **Step 4:** goldens of all four tabs on a phone and Preview on a tablet pane, light and dark.
  Look at each PNG. Commit.

### Task 3: Printing (bookmark `android-print`)

**Status:** Done, in jgindin/graincraft#127. `print` returns a `PrintResult`, so a failure reaches
the snackbar without an exception. The Android printer adds half-inch page margins through `@page`:
margins set in the print attributes came out about four times too wide. Checked on Android 15 only:
the Android 11 emulators on the development machine crash while starting.

**Files:** create `app/src/commonMain/.../app/platform/PacketPrinter.kt` and
`app/src/androidMain/.../app/platform/AndroidPacketPrinter.kt`.

**Interfaces (produced):** `interface PacketPrinter { suspend fun print(jobName: String, html:
String) }`.

- [ ] **Step 1: `PrintPacketTest`:** Print passes exactly the HTML of `ShopPacketExporter.html` and
  the design's name; `secondPressWhilePrintingDoesNothing`; a failure shows a snackbar.
- [ ] **Step 2:** implement with an off-screen `WebView` (JavaScript off, `blockNetworkLoads` on),
  held until the print job has its pages.
- [ ] **Step 3: by hand on an emulator:** save a chevron board and a tumbling cubes board as PDF,
  and compare each with the desktop's: no stage split across pages, every diagram drawn. Record the
  result in the design's "Printing". Commit.

### Task 4: One file store for desktop and Android (bookmark `shared-store`; needs phase 2c)

**Status:** Done, in jgindin/graincraft#141. The source set is `jvmSharedMain`; it also took
`Disk.kt`, `DiskSyncedFiles.kt`, `FolderClaim.kt` and `WorkspaceFiles.kt`, which arrived with phase 6.
The activity now shows `ViewerApp`, and `DeviceOnlyHost` stands in for Google Drive until Task 8.
Android lint does not look inside `jvmSharedMain`, so `AGENTS.md` says to check new Java calls there.

**Files:** move `FileWorkspaceStore.kt` and `SettingsFile.kt` from `app/src/desktopMain` to a source
set shared by the desktop and Android targets; create `AndroidFileDialogs.kt` in `androidMain`.

- [ ] **Step 1:** move the files and replace the calls Android 10 lacks (`Files.readString`,
  `Files.writeString`, `Path.of`) with ones it has. The existing store tests pass unchanged.
- [ ] **Step 2:** `FileDialogs` for Android through FileKit, which publishes an Android build. An
  unreadable or oversized file gives the import's existing message.
- [ ] **Step 3:** the same detekt ban on `java.*` still covers `commonMain` only. Commit.

### Task 5: The shell and the shared screens (bookmark `viewer-shell`)

**Status:** Done, in jgindin/graincraft#140 (the navigation, Designs, the open board beside them, and
saving the field being typed in when the app is left), jgindin/graincraft#141 (Settings without Open
folder) and jgindin/graincraft#142 (Woods and Settings on a phone). `ViewerLifecycleTest` became a
test in `ViewerShellTest`. Trying it with an on-screen keyboard found two faults the plan missed: the
Done key did not commit a number, and the wide dialogs' buttons were under the keyboard.

**Files:** create `app/src/commonMain/.../app/viewer/ViewerApp.kt`, `ViewerNavigation.kt`,
`DesignsScreen.kt`; modify `WoodsScreen.kt`, `ShopScreen.kt`, `ShopFields.kt`, `SettingsScreen.kt`,
`LibraryScreen.kt` (its card shared), `androidApp/.../MainActivity.kt`.

**Interfaces (produced):** `@Composable fun ViewerApp(graph: AppGraph, printer: PacketPrinter)`.

- [ ] **Step 1: `ViewerShellTest`:** a bar at 411 dp and a rail at 1280 dp; list and board side by
  side from 840 dp; back from a board to the list, and from a destination to Designs;
  `boardStaysOpenWhenTheWindowChangesShape`; a board that goes away returns to the list.
- [ ] **Step 2: `DesignsScreenTest`:** cards without a menu, Import, the empty text, unreadable
  files listed as on the desktop, and no way to create, rename, duplicate or delete.
- [ ] **Step 3: `NarrowScreensTest`** at 411 dp: on Woods, Shop and Settings every control is inside
  the window and can be reached by scrolling; Settings has no Open folder.
- [ ] **Step 4: `ViewerLifecycleTest.leavingTheAppSavesTheFieldBeingEdited`.**
- [ ] **Step 5:** goldens of each screen on a phone and a tablet, light and dark; the desktop's do
  not change. Try it on an emulator. Commit.

### Task 6: The rack on a phone (bookmark `rack-narrow`)

**Status:** Done, in jgindin/graincraft#142 (the list and its actions) and jgindin/graincraft#146. The
forms are full-screen dialogs, not routes of their own, so there is no `RackRoutes.kt`. The size
fields also hand over a length as it is typed, on the desktop too, because on a phone a tap on Add
leaves the focus in the field.

**Files:** modify `ui/rack/*.kt`, separating each dialog's fields from its `AlertDialog`; create
`app/src/commonMain/.../app/viewer/RackRoutes.kt`.

- [ ] **Step 1: `RackNarrowTest`** at 411 dp: search above the filters; two-line rows with the
  warning mark; Add as a `FloatingActionButton`; Check a piece and Review reachable from the top
  bar.
- [ ] **Step 2:** Add, Edit, Cut and Check a piece as screens with the same fields, texts and live
  verdict; Add another; back from a half-filled form behaves as the dialog's Cancel. The desktop's
  dialog tests and goldens pass unchanged.
- [ ] **Step 3:** a piece's details beside the list from 840 dp. Goldens, light and dark. Commit.

### Task 7: Packaging and emulator tests (bookmark `android-package`)

**Status:** Steps 1 to 3 done, in jgindin/graincraft#147; step 4 is the owner's. The emulator tests
run in an app of their own, because Android's test runner uninstalls the app it tests. The backup
rules came with the sync, in jgindin/graincraft#145.

**Files:** modify `androidApp/build.gradle.kts`, `.github/workflows/release.yml`, `ci.yml`; create
the launcher icon from `graincraft_studio.png`, the backup rules, and `androidApp/src/androidTest/`.

- [ ] **Step 1:** `versionName` and `versionCode` from `version.properties`, with a test of 0.95 →
  95 and 1.0 → 1000. Release signing from environment variables; without them only debug can be
  built.
- [ ] **Step 2:** a `package-android` job uploads the APK as a build artifact on every PR. `publish`
  does not attach it.
- [ ] **Step 3:** the emulator tests in the design, in a job that is not required. Back up the data
  folder, leaving out the sign-in and sync state.
- [ ] **Step 4: owner:** try the APK on the phone and the tablet, and print one board. Commit.

### Task 8: Storage and the first release (bookmark `android-storage`; needs phase 6)

**Status:** Step 2 done, in jgindin/graincraft#145, not yet tried with a real account. Left: the
owner's steps 1 and 3, and step 4.

- [ ] **Step 1 (owner):** make the signing key and add it to GitHub Actions secrets; register the
  app for Android developer verification; create the Android client in the Google project, with the
  key's fingerprint.
- [ ] **Step 2:** `SignIn` and `TokenStore` for Android through `AuthorizationClient`; the Storage
  card says "This device only". A sync runs when the app comes to the front, and pending uploads
  finish when it leaves.
- [ ] **Step 3:** with two real devices: a board from the desktop shows on the phone, a piece added
  on the phone shows on the desktop, and both work offline and combine.
- [ ] **Step 4:** `publish` attaches the APK. The README says how to install it. Mark phase 5 done
  in the roadmap. Commit.
