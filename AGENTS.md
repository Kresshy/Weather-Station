# AGENTS.md

Instructions for AI coding agents (Claude Code, Gemini CLI, Codex, and others) working in this repository. `CLAUDE.md` and `GEMINI.md` import this file; keep all shared rules here.

## Project Overview

A weather and thermal-detection system for free-flight aeromodelling, in two parts:

- **Firmware** (`arduino/weatherstation/weatherstation.ino`): Arduino Nano with a DS18B20 temperature sensor (OneWire, pin D5), an optical anemometer (interrupt, pin D2) and an HC-05 (Classic) or HM-10 (BLE) module. Sends a frame about every 500 ms at 9600 baud:
  `WS_{"version":2,"numberOfNodes":1,"measurements":[{"windSpeed":..,"temperature":..,"nodeId":0}]}_end`
- **Android app** (`weatherstation/`): receives frames over Classic Bluetooth, BLE, or a built-in simulator, charts wind and temperature, and scores thermal launch suitability.

The app is distributed to testers as signed debug APKs. It is not on Google Play.

## Repository Layout

| Path | Contents |
|---|---|
| `arduino/weatherstation/` | Firmware sketch (the Arduino IDE requires the folder name to match the sketch) |
| `arduino/tests/` | Host C++ unit tests (`weatherstation_test.cpp`) and minimal mocks (`mocks/`) |
| `scripts/` | Cross-agent verification entrypoint (`scripts/verify.sh`) |
| `weatherstation/` | Gradle root of the Android app (run all Gradle commands from here) |
| `weatherstation/app/src/main/java/com/kresshy/weatherstation/` | App source, organised by layer (see Architecture) |
| `weatherstation/app/src/test/` | JUnit, Mockito, Robolectric, and end-to-end integration tests |
| `docs/` | Architecture, wiring, user stories, design docs (`docs/designs/`), smoke test checklist |
| `changelogs/` | One `vX.Y.Z.md` file per release |
| `.agents/skills/` & `.claude/skills/` | Step-by-step procedures (`firmware-change`, `release`, `airfield-ui`, `protocol-change`) |

## Commands

From the repo root (runs both Arduino C++ host tests and Android validation):

```bash
./scripts/verify.sh             # mandatory full-stack validation (firmware + Android)
./scripts/verify.sh --firmware  # Arduino C++ host unit tests only (~1s)
./scripts/verify.sh --android   # Android spotlessApply + test + build only
```

Or run directly from `weatherstation/`:

```bash
./gradlew spotlessApply test build   # mandatory validation for Android changes
./gradlew testDebugUnitTest --tests 'com.kresshy.weatherstation.weather.ThermalAnalyzerTest'  # single test class
./gradlew assembleDebug              # signed debug APK -> app/build/outputs/apk/debug/
./gradlew jacocoTestReport           # coverage -> app/build/reports/jacoco/
```

A full run takes several minutes. Robolectric downloads Android runtime jars on first use; a `Failed to fetch maven artifact org.robolectric:android-all-instrumented` error is a network problem, not a test failure. Re-run that test class before investigating.

## Core Mandates

- **Language**: Android code stays in **Java 8** (source/target compatibility) built with the Java 17 toolchain. Do not add Kotlin source files.
- **Hardware compatibility**: keep both Classic Bluetooth (HC-05) and BLE (HM-10, Nordic UART) working through `CompositeConnection`.
- **Architecture**: Clean Architecture with a strict split between the **Control Plane** (`WeatherConnectionController`: hardware lifecycle, discovery, connections) and the **Data Plane** (`WeatherRepository`: parsing, analysis).
- **Single Heartbeat**: every UI update is driven by the atomic `ProcessedWeatherData` emitted from `WeatherRepositoryImpl.onRawDataReceived`, so raw values and trends never disagree.
- **No emojis** anywhere: code, comments, documentation, changelogs, UI strings, commit messages.
- **Logging**: use Timber. Never `System.out` or `android.util.Log` directly.
- **Airfield UI (Always-Light High-Contrast)**: Theme stays Always-Light Material 3 (`Theme.Material3.Light.NoActionBar` + `MODE_NIGHT_NO`) for direct-sunlight legibility. Maximize graph drawing area: no cards around charts, no opaque pills over traces, and keep the launch status banner strictly single-line (`maxLines="1"`, `ellipsize="end"`, dark ink on amber for `POTENTIAL`). See `.agents/skills/airfield-ui/SKILL.md`.
- **Charts**: MPAndroidChart, keeping the O(1) append-only plotting path for slow tablets.
- **Persistence**: SharedPreferences for settings. Never rename an existing preference key (`pref_interval`, `pref_launch_detector_enabled`, and so on); testers' saved settings depend on them.

## Development Process

- **Do only what was asked.** No "just in case" features or drive-by refactors.
- **No independent decisions.** Architectural, technical and business-logic decisions are proposed to the user and approved before implementation.
- **Ask when ambiguous.** Stop and ask rather than guess.
- **TDD loop**: write a failing test in the matching `test/java/...` package, write the minimal code to pass it, refactor, then run the full validation command.
- **Verification**: a change is not done until `./gradlew spotlessApply test build` passes. For anything touching Bluetooth, charts, the service or logging, also walk through `docs/SMOKE_TEST.md` on real hardware or say clearly that it was not done.

## Architecture

```
activity/     WSActivity + PermissionDelegate, NavigationDelegate, UIEventDelegate
fragment/     Dashboard, BluetoothDeviceList, Settings, LogManager
weather/      WeatherViewModel, WeatherUiState, WeatherMessageParser, ThermalAnalyzer, models
domain/       Use cases bridging the ViewModel to both planes
bluetooth/    Control Plane: WeatherConnectionControllerImpl, WeatherBluetoothManagerImpl,
              BluetoothConnection (Classic, RFCOMM), BleConnection (GATT)
connection/   Connection interface, CompositeConnection router, SimulatorConnection
repository/   Data Plane: WeatherRepositoryImpl (outlier filter, sliding window, analysis)
service/      Foreground WeatherService (connectedDevice type)
logging/      FileLoggingTree (hourly HTML logs testers send back)
di/           Hilt modules
```

Data flow: connection driver buffers bytes and extracts `WS_..._end` frames -> `WeatherRepositoryImpl.onRawDataReceived` -> `WeatherMessageParser` -> outlier rejection -> sliding window -> `ThermalAnalyzer` -> `ProcessedWeatherData` -> `GetWeatherUiStateUseCase` -> `WeatherViewModel` -> fragments.

`docs/ARCHITECTURE.md` has the full diagram.

## Dependency Constraints

- **minSdk is 23 (Android 6.0).** Before upgrading any library, check the `minSdkVersion` in its AAR manifest. Navigation 2.10+ requires minSdk 24, so Navigation stays on 2.9.x until minSdk is raised by decision.
- **MPAndroidChart stays on v3.1.0.** v3.2.0 removes `ValueFormatter`, which the charts use; v4 is a Kotlin rewrite. Upgrading is a planned task, not a routine bump.
- **Kotlin stdlib** is forced in `app/build.gradle`. Do not change it casually; it affects every AndroidX library at runtime.

## Firmware Rules

- The calibration constants (`WIND_SCALE`, `WIND_OFFSET`) are documented in `docs/designs/US003_Wind_Speed_Calibration_Design.md`. Change both together.
- Bump the version in the sketch header comment whenever firmware behaviour changes.
- The serial frame format is a contract with `WeatherMessageParser` and the frame-sync code in `BluetoothConnection` and `BleConnection`. Changing it requires matching app changes and tests.
- Firmware uses ArduinoJson **v5** (`StaticJsonBuffer`). v6+ has an incompatible API.
- See `.claude/skills/firmware-change/SKILL.md` for the full procedure.

## Releases

Follow SemVer. Every release bumps `versionCode` and `versionName` in `weatherstation/app/build.gradle` and adds `changelogs/vX.Y.Z.md`. Testers always receive a **signed debug APK** (`./gradlew assembleDebug`); unsigned release APKs fail to install with "Problem parsing the package". See `.claude/skills/release/SKILL.md`.

## Git

- Never commit directly to `master`; work on a branch.
- Conventional commit prefixes: `feat:`, `fix:`, `chore:`, `docs:`, `test:`, `refactor:`.
- Never commit APKs, `local.properties`, keystores or tester log files.
