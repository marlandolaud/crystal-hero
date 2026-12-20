# 14: Rebuild the index from the share

**What to build:** On a new or reset phone, once Samba settings are entered, the app can rebuild Listings from the listing.json files on the share. Folders without a listing.json are skipped as incomplete.

**Blocked by:** 09

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] A Rebuild from share action in Settings reads every /Crystals/<year>/<listing>/listing.json and fills the index
- [ ] Rebuilt listings show as On share, with thumbnails fetched from the share
- [ ] Incomplete folders (no listing.json) are skipped and counted in the result message
- [ ] Running it twice does not create duplicates
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
