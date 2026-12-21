"""Run a local workout with a webcam."""

import argparse
import json
import sys
from math import isfinite
from pathlib import Path
from sqlite3 import Error as DatabaseError

from . import history

from .lunge import Lunge
from .pullup import Pullup
from .pushup import Pushup
from .session import Session
from .split_squat import BulgarianSplitSquat
from .squat import Squat
from .voice import Voice
from .webcam import run_camera


CUES = {
    "insufficient_depth": "Aim for a deeper squat within your range.",
    "torso_lean": "Try keeping your torso more upright.",
    "knees_inward": "Try keeping your knees aligned over your feet.",
    "uneven_pushup": "Try lowering and rising evenly on both arms.",
    "heel_lift": "Try keeping your heels down.",
    "hip_sag": "Raise your hips to straighten your body line.",
    "hip_pike": "Lower your hips to straighten your body line.",
    "lunge_forward_lean": "Try keeping your torso more upright as you lower.",
    "lateral_swing": "Reduce side-to-side motion.",
    "uneven_pull": "Try pulling evenly with both arms.",
    "split_squat_heel_lift": "Keep the heel of your lead foot down.",
    "split_squat_forward_lean": "Try a more upright torso on the descent.",
}

VARIANTS = {"squat": "pause", "pushup": "knee", "pullup": "chest-to-bar"}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("exercise", choices=("squat", "pushup", "pullup", "lunge",
                                             "bulgarian-split-squat"))
    parser.add_argument("--variant", default="standard",
                        choices=("standard", *VARIANTS.values()),
                        help="Pause squat, knee push-up, or chest-to-bar pull-up")
    parser.add_argument("--weight-kg", type=float,
                        help="Log total external load in kilograms (both hands combined)")
    parser.add_argument("--model", required=True, help="Local Pose Landmarker .task file")
    parser.add_argument("--camera", type=int, default=0)
    parser.add_argument("--side", choices=("left", "right"), default="left")
    parser.add_argument("--view", choices=("side", "front"),
                        help="Camera view. Pull-ups default to front, all other exercises default to side.")
    parser.add_argument("--history", type=Path, help="Save the workout summary to this local SQLite file")
    parser.add_argument("--voice", action="store_true", help="Speak corrective cues offline on Windows")
    targets = parser.add_mutually_exclusive_group()
    targets.add_argument("--target-angle", type=float, help="Custom side-view joint angle or pull-up elbow angle")
    targets.add_argument("--target-drop", type=float, help="Custom front-view descent as a fraction of starting height")
    parser.add_argument("--score", action="store_true", help="Show an experimental score for observed form checks")
    options = parser.parse_args(argv)
    if options.variant not in ("standard", VARIANTS.get(options.exercise)):
        parser.error("--variant is unavailable for the selected exercise")
    if options.weight_kg is not None and (
        not isfinite(options.weight_kg) or options.weight_kg < 0
    ):
        parser.error("--weight-kg must be a finite, nonnegative number")
    if options.voice and sys.platform != "win32":
        parser.error("--voice is available on Windows")
    voice = Voice() if options.voice else None

    pullup = options.exercise == "pullup"
    lunge = options.exercise == "lunge"
    split_squat = options.exercise == "bulgarian-split-squat"
    view = options.view or ("front" if pullup else "side")
    if pullup and view != "front":
        parser.error("pull-ups require a front camera view")
    if (lunge or split_squat or options.variant == "knee") and view != "side":
        parser.error("the selected exercise variation requires a side camera view")
    target = options.target_angle
    if target is not None and (not 45 <= target <= 140 or (view == "front" and not pullup)):
        parser.error("--target-angle needs a side-view exercise or pull-up and an angle from 45 to 140")
    if options.target_drop is not None:
        if view != "front" or pullup or not 0.20 <= options.target_drop <= 0.70:
            parser.error("--target-drop needs a front-view squat or push-up and a fraction from 0.20 to 0.70")
        target = options.target_drop
    analyzer = None
    if lunge:
        analyzer = Lunge(options.side, target=target)
    elif split_squat:
        analyzer = BulgarianSplitSquat(options.side, target=target)
    elif not pullup:
        factory = Squat if options.exercise == "squat" else Pushup
        analyzer = factory(options.side, view=view, target=target, variant=options.variant)
    session = Session(analyzer, scoring=options.score)
    joints = {
        "squat": ("hip", "knee", "ankle"),
        "pushup": ("shoulder", "elbow", "wrist"),
        "pullup": ("shoulder", "elbow", "wrist"),
    }.get(options.exercise, ())
    if options.variant == "knee":
        joints += ("hip", "knee")
    sides = ("left", "right") if view == "front" and not pullup else (options.side,)
    landmarks = (
        analyzer.required_landmarks if lunge or split_squat
        else tuple(f"{side}_{joint}" for side in sides for joint in joints)
    )
    if pullup and options.variant == "standard":
        landmarks += ("left_mouth", "right_mouth")

    def calibrate(_x, y):
        if pullup:
            session.analyzer = Pullup(y, options.side, target=target if target is not None else 105,
                                      variant=options.variant)
            session.reset()

    def render(cv2, frame, pose):
        result = session.update(pose)
        if voice and result and result.errors:
            try:
                voice.speak(CUES[min(result.errors)])
            except OSError as error:
                print(f"PoseFit voice: {error}", file=sys.stderr)
        counts = session.counts
        lines = [
            f"{options.exercise}  |  Space pause/resume  R reset  Q finish",
            f"Completed {counts['completed']}  Flagged {counts['flagged']}  "
            f"Incomplete {counts['incomplete']}  Unassessable {counts['unassessable']}",
        ]
        if pullup and session.analyzer is None:
            lines.append("Face the camera with arms visible. Click the bar to calibrate.")
        elif pullup:
            lines[1] = (f"Total {counts['completed'] + counts['flagged']}   Correct {counts['completed']}   "
                        f"Flagged {counts['flagged']}   Incomplete {counts['incomplete']}   "
                        f"Unassessable {counts['unassessable']}")
            lines.extend(session.analyzer.feedback())
            if session.latest and session.latest.errors:
                lines.append("Last: " + ", ".join(session.analyzer.last_reasons.values()))
            y = round(session.analyzer.bar_y)
            cv2.line(frame, (0, y), (frame.shape[1] - 1, y), (0, 220, 255), 2)
        elif lunge:
            lines.append(f"Side view. Keep your {options.side} foot forward and step back with the other foot.")
        elif split_squat:
            lines.append(f"Side view. Keep your {options.side} foot down and elevate your rear foot.")
        elif view == "front":
            if options.exercise == "squat":
                lines.append("Face the camera squarely. Stand upright with both feet visible.")
                if analyzer.drop is not None:
                    lines.append(f"Stance: {analyzer.stance_label}   Hip drop: {analyzer.drop:.0%}")
            else:
                lines.append("Place the camera in front of your head. Start with both arms straight.")
        else:
            lines.append(f"Use a side view with your {options.side} side facing the camera.")
        if options.variant == "pause":
            lines.append("Hold the bottom position for at least one second.")
        elif options.variant == "knee":
            lines.append("Keep your knees supported and visible.")
        if options.weight_kg is not None:
            lines.append(f"Logged external load: {options.weight_kg:g} kg")
        if options.score and session.scored_reps:
            lines.append(f"Observed form score {session.observed_form_score:.1f}/100 ({session.scored_reps} reps)")
        if session.started is None:
            lines.append("Paused")
        elif any(pose.point(name) is None for name in landmarks):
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
    if options.weight_kg is not None:
        summary["external_load_kg"] = options.weight_kg
    if options.variant != "standard":
        summary["variant"] = options.variant
    if split_squat:
        summary["lead_side"] = options.side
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
