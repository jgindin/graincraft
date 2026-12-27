# Phase 6 design: choosing where data is stored

The [roadmap](../roadmap.md) had phase 6 as Dropbox sync. The owner reconsidered: people should
choose their storage, and Google Drive should come first because it is simpler to use and more
people already have it. Dropbox, and perhaps one day a storage service, follow as further choices.

Calls marked *(My call)* were made while writing this up, not decided by the owner.

## Intent

A woodworker designs a board at a desk and builds it in a shop, often on another device and often
with no signal. Their boards, shop setup and lumber rack should be the same on every device they
own, in an account they already have, without an account or a server of ours.

Two rules from the earlier phases decide the hard cases. Files are never lost to a bug, a newer
version or another device. And the build math must be right: a sync never quietly changes a saw
kerf.

## Goals

- A **Storage** choice in Settings: **This computer only** (the default, as today) or **Google
  Drive**.
- Every device keeps a full copy and works fully offline.
- Everything the owner makes or sets up is synced: designs, trashed designs, custom woods, the shop
  profile, the lumber rack, units and fraction precision.
- Changes made on two devices while apart are combined by fixed rules, and the owner is told when a
  rule had to choose.
- A visible **GrainCraft Studio** folder in Drive that mirrors the folder on the computer.
- A provider seam that Dropbox, and later a remote storage service, can fit without changing the
  rest of the app.

## Non-goals

- Dropbox itself, or any storage service. The seam is checked against Dropbox on paper only.
- Sharing between people, and live editing of one board on two devices at once.
- The Android and web apps (phases 5 and 7). This phase ships on Linux and Windows; the shared parts
  are written so those phases add only sign-in and local files.
- Moving the data folder, or syncing through a folder that another program syncs.
- Encrypting the files in Drive.

## Anti-goals

- A board, rack piece or label lost, or one label left on two boards without telling the owner.
- A device wiped because a Drive folder was deleted, a sign-in lapsed or storage was switched.
- An app that is worse without a cloud account. "This computer only" needs no network at all.
- A client id, secret or token in the repository.

## Approaches considered

In all three the app keeps working from its own local files, and syncing runs beside it.

1. **One shared folder and one sync engine (chosen).** The engine compares and combines; a provider
   only signs in and lists, reads, writes and deletes files. The Drive folder is easy to understand
   and is a real backup. Its cost: Google documents no "only if unchanged" upload, so the engine has
   to notice an overwrite afterwards and repair it.
2. **A folder per device,** each written only by its own device. Overwrites are impossible, but
   every board appears once per device, folders of old devices linger, and every device has to
   combine all of them each time.
3. **A folder that Google's or Dropbox's own program syncs.** Almost nothing to build and no
   sign-in, but it does not reach a phone, there is no known Google Drive program for Linux, and
   nothing would combine two lumber racks.

The owner chose 1. A store that reads and writes the cloud directly was ruled out by offline use.

## What is stored where

| Data | Synced | In the data folder and in Drive |
|---|---|---|
| Designs | Yes | `designs/<id>.graincraft.json` |
| Trashed designs | Yes | `trash/<id>.graincraft.json` |
| Custom woods | Yes | `custom-woods.json` |
| Shop profile | Yes | `shop-profile.json` |
| Lumber rack | Yes | `rack.json` |
| Units, fraction precision | Yes | `settings.json` |
| Light/dark theme, window placement | No | `device.json`, this device only |
| Storage choice, device name | No | `device.json`, this device only |
| Sign-in | No | The system's password store |
| Sync state | No | `sync/`, this device only |

`settings.json` holds the theme and window today. They move to a new `device.json`; when it does not
exist yet, both are taken from the old `settings.json`, so nobody's theme changes on update. Files
set aside as `*.unreadable-*.json` are never synced.

## Settings

The Storage card replaces the "Data folder" card. It uses Material 3 components only.

```
┌ Storage ──────────────────────────────────────────────────┐
│ (•) This computer only                                    │
│ ( ) Google Drive                                          │
│     Keeps your boards, shop setup and lumber rack the     │
│     same on all your devices                              │
│                                                           │
│ Saved in  ~/.local/share/graincraft-studio  [Open folder] │
└───────────────────────────────────────────────────────────┘

┌ Storage ──────────────────────────────────────────────────┐
│ ( ) This computer only                                    │
│ (•) Google Drive                                          │
│     Signed in as owner@example.com                        │
│     Up to date, 2 minutes ago                  [Sync now] │
│                                                           │
│ This device's name  [ Laptop                ]             │
│ Saved in  ~/.local/share/graincraft-studio  [Open folder] │
└───────────────────────────────────────────────────────────┘
```

- **States:** "Up to date", "Syncing", "Waiting for a connection", "Sign in again" (with a button),
  "Google Drive is full", and "Update GrainCraft Studio to sync your ‹rack›" when a newer version
  wrote a file.
- Being offline is normal and shows only here. "Sign in again", a full Drive, and every choice a
  rule made on the owner's behalf also show once as a notice, as the store's notices do today.
- The device name starts as the computer's name and can be edited. It is used only to name copies.

## Connecting, switching and leaving

**Connecting.** Choosing Google Drive opens the browser to sign in; Settings shows "Finish signing
in in your browser" with Cancel, and gives up after five minutes. Nothing is written until sign-in
succeeds and the Drive folder has been read. Then:

- **Drive is empty:** everything on the device is copied up.
- **Only Drive has data:** everything is copied down.
- **Both have data:** a dialog says what will happen before it does ("Drive has 12 boards and this
  computer has 5. They will be combined. 3 rack pieces will need new labels.") with Connect and
  Cancel. Boards, woods and rack pieces from both are kept. If the shop profiles differ, the dialog
  lists the differences and asks which to keep, with neither preselected. The other one is kept
  beside it as `shop-profile.replaced-<millis>.json`. Units and precision take Drive's values.
  *(My call: they change only how numbers are shown.)*

A shop profile still at its defaults does not count as different: the edited one is taken.

**Going back to "This computer only"** forgets the sign-in on this device and stops syncing. Nothing
is deleted on the device or in Drive. The app does **not** revoke Google's permission, because
Google revokes it for the whole project, which would sign out the owner's other devices. Settings
links to Google's account page for that.

**Losing access** (permission withdrawn, account closed, six months unused) shows "Sign in again"
and otherwise behaves like being offline. Changes wait on the device.

**Coming back to the same account** continues from the kept sync state, so changes made meanwhile
are combined normally. **A different account** is a first connection, with the dialog above.

**The Drive folder is gone, or every design has disappeared from it.** Syncing pauses and asks:
"Your GrainCraft Studio folder is missing from Google Drive": **Upload it again** or **Use this
computer only**. It never empties the device.

## How syncing works

The device's own files are the ones the app reads and writes, exactly as today. For each synced file
the engine also keeps the **last agreed copy**: what this device and Drive both had after the last
sync. Comparing the local file and Drive's file with it says who changed what:

| Local | Drive | Result |
|---|---|---|
| Same | Same | Nothing |
| Changed | Same | Upload |
| Same | Changed | Download |
| Changed | Changed, same content | Agree, nothing to combine |
| Changed | Changed, different content | Combine by the rules below, save locally, upload |

A sync runs at launch, five seconds after a save, every five minutes while the app is open, and on
Sync now. On closing, the app waits up to five seconds for pending uploads. A failed sync retries
with growing gaps. *(My call on the times.)* Only one running copy of the app syncs a data folder.

Every local write goes through the store's existing lock and atomic writes, and keeps its rules: a
design from a newer version is never overwritten, on either side.

### Combining

**Designs.** Two versions are the same if they differ only in `revision` and `updatedAtMillis`.
Otherwise both are kept: Drive's version keeps the id, and this device's version becomes a new
design named "Walnut end grain (from Laptop)".

- If the design is **open in the editor** with nothing waiting to upload, the editor shows the new
  version and says so; its undo history is cleared. If it does have changes waiting, both versions
  are kept and the editor carries on with this device's copy.
- A design **open in the editor and deleted on another device** closes with a message, unless it has
  unsaved changes, which bring it back.

**Deleting a design** writes it to `trash/`, then removes it from `designs/`.

- Deleted on one device and edited on the other: the edited design stays.
- Edited and then deleted on one device, and edited on the other: the second edit stays, and the
  deleted version stays in the trash under an id of its own, so it can still be restored.
- Restored on one and purged on the other: the restored design stays.
- Removed from Drive by hand: it goes to the trash on each device, so it can be restored.
- The 30 days count from Drive's modified time for a trashed design that was downloaded.

**Shop profile and app settings.** Combined field by field, and entry by entry in the allowance and
thickness tables. Changes to different fields are both kept. For the same field the newer change
wins, by the devices' clocks, and a notice names it: "Saw kerf is now 1/8", changed on Laptop. Phone
had 3/32"."

- A field that is **missing** is never a change. An older app drops fields it does not know when it
  saves; treating that as a removal would erase them everywhere.
- A file that could not be read and was set aside is replaced by Drive's copy, rather than its
  defaults being uploaded as if the owner had chosen them.

**Custom woods.** Combined wood by wood (by id), then field by field with the same rule. A wood
deleted on one device stays if a piece still in the combined rack uses it.

**Lumber rack.** Combined piece by piece (by id), then field by field. Pieces are never deleted from
the file, so a piece missing on one side is always kept. This also means that starting a new rack
after an unreadable one brings the pieces back from Drive.

- **Clashing labels.** When two pieces have one label, the one added first keeps it (by
  `addedAtMillis`, then by id). The other gets one more than the highest number either device has
  handed out, and its children follow: `WAL 15.1` becomes `WAL 16.1`. Two children made from one
  parent on two devices are renumbered the same way, within the parent.
- **Being told.** The board already has the old label pencilled on it, and the owner may be holding
  another device. So the piece remembers its old label (`relabelFrom`) and its row says "Relabel
  this board: WAL 15 is now WAL 16" on every device, with **Done** to clear it. This new field bumps
  the rack's `schemaVersion`. *(My call.)*
- **Clashing codes.** If two custom woods got the same code, the wood whose first piece is older
  keeps it. If one wood got two codes, the older code wins. Changed pieces are marked for
  relabelling as above. *(My call.)*
- **Old copies.** A piece's label only ever goes up, so of two labels, or two pencil marks, the later
  one wins whatever the devices' clocks say. A device long out of touch can't undo a Done. *(My
  call.)*

Combining must give the same answer on whichever device does it, so every tie is broken by data in
the files and never by which device is running.

### Example: racks

The last agreed rack ends at `WAL 14`. Offline, Laptop adds a board at 10:00 and a second at 10:05;
Phone adds one at 10:02. Laptop syncs first.

| Piece | Before | After Phone syncs |
|---|---|---|
| Laptop, 10:00 | `WAL 15` | `WAL 15` |
| Phone, 10:02 | `WAL 15` | `WAL 17`, "WAL 15 is now WAL 17" |
| Laptop, 10:05 | `WAL 16` | `WAL 16` |

### When two devices write at the same moment

Google Drive's v3 reference documents no way to refuse an upload when the file has changed. The
engine checks the version just before uploading, but a second device can still write in that gap.

Each write therefore gets a short random id and records the ids of the writes it was built on, the
last ten, in the file's private `appProperties`. A device that uploaded write `b2` and later finds a
version whose history does not contain `b2` knows it was overwritten. It still has its own content
and the copy both started from, so it combines them as if it had been offline. It keeps that older
copy until a later sync shows its write survived.

A delete follows the same rules: it is checked just before, it only moves the file to Drive's trash,
and a device whose just-uploaded edit was deleted sees that its write did not survive, so the edited
board stays.

A history too long to tell counts as an overwrite: the worst outcome is a spare copy of a board, not
a lost one. Drive's own old versions are not relied on; Google's guide says only revisions marked
"Keep Forever" can be downloaded.

### Newer versions and damaged files

- A synced file from a newer app is left alone on both sides. That file stops syncing on this device
  until the app is updated; everything else continues.
- A damaged file in Drive never replaces a good local one. It is left there, and Settings names it.
- From this phase on, any new field in a design or in the rack bumps its `schemaVersion`. The shop
  profile, app settings and custom woods may still gain fields without a bump, because of the
  missing-field rule.

## The parts

| Part | Where | What it does |
|---|---|---|
| Combining rules | `:core`, new `core.sync` | Pure functions: last agreed, local and remote in; result and notices out |
| Sync engine | `app.sync`, `commonMain` | Decides what to upload, download and combine; keeps the sync state |
| `RemoteFiles` | `app.sync`, `commonMain` | The provider seam |
| Google Drive | `app.sync.drive`, `commonMain` | `RemoteFiles` over Drive's REST API |
| Sign-in and password store | Interfaces in `commonMain`, `desktopMain` implementations | Browser sign-in; saved tokens |
| `WorkspaceStore` | As today | Gains a flow of outside changes, which the view models follow |

HTTP goes through **Ktor**, which covers desktop, Android and Wasm. *(My call.)*

### The provider seam

In outline; names are the builder's:

```kotlin
interface RemoteFiles {
  /** Everything under the app's folder. */
  suspend fun list(): Listing
  suspend fun read(file: RemoteFile): String
  /** Writes [path] if it is still at [expected]; null means it must not exist yet. */
  suspend fun write(
    path: String,
    text: String,
    expected: RemoteFile?,
    info: WriteInfo,
  ): WriteResult
  /** False when the file had changed. */
  suspend fun delete(file: RemoteFile): Boolean
}
```

- Paths are the ones in the data folder. `WriteResult` is written or changed-meanwhile. Failures are
  offline, sign-in needed, storage full, or other.
- Every listing is whole. Comparing versions finds what changed, and a listing of one small folder
  costs no more than asking for changes, so there is no cursor to lose or expire. *(My call.)*
- A `RemoteFile` has a path, a version, the time its owner changed it, a history and the name of the
  device that wrote it. `WriteInfo` carries the last three. A provider that truly refuses
  stale writes returns no history, and the engine skips the overwrite check.
- **Google Drive** finds files by id, not path, and allows two files with one name. The provider
  keeps the path-to-id map. If two devices created the same file or folder at once, the older one is
  used, the other's content is combined into it, and the spare goes to Drive's trash.
- **Dropbox, on paper:** paths are its own; `update` with a `rev` and `strict_conflict` is a real
  conditional write; `list_folder` cursors give changes. Conditional delete was not confirmed, so
  the engine must not depend on it.
- **A storage service, on paper:** any server offering these four calls with a version check fits.

## Providers: what their documentation says

Checked on 24 December 2026.

| | Google Drive | Dropbox |
|---|---|---|
| Access asked for | [`drive.file`](https://developers.google.com/workspace/drive/api/guides/api-specific-auth): files the app made or the user opened with it | [App folder](https://docs.dropboxapi.com/dropbox-api/docs/developer-resources/developer-guide) |
| App review | [Not mandatory](https://support.google.com/cloud/answer/13463073) for non-sensitive scopes, which `drive.file` is. Showing a name and logo needs a lighter brand check | Needed for growth: at 50 linked users there are two weeks to be approved, or new links freeze |
| Limits before release | [In "Testing"](https://support.google.com/cloud/answer/15549945): 100 listed users, signed out after 7 days | 500 users in development status |
| Desktop sign-in | [Browser, PKCE, a random `127.0.0.1` port](https://developers.google.com/identity/protocols/oauth2/native-app); refresh tokens returned | [PKCE without a secret](https://docs.dropboxapi.com/dropbox-api/docs/oauth); registered redirect address, or a code to paste |
| Android sign-in | [`AuthorizationClient`](https://developer.android.com/identity/authorization), registered by package and signing key; no refresh token kept | PKCE with refresh tokens |
| Web sign-in | [Short-lived tokens, renewed from a click](https://developers.google.com/identity/oauth2/web/guides/use-token-model) | PKCE without refresh tokens |
| Refuses stale writes | [Not documented](https://developers.google.com/workspace/drive/api/reference/rest/v3/files/update) | [Yes, by `rev`](https://docs.dropboxapi.com/dropbox-api/api-reference/user-endpoints/files/upload) |
| Finds changes | [`changes.list`](https://developers.google.com/workspace/drive/api/reference/rest/v3/changes/list), accepts `drive.file` | [Folder cursors](https://docs.dropboxapi.com/dropbox-api/docs/detecting-changes) |

Google's hidden app folder (`drive.appdata`) was rejected: its contents cannot be seen or backed up,
and [it is deleted](https://developers.google.com/workspace/drive/api/guides/appdata) when the user
removes the app from Drive.

Files a person drops into the Drive folder themselves may be invisible to the app, since
`drive.file` does not cover them. Import remains the way to add a file made elsewhere.

### What the test proved

Tested on 24 December 2026 against the owner's Drive, with a desktop client and a "TVs and limited
input devices" client of one Google project, both asking only for `drive.file`:

- **Two clients of one project see the same files.** The second listed, opened and updated the
  first's file, and saw its `appProperties`. Google does not document this and developers' reports
  conflict. The Android client type itself is confirmed when that app signs in for the first time.
- **`changes.list` reports the file to both clients.**
- **An update with a stale `If-Match` is accepted** (HTTP 200), so the overwrite check below the
  combining rules is needed.
- **The account's email can be read** without asking for more access.
- **The desktop client needs its client secret** to sign in and to refresh, even with PKCE.

## Registration and client ids

The owner registers GrainCraft with Google once. People using the app never see this.

- Google's [policies](https://developers.google.com/identity/protocols/oauth2/policies) ask for
  **separate projects** for development and release. Development builds use the first, with listed
  test users; releases use the second, set to "In production".
- The policies also require a production app to have a **public home page on a verified domain**.
  The owner needs one, with a privacy policy, before release. The policy can be short: files go only
  to the user's own Drive, and nothing goes to us. The brand check for the name and logo can follow.
- Google's [API terms](https://developers.google.com/terms) say developer credentials, client ids
  included, may not be embedded in open source projects. So **no client id is committed.** The build
  reads it and the desktop client's secret, which Google requires, from an environment variable or
  the ignored `local.properties`. The release workflow gets it from GitHub Actions secrets.
- **A build without a client id works.** Google Drive is shown disabled: "This build can't connect
  to Google Drive". That covers forks, contributors and pull request checks. The release job refuses
  to publish without one. The README says how to register your own.
- An id inside a released app can be extracted; Google treats desktop apps as unable to keep
  secrets. PKCE, not secrecy, protects the sign-in.

**Tokens** go in the Secret Service on Linux and Credential Manager on Windows. If a Linux system
has no such service, they go in a file only the user can read, and Settings says so. *(My call:
signing in at every launch would make syncing useless there.)* Tokens never enter the data folder's
synced files, a log, an error message or an exported file. The app calls both password stores
itself, through JNA, which FileKit already brings: the ready-made libraries are archived or unmaintained.

## Testing

- Combining rules: hand-worked examples for each rule, and both orders of every example giving the
  same result.
- The engine against an in-memory provider with two or three pretend devices: offline edits, a write
  landing in the gap, a failure at each step of a sync, and a restart in the middle. After any mix,
  the devices agree and no board or piece is missing.
- One shared set of tests every provider must pass; Drive's runs against recorded responses in CI
  and against a real test account by hand.
- Connecting, switching, a missing Drive folder, lapsed sign-in and a build without a client id.
- Screenshots of the Storage card's states and the connect dialog, light and dark.
- By hand on Linux and Windows before release: sign in, sync two devices, go offline, reconnect.

## Order of work

1. The test of Google Drive (done). 2. The settings split. 3. Combining rules. 4. The engine and the
in-memory provider. 5. Sign-in, tokens and client ids. 6. Google Drive. 7. The Storage card and
dialogs. 8. Editor and view models following outside changes. Rack rules need phase 2c merged.

## Left to the builder

- The layout of the `sync/` folder, retry gaps, and names of internal types.
- Exact wording of notices not fixed above, and icons from Material Symbols.

## Done for phase 6

Two computers, one Linux and one Windows, connected to one Google account hold the same boards,
woods, shop profile, rack and units; edits made on both while offline are combined as described;
switching back to "This computer only" loses nothing; a build with no client id works; the
repository holds no client id or token; CI is green.
