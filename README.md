# Crystal Listings

An Android app that organizes crystal photos by listing, then sends each listing to a home Samba share. Spec: [`docs/spec.md`](docs/spec.md). Mockups: [`docs/mockups/`](docs/mockups/README.md). Tickets: [`.scratch/crystal-listing-app/issues/`](.scratch/crystal-listing-app/issues/).

## Layout

| Module | What's in it | Tests |
| --- | --- | --- |
| `domain` | Plain Kotlin: the app's rules, with no Android code | JUnit 5 unit tests, 90% line coverage gate, PIT mutation testing (90% of mutants must be killed) |
| `smb` | Plain Kotlin: the Samba client (jcifs-ng) | Integration tests against a real Samba server in Docker (Testcontainers), 90% line coverage gate |
| `app` | The Android app: Compose screens and activity | Robolectric integration tests on the JVM (90% line coverage gate), Compose UI tests on a device |
| `maestro/` | End-to-end flows | Maestro, against the installed debug app |

## Requirements

- JDK 17 or newer
- Android SDK with platform 35, located through `local.properties` (`sdk.dir=…`) or `ANDROID_HOME`
- Docker, for the Samba server the `smb` integration tests run against (Testcontainers starts and stops it)
- For device tests: an emulator or phone (see below)
- For end-to-end flows: [Maestro](https://maestro.mobile.dev), installed into `~/.maestro`:

  ```sh
  curl -fsSL https://get.maestro.mobile.dev | bash
  ```

## Running the tests

| Command | Runs | Needs a device |
| --- | --- | --- |
| `./gradlew jvmChecks` | Unit tests, integration tests, the coverage gates, mutation testing | No |
| `./gradlew :domain:test` | Domain unit tests only | No |
| `./gradlew :domain:pitest` | Mutation testing; report in `domain/build/reports/pitest/index.html` | No |
| `./gradlew :smb:test` | Samba client against Samba in Docker | No |
| `./gradlew :app:testDebugUnitTest` | App integration tests (Robolectric) only | No |
| `./gradlew :app:connectedDebugAndroidTest` | Compose UI tests | Yes |
| `./gradlew :app:maestroTest` | Installs the debug app and runs every flow in `maestro/` | Yes |
| `./gradlew allTests` | Everything above | Yes |

Coverage reports: `domain/build/reports/jacoco/test/html/`, `smb/build/reports/jacoco/test/html/` and `app/build/reports/jacoco/jacocoTestReport/html/`.

## Running on an emulator

Create an emulator once (API 36 image, Pixel 7 shape):

```sh
sdkmanager "system-images;android-36;google_apis_playstore;x86_64"
avdmanager create avd -n crystal_api36 -d pixel_7 -k "system-images;android-36;google_apis_playstore;x86_64"
```

Start it, wait for it to boot, then run the device tests:

```sh
emulator -avd crystal_api36 -no-snapshot-save &   # add -no-window to run headless
adb wait-for-device
./gradlew allTests
```

Maestro sends usage analytics by default; set `MAESTRO_CLI_NO_ANALYTICS=1` to turn that off. On a slow or headless emulator, the launcher sometimes shows an "isn't responding" dialog over the app. The flows close it if it appears.

To try the app by hand: `./gradlew :app:installDebug`, then open Crystal Listings on the emulator.
