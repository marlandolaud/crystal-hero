# 21: Couldn't send state for uploads

**What to build:** When a send to the share fails in a way that waiting won't fix, the listing stops retrying and Listings shows "Couldn't send: <reason>" in red. Send to share shows on the listing again so she can try once she has fixed it. While it uploads or waits, the status is blue, as the mockup shows.

**Blocked by:** 09

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] A wrong username or password, or a username the share turns away, stops at once: "Couldn't send: Wrong username or password" / "Couldn't send: This username isn't allowed on that share"
- [x] A size mismatch, or any other error, is retried, and stops after 3 failed attempts with its reason
- [x] A server that can't be reached still waits as Waiting for home Wi-Fi, however long it takes
- [x] After Couldn't send, Send to share shows on the listing again, and tapping it sends afresh
- [x] Uploading N of M and Waiting for home Wi-Fi are blue (#2F5FB3); Couldn't send is red
- [x] Unit tests cover the retry-or-stop rule and the label; an integration test covers a wrong password against the Docker Samba server; a flow test covers Couldn't send and sending again; a Compose test covers the status colours
- [x] The full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

**Notes (2026-12-21):**

- The 3 tries count only failures that aren't the server being out of reach. WorkManager's runAttemptCount counts those waits too, so the worker keeps its own count, by work id, in the `send-tries` preferences.
- Couldn't send lives in the failed WorkInfo, which WorkManager prunes after about a day. After that the listing goes back to On phone, still sendable, and the reason is no longer shown. To keep it longer, it would have to be stored with the listing.
- Only a lost connection (unknown host, connect refused, no route, timeout) counts as out of reach. A connection reset mid-upload uses up one of the 3 tries. Once Wi-Fi is gone, the next try can't connect and waits.
- Status colours still go by the label text (`statusColor` in ListingsScreen.kt). StatusChipTest pins them, so a reworded label fails a test rather than turning amber unnoticed.
- No Maestro flow, for the same reason as ticket 09: the flow tests drive WorkManager's test driver.
