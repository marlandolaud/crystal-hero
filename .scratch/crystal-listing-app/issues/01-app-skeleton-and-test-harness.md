# 01: App skeleton and test harness

**What to build:** A Kotlin and Jetpack Compose app (single activity, min SDK 26) that opens to an empty Listings screen saying there are no listings yet, with every kind of test the project needs already running: JVM unit tests, integration tests, Compose UI tests, Maestro end-to-end flows, a coverage check and mutation testing.

**Blocked by:** None (can start immediately)

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] The app builds and launches to an empty Listings screen with a New listing button
- [x] One example test of each kind runs from a single Gradle command: unit, integration, Compose UI, and a Maestro flow
- [x] The build fails if line coverage drops below 90%
- [x] Mutation testing runs against the unit tests and writes a report
- [x] The README explains how to run each kind of test, including on an emulator
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Comments

- 2026-12-20: Built on branch `ticket-01-app-skeleton`. Domain: 3/3 mutants killed, 100% line coverage. App: 96% line coverage (Robolectric). Compose UI test passes on the `crystal_api36` emulator. The coverage gate was shown to fail the build at 50%. Open: Maestro isn't installed on this machine yet, so the Maestro flow (`maestro/01-launch-to-empty-listings.yaml`) and `allTests` haven't been run.
- 2026-12-20: Maestro 2.14.0 installed. `./gradlew allTests` passes on `crystal_api36`: JVM checks, the Compose UI test, and the Maestro flow. The flow closes a system "isn't responding" dialog if one appears; the headless emulator's Pixel Launcher kept freezing and covering the app. A copy of the flow with wrong text was shown to fail.
