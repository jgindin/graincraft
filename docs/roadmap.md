# GrainCraft Studio roadmap

## Intent

GrainCraft Studio helps a woodworker design a cutting board and then build it. You pick the woods,
the pattern and the finished size. The app shows what the board will look like, warns about wood
choices that are bad for a cutting board, and works backwards to a shop plan: what lumber to buy,
what to cut, in what order to glue, and how much to allow for saw kerf, trimming and flattening,
given the tools in your shop.

Two things matter most:

- **The preview must truly reflect what's being built.** It doesn't need to be photorealistic, but
  each piece must show the right species, the right grain (end-grain rings or long-grain lines),
  and the effects of how it was built (for example, neighbouring end-grain cells that came from the
  same strip show the same rings, mirrored where a slice was flipped).
- **The build math must be right.** A wrong dimension wastes expensive lumber.

The owner's main platform is a **native Linux desktop app**. Windows desktop, Android and web follow
later from the same code. Each person chooses where their data is kept: **on their own device only,
or synced between their devices through Google Drive**, with Dropbox to follow. Sharing between
users is out of scope, and nothing is designed for it.

The original idea came from a long spec covering eight pattern families, a 3D viewer, photo and
sketch import, AI prompts, three platforms and Google Drive sync. This roadmap splits that into
phases.

## Roadmap

Each phase ends with a usable app.

| Phase | What it adds |
|---|---|
| **1. Core and Linux desktop** | Wood catalog with cutting-board ratings, units, shop tool profile; stripes (edge grain and end grain), checkerboard and brick (end grain); build math and step-by-step build guide; 2D preview; HTML shop packet; local saving; Material 3 desktop app. Designed below. |
| **2a. More end-grain patterns** | Built: the shop-step recipe engine (phase 1 moved onto it), design schema 2, the pattern picker, wood suggestions, and basketweave, pixel grid (with a paint canvas and identical-row sharing), chaotic, chevron (30° to 60°) and tumbling cubes. See [phase2/phase-2a-implementation.md](phase2/phase-2a-implementation.md). |
| **2b. Face grain** | Built: face-grain stripes, a bookmatch and bandsaw settings (below). |
| 2c. Lumber rack | Every piece of lumber in the shop, scraps included: pencil labels that are never reused, cutting a piece into labelled leftovers, totals, and a keep-or-toss check that says what a piece is good for. **Built.** Designed in [phase2/phase-2c-lumber-rack-design.md](phase2/phase-2c-lumber-rack-design.md), planned in [phase2/phase-2c-implementation.md](phase2/phase-2c-implementation.md). |
| 2d. Boards from your lumber | Plan a board's strips from the pieces you have before buying: a cutting diagram per piece, a shopping list that says how big the boards must be, which designs you can build now, and wood suggestions limited to woods you have. A board marked in progress claims its pieces, and other designs plan around them. Built, except for combining the boards in progress of two devices that both changed the lumber list before syncing, so it is not done. Designed, with 2e, in [phase2/phase-2d-boards-from-lumber-design.md](phase2/phase-2d-boards-from-lumber-design.md), planned in [phase2/phase-2d-implementation.md](phase2/phase-2d-implementation.md). |
| 2e. Built | Record the cuts of a board in progress, so its leftovers go back in the lumber list labelled from their piece, and mark the board as built. Both can be done in the app; combining what two devices recorded is missing, as for 2d. |
| 2f. Suit the board to the lumber | For a board short of lumber, choose between keeping it as designed and letting the app adjust it so more offcuts work, such as gluing up two shorter panels in place of a long one. Outlined in the 2d design. |
| 3. 3D viewer | Orbitable 3D board in shared Compose code: pre-generated grain textures per face, edge profiles, juice groove, finger grips, feet, exploded glue-up view, raw / oiled / aged finishes. Finger grips and rubber feet wait for it: they need dimensions, a way to see them, and real routing steps. |
| 4. Photo and sketch import | Load a photo or sketch, crop and 4-corner deskew, ink thresholding, CIELAB colour matching to species, a ghost overlay under the editor. |
| 5. Android | A phone and tablet app for the shop: the Woods, Rack, Shop and Settings screens in full, and the designs to look at and print, with their preview, build guide, lumber and issues. Boards are still made on the desktop. Released once phase 6's storage works on it. Shop calculators (board feet, fractions) may follow. Designed in [phase5/phase-5-android-design.md](phase5/phase-5-android-design.md), planned in [phase5/phase-5-implementation.md](phase5/phase-5-implementation.md). |
| 6. Choice of storage | Keep data on this device only, or sync designs, custom woods, the shop profile, the lumber rack and units through a visible Google Drive folder. Every device keeps a full copy and works offline; two versions of a design are both kept, and the rest is combined. Dropbox and other storage can be added later. Designed in [phase6/phase-6-storage-design.md](phase6/phase-6-storage-design.md). |
| 7. Web | Kotlin/Wasm build of the same app; IndexedDB storage; the same choice of storage in the browser. |
| 8. Plain-English prompts | Offline rule-based prompt parser, plus optional LLM and vision AI (Gemini, Ollama, OpenAI-compatible) that return a structured design. |
| 9. Windows | Done: an unsigned per-user `.msi` for x64 and one for ARM64, each built on a Windows CI runner of that processor, and attached to each GitHub release, with the data folder in `%APPDATA%`. |

Phase order after phase 1 is a proposal; the owner can reorder.

## Why Google Drive first, and not Dropbox alone or Firebase

More people already have a Google account, and on Android it is usually already on the phone. The
access GrainCraft needs (`drive.file`, only the app's own files) does not require Google's app
review, and sign-in works on Linux, Windows and Android.

Dropbox has two technical advantages: files are addressed by path, and an upload can be refused if
the file changed since revision X. Google documents no such check, so the app notices an overwrite
afterwards and repairs it from its own copy. Dropbox in turn wants to approve the app once 50 people
have connected. It is the next provider, not the only one.

Firebase only becomes worthwhile for sharing with other users or live multi-device editing, and its
Kotlin libraries are weakest on desktop. Sync sits behind one interface, so Dropbox or a storage
service can be added later without reworking the app. The facts and their sources are in the
[phase 6 design](phase6/phase-6-storage-design.md).

## Designs and plans

Each phase gets its own design and implementation plan under `docs/phaseN/`. Phase 1:
[phase1/phase-1-design.md](phase1/phase-1-design.md). Phase 2:
[phase2/phase-2-patterns-design.md](phase2/phase-2-patterns-design.md) (2a) and
[phase2/phase-2b-face-grain-design.md](phase2/phase-2b-face-grain-design.md) (2b), planned in
[phase2/phase-2b-implementation.md](phase2/phase-2b-implementation.md).
