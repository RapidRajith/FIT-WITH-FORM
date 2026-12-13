import io
import json
import unittest
from contextlib import redirect_stdout
from unittest.mock import Mock, patch

from posefit.__main__ import CUES, main
from posefit.core import Point, Pose


class WorkoutReplayTests(unittest.TestCase):
    def test_all_exercises_report_observed_reps_through_the_cli(self):
        cases = [
            ("squat", squat_frames(), "knees_inward"),
            ("pushup", pushup_frames(), "uneven_pushup"),
            ("pullup", pullup_frames(), "lateral_swing"),
        ]
        for exercise, frames, expected_error in cases:
            with self.subTest(exercise=exercise):
                camera = Mock()
                output = io.StringIO()

                def replay(_model, _index, render, key_pressed, calibrate):
                    if exercise == "pullup":
                        calibrate(0, 20)
                    for index, landmarks in enumerate(frames):
                        render(camera, Mock(shape=(480, 640, 3)), Pose(index * 150, landmarks))
                    self.assertTrue(key_pressed(ord("q")))

                with patch("posefit.__main__.run_camera", side_effect=replay), redirect_stdout(output):
                    self.assertEqual(main([exercise, "--view", "front", "--model", "lite.task"]), 0)
                summary = json.loads(output.getvalue())
                self.assertEqual(summary["completed_with_detected_errors"], 1)
                self.assertEqual(summary["detected_errors"], {expected_error: 1})
                overlay_text = [call.args[1] for call in camera.putText.call_args_list]
                self.assertIn(CUES[expected_error], overlay_text)


def squat_frames():
    for index, hip_y in enumerate((0, 25, 48, 25, 0)):
        yield {
            f"{side}_{joint}": point
            for side, sign in (("left", -1), ("right", 1))
            for joint, point in (
                ("hip", Point(sign * 10, hip_y)),
                ("knee", Point(sign * (5 if index == 2 else 10), 50)),
                ("ankle", Point(sign * 10, 100)),
            )
        }


def pushup_frames():
    for index, drop in enumerate((0, 25, 60, 25, 0)):
        right_drop = drop - 25 if index == 2 else drop
        yield {
            f"{side}_{joint}": point
            for side, x, height in (("left", -20, drop), ("right", 20, right_drop))
            for joint, point in (
                ("shoulder", Point(x, height)),
                ("elbow", Point(x, (height + 100) / 2)),
                ("wrist", Point(x, 100)),
            )
        }


def pullup_frames():
    for x, y in ((0, 2), (1, 2), (1, 1.1), (1, 2), (0, 2)):
        yield {
            "left_shoulder": Point(100 + x, y + 20),
            "left_elbow": Point(100, 21),
            "left_wrist": Point(100, 20),
            "left_mouth": Point(100, 19.5),
            "right_mouth": Point(101, 19.5),
        }

