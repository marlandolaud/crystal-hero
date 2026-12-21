# 12: Copy for posting and Share

**What to build:** On a listing, Copy for posting copies the description to the clipboard, and Share sends the listing's photos and videos, in her order and unchanged, through Android's share sheet to Depop, Marketplace or any other app.

**Blocked by:** 03

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Copy for posting puts the description on the clipboard and confirms with a short message
- [x] Share sends every photo and video through the share sheet in display order, through a FileProvider
- [x] Shared videos are the original files, not re-encoded
- [x] Share is disabled with an explanation when the listing has no photos
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- The button is labelled "Share photos", as in the mockup; it sends the videos too. One file goes as a single send, more as one multi-file send, all through the FileProvider (`files/Crystals/` only), in grid order, unchanged.
- Copy for posting copies the description as typed, saved or not. With no description it copies nothing and says "Write a description to copy".
- A listing whose files have left the phone has Share off with "Its photos are on the share, not this phone" until ticket 13 brings them back.

