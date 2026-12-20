# 02: Create a listing

**What to build:** She taps New listing, types a title (required), an optional description and an optional price, and saves. The listing is written as its own folder with a listing.json in app-private storage (not the camera roll), indexed in Room, and appears at the top of Listings with its date and an On phone status.

**Blocked by:** 01

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] A listing can't be saved without a title
- [x] The folder name is the date, the slugged title and a short id, so two listings with the same title never collide
- [x] listing.json holds id, title, description, price, createdAt, photos (empty) and status draft
- [x] Listings shows every listing newest first, with title, date, photo count and status
- [x] Editing a listing's title, description or price updates both listing.json and the index
- [x] Folder and listing.json are the source of truth: the Room index can be rebuilt from the folders on the phone
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- 2026-12-20: Built on branch `ticket-01-app-skeleton`. Listings are folders under app-private `files/Crystals/<year>/<date>_<slug>_<id>/listing.json`, mirroring the share layout; Room (`listing-index.db`) is only an index, rebuilt from the folders when it's empty on start. Decisions: editing the title renames the folder (id and date kept); a price is optional and must be a plain amount (24 or 24.50, a leading `$` is allowed); slugs drop accents and stop at 48 characters. `./gradlew allTests` passes on `crystal_api36`. Domain: 100% line coverage, 85/90 mutants killed (94%); the 5 left are plain getters and a static initializer PIT can't reach (a hand mutation showed the test catches it). PIT now skips Kotlin's compiler-inserted null checks (`avoidCallsTo kotlin.jvm.internal`). App: 98.9% line coverage. Also fixed a race in `allTests` where the Maestro install could run before the device tests uninstalled the app.
- Known, left for later: an edit saved after the listing's folder was removed outside the app throws (only reachable once Remove from phone exists, ticket 10); two listings created within the same second may list in either order.
