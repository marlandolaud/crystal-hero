# 15: Log bulk purchases

**What to build:** A Money screen with Add purchase. She logs a bulk purchase once: date, supplier (Alibaba, eBay or other), item cost, shipping, import duties or customs fees, sales tax, number of pieces, notes, and a receipt screenshot or photo. The app shows the purchase total and the cost per piece, which she can override.

**Blocked by:** 02

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Purchase total is the sum of the cost fields; cost per piece is total ÷ pieces, rounded to the cent
- [x] She can override the cost per piece, and the override is kept
- [x] The receipt image is stored with the purchase in app-private storage
- [x] Money lists purchases newest first with supplier, date, cost per piece, pieces left and total
- [x] Money calculations are unit tested, including rounding
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Decided 2026-12-21: a purchase has an optional Name ("Quartz points"), which the spec's field list lacked but the Money mockup shows. Rows read "Quartz points, 30 pcs" (just "30 pcs" with no name).
- Decided 2026-12-21: purchases are folders, like listings: `<filesDir>/Purchases/<date>_<name or supplier>_<id>/purchase.json` beside `receipt.<ext>`, so ticket 20 can send each folder to `/Crystals/Purchases/` as is. They are kept outside `Crystals/` on the phone, because every folder under there is read as a year of listings. A purchase is built in a hidden `.adding-` folder and moved into place once whole, so a receipt that can't be copied leaves nothing behind.
- Money is in purchase.json as typed (35.50, not 35.5), like listing.json. Cost per piece is the total ÷ pieces, rounded half up to the cent. Her override is stored as `costPerPieceOverride` (null when she left it blank) and wins over the split.
- The date is typed year first (2026-11-28) and starts on today. Item cost and pieces are needed; shipping, duties and sales tax may be left blank and count as $0. The form shows "Total $240.00 · $8.00 each" as she types.
- The receipt is picked with Android's photo picker (screenshots and photos) and copied unchanged. "Pieces left" equals pieces until ticket 16 links listings. Dates from another year show the year ("Oct 14, 2025").
- Purchases can't be edited or deleted yet: nothing in this ticket asked for it.
- The Maestro flow logs a purchase without a receipt, because Maestro can't drive the system photo picker. MoneyFlowTest covers the receipt.
- PIT survivors in this ticket are equivalent: `getOrThrow` on values already checked, a branch inlined from the stdlib, and `prettyPrint` in PurchaseJson's static initializer, which PIT can't re-run. PurchasesTest does catch a JSON that isn't pretty-printed (checked by hand).
- From review: a receipt Android no longer lets the app read (its picker permission ends when the app is restored after being closed) is said on screen as "Couldn't read that receipt" instead of crashing on Save (MoneyViewModelTest).
- Open question for her: "Other" supplier has no field for the shop's name, so an Etsy lot is "Other" with the shop in Notes. The live "Total · $X each" line always shows the even split, even when she types her own cost per piece.
- Maestro flow 12 (copy for posting) fails on this emulator at "Description copied" on the commit before this ticket too: the snackbar is gone before the check. It isn't touched here.
