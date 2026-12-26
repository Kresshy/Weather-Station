# Weather Station for Free Flight Aeromodels

[![Android CI](https://github.com/Kresshy/Weather-Station/actions/workflows/android-verify.yml/badge.svg)](https://github.com/Kresshy/Weather-Station/actions/workflows/android-verify.yml)

A comprehensive weather monitoring and thermal analysis system specifically designed for **free-flight aeromodelling**.
 By deploying static weather stations on an airfield, this system monitors critical changes in wind speed and temperature to detect thermal activity in real-time. Launching a model into a thermal detected by this system significantly increases elevation and extends flight times.

##  Key Features

- **Dual-Mode Bluetooth (Classic + BLE)**: Full support for both legacy HC-05 (Classic) and modern Nordic/HM-10 (BLE) weather station hardware.
- **Real-time Discovery Status**: Visual feedback (progress spinner and "Searching..." status) during active device scans.
- **Thermal Detection**: Purpose-built algorithm to identify rising air currents (thermals) suitable for aeromodel launches.
- **Real-time Airfield Monitoring**: Track precise wind speed and temperature readings via Bluetooth at the launch site.
- **In-App Pairing & Security**: Seamlessly bond with stations and handle PIN security codes without leaving the application.
- **Sectioned UI**: Grouped device list with visual "BLE" badges to distinguish modern Low Energy hardware.
- **Single Heartbeat Architecture**: Guaranteed synchronization between raw sensor readings and analytical trends.
- **Advanced Trend Analysis**: Uses Exponential Moving Averages (EMA) to detect subtle thermal pulses, providing a "Launch Suitability" score (0-100).
- **High-Performance Visualization**: Linear, real-time graphs optimized for legacy hardware (Android 6.0+) with zero-lag $O(1)$ data plotting.
- **Global Compatibility**: Full support for international locales (comma/dot decimal separators) and legacy data formats.
- **High-Integrity Business Logic**: ~90% unit test coverage on core analytical and domain layers, verified via JaCoCo.

##  System Architecture

The application follows **Clean Architecture** principles with a decoupled **Control vs. Data Plane** design:

1.  **UI Layer (MVVM)**: Fragments observe a unified `WeatherUiState` from the `WeatherViewModel`.
2.  **Domain Layer (UseCases)**: The bridge that aggregates data from both planes.
3.  **Data Plane (`WeatherRepository`)**: Exclusively handles sensor data processing, parsing, and analytical trends using the **Single Heartbeat** pattern.
4.  **Control Plane (`WeatherConnectionController`)**: Manages hardware lifecycles and Bluetooth discovery. Uses a **Composite Connection** router to automatically select between Classic BT, BLE, or Simulator drivers based on hardware type.
Detailed hardware documentation can be found here:
- **[Standard Wiring Diagram](docs/WIRING_DIAGRAM.md)**: Current Arduino Nano setup.
- **[Future Hardware Roadmap](docs/FUTURE_IMPROVEMENTS.md)**: Potential sensor upgrades.

##  Data Integrity & Performance

To ensure stable charts and reliable thermal analysis across various hardware generations (API 23-35), the system implements a multi-layer strategy:

1.  **Atomic Event Pipeline (v3.2.0)**:
    - Bundles raw data and analytical trends into a single `ProcessedWeatherData` heartbeat.
    - Eliminates "UI jitter" and ensures that text displays and charts are always in mathematical sync.
2.  **Performance Optimization (v3.1.5+)**:
    - **Constant-Time Plotting**: Removed $O(N)$ chart shifting loops. Adding data is now a lightweight operation, ensuring smooth performance even on 10-year-old devices.
    - **Initial Full Grid**: Charts initialize with a fixed 300-sample grid for consistent airfield viewing.
    - **Linear Rendering**: Pure linear connections between data points for a technical, accurate visualization with minimal CPU/GPU overhead.
3.  **Universal Legacy Parser**:
    - **Locale Independence**: Automatically handles both dot (`.`) and comma (`,`) decimal separators, preventing crashes on international devices.
    - **Format Agnostic**: Support for both JSON and legacy space/comma-separated PDU formats.
4.  **Bluetooth & Platform Stability**:
    - **Client-Only Mode**: Optimized for stability by removing server-socket overhead.
    - **Android 6.0+ Resiliency**: Specialized `PermissionHelper` and Java 8 compatibility fixes ensure 100% reliability on older airfield tablets.

## Getting Started

### Prerequisites
- **JDK 17** (Android code targets Java 8 compatibility, built with the Java 17 toolchain).
- **Android SDK (API 35)** configured via `ANDROID_HOME` or `weatherstation/local.properties`.
- **C++17 compiler (`g++`)** for Arduino host unit tests (Xcode Command Line Tools on macOS, `build-essential` on Linux).
- **Bash** to run `./scripts/verify.sh` (native on macOS/Linux; use Git Bash or WSL on Windows).

### 1. Arduino Setup
Flash the definitive firmware located at **`arduino/weatherstation/weatherstation.ino`**.
- **Dependencies**: `OneWire`, `ArduinoJson` (v5.x).
- **Baud Rate**: 9600 baud.

### 2. Android App
Open the `/weatherstation` folder in Android Studio.
- **Tech Stack**: Java 8 source/target (Java 17 toolchain), Dagger Hilt, ViewBinding, MPAndroidChart, Material 3 (Always-Light High-Contrast).
- **Minimum SDK**: 23 (Android 6.0).
- **Target SDK**: 35 (Android 15).

## Testing & Quality Control

Run the full-stack verification script from the repo root (Arduino C++ host tests + Android formatting, tests, and build):
```bash
./scripts/verify.sh
```
- **Arduino Host Tests**: 8 C++ unit tests in `arduino/tests/weatherstation_test.cpp` compiled directly against `weatherstation.ino`.
- **Android Tests**: 160+ JUnit, Mockito, Robolectric, and end-to-end Arduino-Android integration tests.
- **Static Analysis**: Spotless, PMD, and Android Lint.

## Versioning

This project follows [Semantic Versioning (SemVer)](https://semver.org/):
Detailed version changes can be found in the [changelogs/](changelogs/) directory.

## License

This project is licensed under the **MIT License**. See the [LICENSE](LICENSE) file for details.

Copyright (c) 2014-2026 Szabolcs Varadi
