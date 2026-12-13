# Releases and Windows installer: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`)
> syntax for tracking.

**Status:** Done (0.74). As planned, except:

- pushes run in parallel, one concurrency group per commit, and a superseded PR run is cancelled,
  instead of one queue;
- only the push that changes the version releases (or the first release), not every push whose tag
  is missing;
- packaging runs on every PR and push;
- `.gitattributes` checks text files out with LF and `ThemeTest` matches paths with `/` separators,
  so the tests pass on the Windows runner;
- `publish` downloads the `deb` and `msi` artifacts by name, so a failed run's report artifact is
  never attached.

**Goal:** Publish a GitHub Release with the `.deb` and an unsigned per-user `.msi` on every merge to
`main` that carries a new version, and make the desktop app behave on Windows.

**Architecture:** A new `.github/workflows/release.yml` packages on Ubuntu and Windows on every PR
and every push to `main`; on the push to `main` that changes `versionName` (or the first release),
when its `v<versionName>` tag does not exist yet, a publish job creates the tag and the release
with both files. The `verify` workflow is untouched. The
app picks its data folder and its file opener from the OS name through small pure functions.

**Tech Stack:** GitHub Actions, `gh` CLI, Compose Desktop `nativeDistributions` (jpackage, WiX for
MSI), Kotlin.

**Spec:** [releases-and-windows-design.md](releases-and-windows-design.md)

## Global Constraints

- `verify` (`.github/workflows/ci.yml`, `scripts/ci.sh`) is not changed.
- No secrets: the publish job uses the built-in `GITHUB_TOKEN` with `permissions: contents: write`
  on that job only; every other job has `contents: read`.
- A release never moves an existing tag or replaces assets: if `v<versionName>` exists, nothing is
  published.
- Tag `v<versionName>` (e.g. `v0.73`) on the merged commit; title `GrainCraft Studio <versionName>`;
  notes are the merged commit's full message.
- `versionName` comes only from `version.properties`. MSI and `.deb` versions are `<versionName>.0`
  (Compose's Windows rule `MAJOR.MINOR.BUILD`, MINOR at most 255, accepts `0.73.0`).
- Windows data folder: `%APPDATA%\GrainCraft Studio`, falling back to
  `<home>\AppData\Roaming\GrainCraft Studio`. Linux stays `$XDG_DATA_HOME/graincraft-studio` or
  `~/.local/share/graincraft-studio`.
- MSI: `perUserInstall = true`, fixed `upgradeUuid = "4ca8c394-91d2-4154-985a-612182b201ef"`,
  `menu = true`, `menuGroup = "GrainCraft Studio"`, `shortcut = true`, `dirChooser = false`, icon
  `app/src/desktopMain/packaging/graincraft_studio.ico` made from `graincraft_studio.png`.
- AGENTS.md rules: ktfmt, detekt with no suppressions, tests first and mutation-checked, `jj commit`
  with one plain-sentence message and the `Co-Authored-By: Claude Opus 5.5
  <noreply@anthropic.com>` trailer. An app change bumps `version.properties` and ends the message
  "as version 0.NN".

## Review Focus

1. `XDG_DATA_HOME` set on Windows (Git Bash, MSYS): Windows must still use `%APPDATA%`, never the
   XDG variable. Test in Task 2.
2. `APPDATA` blank or missing: fall back to `<home>\AppData\Roaming`, never a relative path. Test in
   Task 2.
3. OS name spelled `Windows 11`, `Windows Server 2022`, `Linux`, `Mac OS X`: only names starting
   `Windows` (case-insensitive) are Windows; macOS keeps today's behaviour. Test in Task 2.
4. A docs-only merge (version unchanged): the workflow ends green with no release, whether or not
   the version's tag exists yet (a bump's run may still be building). Checked by running the
   `version` job's script against a throwaway repository in Task 1's review.
5. Two merges in quick succession: each push runs in its own concurrency group, so neither waits on
   nor cancels the other; a superseded PR run is cancelled. Checked in Task 1's review.
6. A re-run of a run that published ends green without touching the release.

---

## PR 1 (bookmark `releases`, base `releases-design`)

### Task 1: Release workflow with the Linux package, and the Releases link

**Files:**
- Create: `.github/workflows/release.yml`
- Modify: `README.md` (a "Download" section near the top linking
  `https://github.com/jgindin/graincraft/releases`, saying each merged version is there with the
  `.deb`), `AGENTS.md` (CI section: a second table row for `release.yml`, not required),
  `docs/CODE-TOUR.md` if it lists workflows.

**Interfaces:**
- Produces: workflow jobs `version` (outputs `version`, `release` = `true`/`false`),
  `package-linux` (artifact `deb`), `publish`. Task 4 adds `package-windows` (artifact `msi`) and
  adds it to `publish.needs`.

- [ ] **Step 1:** Write `release.yml`:
  - `name: Release`; `on: push: branches: [main]` and `pull_request:`; top-level
    `permissions: contents: read`; `concurrency` group `release-<sha>` for a push and
    `release-<ref>` for a PR, with `cancel-in-progress` only for a PR.
  - `version` (ubuntu): checkout with `fetch-depth: 0` and tags; read
    `sed -n 's/^versionName=//p' version.properties`; `release=true` only when
    `github.event_name == 'push'`, `git rev-parse -q --verify "refs/tags/v$VERSION"` fails, and
    either no `v*` tag exists or `versionName` in `git show "$BEFORE:version.properties"` differs
    (`BEFORE` is `github.event.before`; missing, all zeros or not in history counts as differing).
    Output `latest=false` when a higher `v*` tag exists (`sort -V`), otherwise `true`.
  - `package-linux` (needs `version`): same Java/Gradle setup as `ci.yml`
    (`actions/checkout@v7`, `actions/setup-java@v6` temurin 25, `gradle/actions/setup-gradle@v6`),
    `./gradlew :app:packageDeb`, upload `app/build/compose/binaries/main/deb/*.deb` as `deb`.
  - `publish` (needs `version`, `package-linux`; `if: needs.version.outputs.release == 'true'`;
    `permissions: contents: write`): checkout (`fetch-depth: 1`), download the `deb` artifact by
    name into `dist/deb` (a re-run must not attach a failed job's report artifact), exit 0 if
    `gh release view "v$VERSION"` finds the release, `git log -1 --format=%B > notes.md`, then
    `gh release create "v$VERSION" dist/deb/*.deb --target "$GITHUB_SHA" --title "GrainCraft
    Studio $VERSION" --notes-file notes.md --latest=<latest>` with
    `GH_TOKEN: ${{ github.token }}`.
  - Each step that is not obvious gets a short comment on why (as in `ci.yml`).
- [ ] **Step 2:** Validate syntax: `python3 -c "import yaml,sys;yaml.safe_load(open(sys.argv[1]))"
  .github/workflows/release.yml` prints nothing; if `actionlint` is available
  (`docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest`), it reports no errors.
- [ ] **Step 3:** README, AGENTS.md (and CODE-TOUR if relevant) updated as above.
- [ ] **Step 4:** `./scripts/ci.sh` passes (nothing in it changed, but the commit must be green).
- [ ] **Step 5:** Commit: `Each push to main that carries a new version publishes a GitHub release
  tagged from version.properties with the .deb attached, and the README links the Releases page.`
  (no version bump: the app does not change). Bookmark `releases`.
- [ ] **Step 6 (after push):** the PR's `Release` run shows `version` and `package-linux` green and
  `publish` skipped.

## PR 2 (bookmark `windows`, base `releases`)

### Task 2: Data folder per OS

**Files:**
- Rename: `app/src/desktopMain/.../app/data/XdgPaths.kt` → `AppDataRoot.kt`;
  `app/src/desktopTest/.../app/data/XdgPathsTest.kt` → `AppDataRootTest.kt`.
- Modify: `app/src/desktopMain/.../app/Main.kt`, `docs/CODE-TOUR.md`.

**Interfaces:**
- Produces: `fun isWindows(osName: String): Boolean` (in `app.platform`, file
  `app/src/desktopMain/.../app/platform/Os.kt`), and
  `fun appDataRoot(osName: String, env: Map<String, String>, home: String): Path` in `app.data`.
  `Main.kt` calls `appDataRoot(System.getProperty("os.name"), System.getenv(),
  System.getProperty("user.home"))`.

- [ ] **Step 1: Failing tests** in `AppDataRootTest` (keep the existing XDG cases, called through
  `appDataRoot("Linux", …)`), plus:
  - `windowsUsesAppData`: `appDataRoot("Windows 11", mapOf("APPDATA" to "C:\\Users\\a\\AppData\\Roaming"), "C:\\Users\\a")`
    equals `Path.of("C:\\Users\\a\\AppData\\Roaming", "GrainCraft Studio")`.
  - `windowsIgnoresXdg`: same with `XDG_DATA_HOME` also set gives the `APPDATA` path.
  - `windowsWithoutAppDataFallsBackToHome`: `APPDATA` blank → `Path.of(home, "AppData", "Roaming",
    "GrainCraft Studio")`.
  - `isWindows`: true for `Windows 11`, `windows server 2022`; false for `Linux`, `Mac OS X`.
  Compare `Path`s built with `Path.of(…)` segments so the test passes on Linux and Windows.
- [ ] **Step 2:** `./gradlew :app:desktopTest --tests '*AppDataRootTest'` fails (no `appDataRoot`).
- [ ] **Step 3:** Implement; Linux and other non-Windows keep the XDG rule and `graincraft-studio`.
- [ ] **Step 4:** Test passes; mutation-check (e.g. make `isWindows` always false, see the Windows
  cases fail, restore).
- [ ] **Step 5:** `./gradlew ktfmtCheck detekt` clean. No commit yet (PR 2 is one commit, Task 4).

### Task 3: Open files with the OS's handler

**Files:**
- Modify: `app/src/desktopMain/.../app/platform/DesktopPlatform.kt`
- Test: `app/src/desktopTest/.../app/platform/OpenCommandTest.kt`

**Interfaces:**
- Consumes: `isWindows(osName)` from Task 2.
- Produces: `internal fun openCommand(osName: String, path: String): List<String>?` — `["xdg-open",
  path]` on non-Windows, non-macOS; `null` on Windows and macOS, meaning use AWT `Desktop.open`.
  `DesktopExternalBrowser(osName: String = System.getProperty("os.name"))` uses it; the AWT path
  stays on a daemon thread, and still serves as the fallback when `xdg-open` is missing.

- [ ] **Step 1: Failing tests:** `openCommand("Linux", "/a b")` = `listOf("xdg-open", "/a b")`;
  `openCommand("Windows 10", "C:\\x")` = `null`; `openCommand("Mac OS X", "/x")` = `null`.
- [ ] **Step 2:** Run `--tests '*OpenCommandTest'`, see it fail.
- [ ] **Step 3:** Implement; update the class KDoc to say why each OS opens the way it does.
- [ ] **Step 4:** Passes; mutation-check; `ktfmtCheck detekt` clean.

### Task 4: MSI packaging, the Windows CI job, version and docs

**Files:**
- Create: `app/src/desktopMain/packaging/graincraft_studio.ico` (16, 24, 32, 48, 64, 128, 256 px,
  made once with Pillow from `app/src/commonMain/composeResources/drawable/graincraft_studio.png`;
  the one-off command goes in the commit's PR description, not in the repo).
- Modify: `app/build.gradle.kts` (`targetFormats(TargetFormat.Deb, TargetFormat.Msi)` and a
  `windows { … }` block with the Global Constraints' values and `iconFile`), `.github/workflows/
  release.yml` (job `package-windows` on `windows-latest`, needs `version`, runs
  `./gradlew :core:jvmTest :app:desktopTest :app:packageMsi`, uploads
  `app/build/compose/binaries/main/msi/*.msi` as `msi`, and on failure uploads test reports; add it
  to `publish.needs`), `version.properties` (next version after `main@origin`'s), `README.md`
  (Windows install note: unsigned, SmartScreen "More info → Run anyway", per user, upgrades in
  place, data in `%APPDATA%\GrainCraft Studio`), `docs/roadmap.md` (phase 9 done),
  `AGENTS.md` (current state and the `release.yml` row mention Windows), `docs/CODE-TOUR.md`.

- [ ] **Step 1:** Generate the `.ico`; check with `python3 -c` that Pillow reads back all seven
  sizes.
- [ ] **Step 2:** Gradle changes; `./gradlew :app:packageDeb` still works on Linux and
  `./gradlew :app:tasks --all | grep packageMsi` lists the task.
- [ ] **Step 3:** Workflow job; YAML check as in Task 1.
- [ ] **Step 4:** Version bump and docs.
- [ ] **Step 5:** `./scripts/ci.sh` passes.
- [ ] **Step 6:** Commit (Tasks 2 to 4 together): `The desktop app builds an unsigned per-user
  Windows MSI on a Windows runner and attaches it to each release, keeps its files in %APPDATA% and
  opens files with Windows' own handler on Windows, as version 0.NN.` Bookmark `windows`.
- [ ] **Step 7 (after push):** the PR's `package-windows` job is green, its MSI artifact downloads,
  and its `:app:desktopTest` ran on Windows.
