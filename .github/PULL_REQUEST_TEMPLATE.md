## Summary

<!-- What changed and why? -->

## Automated Verification

- [ ] `./scripts/verify.sh --firmware` (Arduino C++ host unit tests)
- [ ] `./scripts/verify.sh --android` (`./gradlew spotlessApply test build`)

## Hardware Verification (when applicable)

- [ ] Compiled and flashed `arduino/weatherstation/weatherstation.ino` in Arduino IDE (if `arduino/` changed)
- [ ] Walked through `docs/SMOKE_TEST.md` on HC-05 / BLE hardware (if Bluetooth, charts, service, or logging changed)
- [ ] Not applicable / not yet run on physical hardware
