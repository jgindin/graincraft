# Releases on every merge, and a Windows installer

## Why

The owner wants to download the current build from GitHub after every merged PR instead of
building it locally, and wants a Windows installer now (roadmap phase 9), ahead of face grain
(phase 2b) and the scrap bin (2c).

## Goals

- Each push to `main` that carries a new app version publishes a GitHub Release with the Linux
  `.deb` and the Windows `.msi` attached. The README links the Releases page.
- A Windows build of the desktop app that installs, runs, keeps its files in the Windows place
  for them and opens files with Windows' own handler.

## Non-goals

- Code signing. It needs a certificate the owner would provide; no secret is added until the
  owner asks. Until then the installer is unsigned, and SmartScreen shows "Windows protected your
  PC" on first run: *More info → Run anyway*.
- macOS, Android, an EXE installer, auto-update inside the app, release notes beyond the commit
  message.
- Changing the required `verify` check.

## Anti-goals

- A release that moves an existing tag or replaces assets of a released version.
- A secret in the repository or a workflow that needs one.
- Files a Linux user already has ending up somewhere else.

## Approach

`verify` (`.github/workflows/ci.yml`, `scripts/ci.sh`) stays exactly as it is. A new workflow,
`.github/workflows/release.yml`, runs on every PR and every push to `main`:

1. **version:** reads `versionName` from `version.properties` (the one source of the version, as
   today) and decides whether this run releases: only a push to `main` whose tag `v<version>` does
   not exist yet and that changes `versionName` from the commit before the push (or the first
   release, when no `v*` tag exists). A missing or unknown commit before the push counts as a
   change. This is how docs-only merges, which do not bump the version, make no release, even one
   that lands while the bump's run is still building and its tag does not exist yet.
2. **linux:** on `ubuntu-latest`, `./gradlew :app:packageDeb`, uploading the `.deb`.
3. **windows:** on `windows-latest`, `./gradlew :core:jvmTest :app:desktopTest :app:packageMsi`
   (the app's tests on Windows without the screenshot comparison, whose goldens are rendered on
   Linux), uploading the `.msi`.
4. **release:** with `contents: write` and the built-in `GITHUB_TOKEN`, `gh release create
   v<version> --target <merged sha>`, titled "GrainCraft Studio <version>", described by the merged
   commit's message, with both files attached. It runs only if both builds pass. If the release
   already exists, as on a re-run of a run that published, it stops green.

Packaging and the Windows tests run on every PR and push, so a packaging break shows before the
merge. Pushes run in parallel, one concurrency group per commit, so none waits on or cancels
another (a queue keeps only one pending run and would drop a release); a newer push to a PR
cancels that PR's older run.

The first PR adds the workflow with the Linux job only; the second adds the Windows job and the
Windows code. The first merge after the release PR publishes `v0.73` (or whatever `main` holds),
because no tag exists yet.

### Windows packaging: MSI

The owner picked MSI over EXE: the standard Windows installer, installed per user (no admin
prompt), with a fixed `upgradeUuid` so a newer version replaces the older one, a Start-menu entry
and a desktop shortcut, uninstalled from Settings. The icon is the same image as the window and the
`.deb` (`graincraft_studio.png`), converted once to a committed `.ico` because jpackage on Windows
takes only `.ico`. The MSI version is `<versionName>.0`, as for the `.deb`.

### Linux assumptions in `:app` desktop code

- **Data folder** (`XdgPaths.kt`, used by `Main.kt`): on Windows it is `%APPDATA%\GrainCraft
  Studio` (falling back to `<home>\AppData\Roaming\GrainCraft Studio`); on Linux it stays
  `$XDG_DATA_HOME/graincraft-studio` or `~/.local/share/graincraft-studio`. The choice is a pure
  function of the OS name, the environment and the home folder, so it is unit-tested on Linux.
- **Opening files and folders** (`DesktopExternalBrowser`): `xdg-open` only on Linux; on Windows
  the AWT opener, which uses the shell's file associations, off the UI thread as today.
- File dialogs (FileKit), shortcuts (Ctrl, never Meta), and the file store's atomic renames already
  work on Windows; the Windows job's `:app:desktopTest` confirms the file store there.

## Approaches considered

- **Release from the `verify` workflow** (add jobs to `ci.yml`): one workflow, but PR runs would
  need guards everywhere and the required check's shape would change. Rejected.
- **Release on a manually pushed tag:** the owner wants every merge, without a manual step.
  Rejected.
- **A separate `release.yml` on push to `main`** (chosen): leaves `verify` untouched, and the tests
  already passed on the same tree before the rebase merge, so the release job only packages (plus
  the Windows tests, which nothing else runs).

## Left to the builder

- The exact `.ico` sizes (16 to 256 px) and how it is generated (a one-off script, the result
  committed).
- How the workflow reads the merged commit's message (`git log -1 --format=%B`).
- Whether jpackage accepts a `0.x` MSI version; if not, the smallest mapping that keeps versions
  increasing, documented in the build script.
