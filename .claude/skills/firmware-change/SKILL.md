---
name: firmware-change
description: Safely change the Arduino weather station firmware (arduino/weatherstation/weatherstation.ino) - calibration constants, sensor handling, timing, or the serial frame format - keeping docs and the Android parser in sync. Use for any edit to the .ino sketch.
---

# Firmware change procedure

The sketch is `arduino/weatherstation/weatherstation.ino` (the Arduino IDE requires the sketch to sit in a folder with the same name). Host C++ unit tests in `arduino/tests/weatherstation_test.cpp` compile and test the sketch directly via `./scripts/verify.sh --firmware`, and run in CI (`firmware-tests`). Always also compile and flash in the Arduino IDE for final hardware verification.

## Before editing

- Read the whole sketch and `docs/designs/US003_Wind_Speed_Calibration_Design.md`.
- Libraries: `OneWire` and **ArduinoJson v5** (`StaticJsonBuffer`, `JsonObject&`). Do not use v6/v7 APIs.
- Target is an ATmega328P (2 KB RAM): avoid `String`, keep literals in `F()`, keep JSON buffers small.

## Calibration changes (`WIND_SCALE`, `WIND_OFFSET`)

- Keep the derivation comment above the constants and add a line explaining any correction.
- Update the US003 design doc: the configuration values, the code sample, and the bench-test expected speed (`v = Hz * WIND_SCALE + WIND_OFFSET`; the ISR counts both edges, so pulses = edges / 2).
- Do not edit old changelogs; they record what shipped.

## Frame format changes

The frame `WS_{json}_end` is a contract with the app:
- `WeatherMessageParser` (JSON and legacy space/comma formats),
- frame sync in `BluetoothConnection` and `BleConnection` (`WS_` / `start_` start markers, `_end` end marker).

Any change needs matching app changes plus tests in `WeatherMessageParserTest` and `BluetoothFrameSyncTest`, and the parser must keep accepting the old format so un-flashed stations keep working.

## After editing

1. Bump the version in the sketch header comment.
2. Add or update unit tests in `arduino/tests/weatherstation_test.cpp` and run `./scripts/verify.sh --firmware` (and `./scripts/verify.sh` if the frame contract changed).
3. Update `README.md` and `docs/WIRING_DIAGRAM.md` if pins, libraries or the path changed.
4. Tell the user exactly what to verify on hardware: compile in the Arduino IDE, flash, check the serial monitor output, then the app smoke test (`docs/SMOKE_TEST.md`).
5. A release follows the `release` skill.
