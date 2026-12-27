# Phase 6 Implementation Plan: choosing where data is stored

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`)
> syntax for tracking. When a task is finished, add a **Status:** line under its heading saying what
> was done and where it differs from the steps.

**Goal:** People choose in Settings between keeping their data on this computer only and syncing it
between their devices through Google Drive, with every device keeping a full offline copy.

**Architecture:** Pure combining rules live in `:core` (`core.sync`). A sync engine in the app
compares local files, remote files and the last agreed copies, and applies those rules. A provider
only signs in and lists, reads, writes and deletes files; Google Drive is the first.

**Tech Stack:** as phase 2 (see `gradle/libs.versions.toml`), plus Ktor (Task 6) and a password
store library (Task 6).

**Spec:** [phase-6-storage-design.md](phase-6-storage-design.md). Where they disagree the design wins.

## Global Constraints

- Everything in `AGENTS.md` binds: `:core` pure (JVM and Wasm), no `java.*` in `commonMain`,
  Material 3 components and Material Symbols only, a `testTag` on every interactive element, ktfmt
  and detekt with no suppressions, test first, every new test mutation-checked.
- **"This computer only" is the default and never touches the network.**
- **No client id, secret or token is committed, logged, shown in an error or exported.** A build
  without a client id works, with Google Drive disabled.
- **A sync never empties a device** and never overwrites a file from a newer version, on either side.
- **Combining gives the same answer whichever device does it.** Ties are broken by data in the files.
- **An absent field is never a change** in the shop profile, app settings and custom woods.
- **Version control:** `jj`, one commit and one PR per task on its own bookmark, stacked, "Rebase and
  merge". Each PR that changes the app bumps `versionName` by 0.01 from `main`, adds a `CHANGELOG.md`
  entry and updates `docs/CODE-TOUR.md`.

## Review Focus

1. **A board is saved while a sync is running:** the save is kept and goes up in the next sync. Test:
   `SyncEngineTest.saveDuringSyncIsNotOverwritten` (Task 5).
2. **The app is killed between downloading a file and recording it as agreed:** the next sync makes
   no duplicate board. Test: `SyncEngineTest.restartAfterDownloadMakesNoCopy` (Task 5).
3. **Someone deletes the GrainCraft folder in Drive to free space:** syncing pauses and asks, and
   nothing is trashed. Test: `SyncEngineTest.missingFolderPausesAndKeepsEverything` (Task 5).
4. **A device's clock is wrong by a day:** the shop profile still ends up the same on both devices.
   Test: `FieldCombineTest.equalTimesPickTheSameValueFromEitherSide` (Task 3).
5. **The browser window is closed instead of signing in:** Settings returns to the earlier choice and
   can try again. Test: `LoopbackSignInTest.timeoutLeavesNothingStored` (Task 6).

## Order and what blocks what

Task 1 needs the owner's Google registration. Tasks 2 and 3 hold whatever its answer is, so they do
not wait for it. **Tasks 5 onwards wait for Task 1.** Task 4 waits for phase 2c on `main`.

---

### Task 1: Prove that two sign-ins of one project see the same files

**Status:** done on 24 December 2026; the answer is yes. The findings are in the design under "What
the test proved". Google requires the desktop client's secret, so Task 6 supplies both values.

Throwaway; the script stays in the ignored `.scratch/` and only the findings are committed.

A Google project's "TVs and limited input devices" client may ask for `drive.file`, so it can stand
in for the second app: a desktop client writes, the other client looks. No Android app is needed.
The Android client type itself is confirmed in phase 5.

- [ ] **Step 1 (owner):** in Google Cloud Console create a project for development, enable the Google
  Drive API, set the consent screen to External and Testing with yourself as test user, and create
  two OAuth clients: *Desktop app* and *TVs and Limited Input devices*. Save each client's JSON in
  `.scratch/`.
- [ ] **Step 2:** write `.scratch/drive_probe.py` (Python standard library only). It signs in with
  both clients for `drive.file`, creates a folder and a file with `appProperties` as the desktop
  client, and prints a yes or no for each question:
  - Does the second client list, read and update the file, and see its `appProperties`?
  - Does `changes.list` report the file to both clients?
  - Does an update with a stale `If-Match` fail?
  - Does `about.get` return the account's email under `drive.file` alone?
  - Is the desktop client's secret needed to exchange and refresh tokens?
  It then deletes what it made. Tokens are kept in memory and never printed.
- [ ] **Step 3 (owner):** run it and approve both sign-ins in the browser.
- [ ] **Step 4:** record the answers in the design. If the second client cannot
  see the file, **stop** and take the choice of access back to the owner.

### Task 2: Theme and window placement move to `device.json` (bookmark `device-settings`)

**Status:** done, in version 0.108. `AppSettings.kt` did not need to change: the split is private to
`FileWorkspaceStore`.

**Files:** modify `app/.../data/AppSettings.kt`, `app/src/desktopMain/.../data/FileWorkspaceStore.kt`;
test `app/src/desktopTest/.../data/DeviceSettingsTest.kt`.

**Interfaces:** `WorkspaceStore.loadSettings()` and `saveSettings(AppSettings)` do not change, so no
view model does. On disk `settings.json` holds `units` and `precision`; `device.json` holds `theme`
and `window`.

- [ ] **Step 1: failing tests** in `DeviceSettingsTest : StoreTestBase()`:
  - `savingSplitsSharedAndDeviceSettings`: after a save, `settings.json` has exactly the keys
    `schemaVersion, units, precision` and `device.json` exactly `schemaVersion, theme, window`.
  - `olderSettingsFileKeepsItsThemeAndWindow`: a `settings.json` holding all four fields and no
    `device.json` loads all four.
  - `deviceFileWinsOverAnOldThemeInSettings`: with both files, theme and window come from
    `device.json`.
  - `unreadableDeviceFileLeavesUnitsAlone`: `device.json` is set aside with a notice, and units load.
- [ ] **Step 2:** run `./gradlew :app:desktopTest --tests '*DeviceSettingsTest'`; expect failures.
- [ ] **Step 3:** implement inside `FileWorkspaceStore`. Write `device.json` before `settings.json`:
  stopping between the two must not lose the theme that only the old `settings.json` held.
- [ ] **Step 4:** run the test, then `./gradlew :app:desktopTest`; expect PASS. Commit.

### Task 3: Combining rules for designs, shop, settings and woods (bookmark `combine-rules`)

**Status:** done, in version 0.109. `ShopTablesTest` was added so that a new table in the shop profile
cannot be missed. `sameBoard` takes a nullable design.

**Files:** create in `core/src/commonMain/.../core/sync/`: `FieldCombine.kt`, `ListCombine.kt`,
`DesignCombine.kt`; tests beside them in `commonTest`.

**Interfaces (produced):**

```kotlin
/** One device's version of a file, and when it was last changed there. */
data class Side(val value: JsonObject, val changedAtMillis: Long)
/** Both sides changed [path] differently; [kept] came from the newer side. */
data class FieldChoice(val path: List<String>, val kept: JsonElement, val dropped: JsonElement)
data class CombinedFields(val value: JsonObject, val choices: List<FieldChoice>)
/** [tables] are the fields combined entry by entry; every other field is taken whole. */
fun combineFields(base: JsonObject?, a: Side, b: Side, tables: Set<String> = emptySet()): CombinedFields
val SHOP_TABLES: Set<String>  // endGrainFlattenAllowance, surfacedThickness

data class ItemsSide(val items: List<JsonObject>, val changedAtMillis: Long)
data class CombinedItems(val items: List<JsonObject>, val choices: List<FieldChoice>)
/** Combines lists of objects with an `id`; an id in [inUse] is never removed. */
fun combineItems(base: List<JsonObject>, a: ItemsSide, b: ItemsSide, inUse: Set<String> = emptySet()): CombinedItems

sealed interface DesignState { Live(design); Trashed(design); Gone }
sealed interface DesignOutcome { Settled(state); KeepBoth(remote: DesignState, mine: DesignState) }
fun combineDesign(base: DesignState?, local: DesignState, remote: DesignState): DesignOutcome
fun BoardDesign.sameBoard(other: BoardDesign): Boolean  // ignores revision and updatedAtMillis
fun copyName(name: String, device: String): String      // "Walnut end grain (from Laptop)"
```

A field is one whole value unless named in `tables`, so `{type, thickness}` objects are never mixed
from two devices.

- [ ] **Step 1: `FieldCombineTest`**, each value case asserted with the sides in both orders:
  - changes to different fields are both kept, with no choice reported;
  - the same field changed on both takes the newer side and reports both values;
  - `equalTimesPickTheSameValueFromEitherSide`;
  - a field absent on one side keeps the other side's value, whether or not the base had it;
  - a field set to `null` (no planer) **is** a change;
  - two entries of `surfacedThickness` changed on two devices are both kept;
  - an object field not in `tables` is taken whole.
- [ ] **Step 2: `ListCombineTest`:** added on both sides keeps both; deleted on one and untouched on
  the other is removed; deleted on one and edited on the other stays; deleted but in `inUse` stays;
  order is the base's order, then new items by id.
- [ ] **Step 3: `DesignCombineTest`**, one test per row:

  | Base | Local | Remote | Outcome |
  |---|---|---|---|
  | v1 | v1 | v2 | v2 |
  | v1 | v2 | v1 | v2 |
  | v1 | v2 | v3 | both, remote keeps the id |
  | v1 | v2 | v2 with another revision and time | settled |
  | none | v1 | v2 | both |
  | v1 | trashed v1 | v2 | live v2 |
  | v1 | v2 | trashed v1 | live v2 |
  | v1 | v1 | trashed v1 | trashed v1 |
  | v1 | v1 | gone | trashed v1 |
  | trashed v1 | live v1 | gone | live v1 |
  | trashed v1 | trashed v1 | gone | gone |
  | v1 | trashed v1 | trashed v2 | trashed v2 |
  | v1 | trashed v2 | trashed v3 | both, trashed |

- [ ] **Step 4:** see them fail, implement, run `./gradlew :core:allTests koverVerify`; expect PASS.
  Commit.

### Task 4: Combining rules for the rack (bookmark `combine-rack`; needs phase 2c on `main`)

**Status:** done, in version 0.117 (bookmark `sync-rack`), with the engine, the Rack screen and the
Connect dialog using it. `SyncRackRandomTest` showed that a device long out of touch could bring back
an earlier pencil mark, so of two labels, and of two marks, the later one always wins.

**Files:** create `core/.../sync/RackCombine.kt`; modify `core/.../stock/StockPiece.kt` (add
`relabelFrom: PieceLabel? = null`), `RackJson.kt` (schema 2, still reads 1), the Rack screen's row.

**Interfaces:** `fun combineRacks(base: Rack?, a: RackSide, b: RackSide): CombinedRack`, where
`CombinedRack(rack: Rack, choices: List<FieldChoice>, relabelled: List<StockPiece>)`;
`fun Rack.relabelDone(id: String): Rack`.

- [x] **Step 1: `RackCombineTest`**, both orders: the design's example (`WAL 15` at 10:00 stays, 10:02
  becomes `WAL 17`, 10:05 stays `WAL 16`); children follow a renumbered parent; two children cut from
  `WAL 14` on two devices become `WAL 14.1` and `WAL 14.2`; equal times are split by id; a piece
  missing on one side stays; removed on one side and edited on the other keeps both changes; a rack
  started again after an unreadable file gets its pieces back; clashing and doubled custom codes; the
  result never has `duplicateLabels()`; combining the result again changes nothing.
- [x] **Step 2:** a Rack row with `relabelFrom` shows "Relabel this board: WAL 15 is now WAL 17" with
  **Done** (`rack-relabel-done`). A schema 1 rack loads; a schema 2 rack is `Newer` to an older app.
- [x] **Step 3:** implement, run `:core:allTests` and `:app:desktopTest`, commit.

### Task 5: The sync engine and an in-memory provider (bookmark `sync-engine`)

**Status:** done: Steps 1 to 3 in version 0.110, Step 4 in version 0.111 (bookmark `follow-changes`) and
Step 5 in version 0.112 (bookmark `sync-schedule`). Nothing in the app starts the schedule yet: Task 8
does, once there is a provider to sync with.
`outsideChanges` is a count rather than a list of what changed: each screen reads its own file again.
The interfaces differ from the outline below: files are text, every listing is whole, a missing
history is null, and the store's files reach the engine as `FileWorkspaceStore.synced` and
`syncState(account)`. The tests are in `SyncEngineTest.kt` (three classes), `SyncSettingsTest.kt`
(with joining), `SyncRandomTest.kt` and `DiskSyncTest.kt`.

**Files:** create in `app/src/commonMain/.../app/sync/`: `RemoteFiles.kt`, `SyncedFiles.kt`,
`SyncState.kt`, `SyncEngine.kt`, `SyncSchedule.kt`; modify `WorkspaceStore`, `FileWorkspaceStore`, the
fakes and the view models; tests with `testutil/InMemoryRemote.kt`.

**Interfaces (produced):**

```kotlin
value class Version(val value: String)
data class History(val writes: List<String>)            // newest first, at most 10
data class RemoteFile(val path: String, val version: Version, val modifiedAtMillis: Long, val history: History?)
data class Listing(val files: List<RemoteFile>, val removed: List<String>, val cursor: String, val folderExists: Boolean)
sealed interface WriteResult { Written(file: RemoteFile); ChangedMeanwhile }
enum class RemoteProblem { OFFLINE, SIGN_IN, FULL, OTHER }
class RemoteException(val problem: RemoteProblem) : Exception()
interface RemoteFiles { list(cursor); read(file); write(path, bytes, expected, history); delete(file) }

/** The synced files on this device. A replace fails if the file is no longer [expected]. */
interface SyncedFiles {
  suspend fun snapshot(): Map<String, LocalFile>        // bytes and modified time by path
  suspend fun replace(path: String, expected: ByteArray?, bytes: ByteArray?, modifiedAtMillis: Long): Boolean
  val saved: SharedFlow<Unit>                            // after every save by the app
}
sealed interface SyncStatus { UpToDate(atMillis); Syncing; Waiting; SignInAgain; DriveFull; UpdateApp(what); FolderMissing }
class SyncEngine(...) { val status: StateFlow<SyncStatus>; suspend fun sync(); suspend fun previewJoin(): JoinPreview }
```

`WorkspaceStore` gains `val outsideChanges: SharedFlow<StoreChange>` (design ids, shop, woods, rack,
settings). `replace` runs under the store's existing lock. `RemoteException` carries no response text,
so nothing secret reaches a message.

- [ ] **Step 1: `InMemoryRemote`** with a hook that runs between a write's check and its commit, a
  failure switch per call, and a mode that truly refuses stale writes (standing in for Dropbox).
- [ ] **Step 2: `SyncEngineTest`** with two and three devices, in both modes: the design's four-row
  comparison table; the three Review Focus tests; a write landing in the gap ends with both boards on
  every device; a delete landing on a just-uploaded edit keeps the edit; a history of more than ten
  writes gives a spare copy and never a loss; a newer-schema file is left alone on both sides while
  the rest syncs; a damaged remote file never replaces a local one; a set-aside shop profile is
  replaced by the remote one; every design vanishing at once pauses; a failure at each call followed
  by a clean sync converges; a seeded random mix of 200 edits, deletes, restores and syncs converges
  with no board missing.
- [ ] **Step 3: `JoinTest`:** the counts in the preview; differing shop profiles ask, and one still at
  its defaults does not; the one not chosen is kept as `shop-profile.replaced-<millis>.json`; units
  take the remote values; the same account resumes from its state; another account joins afresh.
- [ ] **Step 4:** the view models follow `outsideChanges`; `EditorViewModelTest` covers an outside
  change with nothing waiting (reload, undo cleared, message) and with changes waiting (continues on
  the copy).
- [ ] **Step 5: `SyncScheduleTest`** in virtual time: at launch, 5 s after the last save, every 5
  minutes, retries after 30 s doubling to 5 minutes, and at most 5 s on closing. A second running copy
  of the app does not sync the same folder.
- [ ] **Step 6:** implement, run all app tests, commit. If the diff is too big to review, split Step 4
  into its own PR.

### Task 6: Signing in, tokens and client ids (bookmark `google-sign-in`)

**Status:** done, in version 0.113, except the check in `publish`, which goes in with Task 8 once the
owner has added both secrets. The sign-in is `BrowserSignIn` in `commonMain` with a `LoopbackListener`
in `desktopMain`, and its result is stored by the caller. The build value is `CloudClients.google`.

**Files:** create `app.sync.auth` interfaces in `commonMain`; `LoopbackSignIn.kt`, `SystemTokenStore.kt`
in `desktopMain`; modify `app/build.gradle.kts` (generated `CloudClients`), `release.yml`, `README.md`,
`gradle/libs.versions.toml` (Ktor and the password store library, latest stable).

**Interfaces (produced):** `interface TokenStore { load(account); save(account, token); clear(account);
val isSystemStore: Boolean }`; `interface SignIn { suspend fun signIn(): SignInResult }`;
`class AccessTokens(...) { suspend fun current(): String }`, which refreshes, and throws
`RemoteException(SIGN_IN)` on `invalid_grant`; `CloudClients.googleClientId: String?`.

- [ ] **Step 1: `LoopbackSignInTest`** against a local fake of Google's endpoints: S256 PKCE and a
  random `state`; a wrong `state` is refused; the listener binds `127.0.0.1` on a free port and closes
  after one answer; `timeoutLeavesNothingStored` (5 minutes, virtual time); cancel; denied consent.
- [ ] **Step 2: `TokenStoreTest`:** save, load and clear; the Linux file fallback is readable only by
  its owner. Tokens and client values never appear in `toString()` or exception messages.
- [ ] **Step 3: the build** reads `GRAINCRAFT_GOOGLE_CLIENT_ID` and
  `GRAINCRAFT_GOOGLE_CLIENT_SECRET` from the environment, else `local.properties`, else null. `release.yml` passes them from Actions
  secrets, and `publish` fails with a clear message when they are missing. This gate is merged
  only after the owner has added them, or releases stop.
- [ ] **Step 4:** the README says how to register your own client. Implement, run, commit.

### Task 7: The Google Drive provider (bookmark `google-drive`)

**Status:** done, in version 0.114. `RealDriveContractTest` passed against a real account on
24 December 2026, including the sign-in of Task 6 and renewing its token. The mock is `FakeDrive`, which follows Google's
documentation, and the long random mixes of `SyncRandomTest` run through it too.

**Files:** create `app/src/commonMain/.../app/sync/drive/GoogleDriveFiles.kt` and its API types.

**Interfaces:** consumes `AccessTokens` and `RemoteFiles`.

- [ ] **Step 1: `RemoteFilesContract`**, an abstract test class run against `InMemoryRemote` and
  against `GoogleDriveFiles` over Ktor's mock engine with recorded responses.
- [ ] **Step 2: `GoogleDriveFilesTest`:** the visible folder is created once; two folders or two files
  of one name combine into the older; a file replaced by hand in Drive (its checksum differs from the
  recorded one) counts as changed; the history fits the 124-byte property limit; delete uses Drive's
  trash; 401 refreshes once; 403 for storage is `FULL`; 429 and 5xx retry; paging.
- [ ] **Step 3:** implement; a manual check against a real test account; commit.

### Task 8: The Storage card and dialogs (bookmark `storage-settings`)

**Status:** Steps 1 to 4 are done, in version 0.115. `Storage` and `Syncing` in `app.sync` take the place
of `StorageViewModel`, since syncing outlives the Settings screen. The app has not been signed in to a
real account from its own Settings screen. Still open: Step 5, until the owner has added the two
values; Step 6 by hand with two devices; and the relabelling notice, which comes with the rack rules
of Task 4. Phase 6 is marked done in the roadmap once the rack syncs too.

**Files:** create `app/src/commonMain/.../ui/settings/StorageCard.kt`, `StorageViewModel.kt`,
`JoinDialog.kt`; modify `SettingsScreen.kt` and `AppGraph.kt`.

- [x] **Step 1: `StorageViewModelTest` and `StorageCardTest`:** every state text in the design word for
  word; no client id disables Google Drive with its text; cancel and timeout return to "This computer
  only"; the join dialog's counts and shop question with neither preselected; leaving keeps every
  file, clears the token and does not call Google's revoke address; the missing-folder question; the
  editable device name.
- [x] **Step 2:** start `SyncSchedule` off the main thread once this device has joined, with
  `FileWorkspaceStore.claimSync`; await `finish()` after `AppController.prepareToClose`; Sync now
  writes the open design (`flushOpenEditor`) before `syncNow()`; say so when `elsewhere` is true.
- [x] **Step 3:** the notices for choices made, relabelling and signing in again, through `StoreNotices`.
- [x] **Step 4:** screenshots of the card's states and the dialog, light and dark; look at each PNG.
- [ ] **Step 5:** `publish` in `release.yml` fails with a clear message when the two Google values are
  missing. Merge this only after the owner has added them, or releases stop.
- [ ] **Step 6:** by hand on Linux and Windows: sign in, sync two devices, go offline, edit both,
  reconnect. Update `README.md` and mark phase 6 done in the roadmap. Commit.

## Before the release (owner)

- A second Google project for releases, "In production", with its client in GitHub Actions secrets.
- A public home page on a verified domain and a privacy policy, linked from the consent screen.
