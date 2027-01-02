# AGENTS.md

Read this before changing anything. It is for AI coding agents (Claude Code, Gemini CLI, Codex and
similar) and for people. If something below disagrees with the repository, trust the repository and
fix this file in the same change.

## What this is

**GrainCraft Studio** (`github.com/jgindin/graincraft`, public, Apache-2.0): a cutting board
designer and shop planner. It previews a board's woods and grain, warns about woods that are bad for
cutting boards, and works backwards from the finished size to a lumber list, cut list and
step-by-step build guide based on the user's shop tools.

- Kotlin Multiplatform + Compose Multiplatform. Package root `com.gindin.graincraft`.
- The first app is a **native desktop app** for Linux and Windows (an unsigned per-user `.msi`,
  phase 9). Android and web come later from the same code; see [docs/roadmap.md](docs/roadmap.md).
- **Current state:** phases 1, 2a, 2b and 9 are built: the domain in `:core` and the desktop app in
  `:app` (designs library, editor with preview, build guide and lumber, Woods, Shop, Settings, shop
  packet export, keyboard shortcuts and a `.deb`, plus the pattern picker, wood suggestions and the
  basketweave, pixel grid, chaotic, chevron and tumbling cubes patterns, a build guide with tables,
  placed diagram labels and results tabs Build, Lumber, Issues, pixel grid pictures and initials,
  and face grain: face-grain stripes and a bookmatch, cathedral figure, bandsaw shop settings,
  face-grain warnings and ring direction in the build guide), and from phase 9 the Windows MSIs and
  a GitHub release with the packages on every version bump, and phase 2c's lumber rack: its domain
  in `core.stock` and a Lumber screen to add, edit, check, cut, remove and review pieces, each with
  its keep-or-toss verdict, and phases 2d and 2e: a board is planned from the rack, started,
  its cuts recorded, and marked as built, also on two devices that are apart, and from
  phase 6 a choice of storage: everything but the theme, window and sign-in can sync through Google
  Drive. See `README.md` for what it does and [docs/CODE-TOUR.md](docs/CODE-TOUR.md) for where each
  part lives.

## Modules (phase 1)

| Module | What | Targets |
|---|---|---|
| `:core` | The domain. Pure Kotlin, no platform code. | `jvm()`, `wasmJs { nodejs() }` and `android` |
| `:app` | The Compose UI, view models and theme (`commonMain`), plus the desktop entry point, dialogs and shortcuts (`desktopMain`). `app.viewer` is the Android app's view-only shell, `androidMain` holds what only Android needs, and `jvmSharedMain` the file storage that both use. | `jvm("desktop")` and `android` |
| `:androidApp` | The Android application: the activity, the manifest and packaging. It is separate because a multiplatform module cannot be an Android application. Unreleased (phase 5). | Android |

Packages under `com.gindin.graincraft`:

- `core.units` (`Length` in nanometres, parser, `UnitFormatter`, board feet), `core.geometry`
  (polygons and transforms), `core.recipe` (shop steps and the engine that runs them),
  `core.patterns` (each pattern's fitting and recipe, panel splitting), `core.wood` (catalog,
  ratings, custom woods), `core.design` (`BoardDesign`, `PatternSpec`, JSON; `GrainMode` is
  `EDGE_GRAIN`, `END_GRAIN` or `FACE_GRAIN`, and `PatternKind.modes` says which a pattern allows),
  `core.shop`
  (`ShopProfile`, flattening tools), `core.fabrication` (validation, compile errors, cut list,
  lumber), `core.layout` (the board's pieces), `core.audit` (warnings), `core.guide` (build stages
  and diagrams), `core.compile` (`DesignCompiler`, the one entry point), `core.texture` (grain
  pixels), `core.palette` (wood suggestions scored in CIELAB), `core.packet` (shop packet HTML),
  `core.sync` (rules for combining two devices' changes).
- Every pattern is a recipe builder in `core.patterns`; `DesignCompiler` runs its recipe once and
  the layout, cut list, guide and warnings are read from that run. Phase 1's separate fabrication
  model (`Fabrication`, `FitRow`, the old layout builder) is gone: do not add per-pattern layout
  or cut-list code, add a builder. Designs are written as schema 2 and schema 1 is still read.
- `app` (shell: `App`, `AppController`, `ShellNavigation`, `AppGraph`; `Main.kt` and
  `Shortcuts.kt` in `desktopMain`), `app.data` (`WorkspaceStore`, `AppSettings`;
  `FileWorkspaceStore` in `jvmSharedMain`), `app.sync` (the sync engine and the provider interface;
  signing in is in `app.sync.auth`, Google Drive in `app.sync.drive`, and `Storage` connects them),
  `app.platform` (dialogs, browser, clock), and `app.ui.*`: `theme`, `components`, `library`, `editor`,
  `preview`, `diagram`, `woods`, `shop`, `settings`, `rack` (the Lumber screen), `lumber` (a board's
  plan from the rack, from starting it until it is built).

- **Files on disk are never lost to a bug or a newer version.** A design is identified by its file
  name (`designs/<id>.graincraft.json`); a file whose id does not match is listed as unreadable,
  and a save never replaces a newer-schema file or another design, and sets a damaged one aside.
  The settings, shop profile and custom woods files carry `schemaVersion`; one that cannot be read,
  or is newer, is renamed to `<name>.unreadable-<millis>.json` and the user is told once. Keep these
  rules for any new file. Before `rack.json` is replaced by one with a higher `schemaVersion`, by a
  save or a sync, it is copied once, byte for byte, to `rack.schema-<old version>.json`, and without
  that copy it isn't written. `Disk.write` is the one place for this. To go back to an older version
  of the app on a computer (a phone's folder can't be reached), close the app, move `rack.json` away
  and rename the copy to `rack.json`. The lumber isn't synced until the app is updated again. Then a
  `rack.json` of an older schema than the rack last agreed with the account is combined with nothing
  agreed, as on joining (`SyncState.beside`), so it undoes no cut and no board on other devices.
  Where a plain field or a removal by hand differs, the list saved later wins, and the user is told.
- Compiling never runs on the main thread: the editor and the library compile on
  `Dispatchers.Default` (`AppGraph.compute` for the library), and core validation bounds every
  pattern element so no saved design can make a compile run away.
- `:core` builds for Wasm so that Java-only APIs can't creep into shared code. `:app`'s targets, the
  desktop and Android, both have `java.*`, so a detekt `ForbiddenImport` rule bans `java.*` and
  `javax.*` in every `commonMain`. Platform services are interfaces in `commonMain`, implemented in
  `desktopMain` and `androidMain`. `jvmSharedMain` may use `java.*`, but only what Android 10 has:
  Android lint, which `./scripts/ci.sh` runs, does not look there, so check each new call.

## Build, test and run

Always use the Gradle wrapper from the repository root (`./gradlew`). Versions live in
`gradle/libs.versions.toml`; do not hardcode them in build scripts. The build uses Java 25
(`java` in the version catalog; CI sets the same version). Gradle itself runs on it too, whatever
`JAVA_HOME` is, so a terminal and Android Studio share one daemon: change
`gradle/gradle-daemon-jvm.properties` along with it, with
`./gradlew updateDaemonJvm --jvm-version=25`. The Android SDK is found
through `ANDROID_HOME` or `sdk.dir` in `local.properties`, which is never committed; the Android
targets are compiled to Java 17 class files.

```bash
./gradlew :core:allTests           # the domain tests, on the JVM and on Wasm (Node)
./gradlew :core:jvmTest --tests 'LayoutTest'      # one core test class, fast
./gradlew :app:desktopTest         # Compose Desktop UI tests
./gradlew :app:desktopTest --tests '*EditorScreenTest'   # one app test class
./gradlew verifyRoborazziDesktop   # compare the screenshot tests with their goldens
./gradlew recordRoborazziDesktop   # re-record goldens, only for an intended visual change
./gradlew :app:run                 # run the desktop app
./gradlew :app:packageDeb          # build the .deb (app/build/compose/binaries/main/deb/)
./gradlew :androidApp:assembleDebug   # build the Android debug APK (needs an Android SDK)
./gradlew :androidApp:phoneUiTestAndroidTest   # Android tests, on an emulator Gradle starts
./scripts/ci.sh                    # everything CI runs, in order
./scripts/run-desktop.sh           # same as ./gradlew :app:run
```

## Code quality gates (CI enforces all of these)

```bash
./gradlew ktfmtCheck detekt     # formatting + static analysis; run before every commit
./gradlew ktfmtFormat           # fix formatting
./gradlew koverVerify           # coverage gate on :core
```

- **Formatting: ktfmt**, Google style, **100 columns**, for all Kotlin and `.kts`. Long `//`
  comments are not re-wrapped by ktfmt: wrap them by hand.
- **Static analysis: detekt** (`dev.detekt` 2.0.0-alpha series, the one that supports the Kotlin
  2.4 compiler). Config: `config/detekt/detekt.yml` (overrides only, each with a reason). **There is
  no baseline: fix findings, don't suppress them.** A narrow `@Suppress` with a reason comment is
  acceptable only where a rule conflicts with an API shape the code doesn't control. The overrides:
  `MagicNumber` ignores `@Composable` functions, ranges, enum arguments, tests and the theme;
  `TooManyFunctions` ignores overridden functions; `FunctionNaming` ignores composables. Default
  limits still apply elsewhere, so a long composable (`LongMethod`, 60 lines) is split, for
  example by moving its state into a holder class.
- **UI is Material 3 Compose components throughout.** Colours, type, shapes and spacing come from
  the app theme (`GrainCraftTheme`, `Spacing`); screens never use colour literals or `fontSize =`.
  A theme test enforces this. Hand-drawn UI is only for the board preview and the build diagrams.
- Comments explain *why the code is the way it is*, in the present tense. Do not write comments that
  refer to how the code used to be ("previously", "originally", "was moved from") or to plan/task
  numbers; they rot.

## Tests

- Write the test first, and **mutation-check** every test you add: break the code under test once,
  see the test fail, restore.
- Build math is the part where a mistake wastes real lumber. Every formula in the phase 1 design has
  hand-checked worked examples as tests.
- Fixtures are synthetic. Never commit real user data or credentials.
- **Layout:** core tests in `core/src/commonTest/` mirror the main packages, with the hand-checked
  worked examples in `Examples.kt`. App tests are in `app/src/desktopTest/`, also by package:
  view model tests drive virtual time (`EditorFixtures.kt`), UI tests use `runComposeUiTest` or
  `runDesktopComposeUiTest(width, height)`, and the fakes (`FakePlatform`, `FakeWorkspaceStore`,
  `FakeFileDialogs`, `FakeExternalBrowser`) are in `testutil/`. `FakePlatform`'s graph compiles
  the library on `Dispatchers.Unconfined`, so it is ready when the UI is idle.
  `EditorScreenHost.kt` has `withEditor` (a live editor alone) and `openInApp` (the whole app with
  key presses routed to the shortcuts as the window routes them). `PreviewExamples.kt` rebuilds
  examples A, B, C, D, E, E2, F, G and H, and the face-grain `faceG` and `faceH`.
- **Screenshot tests: Roborazzi** on Compose Desktop, with goldens in `app/screenshots/`, taken at
  1280 × 800 (the editor's mostly at 1400 × 900) with a fixed version, in light and dark.
  `ScreenshotComparator` in `testutil/Screenshots.kt` fails a screenshot when more than 0.1% of its
  pixels change at all, or more than 50 change clearly: shadow noise passes and a missing badge
  does not. `verifyRoborazziDesktop` runs in CI; run `recordRoborazziDesktop` only when a visual
  change is intended, look at every changed PNG before committing it, and say so in the PR.
  Dependency bumps (Compose, Skiko, Roborazzi) must pass `verifyRoborazziDesktop` with no golden
  changes.

## Version control and hosting

- Colocated **Jujutsu (`jj`) over Git**; the remote is `github.com/jgindin/graincraft`. Commit with
  `jj commit -m ...`, not `git commit`. Messages are a plain complete sentence on what changed and
  why. Use a heredoc or single quotes for messages containing backticks (double quotes make the
  shell eat them). Agents add the `Co-Authored-By:` trailer they were told to use.
- **Work on a bookmark, open a PR, and merge with "Rebase and merge" only.** Never squash and never
  create merge commits. `main` is protected: a PR is required (no approvals needed) and the `verify`
  check must pass on an up-to-date branch. The repository settings allow only "Rebase and merge",
  and merged branches are deleted automatically.
- **One purpose per commit and PR.** Before committing, check the diff against the commit message:
  anything the message does not account for comes out.
- Typical flow:
  ```bash
  jj new main                              # start from the current main
  # ... edit, test ...
  jj commit -m 'Plain sentence about what and why'
  jj bookmark create my-change -r @-
  jj git push --bookmark my-change
  gh pr create --head my-change --base main --fill   # --head is needed: jj leaves git HEAD detached
  # after the PR is merged on GitHub:
  jj git fetch                              # jj recognizes the rebase-merged commits by itself
  ```
- When `main` has moved and your branch is "out-of-date": `jj git fetch`,
  `jj rebase -b my-change -d main`, push.
- **Never commit credentials, keystores or API keys** (Google and Dropbox client ids included).
  `.gitignore` covers the usual files. If a secret is committed by mistake, stop and treat it as
  compromised; deleting it in a follow-up commit is not enough because the repository is public.
- Dependabot opens PRs weekly (Gradle and the workflow actions). Check CI before merging.

## CI and releases (`.github/workflows/ci.yml`, `release.yml`)

| Job | Runs | Required? |
|---|---|---|
| `verify` | `ktfmtCheck detekt`, then `:core:allTests :app:desktopTest verifyRoborazziDesktop koverVerify :app:packageDeb :androidApp:assembleDebug :androidApp:lintDebug` | **Yes** (branch protection) |
| `android-emulator` | `:androidApp:phoneUiTestAndroidTest`: starts, imports, turns and prints on an emulator | No |

`verify` runs `./scripts/ci.sh`, the single definition of the checks. The Roborazzi tasks for the
`desktop` target are `recordRoborazziDesktop` and `verifyRoborazziDesktop`.

`.github/workflows/release.yml` (workflow `Release`) is separate from `verify`:

| Job | Runs | Required? |
|---|---|---|
| `version` | reads `version.properties`; releases only on the push to `main` that changes `versionName` (or the first release) when its `v<versionName>` tag is new | No |
| `package-linux` | `:app:packageDeb`, on every PR and push | No |
| `package-windows` | twice, on `windows-latest` (x64) and `windows-11-arm` (ARM64): `:core:jvmTest :app:desktopTest :app:packageMsi` (`:app:packageMsi` only runs on Windows and builds for the runner's processor), with `-x64` or `-arm64` added to the MSI's name, on every PR and push | No |
| `package-android` | `:androidApp:assembleDebug`, on every PR and push; a test build, which `publish` does not attach | No |
| `publish` | creates the tag and the GitHub release with the packages, for a new version only | No |

Android release builds are shrunk by R8, code and resources. The emulator tests run against a build
shrunk the same way (`uiTest`), so they fail when R8 removes something the app needs. The app looks
nothing up by name, so `androidApp/proguard-rules.pro` has no rules; one added there must say what
needs it. Rules only the tests need go in `proguard-androidTest-app.pro`.

Android's `versionCode` comes from `versionName` (0.95 is 95, 1.0 is 1000). Test and release builds
are signed with the owner's keystore, alias `graincraft`, through the Gradle properties
`gindin.signing.storeFile`, `gindin.signing.storePassword` and `gindin.signing.keyPassword` in
`~/.gradle/gradle.properties`, which the owner's other Android apps share. Without them, as on
GitHub, test builds have Android's debug key and there is no release build. That key is
the Play *upload* key: Play App Signing signs what people install with a key Google keeps. The
Google project therefore needs an Android client for each fingerprint, the upload key's for test
builds and Play's for the released app. `./gradlew :androidApp:bundleRelease` builds the bundle to
upload, in `androidApp/build/outputs/bundle/release/`. The emulator tests run
in an app of their own (`…graincraft.uitest`), because Android's test runner uninstalls the app it
tests.

`.github/workflows/website.yml` publishes `site/` to GitHub Pages as `https://graincraft-studio.com`
(the domain is set in the repository's Pages settings) when it changes on `main`. Its
`privacy.html` is the policy that Google Play and Google's sign-in page link to, so a change to what
the app stores or sends has to change that page too, with its date.

Actions in `ci.yml` and `release.yml` are pinned by commit, with the version in a comment, because a
tag can be moved and the package jobs see the Google secrets. Dependabot updates both.

If `publish` fails, delete any draft release `v<version>` on GitHub and re-run the failed jobs.

## Planning documents

- `docs/play-store/`: the Google Play listing, declarations, pictures and release steps. A change to
  what the app stores or sends has to change the declarations too.
- `docs/roadmap.md`: the phases (1 core and Linux desktop, 2 more patterns, 3 3D viewer, 4 photo
  import, 5 Android, 6 choice of storage, 7 web, 8 prompts, 9 Windows).
- `docs/phase1/phase-1-design.md` and `phase-1-implementation.md`: the phase 1 design and its
  task-by-task plan, with a status note on each task once it is done. Each phase gets its own design and
  implementation plan under `docs/phaseN/`; keep status notes current when you finish work.
