# 09: Send to share

**What to build:** She taps Send to share on a listing and it uploads to the Samba share as one folder under /Crystals/<year>/, as a background job that survives the app closing and retries on failure. Listings shows Uploading N of M while it runs and On share when every file is verified. If the server can't be reached, the listing waits as Waiting for home Wi-Fi and goes when it can.

**Blocked by:** 03, 08

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Nothing uploads unless she taps Send to share
- [x] Each file uploads as a .part file and is renamed when complete; the remote size of every file is checked against the local one
- [x] listing.json is written last, with status uploaded and uploadedAt, so a folder without it is known to be incomplete
- [x] Killing the app mid-upload and reopening resumes or retries without duplicate or half-written files
- [x] With the server unreachable, the listing shows Waiting for home Wi-Fi and uploads once it is reachable
- [x] Integration tests cover a full upload, a failed size check, and an interrupted upload against the Docker Samba server
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

**Notes (2026-12-20):**

- Upload only on home Wi-Fi is already honoured here: the job needs an unmetered network when it is on, any network when it is off. Ticket 10's check for it can build on this.
- Any failed attempt (server unreachable, wrong password, a size mismatch) is retried, and the listing shows Waiting for home Wi-Fi while it waits. A distinct "Couldn't send: …" state for errors that waiting won't fix is not built yet.
- Retries back off linearly from 2 minutes, so after a long time away from home the next try can be a while off.
- No Maestro flow: Send to share is covered by Robolectric flow tests, the device test `SendToShareDeviceTest`, and the smb integration tests against Docker Samba.
