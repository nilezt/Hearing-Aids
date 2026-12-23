# AcoustiTune DSP — Native Android Hearing Aid App

Real-time low-latency hearing aid DSP and pure-tone audiometry app for Android built with **Kotlin**, **Jetpack Compose**, and **Google Oboe (C++ NDK / AAudio)**.

## 1-Tap Android APK Download
Download and install directly on your Android phone (no PC or unzip required):

- **Latest Debug APK:** https://github.com/nilezt/Hearing-Aids/releases/download/latest-debug/AcoustiTune-DSP-debug.apk
- **Release Page:** https://github.com/nilezt/Hearing-Aids/releases/tag/latest-debug

> **Safety reminder:** Always connect wired or Bluetooth headphones/earbuds before tapping **Start Live Hearing DSP** to avoid loud acoustic feedback.

## Architecture
- `android/app/src/main/cpp/` — Real-time C++ Oboe DSP engine (`AudioEngine.cpp`, `AudioEngine.h`, `jni_bridge.cpp`, `CMakeLists.txt`):
  - Low-latency AAudio/Oboe input & stereo output streams
  - 130 Hz high-pass rumble filter & smooth downward-expander noise gate
  - Independent Left/Right 6-band audiometric biquad equalizer (250 Hz – 8 kHz)
  - Soft-knee `tanh` hearing-protection limiter
- `android/app/src/main/java/com/acoustitune/dsp/` — Foreground microphone service (`AudioService.kt`), NAL-R Half-Gain audiogram fitter (`AudiogramFitter.kt`), pure-tone audiometry generator (`PureToneGenerator.kt`), and Jetpack Compose UI.
- `.github/workflows/android-apk.yml` — Automatically runs unit tests, builds `AcoustiTune-DSP-debug.apk`, and updates the `latest-debug` GitHub Release on pushes to `main`.

## Local Build
```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
