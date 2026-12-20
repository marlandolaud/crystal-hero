# 10: Remove from phone (automatic or manual)

**What to build:** She chooses when the full-size files leave the phone. With Remove from phone after upload on, they are deleted as soon as every file is verified on the share. With it off, they stay until she taps Remove from phone on the listing, for example once she has posted it. Thumbnails stay either way. With Upload only on home Wi-Fi on, uploads also wait until the phone is on Wi-Fi, never mobile data.

**Blocked by:** 09

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Files are never deleted from the phone before every file is verified on the share
- [ ] Setting on: full-size files are deleted right after a verified upload and only thumbnails remain
- [ ] Setting off: files stay, and the listing offers Remove from phone, which asks for confirmation
- [ ] Remove from phone is not offered for a listing that is not On share
- [ ] Upload only on home Wi-Fi on: an upload started on mobile data waits and runs once on Wi-Fi
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
