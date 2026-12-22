# 20: Sync purchases to the share

**What to build:** Each bulk purchase is also kept on the share as a folder under /Crystals/Purchases/ holding purchase.json and the receipt image, so purchases survive a phone change and can be read from a laptop.

**Blocked by:** 09, 15

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Creating (editing doesn't exist yet, see below) a purchase queues an upload of its folder, using the same upload rules as listings
- [x] purchase.json holds every purchase field, including the cost-per-piece override
- [x] Rebuild from share (ticket 14) also restores purchases and their links to listings
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- Done 2026-12-22. Saving a purchase (on Money, or New bulk purchase from a listing) queues its folder for `/Crystals/Purchases/<date>_<name>_<id>/` with WorkManager, with the same rules as listings: it waits for a network (Wi-Fi only with Upload only on home Wi-Fi on), retries every few minutes for as long as the server can't be reached, and stops on a failure waiting won't fix (e.g. a refused login). The receipt goes first and is kept if it is already there whole; purchase.json always goes, last, so a folder without one never finished sending. A purchase queued again replaces the send still waiting (ready for editing).
- purchase.json is the phone's own file sent as it is, so it carries every field, `costPerPieceOverride` included (null when she left it blank).
- Rebuild from share now also brings back each purchase in `Purchases/` that isn't on the phone (same id), with its receipt, before the listings. Links come back with the listings, because each listing.json names its purchase. A purchase folder with no readable purchase.json, or one whose receipt is named outside its folder, is skipped and counted as incomplete. A receipt missing from the share only leaves the purchase without one. Settings says e.g. "Added 3 listings and 2 purchases from the share".
- Queuing a send only checks that a server and share are entered (`SettingsStore.shareSetUp`). It no longer opens the encrypted password just to decide, so the encrypted preferences open the first time the password is read or saved.
- Editing purchases doesn't exist yet (ticket 15). `SendPurchase.send` uses REPLACE, so wiring an edit to it later is one call.
- No Maestro flow: Maestro runs the installed app with no share (as in ticket 14). PurchaseSyncFlowTest (Robolectric) and PurchaseSyncDeviceTest (emulator, share in memory) cover the send and the rebuild; PurchaseShareTest covers both against Samba in Docker.
- Known limit / open question for the user: a purchase is queued only when it is saved. One logged before the share was set up, or before this ticket, or whose send gave up (e.g. wrong password), never reaches the share, and nothing on screen says so. Options: send every purchase not yet on the share when Settings is saved or Money opens, and/or show a status per purchase as listings have.
- From review, left as is: SendPurchase repeats SendReport's queue-and-retry code. Pulling out a shared worker would touch the report and listing senders too. ShareRebuild takes purchases as an optional argument so existing callers and tests stay as they were.
- PIT: the only new survivors are equivalent (closing the receipt's output stream in `use`, and the `use` lambda's Unit return), the same pair that survives for listings.
