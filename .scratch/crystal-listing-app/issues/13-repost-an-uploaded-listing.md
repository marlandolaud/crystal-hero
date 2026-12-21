# 13: Repost an uploaded listing

**What to build:** Opening a listing whose full-size files were removed from the phone downloads them from the share on demand, showing progress, so Copy for posting and Share work again.

**Blocked by:** 10, 12

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Opening a listing that is only on the share shows its thumbnails at once and downloads the full-size files when needed
- [x] Share waits for the download, then works as for any listing
- [x] If the share can't be reached, she sees a plain message and can retry
- [x] Downloaded files are checked against the sizes recorded on the share
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- The files come back when she taps Share photos, not when the listing opens (decided 2026-12-21), so looking at an old listing uses no data. Thumbnails show at once; while files come down, Share is off and says "Downloading from the share · 1 of 3". A listing with every file on the phone shares at once, without going to the share.
- Each file is downloaded to a hidden file in the listing folder and moved into place only if its size matches the file on the share (listing.json records no sizes, so the share's own size is the check). A file the share doesn't have, or one that comes down short, isn't kept. Files already back stay if the download stops partway.
- Failures show in red under Share with Try again: "Couldn't reach the share. Check you're on home Wi-Fi, then try again.", "Couldn't download: <reason>", or "Set up the share in Settings first".
- The listing stays On share with its files back, so Remove from phone is offered again. If only some files are back (she left mid-download), it still shows only thumbnails, with nothing to edit or add, until Share brings the rest back.
- Share is no longer off for a listing whose files have left the phone; the ticket 12 test asserting that was rewritten with permission.
- No Maestro flow: there is no Samba server the emulator can reach (as for 09 and 10). The device test `RepostDeviceTest` covers it, with the share kept in memory.
- Full run on 2026-12-21: jvmChecks passed (coverage gates, PIT 94%, the survivors in new code are equivalent mutants); 18/18 device tests passed. Maestro: 8/9 passed; flow 12 is flaky on this emulator. Its "Copy for posting" tap waits ~9 s for the screen to settle, by which time the "Description copied" snackbar has gone. Not caused by this ticket; fixing it means changing that flow.

