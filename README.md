# KineFit

**AI-powered exercise form analysis and repetition counting using computer vision.**

![Python](https://img.shields.io/badge/Python-3.11-blue)
![MediaPipe](https://img.shields.io/badge/MediaPipe-Pose_Landmarker-orange)
![OpenCV](https://img.shields.io/badge/OpenCV-Computer_Vision-green)
![Status](https://img.shields.io/badge/Status-In_Development-yellow)

## Overview

KineFit is a computer vision and AI research project designed to analyze exercise form, count repetitions, and provide real-time corrective feedback using a camera.

The project uses Google's pretrained MediaPipe Pose Landmarker to extract 33 body landmarks and combines biomechanical analysis, joint angle calculations, and finite state machines to evaluate exercise movements.

The initial implementation targets a Python-based webcam prototype, followed by Android deployment.

## Core Features

- Real-time human pose estimation and skeletal landmark visualization.
- Automatic repetition counting using movement state machines.
- Exercise-specific form assessment and corrective feedback.
- Detection of incomplete repetitions and observable form errors.
- Landmark confidence filtering and temporal smoothing.
- Manual exercise selection.
- Modular architecture for adding new exercises.

## Supported Exercises (Planned)

| Exercise | Repetition tracking | Form assessment |
| --- | --- | --- |
| Squats | Standing and bottom positions | Depth, torso inclination, heel lift and knee alignment |
| Push-ups | Elbow flexion and extension | Range of motion, hip sagging and body alignment |
| Pull-ups | Hanging and elevated positions | Range of motion, swinging and movement symmetry |

Form checks depend on camera positioning and landmark visibility. Pull-up height assessment may require manual bar calibration.

## Technology Stack

| Technology | Purpose |
| --- | --- |
| Python 3.11 | Prototype development |
| MediaPipe Pose Landmarker | Human pose estimation |
| OpenCV | Camera input and visualization |
| NumPy | Joint angles and geometric calculations |
| SciPy | Signal processing and smoothing |
| Pytest | Unit and integration testing |
| Scikit-learn / PyTorch | Future custom ML models |
| Kotlin / CameraX | Future Android deployment |

## System Architecture

```mermaid
flowchart TD
    A[Camera Input] --> B[MediaPipe Pose Landmarker]
    B --> C[Landmark Preprocessing]
    C --> D[Feature Extraction]
    D --> E[Exercise Analyzer]
    E --> F[Repetition Counter]
    E --> G[Form Evaluator]
    F --> H[Real-time Feedback]
    G --> H
    H --> I[Workout Summary]
```

## Proposed Project Structure

```text
KineFit/
├── models/                     # Pretrained pose models
├── src/
│   ├── __init__.py
│   ├── main.py                 # Application entry point
│   ├── pose/
│   │   ├── __init__.py
│   │   ├── detector.py          # MediaPipe integration
│   │   ├── landmarks.py         # Landmark definitions
│   │   └── preprocessing.py     # Filtering and smoothing
│   ├── features/
│   │   ├── __init__.py
│   │   ├── angles.py            # Joint angle calculations
│   │   ├── distances.py         # Body alignment measurements
│   │   └── motion.py            # Temporal movement features
│   ├── exercises/
│   │   ├── __init__.py
│   │   ├── base_analyzer.py     # Common exercise interface
│   │   ├── squat.py             # Squat analysis
│   │   ├── pushup.py            # Push-up analysis
│   │   └── pullup.py            # Pull-up analysis
│   ├── engine/
│   │   ├── __init__.py
│   │   ├── state_machine.py     # Movement phase tracking
│   │   ├── rep_counter.py       # Repetition counting
│   │   └── form_evaluator.py    # Form assessment
│   └── feedback/
│       ├── __init__.py
│       └── visual.py           # Real-time feedback
├── configs/
│   ├── squat.yaml
│   ├── pushup.yaml
│   └── pullup.yaml
├── datasets/                   # Consented research data
├── notebooks/                  # Research experiments
├── training/                   # Future ML training scripts
├── tests/                      # Automated tests
├── android/                    # Future Android application
├── docs/
│   ├── PRD.md
│   └── ARCHITECTURE.md
├── requirements.txt
├── .gitignore
└── README.md
```

## Development Roadmap

- [ ] Set up MediaPipe and live webcam pose detection.
- [ ] Implement joint angle calculation and landmark preprocessing.
- [ ] Implement squat repetition counting and form assessment.
- [ ] Implement push-up analysis.
- [ ] Implement pull-up analysis.
- [ ] Add real-time feedback and workout summaries.
- [ ] Collect and evaluate labelled exercise data.
- [ ] Train and benchmark custom form classification models.
- [ ] Deploy the core engine on Android.
- [ ] Add additional exercises.
- [ ] Implement optional automatic exercise recognition.

## Research Objectives

- Compare rule-based and machine learning-based form assessment.
- Evaluate repetition counting accuracy and form classification performance.
- Analyze the impact of landmark smoothing and personalized thresholds.
- Benchmark real-time performance on mobile devices.

## Project Status

Early-stage development. The features and directory structure above describe the intended implementation, not completed functionality. Exercise thresholds and model performance will require experimental validation.

KineFit is an exercise assistance tool, not a medical assessment or injury prevention system.

## References

- [Google MediaPipe Pose Landmarker](https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker)
- [BlazePose Research Paper](https://arxiv.org/abs/2006.10204)
- [OpenCV Documentation](https://docs.opencv.org/)

## Run the webcam prototype

Use Python 3.11 and install the dependencies with `python -m pip install -r requirements.txt`. Download the Lite .task model from the [MediaPipe Pose Landmarker guide](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker) and pass its local path.

```powershell
python -m posefit squat --model models/pose_landmarker_lite.task
python -m posefit pushup --model models/pose_landmarker_lite.task
python -m posefit pullup --model models/pose_landmarker_lite.task
python -m unittest discover -s tests -v
```

Use --side right when the right side faces the camera. For pull-ups, face the camera and click the bar in the preview to calibrate. Recalibrate after moving the camera. Space pauses and resumes, R resets, and Q ends the workout and prints the summary. Exercise thresholds are provisional. Side view is the default for squats and push-ups. Add --view front to enable the calibrated knee or push-up symmetry check; the checks that need a side view are unavailable in that mode.

### Live webcam validation before merging

1. Run a side-view squat, then run with --view front. Stand upright first to calibrate. Confirm a neutral rep counts, an observable inward knee movement gets the front-view cue, and covering a knee makes the active rep unassessable.
2. Run a side-view push-up, then run with --view front. Put the camera in front of your head with both arms visible and start at full extension. Confirm an even rep counts, uneven lowering gets a cue, and hiding an arm makes the active rep unassessable.
3. Run a front-view pull-up. Click the bar, start at a hang, and confirm a full cycle counts, a partial cycle is incomplete, and losing required landmarks suspends the active rep.
4. Confirm the overlay and workout summary match observations and pause, resume, reset, and quit work. Run each check in good lighting with a fixed camera. Use R to recalibrate after moving the camera.

## Test recorded push-ups

Use a local Pose Landmarker model and a video that OpenCV can decode, including iPhone MOV files. Select the arm closest to the camera. The following examples use a model in the project root.

```powershell
python -m posefit.video sampleTestCase/IMG_4009.MOV --model pose_landmarker_lite.task --side left --start-angle 140 --output recordings/IMG_4009.mp4 --play
python -m posefit.video sampleTestCase/IMG_4012.MOV --model pose_landmarker_lite.task --side right --start-angle 140 --output recordings/IMG_4012.mp4 --play
```

The analyzer uses video timestamps and prints a JSON summary with attempt times, outcomes and observed checks. Omit both `--output` and `--play` for analysis only. The silent MP4 replay uses the average frame rate. Press Space to play or pause, R to restart and Q to close. Local samples and replays in these two folders are ignored by Git.

The side-view default requires a 160° return and a descent to 100° or below. The examples use a more permissive 140° return based on the visible elbow angles in these clips. That setting can count partial extensions. Side view checks hip sag and pike. Use `--view front` without a start angle for arm symmetry. The score summarizes observed checks. Measuring accuracy requires independently labeled examples.

## Test recorded squats

Front-view squats use the median of three recent landmark samples within 100 ms. The analyzer estimates narrow, standard or wide stance from ankle spacing relative to standing leg height. These labels describe the projected stance and can change with camera angle. The replay shows estimated hip drop, and the JSON records the stance at the start of each attempt.

The default depth check requires at least 30% hip drop and a hip-to-knee height difference within a quarter of the standing thigh height. At 50% drop or more, it allows up to a third to accommodate perspective. The front-view form score covers inward knee movement only. Use independently labeled clips to validate depth and form.

Use `--exercise squat --view front` for knee tracking or `--view side --side left` for depth, torso lean and heel lift with the left side visible. Start each set standing with both feet in frame. For a video with breaks or stance changes, specify each set's start and end in seconds. The analyzer recalibrates at the start of each window and pauses counting outside the windows. The replay keeps the original timeline.

```powershell
python -m posefit.video sampleTestCase/SQUATS1.mp4 --exercise squat --view front --model pose_landmarker_lite.task --set-window 0 25 --set-window 43 68 --set-window 89 112 --output recordings/SQUATS1_sets.mp4 --play
```

## Evaluate repetition events

Export a JSON array with one object per session. Each object has participant_id, split (train, validation or test), expected_completed_ms and detected_completed_ms. The last two fields contain completed repetition end timestamps in milliseconds relative to the same recording start. Labelled and detected events are paired one to one within the tolerance. Divide participants across splits before tuning. Keep participant recordings and identifying information outside Git.

Run python -m posefit.evaluation sessions.json --tolerance-ms 300 to report test-session count MAE and repetition event precision and recall. The evaluation command consumes event exports. Replay automation, trainer-reviewed form labels, form metrics and device measurements remain research work.

## Optional workout history and voice

Use --history workouts.sqlite to store a finished workout with recorded attempts.
Run python -m posefit.history workouts.sqlite to view recent summaries.
History stores summary data locally. Camera frames are never written to the history file.
On Windows, add --voice to hear corrective cues after reps through installed system voices.

## Personal targets and observed form score

Use --target-angle DEGREES to set a personal side-view squat or push-up target, or a pull-up elbow-angle target. Pull-ups still require bar clearance. Use --target-drop FRACTION for a front-view squat or push-up. The default targets apply when these flags are omitted.

Use --score to show an experimental 0-100 score for observed form checks on completed reps. Each evaluated check contributes equally within a rep, and each scored rep contributes equally to the session. Unavailable checks and unassessable reps are excluded. Scores depend on the exercise and view, and the weights still require labelled-data validation.

## Workout analytics

Run python -m posefit.history workouts.sqlite --stats to see session counts, active time, repetition outcomes, common form flags, and average observed scores by exercise and camera view. Score averages are weighted by the number of scored reps.

## Reverse lunge

Run python -m posefit lunge --side left --model models/pose_landmarker_lite.task and position the camera at your side with both feet in frame. Begin standing, keep the selected lead foot forward, step back with the other foot, then return to standing. Run a separate set with --side right for the opposite lead leg.

The prototype counts full and partial cycles, suspends evaluation when required landmarks are obscured, and flags visible forward torso lean at the bottom. The default lead knee target is 110 degrees. Override it with --target-angle. Lunge thresholds have been tested with synthetic landmarks and still need live validation.

## Exercise variations and external load

| Exercise | Option | What changes |
| --- | --- | --- |
| Push-up | `--variant knee` | Side-view elbow-based rep counting with hip alignment measured from shoulder to knee. |
| Pull-up | `--variant chest-to-bar` | Calibrate the bar as usual. The rep requires the selected shoulder to reach bar height as a proxy for a higher pull. |
| Squat | `--variant pause` | Hold the bottom position for at least one second before returning to standing. Works with either supported camera view. |
| Bulgarian split squat | `bulgarian-split-squat --side left` | Side-view lead-knee range with checks for lead heel lift and forward torso lean. The rear ankle must appear elevated and behind the lead foot. |

```powershell
python -m posefit bulgarian-split-squat --side left --weight-kg 16 --model models/pose_landmarker_lite.task --history workouts.sqlite
```

Choose the lead leg with `--side` and keep both feet and the lead hip, knee, and ankle in frame. Start tall in the split stance and keep the rear foot elevated. Run a separate set for each lead leg. `--weight-kg` logs the total external load (two 8 kg dumbbells total 16 kg). Omit it for an unspecified load or use zero to explicitly log bodyweight. The summary and optional local history store the entered weight. The webcam tracks body landmarks. Load and equipment contact are not inferred from the image.

These variants use provisional thresholds. Live webcam testing remains pending.
