# 05: Reorder and delete photos

**What to build:** On the listing she can hold and drag to reorder photos and videos, and delete a bad one after confirming. The order she sets is what everything else uses: the cover thumbnail, the share sheet and the upload.

**Blocked by:** 03

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Dragging changes the order of photos in listing.json and the order persists after restarting the app
- [x] Deleting asks for confirmation, removes the file from the folder and removes it from listing.json
- [x] The cover thumbnail on Listings follows the first item in the new order
- [x] Reordering and deleting can be done with TalkBack (accessibility actions, not only drag gestures)
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- 2026-12-20: The order lives only in listing.json's `photos`. Moving a photo or video never renames its file (01.jpg stays 01.jpg wherever it sits), so the cover, and later the share sheet and upload, just follow `photos`. `Listings.movePhoto(id, name, to)` and `Listings.deletePhoto(id, name)` live in the domain. Delete first sets the file aside under a hidden `.deleting-NN.ext` name, then saves listing.json, then removes the file. If the save fails the file goes back under its own name, and once it succeeds nothing can bring it back (so she never sees "couldn't delete" for a photo that is gone).
- Decisions:
  - **Each tile has a small × in its top-right corner to delete it.** The mockup shows no delete control. Tapping a tile is left free for ticket 06's "open any photo from the listing grid in the editor".
  - The confirmation reads "Delete photo 2?" (or "video") with Delete / Cancel.
  - **Hold-and-drag** is watched on the whole grid, not per tile, so the drag carries on while the tile moves between rows. The grid shows the new order live (the held tile lifts slightly and gets a border) and saves once, on letting go. Holding a gap or an empty cell picks up nothing.
  - **TalkBack** gets "Move earlier", "Move later" (only where possible) and "Delete" as custom actions on each tile. Delete still asks first.
  - The grid heading "Photos and video · N" and the hint "Hold and drag to reorder" come from the mockup. The hint shows only with two or more items.
  - A move shows straight away. If it can't be saved, the grid goes back to the order on the phone and a snackbar says "Couldn't move that photo. Try again." (the same for delete). Changes run one at a time, and only the latest one's result is shown.
- Tests:
  - Domain `ListingPhotoOrderTest`: order in listing.json and the index, names unchanged, both ends, bad positions and names, cover follows, delete removes the entry and the file, video, rollback when listing.json can't be written, the `moved` helper.
  - Robolectric `PhotoGridTest` (heading, confirm and cancel, TalkBack actions offered and run, drag across rows, drop in place, swipe without holding, holding an empty cell), `PhotoGridGeometryTest` and `PhotoOrderFlowTest`. The last runs through the real app: TalkBack and drag moves saved, cover follows, reopening shows the order, moves in a row, a fresh index rebuilt from the folders reads the order back, deletes, and failed move and delete.
  - Device `PhotoOrderDeviceTest`: real touch drag, TalkBack action, confirmed delete.
  - Maestro `05-reorder-and-delete-photos.yaml`: delete with Cancel, then Delete. Maestro can't hold then drag, so the drag is covered by the device test.
  - `./gradlew allTests` passes on `crystal_api36`. Domain: 100% lines, 134/143 mutants killed. The 9 survivors are the same as before; all 15 new mutants are killed. App: 98.4% lines. All 7 device tests and all 5 Maestro flows pass.
- Notes:
  - The grid geometry (`gridIndexAt`, `tileAt`) sits in `app`, so it is unit-tested but not mutation-tested (PIT runs on `domain` only).
  - Moving a tile into another row with a TalkBack action recreates its node, so TalkBack focus may not follow it. Worth a manual check with TalkBack on the phone.
  - During this ticket the emulator's Gboard once showed only its compact hardware-keyboard toolbar, and Maestro's `hideKeyboard` then acted as Back and left the form, failing flows 02–04. That cleared up by itself and all flows pass. The new flow doesn't use `hideKeyboard`.

