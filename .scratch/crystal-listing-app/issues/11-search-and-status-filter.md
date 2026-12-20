# 11: Search and status filter

**What to build:** Listings gets a search bar and All / On phone / On share filter chips. Typing "quartz" finds every listing with that word in its title or description, using full-text search in the Room index.

**Blocked by:** 02

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Search matches words in the title and description, case-insensitively
- [ ] Filter chips combine with search
- [ ] An empty result shows a plain message, not a blank screen
- [ ] Search stays fast with 1,000 listings in the index (a test seeds them)
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
