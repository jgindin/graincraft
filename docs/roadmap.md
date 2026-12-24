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

The owner's main platform is a **native Linux desktop app**. Windows desktop, Android and web
follow later from the same code. Syncing between the owner's own devices uses a **Dropbox app
folder**. Sharing between users is out of scope, and nothing is designed for it.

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
| 2d. Stock in designs | Plan parts from the rack before buying (nesting strips onto offcuts), a cutting diagram per piece, a shopping-trip list of minimum board sizes, "what can I build now", and suggestions that favour woods in the rack. |
| 2e. Built | "Mark as built": a design's pieces leave the rack and its predicted leftovers go back in, labelled from their parent. |
| 3. 3D viewer | Orbitable 3D board in shared Compose code: pre-generated grain textures per face, edge profiles, juice groove, finger grips, feet, exploded glue-up view, raw / oiled / aged finishes. Finger grips and rubber feet wait for it: they need dimensions, a way to see them, and real routing steps. |
| 4. Photo and sketch import | Load a photo or sketch, crop and 4-corner deskew, ink thresholding, CIELAB colour matching to species, a ghost overlay under the editor. |
| 5. Android | Phone and tablet layouts, the system file picker for import and export, camera capture for phase 4, printing through Android's print system. |
| 6. Dropbox sync | Sync designs, shop profile, custom woods and the lumber rack through an app folder (`/Apps/GrainCraft Studio/`) on desktop and Android. Conflicts keep both copies. |
| 7. Web | Kotlin/Wasm build of the same app; IndexedDB storage; Dropbox sync in the browser. |
| 8. Plain-English prompts | Offline rule-based prompt parser, plus optional LLM and vision AI (Gemini, Ollama, OpenAI-compatible) that return a structured design. |
| 9. Windows | Done: an unsigned per-user `.msi` for x64 and one for ARM64, each built on a Windows CI runner of that processor, and attached to each GitHub release, with the data folder in `%APPDATA%`. |

Phase order after phase 1 is a proposal; the owner can reorder.

## Why Dropbox, not Google Drive or Firebase

Google Drive needs different sign-in mechanisms on each platform, short-lived tokens in the
browser, ID-based folder lookups, and a `drive.file` scope that can't see files made elsewhere.
Dropbox uses one OAuth flow with PKCE everywhere, has long-lived refresh tokens, addresses files by
path, and supports "fail if the file changed since revision X" uploads, which is exactly the
conflict check this app needs. Firebase only becomes worthwhile for sharing with other users or
live multi-device editing, and its Kotlin libraries are weakest on desktop. Sync sits behind one
interface, so a different back end can be added later without reworking the app. None of this is
in phase 1.

## Designs and plans

Each phase gets its own design and implementation plan under `docs/phaseN/`. Phase 1:
[phase1/phase-1-design.md](phase1/phase-1-design.md). Phase 2:
[phase2/phase-2-patterns-design.md](phase2/phase-2-patterns-design.md) (2a) and
[phase2/phase-2b-face-grain-design.md](phase2/phase-2b-face-grain-design.md) (2b), planned in
[phase2/phase-2b-implementation.md](phase2/phase-2b-implementation.md).
