# 09: Send to share

**What to build:** She taps Send to share on a listing and it uploads to the Samba share as one folder under /Crystals/<year>/, as a background job that survives the app closing and retries on failure. Listings shows Uploading N of M while it runs and On share when every file is verified. If the server can't be reached, the listing waits as Waiting for home Wi-Fi and goes when it can.

**Blocked by:** 03, 08

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Nothing uploads unless she taps Send to share
- [ ] Each file uploads as a .part file and is renamed when complete; the remote size of every file is checked against the local one
- [ ] listing.json is written last, with status uploaded and uploadedAt, so a folder without it is known to be incomplete
- [ ] Killing the app mid-upload and reopening resumes or retries without duplicate or half-written files
- [ ] With the server unreachable, the listing shows Waiting for home Wi-Fi and uploads once it is reachable
- [ ] Integration tests cover a full upload, a failed size check, and an interrupted upload against the Docker Samba server
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
