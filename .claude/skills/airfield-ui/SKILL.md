---
name: airfield-ui
description: Design and modify Android UI screens for Weather Station under direct-sunlight airfield conditions. Use before proposing or implementing any layout, theme, color, or chart change.
---

# Airfield UI Guidelines

This app is used outdoors on bright, sunny airfields while holding a free-flight model. Sunlight legibility and maximum graph area take priority over decorative UI chrome.

## Mandatory Rules

1. **Always-Light High-Contrast Material 3**: keep `Theme.Material3.Light.NoActionBar` and `AppCompatDelegate.MODE_NIGHT_NO` in `WSApplication`. Use color tokens from `res/values/colors.xml` (`#FFFFFF` canvas, `#111827` primary ink, `#0D47A1` primary/wind, `#C62828` temp/danger).
2. **Maximize chart drawing space**:
   - Do NOT wrap `LineChart` views in cards with outer margins.
   - Do NOT place opaque pills or boxes behind the floating wind/temp readouts; keep transparent backgrounds with a subtle white text halo so the right-edge trace is never obscured.
   - Use `1dp` hairline dividers (`@color/dividerSubtle` / `@color/dividerHairline`) instead of card borders.
3. **Single-line launch banner**: `launchStatusText` must stay `maxLines="1"` with `ellipsize="end"` (never wrap onto 2 lines). Use dark ink (`@color/launchOnLight`) on amber (`@color/launchAmber`) for `POTENTIAL`, and white ink on green/red/slate.
4. **Touch & Edge-to-Edge safety**:
   - Interactive controls (`PAIR`, `Delete`, `Share`) must have at least `48dp` touch height.
   - Bottom bars must apply `WindowInsetsCompat.Type.systemBars()` bottom padding for Android 15 (`targetSdk 35`).
   - Use `sp` for text sizes and RTL-safe `start`/`end` attributes.
5. **Preserve chart performance**: keep `MPAndroidChart:v3.1.0`, `LINEAR` mode, `setAutoScaleMinMaxEnabled(true)`, and O(1) append-only pruning.
6. **Before editing UI**: show the user a Before vs. After mockup and get approval before modifying XML or Fragment UI code.
7. **No emojis** anywhere in UI strings, layouts, or comments.
