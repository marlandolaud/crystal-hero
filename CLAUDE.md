# Crystal listing app

Native Android app (Kotlin, Jetpack Compose) for organizing crystal sale listings. Spec: `docs/spec.md`. Mockups: `docs/mockups/`.

## Testing

- Unit tests (JVM), integration tests (Room, file storage, and SMB against a Samba server in Docker), and UI tests (Compose UI tests plus Maestro end-to-end flows).
- Playwright can't drive a native Android app, so Compose UI tests and Maestro take the place of Playwright here.
- Coverage at least 90%, with mutation testing on the unit tests.

## Agent skills

### Issue tracker

Issues are local markdown files under `.scratch/<feature-slug>/issues/`. See `docs/agents/issue-tracker.md`.

### Triage labels

Default labels (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`), recorded as a `Status:` line. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root, created when needed. See `docs/agents/domain.md`.
