# 05: Reorder and delete photos

**What to build:** On the listing she can hold and drag to reorder photos and videos, and delete a bad one after confirming. The order she sets is what everything else uses: the cover thumbnail, the share sheet and the upload.

**Blocked by:** 03

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Dragging changes the order of photos in listing.json and the order persists after restarting the app
- [ ] Deleting asks for confirmation, removes the file from the folder and removes it from listing.json
- [ ] The cover thumbnail on Listings follows the first item in the new order
- [ ] Reordering and deleting can be done with TalkBack (accessibility actions, not only drag gestures)
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
