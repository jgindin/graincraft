# Releasing on Google Play

What is left to do by hand, in order. The texts are in [listing.md](listing.md), the answers in
[declarations.md](declarations.md) and the pictures in [graphics](graphics).

## Once, before the first release

1. **Back up the upload key.** Keep a copy of the keystore and its password somewhere other than
   this computer. Google can replace a lost upload key, but it takes time.
2. **Create the app** in Play Console: GrainCraft Studio, app, free. Keep the default signing choice,
   where Google makes and holds the app signing key.
3. **Build the bundle** and upload it as an internal test:
   `./gradlew :androidApp:bundleRelease`, which writes to
   `androidApp/build/outputs/bundle/release/`.
4. **Set up Google sign-in**, in the same Google Cloud project as the desktop app, so both see the
   same Drive folder. Create two OAuth clients of type Android, both for the package
   `com.gindin.graincraft`:
   - one with the SHA-1 of the upload key, for builds made on this computer
   - one with the SHA-1 of the app signing key, shown in Play Console on the app signing page once
     the first bundle is uploaded
5. **Verify the domain** `graincraft-studio.com` in Google Search Console, then fill in the home page
   and privacy policy on the project's branding page and submit it for verification. Set the
   project's publishing status to "In production": while it is "Testing", people are signed out of
   Drive after 7 days.
6. **Try the internal test** on a phone and a tablet, installed from Play. Uninstall any test build
   first, because it has a different signature. Check these, since the automated tests cannot:
   - connecting Google Drive, and a change on the computer reaching the phone and back
   - printing a board
7. **Fill in the store listing and the declarations**, and add the pictures. The sign-in details need a
   Google account made only for the review; check that it can connect Google Drive in the internal
   test.
8. **Choose the countries, and send the release for review.** A personal account made after
   November 13, 2023 must first run a closed test with 12 people for 14 days. An older one can go
   straight to production.

## Each later release

Raise `versionName` in `version.properties`, which gives the higher `versionCode` Play asks for,
build the bundle and upload it. Check that [declarations.md](declarations.md) and the privacy policy
still hold.

## Pictures

| Files | Where in Play Console |
|---|---|
| `icon-512.png` | App icon |
| `feature-1024x500.png` | Feature graphic |
| `phone-*` | Phone screenshots |
| `tablet7-*` | 7-inch tablet screenshots |
| `tablet10-*` | 10-inch tablet screenshots |

The screenshots are the app's own screens, drawn by its test tools with made-up boards and lumber,
so they have no Android status bar. Replace them when the screens change noticeably.
