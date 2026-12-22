# 16: Link a listing to a purchase

**What to build:** The listing screen gets a From bulk purchase dropdown listing her purchases newest first, each with supplier, date and pieces left. Picking one links the listing and shows its piece cost read-only beside the price. The dropdown also offers Not from a bulk purchase, where she types the cost, and New bulk purchase, which logs one without leaving the listing.

**Blocked by:** 15

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Linking a listing lowers that purchase's pieces-left count; unlinking or deleting the listing raises it again (deleting comes with ticket 17; the count follows from links, so it needs nothing more)
- [x] Each purchase on the Money screen lists the listings made from it
- [x] Not from a bulk purchase stores a typed cost on the listing
- [x] New bulk purchase returns to the listing with the new purchase selected
- [x] The link and cost are saved in listing.json
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Pieces left isn't stored: it is the purchase's pieces less the listings linked to it, read from the index (`Listings.madeFrom`). Linking, unlinking or moving a listing to another purchase changes it at once, and a listing that goes gives its piece back with no extra step. It never shows below 0, even if more listings are linked than the lot had.
- Decided 2026-12-21: the app has no Delete listing yet, and removing a listing is to be tied to Mark as sold: Remove asks "Was it sold?" (yes → Mark as sold); if not, "Keep it to post later?"; only if not again is it deleted. That flow is recorded on ticket 17. This ticket counts links so that the piece comes back when it lands.
- listing.json gets `"purchase": "<id>"` and `"cost": 8.00` (money as typed), each only when set, as `uploadedAt` is, so listings from before this ticket are unchanged. A linked listing's cost is the purchase's cost per piece when saved (purchases can't be edited yet), kept in listing.json so it travels with the photos and ticket 18 can total unsold stock from listings alone.
- A listing linked to a purchase that isn't on the phone (rebuilt from the share before ticket 20 brings purchases back) keeps its link and cost; the dropdown shows "A purchase not on this phone".
- A new listing starts on "Not from a bulk purchase", with the cost blank (allowed, like the price). Nothing is picked for her, so a listing is never linked to a lot by mistake.
- The Room index gains `purchaseId` and `cost` (schema version 3). The old index is dropped and rebuilt from the folders on first open.
- New bulk purchase opens Add purchase over the listing (its back button reads "Back to listing"). Saving returns with the purchase picked and what she typed kept; Back keeps what was picked before.
- Money lists the listings made from each purchase under its row ("Listed: Quartz pendant, Quartz necklace", newest first). The mockup has no design for this.
