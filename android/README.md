# FIT-WITH-FORM Android

Open this directory as a Gradle project in Android Studio, or build it from PowerShell with JDK 17 or 21 and Android SDK Platform 35. The build uses Android Gradle Plugin 8.7.3 and the checked-in Gradle 8.9 wrapper. Both modules target Java 17 bytecode. Install Android SDK Build-Tools 34.0.0 through SDK Manager.

Set the SDK path through Android Studio, `ANDROID_HOME`, or `sdk.dir` in the local, ignored `android/local.properties` file. Use the same supported JDK in Android Studio's Gradle settings and `JAVA_HOME` for terminal builds.

```powershell
cd android
.\gradlew.bat :core:test :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Workout flow

Select squats or push-ups with a side or front view, or pull-ups with a front view. For side views choose the side facing the camera. For pull-ups choose the arm to track. Follow the setup guidance and select **Start camera workout** or **Run demo**.

The demo passes synthetic landmarks through the same analyzers as the camera. Each uninterrupted demo includes one unflagged rep, one flagged rep, one incomplete attempt and one tracking interruption. The first two count toward completed reps. Unclear attempts lost tracking. Unflagged means no error was detected in available checks.

Pause, backgrounding and rotation cancel any unfinished attempt. Resume from the starting position. Reset clears totals and restarts the demo or camera. Finish freezes the counts and shows a summary. New workout returns to setup. The [plan](../docs/superpowers/plans/2026-12-19-fit-with-form-android.md) covers history, variants and scoring in Phase 5.

## Offline camera check

Open the app and allow camera access. The app prefers the front camera and falls back to the rear camera. Step back until your whole body is visible. Tap the pull-up bar to mark its height with a yellow line. Repeat calibration after rotating or resizing the preview. The app processes frames in memory and does not request internet access.

The APK includes Google's [Pose Landmarker Lite float16 v1](https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task) as an uncompressed asset. SHA-256 is `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a`. CameraX 1.4.2 shares one viewport across preview and analysis. MediaPipe Tasks Vision 0.10.21 runs in VIDEO mode on the CPU. Use an ARM device or an emulator with ARM64 translation for the 64-bit build.

Run `android\gradlew.bat -p android :app:testDebugUnitTest :core:test :app:assembleDebug` from the repository root. The API 35 Pixel 8 emulator with an emulated front camera reached the ready state after processing a frame. Verify full-body overlay alignment, camera rotation, calibration and latency on a physical phone.

From the repository root, run `python -m unittest discover -s tests` and `android\gradlew.bat -p android :core:test :app:assembleDebug`. Both suites replay the [same synthetic cases](../tests/fixtures/pose_replays.json) twice, resetting between runs. Each frame contains a timestamp in milliseconds and pixel coordinates with confidence. Tests compare event timing, outcomes, assessed checks and errors. The fixtures and JSON reader are test-only.
