# 18: Money totals

**What to build:** The top of the Money screen shows, for the chosen year to date: profit, gross sales, fees and shipping, and cost of items sold, plus gross sales by platform with the number of sales, a by-month breakdown, and the value of unsold stock at cost.

**Blocked by:** 17

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Totals match hand-calculated figures for a seeded set of purchases and sales
- [ ] Gross sales are shown per platform (as on a 1099-K: before fees and shipping)
- [ ] Unsold stock value is the sum of piece costs of linked listings not yet sold
- [ ] A year picker switches every figure to that year
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
