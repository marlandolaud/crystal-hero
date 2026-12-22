# 18: Money totals

**What to build:** The top of the Money screen shows, for the chosen year to date: profit, gross sales, fees and shipping, and cost of items sold, plus gross sales by platform with the number of sales, a by-month breakdown, and the value of unsold stock at cost.

**Blocked by:** 17

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Totals match hand-calculated figures for a seeded set of purchases and sales
- [x] Gross sales are shown per platform (as on a 1099-K: before fees and shipping)
- [x] Unsold stock value is the sum of piece costs of linked listings not yet sold
- [x] A year picker switches every figure to that year
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Decided 2026-12-22, while doing ticket 18: gross sales are sale price + shipping charged to the buyer (what a 1099-K reports as gross payments), and Fees + shipping are platform fees + shipping she paid. So profit = gross sales − fees and shipping − cost of items sold, which adds up each sale's profit (net payout − cost). This matches the mockup's sample numbers ($2,940.00 − $612.30 − $1,043.20 = $1,284.50).
- A sale is counted in the year of its date sold. Each figure is for that year; the year picker offers this year and every year with a listing made or a sale, newest first, and starts on the newest.
- Unsold stock counts every listing with a cost that hadn't sold: a piece of a bulk purchase or a one-off cost she typed (a one-off buy is stock too). Pieces of a purchase not yet made into a listing aren't counted. For this year it is "on hand" today; for an earlier year it is the stock at that year's end (listings made by Dec 31 and not sold by then).
- A sale whose listing has no cost counts its cost as $0 in the totals, and Money says how many such sales there are, so profit is too high until a cost is added (in the spirit of ticket 17's "a missing cost isn't $0").
- By month lists the months with sales, in order, each with the number of sales, gross sales and profit. Gross by platform is biggest first, with a bar for each platform's share, as in the mockup.
- Totals come from the listings in the index, so a sold listing removed from the phone (still in the index) is counted. The figures are read when Money opens.
- Open question for the user (from review): the spec's "Unsold inventory value: sum of piece costs for items not yet sold" could also count a purchase's pieces not yet made into a listing (e.g. a 30-piece lot with 5 listed would count all 25 others). The ticket says linked listings, so they're left out for now.
