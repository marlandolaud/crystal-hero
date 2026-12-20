# 02: Create a listing

**What to build:** She taps New listing, types a title (required), an optional description and an optional price, and saves. The listing is written as its own folder with a listing.json in app-private storage (not the camera roll), indexed in Room, and appears at the top of Listings with its date and an On phone status.

**Blocked by:** 01

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] A listing can't be saved without a title
- [ ] The folder name is the date, the slugged title and a short id, so two listings with the same title never collide
- [ ] listing.json holds id, title, description, price, createdAt, photos (empty) and status draft
- [ ] Listings shows every listing newest first, with title, date, photo count and status
- [ ] Editing a listing's title, description or price updates both listing.json and the index
- [ ] Folder and listing.json are the source of truth: the Room index can be rebuilt from the folders on the phone
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
