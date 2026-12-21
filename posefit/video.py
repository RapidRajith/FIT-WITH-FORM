"""Analyze recorded push-ups using the webcam model and the video's clock."""

import argparse
import json
from math import isfinite
from pathlib import Path
from time import monotonic

from .pushup import Pushup
from .session import Session
from .webcam import create_detector, detect_pose, draw_skeleton


def frame_time(raw_ms, previous, fps):
    if isfinite(raw_ms) and round(raw_ms) > previous:
        return round(raw_ms)
    return 0 if previous < 0 else previous + max(1, round(1000 / fps))


def frames(cv2, capture, fps):
    previous = -1
    while True:
        ok, frame = capture.read()
        if not ok:
            break
        previous = frame_time(capture.get(cv2.CAP_PROP_POS_MSEC), previous, fps)
        height, width = frame.shape[:2]
        scale = min(960 / width, 640 / height, 1)
        if scale < 1:
            frame = cv2.resize(frame, (round(width * scale), round(height * scale)))
        yield previous, frame
    if previous < 0:
        raise ValueError("No decodable frames. Check the file and video codec.")


def overlay(cv2, frame, pose, session):
    draw_skeleton(cv2, frame, pose)
    width = max(frame.shape[1], 660)
    canvas = cv2.copyMakeBorder(frame, 90, 0, 0, width - frame.shape[1],
                                cv2.BORDER_CONSTANT, value=(28, 24, 20))
    counts = session.counts
    total = counts["completed"] + counts["flagged"]
    score = session.observed_form_score
    latest = session.latest
    status = "Waiting for first rep"
    if latest:
        status = latest.outcome.name.replace("_", " ").title()
        if latest.errors:
            status += " / " + ", ".join(sorted(latest.errors)).replace("_", " ")
        elif not latest.assessed:
            status += " / form unavailable"
    lines = (
        f"PUSH-UPS    {pose.timestamp_ms / 1000:05.2f}s     Reps {total}     Flagged {counts['flagged']}",
        f"Incomplete {counts['incomplete']}    Unassessable {counts['unassessable']}    "
        f"Form score {score if score is not None else '--'}/100",
        f"Last attempt: {status}",
    )
    for i, line in enumerate(lines):
        cv2.putText(canvas, line, (12, 23 + 27*i), cv2.FONT_HERSHEY_SIMPLEX,
                    0.56, (135, 230, 165) if i == 0 else (235, 235, 235), 1, cv2.LINE_AA)
    return canvas


def analyze(source, model, analyzer, output=None):
    import cv2

    if not source.is_file():
        raise ValueError(f"Video not found: {source}")
    if output and (output.suffix.lower() != ".mp4" or output.resolve() == source.resolve()):
        raise ValueError("Choose a separate .mp4 output path")
    capture = cv2.VideoCapture(str(source))
    writer = None
    timestamp = 0
    session = Session(analyzer, clock=lambda: timestamp / 1000, scoring=True)
    attempts = []
    count = 0
    try:
        if not capture.isOpened():
            raise ValueError(f"Cannot decode {source}")
        capture.set(cv2.CAP_PROP_ORIENTATION_AUTO, 1)
        fps = capture.get(cv2.CAP_PROP_FPS)
        if not isfinite(fps) or fps <= 0:
            fps = 30
        expected = capture.get(cv2.CAP_PROP_FRAME_COUNT)
        with create_detector(model) as detector:
            for timestamp, frame in frames(cv2, capture, fps):
                count += 1
                pose = detect_pose(cv2, detector, frame, timestamp)
                result = session.update(pose)
                if result:
                    attempts.append(dict(end_ms=timestamp, outcome=result.outcome.name.lower(),
                                         errors=sorted(result.errors), assessed=sorted(result.assessed)))
                if output:
                    annotated = overlay(cv2, frame, pose, session)
                    if writer is None:
                        output.parent.mkdir(parents=True, exist_ok=True)
                        writer = cv2.VideoWriter(str(output), cv2.VideoWriter_fourcc(*"mp4v"),
                                                 fps, annotated.shape[1::-1])
                        if not writer.isOpened():
                            raise RuntimeError(f"Cannot write {output}")
                    writer.write(annotated)
        if expected > count + 1:
            raise RuntimeError(f"Video ended early after {count} of {expected:g} frames")
    finally:
        capture.release()
        if writer is not None:
            writer.release()
    return dict(video=source.name, frames=count, view=analyzer.view, side=analyzer.side,
                start_angle=analyzer.start_angle if analyzer.view == 'side' else None,
                reps=session.counts["completed"] + session.counts["flagged"],
                **session.summary(), attempts=attempts)


def replay(path, x=35, y=35):
    """Start paused. Replay only the rendered frames so counts never accumulate."""
    import cv2

    window = f"PoseFit | {path.stem} | Space play/pause   R restart   Q close"
    capture = cv2.VideoCapture(str(path))
    try:
        ok, frame = capture.read()
        if not ok:
            raise ValueError(f"Cannot play {path}")
        period = 1 / capture.get(cv2.CAP_PROP_FPS)
        cv2.namedWindow(window, cv2.WINDOW_NORMAL)
        cv2.resizeWindow(window, 720, round(720 * frame.shape[0] / frame.shape[1]))
        cv2.moveWindow(window, x, y)
        paused = True
        deadline = monotonic()
        while True:
            cv2.imshow(window, frame)
            key = cv2.waitKey(40 if paused else max(1, round((deadline - monotonic()) * 1000))) & 255
            if key in (27, ord("q"), ord("Q")) or cv2.getWindowProperty(window, cv2.WND_PROP_VISIBLE) < 1:
                break
            if key == ord(" "):
                paused = not paused
                deadline = monotonic()
            if key in (ord("r"), ord("R")):
                capture.set(cv2.CAP_PROP_POS_FRAMES, 0)
                paused = False
                deadline = monotonic()
            if not paused:
                ok, next_frame = capture.read()
                if ok:
                    frame = next_frame
                    deadline += period
                else:
                    paused = True
                    capture.set(cv2.CAP_PROP_POS_FRAMES, 0)
    finally:
        capture.release()
        cv2.destroyAllWindows()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("video", type=Path)
    parser.add_argument("--model", required=True, type=Path)
    parser.add_argument("--side", choices=("left", "right"), default="left")
    parser.add_argument("--view", choices=("side", "front"), default="side")
    parser.add_argument("--start-angle", type=int, help="Side-view return angle in degrees (default 160)")
    parser.add_argument("--output", type=Path, help="Save a silent annotated MP4")
    parser.add_argument("--play", action="store_true", help="Open the saved simulation for replay")
    args = parser.parse_args(argv)
    if args.play and not args.output:
        parser.error("--play requires --output")
    if args.start_angle is not None and args.view != "side":
        parser.error("--start-angle requires a side view")
    try:
        analyzer = Pushup(args.side, view=args.view,
                          start_angle=160 if args.start_angle is None else args.start_angle)
        report = analyze(args.video, args.model, analyzer, args.output)
        print(json.dumps(report, indent=2), flush=True)
        if args.play:
            replay(args.output)
    except (ValueError, RuntimeError, OSError, ImportError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
