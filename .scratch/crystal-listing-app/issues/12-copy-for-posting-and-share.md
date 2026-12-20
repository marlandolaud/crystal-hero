# 12: Copy for posting and Share

**What to build:** On a listing, Copy for posting copies the description to the clipboard, and Share sends the listing's photos and videos, in her order and unchanged, through Android's share sheet to Depop, Marketplace or any other app.

**Blocked by:** 03

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Copy for posting puts the description on the clipboard and confirms with a short message
- [ ] Share sends every photo and video through the share sheet in display order, through a FileProvider
- [ ] Shared videos are the original files, not re-encoded
- [ ] Share is disabled with an explanation when the listing has no photos
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
