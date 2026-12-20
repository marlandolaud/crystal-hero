# 01: App skeleton and test harness

**What to build:** A Kotlin and Jetpack Compose app (single activity, min SDK 26) that opens to an empty Listings screen saying there are no listings yet, with every kind of test the project needs already running: JVM unit tests, integration tests, Compose UI tests, Maestro end-to-end flows, a coverage check and mutation testing.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] The app builds and launches to an empty Listings screen with a New listing button
- [ ] One example test of each kind runs from a single Gradle command: unit, integration, Compose UI, and a Maestro flow
- [ ] The build fails if line coverage drops below 90%
- [ ] Mutation testing runs against the unit tests and writes a report
- [ ] The README explains how to run each kind of test, including on an emulator
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
