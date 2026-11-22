# Hardware Smoke Test

Unit tests replace Bluetooth, the service and the charts with fakes, so they cannot catch a real hardware regression. Run this checklist before handing an APK to testers whenever a change touches Bluetooth, charts, the foreground service, logging, settings, dependencies, or the SDK levels.

Record the result in the pull request or changelog: build version, devices used, and any step that failed or was skipped.

## Test matrix

| Device | Android | Station | Required for |
|---|---|---|---|
| Oldest tester tablet | lowest supported (currently 6.0, API 23) | HC-05 (Classic) | every release |
| Recent phone | latest available (14 or newer) | HM-10 / Nordic (BLE) | every release |
| Any device | any | Simulator mode | every release |

## 1. Install and permissions

- [ ] Install the signed debug APK over the previous version (upgrade path, not a clean install). Saved settings are kept.
- [ ] First launch asks for the expected permissions (Location on old Android; Nearby devices / Bluetooth on Android 12+; Notifications on Android 13+). Denying and re-granting does not crash the app.

## 2. Discovery and pairing

- [ ] The device list shows paired devices, and scanning shows the "Searching..." status bar.
- [ ] BLE stations show the "BLE" badge; Classic stations do not.
- [ ] Pairing a new HC-05 with its PIN works without leaving the app.

## 3. Connection and data

- [ ] Connecting to the HC-05 shows live wind and temperature within a few seconds.
- [ ] Connecting to the HM-10 shows live data (exercises the BLE notification path).
- [ ] Simulator mode (Settings) shows live data with no station.
- [ ] Values show 2 decimal places and look plausible (temperature near ambient, wind 0 when the cups are still).

## 4. Charts

- [ ] The dashboard and graph screens fill from the right edge with a constant time window.
- [ ] Changing the interval (2, 3, 5, 10 minutes) in Settings changes the window; data older than the window disappears.
- [ ] Rotating the device (and on tablets, resizing / split screen) keeps the charts and data without a crash.
- [ ] After 10+ minutes of data the UI stays smooth on the oldest tablet.

## 5. Reconnect and lifecycle

- [ ] Power-cycling the station: the app reports the disconnect, and reconnecting from the device list restores live data.
- [ ] With "Reconnect" enabled in Settings, relaunching the app offers to reconnect to the last station, and accepting it connects.
- [ ] The foreground notification is shown while connected. Locking the screen for 2+ minutes keeps data flowing.
- [ ] Back navigation: from a sub-screen goes back; with the drawer open closes the drawer; on the main screen leaves the app.
- [ ] Quitting with "Disable Bluetooth on Quit" enabled turns Bluetooth off on Android 12 and older. (Android 13+ no longer lets apps turn Bluetooth off; nothing should crash.)

## 6. Thermal detector

- [ ] Enabling the launch detector shows a score and decision; disabling it returns to WAITING with score 0.
- [ ] Changing sensitivity (Low, Normal, High) is applied without restarting.

## 7. Logging

- [ ] With logging enabled, a log file appears in Settings > Manage Log Files and can be shared.
- [ ] Old logs are removed according to the "days to keep" setting.
