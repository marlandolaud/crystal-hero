# 10: Remove from phone (automatic or manual)

**What to build:** She chooses when the full-size files leave the phone. With Remove from phone after upload on, they are deleted as soon as every file is verified on the share. With it off, they stay until she taps Remove from phone on the listing, for example once she has posted it. Thumbnails stay either way. With Upload only on home Wi-Fi on, uploads also wait until the phone is on Wi-Fi, never mobile data.

**Blocked by:** 09

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Files are never deleted from the phone before every file is verified on the share
- [x] Setting on: full-size files are deleted right after a verified upload and only thumbnails remain
- [x] Setting off: files stay, and the listing offers Remove from phone, which asks for confirmation
- [x] Remove from phone is not offered for a listing that is not On share
- [x] Upload only on home Wi-Fi on: an upload started on mobile data waits and runs once on Wi-Fi
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

**Notes (2026-12-21):**

- Thumbnails go in a hidden `.thumbs/` folder inside the listing's folder, one per file, named after it (`01.jpg.jpg`, `02.mp4.jpg`). They are JPEGs no bigger than 512 px on the longer side, kept upright, and a video's comes from its first frame. listing.json and the folder stay, so the listing, its index entry and its cover (now the thumbnail) are all kept.
- If a thumbnail can't be made (an unreadable video, say), that file is still removed, since it is verified on the share. Otherwise one bad file would block Remove from phone for good. Its tile is then blank until ticket 13 brings it back.
- The only guard is the listing's status, so any change to its files after upload (Take photos, crop, delete, reorder) puts it back to On phone. It must be sent again before anything can be removed, so a file that never reached the share is never deleted. Take photos is hidden once only thumbnails are left.
- Upload only on home Wi-Fi was already in ticket 09 (an UNMETERED network constraint). A flow test now covers the mobile data → waits → Wi-Fi → sent path.
- No Maestro flow, for the same reason as tickets 09 and 21: a listing only gets to On share through an upload, and the flow tests drive WorkManager's test driver. RemoveFromPhoneDeviceTest covers the manual remove on a device, with a real thumbnail.

