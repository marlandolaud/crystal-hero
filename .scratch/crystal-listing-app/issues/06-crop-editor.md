# 06: Crop editor

**What to build:** After each photo, the crop editor opens on it (Photo N of M). She can drag crop handles, pick an aspect preset (Free, 1:1, 4:5, 3:4), rotate 90°, flip, Reset, and Save over the original, or tap Keep as is to skip editing. She can also open any photo from the listing grid in the editor.

**Blocked by:** 03

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Save writes the edited image over the original file and the grid thumbnail updates
- [x] Keep as is leaves the file byte-for-byte unchanged
- [x] Each aspect preset locks the crop box to its ratio; Free does not
- [x] Reset returns to the original image and crop
- [x] Rotate and flip are applied to the saved file, not only shown on screen, and EXIF orientation is handled
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- 2026-12-20: The editor is its own screen (`listing/{id}/photo/{name}`). The camera opens it after each photo it saves, and Save or Keep as is goes back to the camera. Tapping a photo tile in the grid opens it too, and goes back to the listing. A video tile opens nothing (trim, ticket 07, was dropped). The title counts photos only, in the listing's order ("Photo 2 of 3").
- The geometry lives in the domain. `Orientation` is a turn plus a mirror, and maps the 8 EXIF tags. `CropEdit` holds the crop box over the photo as she sees it (upright from its EXIF), plus the presets, corner drags, moving the box, Rotate (a quarter turn anticlockwise, as the mockup's icon shows), Flip (left to right as she sees it) and Reset. `cut()` gives the box in the file's own pixels and the orientation to apply.
- Saving (`app/editor/PhotoFiles.kt`) decodes the file's raw pixels, cuts the box out, then turns and mirrors it with one matrix and writes a JPEG at quality 95. The result has upright pixels and no EXIF, so nothing turns it twice. `Listings.replacePhoto` writes into a hidden `.editing-*.jpg` beside the original, then moves it over the original in one atomic step. listing.json doesn't change. If writing fails, the original is untouched and the snackbar says "Couldn't save that photo. Try again.".
- Decisions:
  - **Save with nothing changed writes nothing**, the same as Keep as is. Re-encoding an untouched JPEG would only lose quality.
  - **Back is Keep as is.**
  - **With a preset, a corner follows whichever side the finger moved more**, and the opposite corner stays put. The box stays on the photo, and no side gets smaller than a tenth of the photo's shorter side. Picking a preset gives the largest box of that shape, centred. Rotate with a preset refits the box. Dragging inside the box moves it (not in the ticket, but needed to place a locked box).
  - A photo that can't be read shows "Couldn't open this photo." and can only be kept.
  - The grid thumbnail updates because Coil 2 keys a file by its path and last-modified time, and Save replaces the file.
- Tests:
  - Domain `OrientationTest`, `CropEditTest`, `ListingPhotoEditTest`: 100% lines on the new code. Pitest: 233/242 overall. The 9 survivors are the ones from before; every new mutant is killed. `./gradlew allTests` passes on `crystal_api36`: app 98.5% lines, domain 99.4%, 9/9 device tests, 6/6 Maestro flows.
  - Robolectric with native graphics:
    - `PhotoFilesTest`: real JPEGs in four coloured quarters, crop, rotate, flip, EXIF 6, preset.
    - `EditorScreenTest`: controls, presets, handle and box drags, Reset, Back, the shading outside the box, can't-read, saving.
    - `EditorFlowTest`: camera → editor, Keep as is byte-for-byte, Save over the original, an untouched Save writes nothing, opening from the grid, a video doesn't open the editor, a failed save, an unreadable photo.
    - New `PhotoGridTest` cases: tap, and the TalkBack "Edit" action.
  - Existing flow tests (`PhotoFlowTest`, `VideoFlowTest`, `PhotoOrderFlowTest`, `TakePhotosDeviceTest`, Maestro 03 and 05) now tap Keep as is after each photo, as agreed. `FakeCamera.bytes` became settable.
  - Device `EditorDeviceTest`: a real CameraX photo, a real touch drag of a handle plus Rotate, Save, then the saved size and upright EXIF are checked. Also open from the grid, then Keep as is leaves the file unchanged.
  - Maestro `06-crop-editor.yaml`.
- Notes:
  - Edits in progress are lost if the phone is turned while the editor is open (the activity is recreated and the photo reloads). Worth a later ticket if it bothers her.
  - Saving decodes the whole photo (about 48 MB for 12 MP) and frees it before encoding. That is fine on the Pixel 9a, but worth watching if photos get much bigger.
  - Saving drops the photo's EXIF (date taken, and GPS if the camera wrote it). Ticket 09 should make sure hidden working files (`.editing-*`, `.capture-*`, `.deleting-*`) left by a crash are never uploaded.

