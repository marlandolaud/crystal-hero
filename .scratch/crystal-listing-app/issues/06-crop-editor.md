# 06: Crop editor

**What to build:** After each photo, the crop editor opens on it (Photo N of M). She can drag crop handles, pick an aspect preset (Free, 1:1, 4:5, 3:4), rotate 90°, flip, Reset, and Save over the original, or tap Keep as is to skip editing. She can also open any photo from the listing grid in the editor.

**Blocked by:** 03

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Save writes the edited image over the original file and the grid thumbnail updates
- [ ] Keep as is leaves the file byte-for-byte unchanged
- [ ] Each aspect preset locks the crop box to its ratio; Free does not
- [ ] Reset returns to the original image and crop
- [ ] Rotate and flip are applied to the saved file, not only shown on screen, and EXIF orientation is handled
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
