# 07: Trim a video

**What to build:** Opening a video in the editor shows a trim control instead of crop: she sets a start and an end and saves. The trimmed clip keeps the original quality, with no re-encoding where the phone allows it.

**Blocked by:** 04, 06

**Status:** wontfix

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Trim saves a clip from the chosen start to end and replaces the original in the listing
- [ ] The trimmed file keeps the original resolution, frame rate and codec
- [ ] The duration badge in the grid updates after the trim
- [ ] Cancel leaves the video unchanged
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- 2026-12-20: Taken off the roadmap at her request. Videos are kept as recorded; tapping a video in the grid opens nothing.
