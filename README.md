# AOD Pulse — 10-Second Timed AOD for Google Pixel

An Android app (Kotlin + Jetpack Compose + Material You) that overrides Google Pixel's Always-On Display (`Settings.Secure.doze_always_on`) to behave like Xiaomi's **show for 10 seconds after screen lock** mode.

## Download

- **[Download AOD-Pulse-v1.0.0.apk (891 KB)](https://github.com/rudhra97/AOD-Pulse/raw/main/releases/AOD-Pulse-v1.0.0.apk)**
  - `minSdk 26` · `targetSdk 35` · Signed with Android Debug key for sideloading
  - SHA-256: `998c711c68c17222ed2813fc7e96afcddff721679f5c9224216669ec1b6dc85e`

## How It Works on Pixel Phones

Pixel phones don't expose a native timeout for Always-On Display. AOD Pulse uses a lightweight foreground service (`AodTimerService`) that listens for screen lock/unlock broadcasts and toggles `Settings.Secure.doze_always_on`:

1. **Pre-Armed Mode (Recommended default):**
   - While your screen is **ON**, `doze_always_on` is kept at `1`.
   - When you lock your Pixel, it transitions smoothly into **native Pixel AOD** (clock, At a Glance, notifications, burn-in protection, LTPO 1 Hz low power).
   - Exactly **10 seconds** later (configurable from `3s` to `60s`), AOD Pulse writes `doze_always_on = 0`, turning the screen completely off.
   - When you turn the screen back ON, it immediately re-arms `doze_always_on = 1` for the next lock.
2. **Flip on Lock Mode (Experimental):**
   - Keeps `doze_always_on = 0` while unlocked, flips to `1` on screen lock, and back to `0` after the timer. (Note: some Pixel Android versions will not wake AOD after screen-off.)

## Features

- **Xiaomi-style duration presets**: `5s`, `10s`, `15s`, `30s`, `60s` + slider (`3s`–`60s`)
- **Live Pixel state observer**: displays `doze_always_on` (`ON (1)` / `OFF (0)`) in real time
- **Keep AOD on while charging** (bedside clock / Pixel Stand)
- **Pause in Battery Saver**
- **Pocket detection** (turns AOD off immediately during the countdown using the proximity sensor)
- **Start on boot** & **Quick Settings Tile** (`AOD Pulse`)
- **Safe restore**: saves your previous AOD setting and restores it when turned off
- **Recent activity log** & **Test timer** button for instant verification
- **Bounded wake lock + AlarmManager backup** for accurate cutoff even in deep sleep

## One-Time Setup on Your Pixel (No Root Required)

Because modifying `Settings.Secure` requires `WRITE_SECURE_SETTINGS`, grant it once via ADB after installing the APK:

```bash
# Install debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Grant permission (persists across reboots and app updates)
adb shell pm grant com.pixel.timedaod android.permission.WRITE_SECURE_SETTINGS
```

Or on-device via **Shizuku / LADB / Wireless Debugging**:

```bash
pm grant com.pixel.timedaod android.permission.WRITE_SECURE_SETTINGS
```

## Build & Test

```bash
gradle testDebugUnitTest assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`
