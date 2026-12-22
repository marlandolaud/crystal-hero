# 19: Year-end report

**What to build:** One tap on Year-end report produces, for the chosen year, a CSV of every sale and every purchase and a PDF summary with totals by platform and the receipt photos attached. She can share both, and both are also saved to the share under /Crystals/Reports/<year>/.

**Blocked by:** 18, 08

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] The CSV has one row per sale and one per purchase, with the figures used on the Money screen
- [x] The PDF totals match the Money screen for that year and include each receipt image
- [x] Both files are offered through the share sheet and uploaded to /Crystals/Reports/<year>/
- [x] If the share can't be reached, the files are still produced on the phone and the upload waits
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Done 2026-12-22. Year-end report (CSV + PDF) is a button at the foot of Money, for the year picked there. It makes `<year>-sales-and-purchases.csv` and `<year>-summary.pdf` in app storage (`Reports/<year>/`, replacing any made before), opens the share sheet with both, and queues them for the share's `Reports/<year>/` (WorkManager, same network and retry rules as listings: it waits for as long as the server can't be reached; a refused login stops it). The note under the button says where the copy goes.
- The CSV has one row per sale (by date) then one per purchase (by date), with Money's figures: gross sales = price + shipping charged, fees + shipping, net payout, cost, profit. A sale with no cost counts it as 0.00, as Money does, and its Notes say so. Text a spreadsheet would run as a formula gets a leading apostrophe.
- The PDF has Money's totals for the year (profit, gross sales, fees + shipping, cost of items sold, unsold stock), gross sales by platform with the number of sales (as on a 1099-K), by month, the year's bulk purchases with their totals, then each receipt on a page of its own. A receipt that can't be added is noted on its purchase's line.
- Decided with the user: the PDF is written by a small PDF writer in the domain module (Helvetica text, US letter; JPEGs embedded as they are). Any other receipt (PNG, WebP, HEIF, a CMYK or 12-bit JPEG, or a photo whose EXIF says to turn it) is turned upright and converted to JPEG by the app first, at most 2000 px a side. PDFBox is a test-only dependency, to read the PDF back.
- After review: the year picker now also offers years she only bought stock in, so their purchases and receipts can be reported.
- Open question for the user (from review): "totals by platform" shows each platform's gross sales and number of sales, as Money does. It could also show fees, net payout and profit per platform.
- Known limit: with no share set up in Settings, nothing is queued; the report stays on the phone and Money says to set up the share. Making it again once the share is set up sends it.

