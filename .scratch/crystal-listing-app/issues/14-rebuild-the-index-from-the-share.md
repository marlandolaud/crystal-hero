# 14: Rebuild the index from the share

**What to build:** On a new or reset phone, once Samba settings are entered, the app can rebuild Listings from the listing.json files on the share. Folders without a listing.json are skipped as incomplete.

**Blocked by:** 09

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] A Rebuild from share action in Settings reads every /Crystals/<year>/<listing>/listing.json and fills the index
- [x] Rebuilt listings show as On share, with thumbnails fetched from the share
- [x] Incomplete folders (no listing.json) are skipped and counted in the result message
- [x] Running it twice does not create duplicates
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Thumbnails come from the share's own files (decided 2026-12-21): each photo and video is downloaded to the listing folder, shrunk with the same thumbnail maker Remove from phone uses, and the full-size copy deleted. Nothing new is written to the share, but every video comes down once in full.
- Rebuild from share is at the bottom of Settings, under "New phone", with a "Rebuilding · 2 of 10" line while it runs. A listing comes back only once its listing.json and thumbnails are all on the phone (built in a hidden folder, then moved into place), so a rebuild cut off partway can just be run again.
- A listing already on the phone (same id at the end of its folder name) is left as it is, never fetched again. Only year folders (four digits) are read, so Reports and Purchases are never counted as incomplete. A listing.json that can't be read, or that names a file outside its folder, counts as incomplete. A file listing.json names that isn't on the share only goes without its thumbnail. Rebuilt listings are always On share, whatever their listing.json says, so Share can bring their files back.
- No Maestro flow: Maestro runs the installed app with no share to rebuild from. The Compose device test covers it on a device with the share kept in memory.

