"""Run a local workout with a webcam."""

import argparse
import json
import sys
from pathlib import Path
from sqlite3 import Error as DatabaseError

from . import history

from .pullup import Pullup
from .pushup import Pushup
from .session import Session
from .squat import Squat
from .voice import Voice
from .webcam import run_camera


CUES = {
    "insufficient_depth": "Aim for a deeper squat within your range.",
    "torso_lean": "Try keeping your torso more upright.",
    "knees_inward": "Try keeping your knees aligned over your feet.",
    "uneven_pushup": "Try lowering and rising evenly on both arms.",
    "heel_lift": "Try keeping your heels down.",
    "hip_sag": "Raise your hips to align shoulders and ankles.",
    "hip_pike": "Lower your hips to align shoulders and ankles.",
    "lateral_swing": "Reduce side-to-side motion.",
    "uneven_pull": "Try pulling evenly with both arms.",
}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("exercise", choices=("squat", "pushup", "pullup"))
    parser.add_argument("--model", required=True, help="Local Pose Landmarker .task file")
    parser.add_argument("--camera", type=int, default=0)
    parser.add_argument("--side", choices=("left", "right"), default="left")
    parser.add_argument("--view", choices=("side", "front"),
                        help="Camera view. Squats and push-ups default to side, pull-ups to front.")
    parser.add_argument("--history", type=Path, help="Save the workout summary to this local SQLite file")
    parser.add_argument("--voice", action="store_true", help="Speak corrective cues offline on Windows")
    options = parser.parse_args(argv)
    if options.voice and sys.platform != "win32":
        parser.error("--voice is available on Windows")
    voice = Voice() if options.voice else None

    pullup = options.exercise == "pullup"
    factory = {"squat": Squat, "pushup": Pushup}.get(options.exercise)
    view = options.view or ("front" if pullup else "side")
    if pullup and view != "front":
        parser.error("pull-ups require a front camera view")
    session = Session(None if pullup else factory(options.side, view=view))
    joints = {
        "squat": ("hip", "knee", "ankle"),
        "pushup": ("shoulder", "elbow", "wrist"),
        "pullup": ("shoulder", "elbow", "wrist"),
    }[options.exercise]
    sides = ("left", "right") if view == "front" and not pullup else (options.side,)
    landmarks = [f"{side}_{joint}" for side in sides for joint in joints]
    if pullup:
        landmarks.extend(("left_mouth", "right_mouth"))

    def calibrate(_x, y):
        if pullup:
            session.analyzer = Pullup(y, options.side)
            session.reset()

    def render(cv2, frame, pose):
        result = session.update(pose)
        if voice and result and result.errors:
            try:
                voice.speak(CUES[min(result.errors)])
            except OSError as error:
                print(f"PoseFit voice: {error}", file=sys.stderr)
        summary = session.summary()
        lines = [
            f"{options.exercise}  |  Space pause/resume  R reset  Q finish",
            f"Completed {summary['completed_without_detected_errors']}  "
            f"Flagged {summary['completed_with_detected_errors']}  "
            f"Incomplete {summary['incomplete']}  Unassessable {summary['unassessable']}",
        ]
        if pullup and session.analyzer is None:
            lines.append("Face the camera with arms visible. Click the bar to calibrate.")
        elif pullup:
            y = round(session.analyzer.bar_y)
            cv2.line(frame, (0, y), (frame.shape[1] - 1, y), (0, 220, 255), 2)
        elif view == "front":
            if options.exercise == "squat":
                lines.append("Face the camera squarely. Stand upright with both feet visible.")
            else:
                lines.append("Place the camera in front of your head. Start with both arms straight.")
        else:
            lines.append(f"Use a side view with your {options.side} side facing the camera.")
        points = pose.points(*landmarks)
        if session.started is None:
            lines.append("Paused")
        elif points is None:
            lines.append("Move into view so the required landmarks are visible.")
        elif session.latest:
            lines.extend(CUES[error] for error in sorted(session.latest.errors))
        for row, line in enumerate(lines, 1):
            cv2.putText(frame, line, (10, row * 23), cv2.FONT_HERSHEY_SIMPLEX,
                        0.5, (255, 255, 255), 2, cv2.LINE_AA)

    def key_pressed(key):
        if key == ord(" "):
            session.toggle_pause()
        if key in (ord("r"), ord("R")):
            session.reset()
        return key in (27, ord("q"), ord("Q"))

    try:
        run_camera(options.model, options.camera, render, key_pressed, calibrate)
    except (ImportError, ValueError, RuntimeError) as error:
        print(f"PoseFit: {error}", file=sys.stderr)
        return 1
    finally:
        if voice:
            voice.close()
    summary = session.summary()
    print(json.dumps(summary, indent=2))
    if options.history and session.counts:
        try:
            history.save(options.history, options.exercise, view, summary)
        except (OSError, DatabaseError) as error:
            print(f"PoseFit history: {error}", file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
