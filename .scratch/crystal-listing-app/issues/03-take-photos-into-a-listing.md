# 03: Take photos into a listing

**What to build:** From a listing she taps Take photos, and the in-app CameraX camera saves every shot straight into that listing's folder. Done returns to the listing, which shows a photo grid; Listings shows the first photo as the cover thumbnail and the updated photo count.

**Blocked by:** 02

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] The camera asks for camera permission and explains why if it is refused
- [ ] The camera shows the listing's title and how many photos and videos it holds, with flash, flip, a thumbnail of the last shot, and Done
- [ ] Photos are saved as numbered files (01.jpg, 02.jpg, …) in the listing folder and appended to photos in listing.json
- [ ] No photo appears in the phone's gallery or Google Photos
- [ ] Thumbnails load through Coil on both the listing grid and the Listings cover
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
