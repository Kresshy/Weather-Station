---
name: release
description: Cut a Weather Station release - bump versionCode/versionName, write changelogs/vX.Y.Z.md, validate, and build the signed debug APK for testers. Use when the user asks to release, bump the version, or produce an APK.
---

# Release procedure

1. **Confirm the version with the user.** SemVer: patch for fixes and calibration changes, minor for features, major for breaking protocol or settings changes. Do not pick a version without approval.
2. **Bump** `versionCode` (+1) and `versionName` in `weatherstation/app/build.gradle`.
3. **Firmware**: if the sketch changed since the last release, bump the version in its header comment (`Weather Station Firmware vX.Y`).
4. **Changelog**: create `changelogs/vX.Y.Z.md`. Follow the existing structure (title line, "Bug Fixes & Refinements" or "New Features", "Documentation", "Deliverables"). No emojis. State whether stations need re-flashing and whether the app changed.
5. **Validate** from `weatherstation/`: `./gradlew spotlessApply test build`. All tests must pass. A Robolectric "Failed to fetch maven artifact" error is a download problem; re-run that test class once.
6. **Smoke test**: if the release touches Bluetooth, charts, the service, logging or settings, ask the user to run `docs/SMOKE_TEST.md` on hardware. Report honestly if it was not run.
7. **APK** (only if requested): `./gradlew assembleDebug`, then copy `app/build/outputs/apk/debug/app-debug.apk` to the repo root as `WeatherStation_vX.Y.Z_debug.apk` (git-ignored). Never hand out an unsigned release APK.
8. **Commit** on a branch, not `master`: `chore: release vX.Y.Z` or a `fix:`/`feat:` message describing the change. Do not push or tag without the user asking.
