# 15: Log bulk purchases

**What to build:** A Money screen with Add purchase. She logs a bulk purchase once: date, supplier (Alibaba, eBay or other), item cost, shipping, import duties or customs fees, sales tax, number of pieces, notes, and a receipt screenshot or photo. The app shows the purchase total and the cost per piece, which she can override.

**Blocked by:** 02

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Purchase total is the sum of the cost fields; cost per piece is total ÷ pieces, rounded to the cent
- [ ] She can override the cost per piece, and the override is kept
- [ ] The receipt image is stored with the purchase in app-private storage
- [ ] Money lists purchases newest first with supplier, date, cost per piece, pieces left and total
- [ ] Money calculations are unit tested, including rounding
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
