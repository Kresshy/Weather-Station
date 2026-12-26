---
name: protocol-change
description: Safely change the Arduino-to-Android serial/Bluetooth/BLE frame protocol (WS_{json}_end), JSON schema, or frame-sync logic while keeping un-flashed stations and legacy formats working.
---

# Protocol Change Procedure

The wire contract between `arduino/weatherstation/weatherstation.ino` and the Android app is:

```
WS_{"version":2,"numberOfNodes":1,"measurements":[{"windSpeed":..,"temperature":..,"nodeId":0}]}_end
```

## Components Covered by This Contract

1. **Firmware**: `arduino/weatherstation/weatherstation.ino` (`sendTelemetryPacket`, ArduinoJson v5 `StaticJsonBuffer<200>`) and `arduino/tests/weatherstation_test.cpp`.
2. **Transport frame sync**: `BluetoothConnection.java` (Classic RFCOMM blocking read) and `BleConnection.java` (20-byte BLE MTU chunk reassembly).
3. **Parser & Models**: `WeatherMessageParser.java`, `Measurement.java`, `WeatherData.java`.
4. **End-to-End Integration**: `ArduinoAndroidIntegrationTest.java`, `WeatherMessageParserTest.java`, `BluetoothFrameSyncTest.java`.

## Rules

- **Backward compatibility**: `WeatherMessageParser` must continue accepting existing JSON v1/v2 frames and valid legacy space/comma-separated frames so un-flashed field stations keep working.
- **Reject incomplete/garbage frames**: never default missing numeric fields to `0.0` (a single `0.0` spikes the chart Y-axis).
- **20-byte BLE MTU safety**: keep frames compact and test arbitrary 20-byte chunk boundaries in `ArduinoAndroidIntegrationTest`.
- **Verification**: run `./scripts/verify.sh` (both Arduino C++ host tests and Android tests) and verify on real HC-05 + HM-10 hardware using `docs/SMOKE_TEST.md`.
