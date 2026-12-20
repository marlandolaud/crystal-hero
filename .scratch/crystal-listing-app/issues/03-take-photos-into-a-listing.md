# 03: Take photos into a listing

**What to build:** From a listing she taps Take photos, and the in-app CameraX camera saves every shot straight into that listing's folder. Done returns to the listing, which shows a photo grid; Listings shows the first photo as the cover thumbnail and the updated photo count.

**Blocked by:** 02

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] The camera asks for camera permission and explains why if it is refused
- [x] The camera shows the listing's title and how many photos and videos it holds, with flash, flip, a thumbnail of the last shot, and Done
- [x] Photos are saved as numbered files (01.jpg, 02.jpg, …) in the listing folder and appended to photos in listing.json
- [x] No photo appears in the phone's gallery or Google Photos
- [x] Thumbnails load through Coil on both the listing grid and the Listings cover
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- 2026-12-20: Shots are taken into a hidden `.capture-*.jpg` in the listing folder, then moved to the next free number (`01.jpg`, `02.jpg`, … past `99`) and appended to `photos` in listing.json and the index. A number already used by any file in the folder is never reused, so nothing is overwritten. If listing.json can't be written, the shot is moved back rather than left numbered. CameraX writes straight to that file (no MediaStore), and the device test checks the MediaStore count is unchanged. Decisions: Take photos on a new listing saves it first (the camera needs a folder), and from then on it is that listing, open for editing. Save moved to a pinned bottom bar so it stays reachable below the growing form. Switch camera is hidden on phones without a front camera. The camera waits for CameraX to finish starting, so an early tap doesn't fail. A refused permission shows an explanation with Allow camera, Open settings and Not now, and it is re-checked on return from Settings. The camera is behind a `ListingCamera` interface: the JVM tests use a fake, and `CameraXCamera` is excluded from the JVM coverage gate and covered by `TakePhotosDeviceTest` on the emulator instead. Robolectric now runs at a Pixel 7 screen size (`robolectric.properties`). `./gradlew allTests` passes on `crystal_api36`: domain 100% lines, 102/111 mutants killed (92%); the new survivors are an equivalent early `return emptyList()` and Kotlin's inlined `count` overflow check. App: 99.1% lines.
- Left for later: the grid has no "Photos and video · N" heading from the mockup, and Switch camera uses the stock Refresh icon (the mockup has no flip glyph).
