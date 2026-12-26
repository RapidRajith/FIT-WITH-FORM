# FIT-WITH-FORM Android

Open this directory as a Gradle project in Android Studio, or build it from PowerShell with JDK 17 or 21 and Android SDK Platform 35. The build uses Android Gradle Plugin 8.7.3 and the checked-in Gradle 8.9 wrapper. Both modules target Java 17 bytecode. Install Android SDK Build-Tools 34.0.0 through SDK Manager.

Set the SDK path through Android Studio, `ANDROID_HOME`, or `sdk.dir` in the local, ignored `android/local.properties` file. Use the same supported JDK in Android Studio's Gradle settings and `JAVA_HOME` for terminal builds.

```powershell
cd android
.\gradlew.bat :core:test :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Workout flow

Set a rep goal from 1 to 999 (default 15). The lime border fills as you complete reps and the counter continues beyond the goal. Completed reps include flagged reps. Form warnings take priority over celebration text. The messages change at 11, 21, 31, 41, 51 and every ten completed reps after that.

Choose **Preview milestones** for 35 accelerated synthetic attempts with your selected movement and target. The normal **Run demo** still shows four different outcomes. Both use the same analyzers as the camera, so a custom target can change the count.

Select squats or push-ups with a side or front view, or pull-ups with a front view. For side views choose the side facing the camera. For pull-ups choose the arm to track. Follow the setup guidance and select **Start camera workout** or **Run demo**.

The demo passes synthetic landmarks through the same analyzers as the camera. Each uninterrupted demo includes one unflagged rep, one flagged rep, one incomplete attempt and one tracking interruption. The first two count toward completed reps. Unclear attempts lost tracking. Unflagged means no error was detected in available checks.

For side-view push-ups, the live readout shows the selected elbow angle. With the default settings, lower to 100° or less and return to 140° or more. The return threshold accounts for camera perspective and increases for custom targets above 120°. Keep the selected shoulder, elbow and wrist visible throughout the rep.

Pause, backgrounding and rotation cancel any unfinished attempt. Resume from the starting position. Reset clears totals and restarts the demo or camera. Finish freezes the counts and shows a summary. New workout returns to setup.

## Variations and targets

| Movement | Setup | Default target |
| --- | --- | --- |
| Pause squat | Front or side, hold the bottom for one second | 30% hip drop or 105° knee |
| Knee push-up | Side, knees visible as the support point | 100° elbow |
| Chest-to-bar pull-up | Front, tap the bar, shoulder height estimates clearance | 105° elbow |
| Reverse lunge | Side, select the leg remaining forward | 110° knee |
| Bulgarian split squat | Side, rear ankle elevated behind the lead foot | 105° knee |

Enter a target angle from 45 to 140 degrees or a front-view drop from 20 to 70 percent. Leave the field empty to use the displayed default. Demo outcomes can change with custom targets. Enter the combined external weight in kilograms, including both dumbbells. Load is optional and does not affect rep detection.

## History, scoring and voice

Finish a session with at least one attempt to save a local summary. History separates camera workouts from demos. Sessions include totals, tracked duration, form checks that failed, target, optional load and lead leg for unilateral exercises. No image or landmark data is stored. Clearing app data or uninstalling removes history.

Each scored rep earns the percentage of its available checks that passed. Incomplete attempts, tracking interruptions and completed reps without observed checks are excluded. Analytics weight scores by the number of scored reps within each exercise, view and variation. This experimental score does not measure detection accuracy.

Enable offline voice feedback before starting a session. Install an offline English voice in the device's text-to-speech settings if unavailable, then pause and resume to reconnect. Written feedback stays visible. Spoken corrections are spaced at least 2.5 seconds apart, or six seconds for consecutive identical cues.

## Offline camera check

Open the app and allow camera access. The first workout uses the rear camera when available. Tap **Flip** in the upper right of the live preview to switch cameras. The app remembers your choice across workouts and restarts. On devices with just one camera, the app uses that camera and hides Flip. Switching keeps completed reps and clears any partial movement. Return to the starting position with your whole body visible. For pull-ups, tap the bar to mark its height with a yellow line. Repeat calibration after flipping cameras, rotating or resizing the preview. The app processes frames in memory and does not request internet access.

The APK includes Google's [Pose Landmarker Lite float16 v1](https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task) as an uncompressed asset. SHA-256 is `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a`. CameraX 1.4.2 shares one viewport across preview and analysis. MediaPipe Tasks Vision 0.10.21 runs in VIDEO mode on the CPU. Use an ARM device or an emulator with ARM64 translation for the 64-bit build.

Run `android\gradlew.bat -p android :app:testDebugUnitTest :core:test :app:assembleDebug` from the repository root. The API 35 Pixel 8 emulator with an emulated front camera reached the ready state after processing a frame. Verify full-body overlay alignment, camera rotation, calibration and latency on a physical phone.

From the repository root, run `python -m unittest discover -s tests` and `android\gradlew.bat -p android :core:test :app:assembleDebug`. Both suites replay the [same synthetic cases](../tests/fixtures/pose_replays.json) twice, resetting between runs. Each frame contains a timestamp in milliseconds and pixel coordinates with confidence. Tests compare event timing, outcomes, assessed checks and errors. The fixtures and JSON reader are test-only.
