# Caffeine — Dexcom G7 Driving Display Design Spec

**Date:** 2026-10-16  
**Package:** `com.caffeine.app`  
**Platform:** Android (Kotlin, Jetpack Compose, Material 3, `minSdk = 26`, `targetSdk = 35`)

## 1. Purpose & Goals
Caffeine is a single-screen Android application built for drivers using a Dexcom G7 Continuous Glucose Monitor (CGM). While open, the app keeps the phone screen awake and displays the current blood glucose reading (`mg/dL`), directional trend arrow, and reading age in oversized, high-contrast typography suitable for a quick glance on a car mount.

## 2. Data Acquisition: Dexcom G7 Notification Listener
Based on research into the Dexcom G7 Android ecosystem (`com.dexcom.g7`), Google Health Connect (which imposes a 3-hour delay), and open-source CGM tools (`xDrip+`, `GlucoDataHandler`):
- **Primary Source**: Android `NotificationListenerService` (`DexcomNotificationListener`) listening to package `com.dexcom.g7` (plus regional/G6 variants `com.dexcom.g6*`, `com.dexcom.d1plus`, `com.dexcom.stelo`).
- **Initial Load**: On service bind (`onListenerConnected`) and when requested by the UI, `getActiveNotifications()` is queried immediately so the current reading appears without waiting up to 5 minutes for the next sensor transmission.
- **Filtering Foreground Banner**: `com.dexcom.g7` posts both a status notification (which includes a non-null `Notification.EXTRA_TITLE` like `"Dexcom app is running"`) and the live glucose reading notification (which uses a custom `RemoteViews` in `notification.contentView` / `bigContentView`). Notifications where `EXTRA_TITLE` and `EXTRA_TEXT` represent only the running service banner without a valid reading are ignored.
- **View Tree Extraction (`DexcomNotificationParser`)**:
  1. Inflate `notification.bigContentView ?: notification.contentView` via `remoteViews.apply(context, null)` and recursively inspect all visible `TextView` and `ImageView` nodes (as well as standard `Notification.EXTRA_TITLE` / `EXTRA_TEXT` strings as fallback).
  2. **Glucose Value (`mg/dL`)**: Prefer a `TextView` whose resource entry name contains `glucose_value` (e.g., `app:id/glucose_value_text`), or extract integer values in the valid CGM range (`39..401` mg/dL, or `"LOW"` -> `<40`, `"HIGH"` -> `>400`).
  3. **Trend Arrow (`TrendArrow`)**:
     - Inspect all `TextView` texts, `TextView.contentDescription`, `ImageView.contentDescription`, and `Notification.extras` for Unicode trend arrows (`↑↑`, `↑`, `↗`, `→`, `↘`, `↓`, `↓↓`) or English/localized trend descriptions (`"rising quickly"`, `"rising"`, `"steady"`, `"falling"`, etc.).
     - **Delta Slope Fallback**: If the notification's `ImageView` has no content description and no arrow character is present, compute the rate of change `(currentMgDl - previousMgDl) / elapsedMinutes` from the previous reading (when `1..15` minutes apart) and map to the standard Dexcom rate thresholds:
       - `> +3.0` mg/dL/min: `DOUBLE_UP` (`↑↑`)
       - `+2.0 .. +3.0` mg/dL/min: `SINGLE_UP` (`↑`)
       - `+1.0 .. +2.0` mg/dL/min: `FORTY_FIVE_UP` (`↗`)
       - `-1.0 .. +1.0` mg/dL/min: `FLAT` (`→`)
       - `-2.0 .. -1.0` mg/dL/min: `FORTY_FIVE_DOWN` (`↘`)
       - `-3.0 .. -2.0` mg/dL/min: `SINGLE_DOWN` (`↓`)
       - `< -3.0` mg/dL/min: `DOUBLE_DOWN` (`↓↓`)

## 3. Architecture & Components
Following minimal, zero-bloat modern Android standards:
- `GlucoseReading.kt`: Immutable model (`mgDl: Int`, `displayValue: String`, `trend: TrendArrow`, `timestampMillis: Long`) and `TrendArrow` enum with symbol and accessibility label.
- `GlucoseRepository.kt`: Singleton `StateFlow<GlucoseReading?>` holder that stores the latest reading, persists the last reading to `SharedPreferences` so app restarts immediately show the last known reading (with accurate staleness), and computes delta-based trend fallback when needed.
- `DexcomNotificationParser.kt`: Pure parsing logic for extracting `mg/dL` and `TrendArrow` from raw strings / view hierarchy nodes, easily unit-testable on the JVM.
- `DexcomNotificationListener.kt`: Android `NotificationListenerService` bridging `StatusBarNotification` updates from `com.dexcom.g7` into `GlucoseRepository`.
- `MainActivity.kt` & `DrivingScreen.kt`:
  - Applies `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`, `setShowWhenLocked(true)`, and `setTurnScreenOn(true)` so the screen never dims, locks, or shuts down while Caffeine is in the foreground.
  - Checks if `NotificationListenerService` permission is enabled via `Settings.Secure.getString(contentResolver, "enabled_notification_listeners")` on `ON_RESUME`.
  - **Permission Missing State**: High-contrast prompt explaining that Caffeine needs Notification Access to read the Dexcom G7 banner, with a single button launching `Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)`.
  - **Driving Display State**:
    - Pure black (`#000000`) OLED background to minimize night-driving glare and heat.
    - Color-coded glucose value and trend arrow:
      - **Urgent Low (`< 70 mg/dL`)**: High-visibility Red (`#FF5252`)
      - **In Range (`70..180 mg/dL`)**: High-visibility Green (`#00E676`)
      - **High (`> 180 mg/dL`)**: High-visibility Amber (`#FFD740`)
      - **Stale (`> 10 minutes old`)**: Muted Gray (`#9E9E9E`) with a strikethrough/warning badge so the driver never mistakes old data for live data.
    - Relative timestamp ticker (`"Just now"`, `"2 min ago"`) refreshed every 15 seconds via Compose `LaunchedEffect`.

## 4. Testing Strategy
- JVM unit tests (`DexcomNotificationParserTest`) verifying extraction of `mg/dL` values, `"LOW"`/`"HIGH"` bounds, Unicode trend arrows, descriptive trend labels, and rate-of-change fallback calculations.
