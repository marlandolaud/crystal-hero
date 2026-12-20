# 16: Link a listing to a purchase

**What to build:** The listing screen gets a From bulk purchase dropdown listing her purchases newest first, each with supplier, date and pieces left. Picking one links the listing and shows its piece cost read-only beside the price. The dropdown also offers Not from a bulk purchase, where she types the cost, and New bulk purchase, which logs one without leaving the listing.

**Blocked by:** 15

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Linking a listing lowers that purchase's pieces-left count; unlinking or deleting the listing raises it again
- [ ] Each purchase on the Money screen lists the listings made from it
- [ ] Not from a bulk purchase stores a typed cost on the listing
- [ ] New bulk purchase returns to the listing with the new purchase selected
- [ ] The link and cost are saved in listing.json
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
