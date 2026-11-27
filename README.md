# Awaaz Suraksha — ERSS Voice Safety Shield

Reconstructed Flutter source repository from `app-debug.apk` (`com.awaaz.awaaz_sos`), preserving the exact UI, options, and settings while fixing runtime bugs.

## Bug Fixes Applied

1. **Microphone Access & Voice Recognition**:
   - Added `<intent><action android:name="android.speech.RecognitionService" /></intent>` to `<queries>` in `android/app/src/main/AndroidManifest.xml` (required on Android 11+ / targetSdk 35 for `speech_to_text` to bind to the system speech recognizer).
   - Fixed lifecycle race condition in `didChangeAppLifecycleState` so `_checkPermissions()` is awaited before starting `_startVoiceGuard()`.
   - Eliminated microphone contention between the foreground `SpeechToText` instance, the background `FlutterForegroundTask` isolate (`_SosBackgroundHandler`), and `SosActiveScreen`'s `AudioRecorder` by coordinating pause/resume via `FlutterForegroundTask.sendDataToTask` and stopping speech recognition before opening `SosActiveScreen`.
   - Properly stops `SpeechToText` and `FlutterForegroundTask` when the **Voice Wake-Word Listener** toggle is turned off, and stops accelerometer listening when **Shake to SOS** is turned off.

2. **SOS Siren Not Buzzing / Playing**:
   - Replaced `SystemSound.play(SystemSoundType.alert)` (which is silent/inaudible on Android) with a native Android `MethodChannel` (`com.awaaz.awaaz_sos/siren`) in `MainActivity.kt` using `AudioTrack` (`USAGE_ALARM`) to synthesize a high-decibel dual-tone alternating siren (880 Hz / 660 Hz) paired with continuous vibration (`Vibrator` + `HapticFeedback.heavyImpact()`).
   - Wired both **Test Loud SOS Siren** and `SosActiveScreen` to the native siren, and ensured it stops cleanly on **CANCEL / I AM SAFE** and `dispose()`.

3. **Audio Evidence, Profile & Lifecycle Fixes**:
   - Added `await _recorder.stop()` on SOS cancel/dispose so `.m4a` evidence recordings are properly finalized.
   - Persisted recorded `.m4a` paths in `SharedPreferences` and wired the **Audio Evidence Vault** play button to Android `MediaPlayer` via `com.awaaz.awaaz_sos/audio`.
   - Added `TextEditingController`s for **Citizen Safety Profile** fields (`userName`, `bloodGroup`, `cityState`) so saved values load back on startup.
   - Added `mounted` guards around async `setState` calls and reset `_checkInSecondsRemaining` when the Check-In timer expires.
   - Added `sms` scheme to `<queries>` in `AndroidManifest.xml` for Android 11+ SMS fallback.

## Project Structure

```text
awaaz-suraksha/
├── android/
│   ├── app/
│   │   ├── build.gradle
│   │   └── src/main/
│   │       ├── AndroidManifest.xml
│   │       ├── kotlin/com/awaaz/awaaz_sos/MainActivity.kt
│   │       └── res/
│   ├── build.gradle
│   ├── gradle.properties
│   ├── gradle/wrapper/gradle-wrapper.properties
│   └── settings.gradle
├── lib/
│   └── main.dart
├── analysis_options.yaml
├── pubspec.yaml
└── README.md
```

## Build & Run

```bash
flutter pub get
flutter run
```
