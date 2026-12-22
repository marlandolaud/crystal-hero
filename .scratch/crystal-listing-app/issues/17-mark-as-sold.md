# 17: Mark as sold

**What to build:** On a listing, Mark as sold asks for date sold, platform, sale price, shipping charged to the buyer, platform fees and shipping she paid. The app shows net payout and profit, and the listing shows it is sold.

**Blocked by:** 16

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Net payout = sale price + shipping charged − platform fees − shipping paid
- [x] Profit = net payout − piece cost
- [x] The sale is stored as a sale object in listing.json and in the index
- [x] A sale can be edited or undone
- [x] Sold listings can be filtered on Listings
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Decided 2026-12-21, while doing ticket 16: Delete listing is tied to marking sold. Removing a listing first asks "Was it sold?": yes goes to Mark as sold. If not, it asks whether to keep it to post later: yes keeps it as it is. Only if not again is the listing deleted (folder and index row), which gives its piece back to the purchase it came from (pieces left is counted from links, see ticket 16).
- Decided 2026-12-21 (with the user): the platform is a fixed list: Depop, Facebook Marketplace, eBay, Etsy, Other (listing.json spells them `depop`, `facebook`, `ebay`, `etsy`, `other`), so ticket 18/19 totals by platform group cleanly.
- listing.json gets a `sale` object only once sold: `{"date": "2026-12-20", "platform": "depop", "price": 24.00, "shippingCharged": 5.5, "fees": 3.10, "shippingPaid": 0}`, money as typed. The date and sale price are required; the other amounts default to 0. Undo sale takes the object away. The Room index keeps the six fields as columns (schema version 4, rebuilt from the folders).
- Mark as sold is its own screen, opened from the listing (which saves what she typed first). It starts from today and the listing's price, and shows net payout and profit as she types. With no cost on the listing there's no profit to show ("Add a cost to the listing to see profit"): a missing cost isn't counted as $0. Once sold, the listing shows "Sold Dec 20 on Depop" and "Net payout $21.00 · Profit $13.00", and the button reads Edit sale, which also offers Undo sale (asked first).
- A sold listing's status reads Sold, wherever it is kept. Listings gains a Sold chip; On phone and On share leave sold listings out (decided with the user).
- Delete listing is a new button on saved listings (Remove from phone is unchanged), and runs the flow above. It only deletes the phone's copy; a copy on the share stays. It isn't offered while the listing is being sent, nor once sold: a sale is a record to keep, so she undoes it first (decided with the user after review: deleting a sold listing would have given its piece back and lost the sale).
- Follow-up (decided with the user): a sale or undo on a listing already on the share changes only the phone's listing.json, as editing one already does, so Rebuild from share brings it back without its sale. It needs syncing listing changes to the share, in the spirit of ticket 20.
