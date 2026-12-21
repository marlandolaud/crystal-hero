# 11: Search and status filter

**What to build:** Listings gets a search bar and All / On phone / On share filter chips. Typing "quartz" finds every listing with that word in its title or description, using full-text search in the Room index.

**Blocked by:** 02

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Search matches words in the title and description, case-insensitively
- [x] Filter chips combine with search
- [x] An empty result shows a plain message, not a blank screen
- [x] Search stays fast with 1,000 listings in the index (a test seeds them)
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Search matches each typed word as the start of a word ("qua" finds quartz while typing), and every word must match. Typed punctuation and FTS operators are read as plain words.
- Open question: a listing being sent shows "Uploading" but is still under the On phone chip, because its files are still on the phone.
- The index database moved to version 2 (FTS table). An older index is dropped and rebuilt from the folders.
