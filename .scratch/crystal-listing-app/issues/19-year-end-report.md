# 19: Year-end report

**What to build:** One tap on Year-end report produces, for the chosen year, a CSV of every sale and every purchase and a PDF summary with totals by platform and the receipt photos attached. She can share both, and both are also saved to the share under /Crystals/Reports/<year>/.

**Blocked by:** 18, 08

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] The CSV has one row per sale and one per purchase, with the figures used on the Money screen
- [ ] The PDF totals match the Money screen for that year and include each receipt image
- [ ] Both files are offered through the share sheet and uploaded to /Crystals/Reports/<year>/
- [ ] If the share can't be reached, the files are still produced on the phone and the upload waits
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
