# Caffeine ☕

**Caffeine** is a single-screen, distraction-free Android driving display for the **Dexcom G7** Continuous Glucose Monitor (CGM).

When opened on your car mount, Caffeine keeps your phone screen awake (`FLAG_KEEP_SCREEN_ON`) and renders your real-time blood glucose reading (`mg/dL`), directional trend arrow, and reading freshness in oversized, high-contrast typography designed for a quick, safe glance while driving.

---

## How It Works

Caffeine uses Android's native `NotificationListenerService` (`DexcomNotificationListener`) to read the live glucose notification posted by the official **Dexcom G7** app (`com.dexcom.g7`) directly on your device:

1. **Zero Cloud Setup or Login**: Reads directly from the local Dexcom G7 notification (`RemoteViews`)—works completely offline and does not require a Dexcom Share follower account.
2. **Immediate Display**: Scans active notifications as soon as the app opens and updates automatically every 5 minutes when a new G7 reading arrives.
3. **Smart Trend Extraction**: Parses the trend arrow from the notification view hierarchy (`↑↑`, `↑`, `↗`, `→`, `↘`, `↓`, `↓↓`) and falls back to calculating the exact rate of change (`mg/dL/min`) between consecutive readings when needed.
4. **Always Awake Driving Mode**: Prevents the phone from sleeping or locking while active, using a pure black (`#000000`) OLED background to eliminate glare during night driving.
5. **Color-Coded Safety**:
   - **Green (`#00E676`)**: In range (`70–180 mg/dL`)
   - **Amber (`#FFD740`)**: High (`> 180 mg/dL`)
   - **Red (`#FF5252`)**: Urgent Low (`< 70 mg/dL`)
   - **Gray (`#9E9E9E`)**: Stale reading (`> 10 minutes old`)

---

## Setup & Usage

1. Ensure the official **Dexcom G7** app is installed and actively receiving sensor readings on your phone (with notifications enabled).
2. Install and launch **Caffeine**.
3. On first launch, tap **Grant Notification Access** and enable **Caffeine** in Android's Notification Listener settings.
4. Return to **Caffeine**—your current glucose reading and trend arrow will appear immediately and the screen will stay awake for your drive.

---

## Tech Stack & Architecture

- **Language**: Kotlin 2.0
- **UI**: Jetpack Compose (Material 3), Edge-to-Edge immersive dark UI
- **Data Layer**:
  - `DexcomNotificationListener`: `NotificationListenerService` inspecting `com.dexcom.g7` custom `RemoteViews` notifications.
  - `DexcomNotificationParser`: Pure, unit-tested parser extracting `mg/dL` values, `"LOW"`/`"HIGH"` bounds, and `TrendArrow` indicators.
  - `GlucoseRepository`: Reactive `StateFlow<GlucoseReading?>` state holder with `SharedPreferences` persistence.

## Building & Running Tests

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```
