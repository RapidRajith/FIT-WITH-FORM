# PoseFit AI

## Product Requirements Document

**Version:** 1.0\
**Status:** Proposed\
**Project Type:** Artificial Intelligence, Computer Vision and Mobile Application\
**Target Platform:** Android\
**Primary Technology:** Google MediaPipe Pose Landmarker\
**Project Name:** PoseFit AI (working title)

## 1. Product Overview

PoseFit AI is a real-time exercise monitoring and form evaluation system that uses computer vision to analyze human body movements through a standard smartphone camera.

The system leverages pretrained human pose estimation models to extract skeletal landmarks and applies biomechanical analysis, deterministic algorithms and machine learning techniques to evaluate exercise form, count repetitions and provide personalized corrective feedback.

The initial implementation focuses on squats, push-ups and pull-ups. Automatic exercise recognition and additional exercise support will be introduced in subsequent development phases.

## 2. Problem Statement

Individuals exercising without professional supervision may have difficulty identifying incorrect posture, incomplete repetitions and inconsistent movement patterns.

Existing fitness tracking methods often depend on manual repetition counting, wearable devices or professional trainers.

The proposed system aims to provide accessible, camera-based exercise monitoring without requiring specialized hardware.

## 3. Product Objectives

- Detect human body landmarks in real time.
- Automatically count exercise repetitions.
- Evaluate exercise-specific movement quality.
- Distinguish completed, incomplete and unassessable repetitions.
- Identify observable exercise form errors.
- Provide actionable visual and optional audio feedback.
- Support offline inference on Android devices.
- Enable future expansion to additional exercises.
- Evaluate the accuracy and performance of the system through experimental research.

## 4. Target Users

- Beginners learning exercise techniques.
- Home workout enthusiasts.
- Gym users.
- Calisthenics practitioners.
- Fitness trainers using supplementary monitoring tools.
- Researchers studying computer vision-based movement analysis.

## 5. Product Scope

### 5.1 Minimum Viable Product

- Single-person pose tracking.
- Manual exercise selection.
- Squat analysis.
- Push-up analysis.
- Strict pull-up analysis.
- Real-time repetition counting.
- Exercise-specific form error detection.
- Skeletal landmark visualization.
- Camera positioning guidance.
- Workout session summary.

### 5.2 Secondary Features

- Audio feedback.
- Form quality scoring.
- Workout history.
- Personalized range-of-motion calibration.
- Performance analytics.
- Android application optimization.

### 5.3 Future Features

- Automatic exercise classification.
- Lunges, planks, sit-ups, dips and other exercises.
- Personalized exercise recommendations.
- Advanced temporal movement analysis.
- Optional cloud synchronization.

### 5.4 Out of Scope

- Medical diagnosis.
- Injury prediction or prevention guarantees.
- Multi-person exercise tracking.
- Wearable hardware integration.
- Automatic exercise identification in the initial MVP.

## 6. Functional Requirements

| ID    | Requirement                         | Priority |
| ----- | ----------------------------------- | -------- |
| FR-01 | Capture live camera frames          | P0       |
| FR-02 | Detect 33 human body landmarks      | P0       |
| FR-03 | Allow manual exercise selection     | P0       |
| FR-04 | Calculate relevant joint angles     | P0       |
| FR-05 | Track exercise movement phases      | P0       |
| FR-06 | Count completed repetitions         | P0       |
| FR-07 | Detect incomplete repetitions       | P0       |
| FR-08 | Evaluate squat form                 | P0       |
| FR-09 | Evaluate push-up form               | P0       |
| FR-10 | Evaluate pull-up form               | P0       |
| FR-11 | Display corrective feedback         | P0       |
| FR-12 | Reject unreliable pose observations | P0       |
| FR-13 | Support pause, resume and reset     | P0       |
| FR-14 | Display session summary             | P1       |
| FR-15 | Generate form quality scores        | P1       |
| FR-16 | Provide voice feedback              | P1       |
| FR-17 | Store workout history locally       | P1       |
| FR-18 | Recognize exercise automatically    | P2       |
| FR-19 | Support additional exercises        | P2       |

P0: Essential; P1: Secondary; P2: Future.

## 7. User Workflow

1. User opens the application.
2. User selects an exercise.
3. Application requests camera permission.
4. Application provides camera positioning instructions.
5. User positions their body within the camera frame.
6. Application verifies landmark visibility and performs calibration.
7. User begins exercising.
8. System continuously extracts and processes pose landmarks.
9. Exercise analyzer evaluates movement phases and form.
10. Repetition counter records completed movement cycles.
11. Feedback engine communicates detected errors.
12. User completes the workout.
13. Application displays session statistics.

## 8. Technical Architecture

The system consists of the following independent modules:

### 8.1 Video Input Module

Captures webcam footage during prototype development and smartphone camera footage during Android deployment.

### 8.2 Pose Estimation Module

Uses MediaPipe Pose Landmarker to generate normalized image landmarks, estimated 3D landmarks and confidence information.

### 8.3 Preprocessing Module

Performs coordinate normalization, temporal smoothing, visibility filtering and missing landmark handling.

### 8.4 Feature Extraction Module

Extracts joint angles, relative distances, body alignment, movement velocity, symmetry and range-of-motion features.

### 8.5 Exercise Analysis Module

Provides independent analyzers for squats, push-ups and pull-ups through a common interface.

### 8.6 Repetition Counting Module

Uses exercise-specific finite state machines, hysteresis thresholds and temporal validation to identify completed repetitions.

### 8.7 Form Evaluation Module

Evaluates exercise-specific biomechanical rules. A trained multi-label classifier may be added to improve error recognition.

### 8.8 Feedback Module

Generates concise corrective instructions, visual indicators and optional audio alerts.

### 8.9 Session Management Module

Stores repetition counts, incomplete repetitions, detected form errors, session duration and optional quality scores.

### 8.10 Exercise Recognition Module

A future module that classifies exercises from temporal sequences of normalized pose features.

## 9. Exercise Requirements

### Squats

- Identify standing and bottom positions.
- Detect complete movement cycles.
- Evaluate squat depth.
- Evaluate observable torso inclination.
- Detect potential heel lifting.
- Detect inward knee displacement when an appropriate camera view is available.

### Push-ups

- Identify top and bottom positions.
- Evaluate elbow range of motion.
- Detect hip sagging and excessive hip elevation.
- Detect incomplete repetitions.
- Evaluate observable movement symmetry.

### Pull-ups

- Identify hanging and elevated positions.
- Evaluate elbow range of motion.
- Detect incomplete repetitions.
- Evaluate excessive swinging.
- Evaluate left-right movement differences.
- Support manual pull-up bar calibration.

## 10. Repetition Counting Logic

The system shall track movement through exercise-specific states:

READY → MOVING → TARGET_REACHED → RETURNING → COMPLETED

A repetition is counted only when the required state transitions occur.

Completed repetitions containing form errors shall be recorded separately from completed repetitions without detected errors.

Incomplete movement cycles shall be tracked separately.

When required landmarks become unreliable, the system shall suspend evaluation rather than fabricate a result.

## 11. Form Evaluation and Scoring

The system shall evaluate observable movement quality using configurable exercise-specific criteria.

The initial implementation may use a weighted score from 0 to 100 based on range of motion, alignment, movement control and other applicable features.

Scoring weights and thresholds must be validated using labelled exercise examples.

Unavailable measurements shall be marked as unassessable. The application shall not interpret a lack of visible errors as proof of safe or perfect exercise technique.

## 12. Non-Functional Requirements

| Requirement               | Proposed Target                              |
| ------------------------- | -------------------------------------------- |
| Processing speed          | At least 20 analyzed FPS on reference device |
| Feedback latency          | Below 200 ms at the 95th percentile          |
| Rep counting accuracy     | At least 95% on controlled test sessions     |
| Form error classification | Macro F1 score of at least 0.85              |
| Network dependency        | Offline core functionality                   |
| Privacy                   | No raw video storage by default              |
| Scalability               | New exercises through modular analyzers      |
| Reliability               | Suspend analysis when tracking is unreliable |
| Usability                 | Clear camera guidance and feedback           |

All performance targets are provisional and subject to experimental validation.

## 13. Dataset Requirements

The research dataset should include:

- Correctly performed exercises.
- Exercise-specific form errors.
- Incomplete repetitions.
- Different exercise speeds.
- Different body proportions.
- Different clothing and lighting conditions.
- Supported camera angles.
- Occluded or partially visible movements.

Each sample should contain an anonymized participant identifier, exercise label, timestamped pose landmarks, movement phase, repetition annotations, form error labels and camera view.

Training, validation and testing datasets shall be separated by participant to prevent data leakage.

Video recording requires informed participant consent.

## 14. Testing and Evaluation

- Unit testing of joint angle calculations.
- State machine transition testing.
- False repetition and incomplete repetition testing.
- Landmark visibility and occlusion testing.
- Trainer-reviewed form error evaluation.
- Comparison of MediaPipe Lite, Full and Heavy variants.
- Cross-participant generalization testing.
- Android latency, frame rate and thermal performance testing.

Evaluation metrics shall include repetition count MAE, repetition event precision and recall, macro F1, per-error classification performance, processing latency and frame rate.

## 15. Acceptance Criteria

The MVP is considered complete when:

- All three initial exercises are supported.
- Users can manually select an exercise.
- The system displays live skeletal landmarks.
- Repetition counting meets the defined controlled-test target.
- The system detects the supported form errors.
- Incomplete repetitions are distinguished from completed repetitions.
- Low-confidence tracking does not generate misleading feedback.
- The application displays a workout summary.
- Core functionality runs offline on the selected Android reference device.

## 16. Risks and Limitations

- Single-camera pose estimation cannot reliably measure every biomechanical feature.
- Incorrect camera placement can reduce accuracy.
- Occluded landmarks may prevent reliable evaluation.
- Different body proportions require adaptable thresholds.
- Pull-up bar detection is not provided by MediaPipe Pose Landmarker.
- Mobile device performance may vary.
- Form labels require qualified human review.
- The application is an exercise assistance tool, not a medical or injury prevention system.

## 17. Future Development

The long-term objective is to develop an extensible exercise intelligence platform supporting automatic exercise recognition, personalized movement assessment and additional exercise categories while maintaining real-time mobile performance and user privacy.
