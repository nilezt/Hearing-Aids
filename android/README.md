# AcoustiTune DSP — Native Android App (Kotlin + C++ Oboe)

Real-time low-latency hearing aid DSP and pure-tone audiometry app built with **Kotlin**, **Jetpack Compose**, and **Google Oboe (AAudio / OpenSL ES)**.

## Features
- **Low-Latency C++ Oboe DSP Pipeline** (`AudioEngine.cpp` + `jni_bridge.cpp`):
  - Exclusive/LowLatency AAudio input & stereo output streams with automatic fallback
  - High-pass rumble filter (130 Hz)
  - Smooth downward-expander noise gate
  - Independent Left/Right 6-band audiometric biquad equalizer (250 Hz – 8 kHz)
  - Soft-knee `tanh` safety peak limiter for hearing protection
- **Foreground Audio Service** (`AudioService.kt`): keeps real-time DSP active with the screen locked, with a notification Stop action and optional Bluetooth BLE Audio / ASHA / SCO routing.
- **Pure-Tone Audiometry Studio** (`HearingTestScreen.kt` + `PureToneGenerator.kt`):
  - ISO audiogram visualization (`O` Right / `X` Left)
  - Triple-pulsed pure tone generator (250 Hz – 8 kHz) with Hughson-Westlake controls
  - Half-Gain (modified NAL-R) prescription calculator and WHO PTA assessment

## Install Directly on Your Android Phone (No PC Required)
1. Open this repository on GitHub and go to the **Actions** tab.
2. Open the latest **Build Android APK** workflow run.
3. Under **Artifacts**, download **`AcoustiTune-DSP-debug-apk`** and unzip it.
4. Tap **`AcoustiTune-DSP-debug.apk`** on your Android phone (allow *Install unknown apps* if prompted).
5. **Connect wired or Bluetooth headphones/earbuds** before tapping **Start Live Hearing DSP** to avoid acoustic feedback.

## Local Build (Optional)
```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
The built APK is output to `android/app/build/outputs/apk/debug/app-debug.apk`.
