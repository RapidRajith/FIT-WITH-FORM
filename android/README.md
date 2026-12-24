# FIT-WITH-FORM Android

Open this directory as a Gradle project in Android Studio, or build it from PowerShell with JDK 17 or 21 and Android SDK Platform 35. The build uses Android Gradle Plugin 8.7.3 and the checked-in Gradle 8.9 wrapper. Both modules target Java 17 bytecode. Install Android SDK Build-Tools 34.0.0 through SDK Manager.

Set the SDK path through Android Studio, `ANDROID_HOME`, or `sdk.dir` in the local, ignored `android/local.properties` file. Use the same supported JDK in Android Studio's Gradle settings and `JAVA_HOME` for terminal builds.

```powershell
cd android
.\gradlew.bat :core:test :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The app module contains the launcher activity. The core module defines the Kotlin pose, repetition event, and analyzer contracts used by the upcoming replay and camera work.

The Kotlin core analyzes standard side and front squats, side and front push-ups, and front pull-ups with a calibrated bar height. The launcher still displays the scaffold screen. CameraX and on-device pose detection are next in the [implementation plan](../docs/superpowers/plans/2026-12-19-fit-with-form-android.md).

From the repository root, run `python -m unittest discover -s tests` and `android\gradlew.bat -p android :core:test :app:assembleDebug`. Both suites replay the [same synthetic cases](../tests/fixtures/pose_replays.json) twice, resetting between runs. Each frame contains a timestamp in milliseconds and pixel coordinates with confidence. Tests compare event timing, outcomes, assessed checks and errors. The fixtures and JSON reader are test-only.
