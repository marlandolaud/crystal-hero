# 04: Record video into a listing

**What to build:** The camera gets a Photo / Video toggle. Video records into the same listing as MP4 (H.264 video, AAC audio) at 30 fps and 1080p by default, with 4K as a setting, falling back to the next quality down only when the phone can't do it. The file is never re-encoded. The camera shows the active quality (for example "1080p · 30") before recording, and the listing grid shows videos with a play badge and their duration.

**Blocked by:** 03

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Quality is chosen UHD → FHD → HD, starting from the setting, and the label shows what was actually chosen
- [ ] The recorded file is stored unchanged in the listing folder and listed in listing.json
- [ ] Microphone permission is requested for video, and video still records silently if it is refused
- [ ] Manual check, recorded in this ticket's Comments: a 1080p clip from this app uploads to Depop without a quality rejection
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
