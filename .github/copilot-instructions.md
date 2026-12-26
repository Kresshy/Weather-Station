# GitHub Copilot Instructions

Follow all project rules, architecture guidelines, and commands in `AGENTS.md` at the repository root.

Key guardrails:
- **Language**: Android app stays in Java 8 (built with Java 17 toolchain). Never add Kotlin files.
- **Architecture**: Preserve the Control Plane (`WeatherConnectionController`) vs. Data Plane (`WeatherRepository`) split and the Single Heartbeat `ProcessedWeatherData` pipeline. Keep Classic Bluetooth (HC-05) and BLE (HM-10 / Nordic UART) working via `CompositeConnection`.
- **Airfield UI**: Always-Light high-contrast Material 3 (`MODE_NIGHT_NO`), no cards around charts, no opaque pills over traces, strictly single-line launch status banner. See `.agents/skills/airfield-ui/SKILL.md`.
- **Firmware**: Arduino Nano (ATmega328P, 2 KB RAM) with `OneWire` and `ArduinoJson` v5 (`StaticJsonBuffer`). Keep `WS_{json}_end` frame compatibility with Android. See `.agents/skills/firmware-change/SKILL.md` and `.agents/skills/protocol-change/SKILL.md`.
- **No emojis** anywhere (code, comments, docs, UI strings, commit messages).
- **Verification**: Run `./scripts/verify.sh` (or `./gradlew spotlessApply test build` in `weatherstation/` and `./scripts/verify.sh --firmware`) before finishing.
- **Git**: Never commit directly to `master`; work on a branch using conventional commits.
