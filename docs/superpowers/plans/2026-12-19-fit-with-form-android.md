# FIT-WITH-FORM Android Implementation Plan

> **For agentic workers:** Use the superpowers:executing-plans skill to work through one phase at a time. Verify each phase and report what changed, what passed, and what still needs device or labelled-data validation.

**Goal** — Deliver the PRD's offline Android workout flow, starting with squat, push-up, and strict pull-up parity against the existing Python prototype.

**Architecture** — Put rep analysis in a pure Kotlin JVM module. An Android app adapts CameraX and MediaPipe results into the same timestamped pixel-space landmark contract used by Python. A session controller consumes analyzer results, owns workout state, and publishes immutable UI state.

**Tech stack** — Kotlin, Gradle Wrapper, Android SDK, CameraX, MediaPipe Tasks, Android Views for the initial camera UI, and local persistence for the follow-up. Use compatible stable dependency versions and pin the versions verified in Phase 1.

**Spec** — [PoseFit AI PRD](../../../POSEFIT%20AI%20_PRD.md). This plan expands the Android work in the [prototype plan](2026-12-13-posefit.md). Replay parity uses the updated Python baseline at e70c0c5.

## Constraints and decisions

- Android, single person, manual exercise selection, and offline core functionality.
- No raw video storage by default. Bundle the model so the installed app has no runtime model download.
- Keep completed reps with and without detected form errors, incomplete attempts, and unassessable attempts distinct. Preserve unavailable form checks in test outputs.
- Default to the bundled Lite model on CPU. Compare Lite, Full, and Heavy on the reference device before changing the default.
- Work on one Android implementation branch with a verifiable commit and a short user update after each phase. The current request is for the plan.
- The workspace has a Java executable, but no Android SDK at the standard Windows location and no adb or Gradle on PATH. Confirm the JDK version and locate or provision the SDK in Phase 1.
- Live webcam testing is deferred. Build, replay, and simulated-input work can continue. Camera and performance claims require a device when available.

## Phase 1 — Android scaffold and shared replay contract

- [x] Create the Gradle Wrapper, `android/settings.gradle.kts`, `android/app/build.gradle.kts`, and `android/core/build.gradle.kts`. Pin Gradle, AGP, Kotlin, and SDK levels after checking compatibility. Add a launchable debug activity and keep SDK paths and build outputs out of Git.
- [x] Add `tests/fixtures/pose_replays.json` and `tests/test_pose_replays.py`. Use one test vector format containing exercise, view, side, optional bar height in pixels, timestamped landmark triplets (x, y, confidence), and expected rep events with assessed and failed checks. Populate it with the current synthetic examples and explicit no-rep, dropout, and stale-frame sequences. Expected outcomes come from reviewed fixture assertions.
- [x] Define `PoseFrame(timestampMs: Long, landmarks: Map<String, Point>)`, `Point(x: Double, y: Double, confidence: Double)`, `RepEvent`, and `ExerciseAnalyzer.update(frame: PoseFrame): RepEvent?` plus `reset()` in `android/core/src/main/kotlin/fitwithform/core/Pose.kt`. A null result means the frame did not produce a rep event.
- [x] Verify `python -m unittest discover -s tests` and, from `android/`, `.\gradlew.bat :core:test :app:assembleDebug`. The debug APK and a successful Python fixture replay close this phase.

## Phase 2 — Port the three MVP exercise analyzers

- [x] Port the angle helper and cycle state machine into `android/core/src/main/kotlin/fitwithform/core/Cycle.kt`. Match the Python boundaries for confidence, timestamps, interruption, minimum attempt duration, and continuous target holds. Test that stale frames cannot advance state, a gap ends an active attempt as unassessable, and a partial movement returning to start produces an incomplete event.
- [x] Add `Squat.kt`, `PushUp.kt`, and `PullUp.kt` under the Kotlin core package. Match Python thresholds and reset behavior. Include side squat depth, torso lean and heel lift, front squat inward knee tracking, side push-up elbow range and hip alignment, front push-up symmetry, and strict pull-up hang, bar clearance, swing and asymmetry.
- [x] Add `ReplayParityTest.kt` under the core test package. Run the shared fixture data through Kotlin. Assert exact event ordering, timestamps, outcome and form-check sets for all three exercises, including mirrored views, shoulder or ankle occlusion, missing optional landmarks, and incomplete reps.
- [x] Verify `.\gradlew.bat :core:test` and the Python suite. Review any intended behavior changes explicitly before updating a shared fixture.

## Phase 3 — Offline Android camera and overlay

- [x] Add `CameraPoseSource.kt`, `PreviewTransform.kt`, and `SkeletonOverlay.kt` in the app's camera package. Bind CameraX Preview and ImageAnalysis to the lifecycle. Use latest-frame backpressure and one analysis executor. Start with MediaPipe VIDEO mode, publish ordered frames, and close every image proxy on success, error, and cancellation. Record the bundled Lite model version and source.
- [x] Convert normalized results to upright, unmirrored image pixels for analysis. Apply preview scale, crop, rotation and display mirroring only in the view transform. Use its inverse to convert a tap on the pull-up bar to the analyzer's pixel coordinates. Recalibrate when the camera geometry changes.
- [x] Verify matrix round trips with rotated and mirrored fixtures. Mock detector, camera, and permission failures to verify a useful UI state and resource cleanup. Verify the APK contains the asset and can load it locally. Complete the real preview and offline smoke test later when device testing resumes.

- [ ] Physical device follow-up — verify overlay alignment, rotation and tap calibration with a person in frame. The API 35 emulator passed the offline camera and model startup check.

## Phase 4 — Android workout flow

- [x] Add `WorkoutViewModel.kt` and `WorkoutActivity.kt` in the app's workout package. Wire manual exercise and view selection, permission flow, camera positioning guidance, tracking status, pull-up bar calibration, overlay, and corrective cues.
- [x] Expose pause, resume, reset, and finish. Discard in-flight results that belong to an old session or prior reset. Pause cancels an unfinished attempt and resume requires a fresh start position. Reset clears totals and analyzer state. Finish shows one workout summary.
- [x] Test the full flow with fake pose input. Denied permission must offer recovery. Rotation or backgrounding must avoid duplicate analyzers and double counting. Overlay and summary must report the same completed, flagged, incomplete, and unassessable totals.
- [x] Verify `.\gradlew.bat :core:test :app:testDebugUnitTest :app:assembleDebug`. A user can select and complete all three MVP exercises in a replay-backed debug session.

## Phase 5 — Bring over the existing prototype extras

- [x] Port knee push-ups, chest-to-bar pull-ups, pause squats, reverse lunges, and Bulgarian split squats. Add replay fixtures for each. Allow explicit total external load in kilograms and record lead leg where applicable. Rep detection reads pose data and the summary records the entered load.
- [x] Add configurable movement targets, experimental observed-only scoring, local workout history and analytics by exercise, view, and variant. Verify saved load and totals survive app restart. Verify score exclusion for unavailable checks and older history entries without variant or load.
- [x] Add opt-in Android voice feedback with an installed offline voice and visual cue fallback. Verify repeated feedback is limited and uninstall or unavailable voice produces a recoverable state.

Verified on the API 35 Pixel 8 emulator using synthetic pose input. History retained load, target, lead leg and counts after restart. Android confirmed local speech completion and visual fallback with the engine disabled. Physical movement accuracy and audible voice quality remain device checks.

## Phase 6 — Device validation and measured optimization

- [ ] Record the reference device, Android version, camera resolution, model, delegate and build. Measure delivered analyzed FPS separately from preview FPS, and timestamp from frame capture to feedback presentation. Report dropped frames and thermal behavior over a ten-minute run. Compare Lite, Full, and Heavy under the same conditions.
- [ ] Validate with consented, trainer-reviewed sessions covering camera views, movement speeds, incomplete reps and occlusions. Keep participants separate across training, validation, and test splits. Report event precision and recall with a declared match window, count MAE, the percentage of sessions with exactly correct counts as the provisional count-accuracy definition, and per-error precision, recall and macro F1. Report tracking coverage alongside accuracy.
- [ ] Check the PRD's provisional goals of at least 20 analyzed FPS, under 200 ms p95 feedback latency, at least 95% rep-count accuracy, and macro F1 of at least 0.85. Compare changes against the replay suite and held-out results before promoting any tuned thresholds.
- [ ] Record which gates passed and which require further calibration. Schedule PRD future work such as automatic exercise recognition, further exercises, and optional cloud sync after the validated MVP.

## References

- [CameraX image analysis and backpressure](https://developer.android.com/media/camera/camerax/analyze)
- [MediaPipe Pose Landmarker Android Kotlin quickstart](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker)
- [Java and JDK versions for Android builds](https://developer.android.com/build/jdks)
