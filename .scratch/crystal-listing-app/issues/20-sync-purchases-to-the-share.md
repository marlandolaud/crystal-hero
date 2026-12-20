# 20: Sync purchases to the share

**What to build:** Each bulk purchase is also kept on the share as a folder under /Crystals/Purchases/ holding purchase.json and the receipt image, so purchases survive a phone change and can be read from a laptop.

**Blocked by:** 09, 15

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Creating or editing a purchase queues an upload of its folder, using the same upload rules as listings
- [ ] purchase.json holds every purchase field, including the cost-per-piece override
- [ ] Rebuild from share (ticket 14) also restores purchases and their links to listings
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
