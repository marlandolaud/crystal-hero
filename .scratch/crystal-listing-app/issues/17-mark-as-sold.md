# 17: Mark as sold

**What to build:** On a listing, Mark as sold asks for date sold, platform, sale price, shipping charged to the buyer, platform fees and shipping she paid. The app shows net payout and profit, and the listing shows it is sold.

**Blocked by:** 16

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Net payout = sale price + shipping charged − platform fees − shipping paid
- [ ] Profit = net payout − piece cost
- [ ] The sale is stored as a sale object in listing.json and in the index
- [ ] A sale can be edited or undone
- [ ] Sold listings can be filtered on Listings
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
