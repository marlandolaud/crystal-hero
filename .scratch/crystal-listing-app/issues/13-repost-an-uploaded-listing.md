# 13: Repost an uploaded listing

**What to build:** Opening a listing whose full-size files were removed from the phone downloads them from the share on demand, showing progress, so Copy for posting and Share work again.

**Blocked by:** 10, 12

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Opening a listing that is only on the share shows its thumbnails at once and downloads the full-size files when needed
- [ ] Share waits for the download, then works as for any listing
- [ ] If the share can't be reached, she sees a plain message and can retry
- [ ] Downloaded files are checked against the sizes recorded on the share
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
