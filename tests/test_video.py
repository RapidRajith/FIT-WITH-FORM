import unittest
from math import cos, radians, sin
from pathlib import Path
from unittest.mock import MagicMock, patch

from posefit.core import Point, Pose
from posefit.pullup import Pullup
from posefit.pushup import Pushup
from posefit.squat import Squat
from posefit.video import analyze, frame_time, set_index


class VideoTests(unittest.TestCase):
    def test_squat_recalibrates_between_sets_and_skips_rest(self):
        windows = [(0, 0.5), (1, 1.5)]
        self.assertIsNone(set_index(500, windows))
        self.assertEqual(set_index(1000, windows), 1)
        cv2 = MagicMock()
        capture = cv2.VideoCapture.return_value
        capture.get.side_effect = [10, 15]
        poses = []
        for i in range(15):
            span = 20 if i < 10 else 10
            hip = (0, 25, 50, 25, 0)[i % 5]
            poses.append(Pose(i * 100, {
                f"{side}_{joint}": Point(x, y)
                for side, x in (("left", -span), ("right", span))
                for joint, y in (("hip", hip), ("knee", 50), ("ankle", 100))
            }))
        with patch.dict("sys.modules", cv2=cv2), patch("posefit.video.create_detector"), \
                patch("posefit.video.frames", return_value=[(p.timestamp_ms, None) for p in poses]), \
                patch("posefit.video.detect_pose", side_effect=poses):
            report = analyze(Path(__file__), "model", Squat(view="front"), windows=windows)
        self.assertEqual(report["exercise"], "squat")
        self.assertEqual(report["reps"], 2)
        self.assertEqual([a["set"] for a in report["attempts"]], [1, 2])

    def test_pullup_bar_in_video_coordinates(self):
        cv2 = MagicMock()
        capture = cv2.VideoCapture.return_value
        capture.get.side_effect = [30, 1, 0]
        frame = MagicMock()
        frame.shape = (360, 640, 3)
        capture.read.side_effect = [(True, frame), (False, None)]
        with patch.dict("sys.modules", cv2=cv2), patch("posefit.video.create_detector"), \
                patch("posefit.video.detect_pose", return_value=Pose(0, {})):
            report = analyze(Path(__file__), "model", Pullup(63))
        self.assertEqual(report["exercise"], "pullup")
        self.assertEqual(report["view"], "front")
        self.assertEqual(report["bar_y"], 63)
        self.assertEqual(report["reps"], 0)

    def test_timestamp_fallback(self):
        self.assertEqual(frame_time(0, -1, 30), 0)
        self.assertEqual(frame_time(82.3, 33, 30), 82)
        for bad in (0, 82, float("nan")):
            self.assertEqual(frame_time(bad, 82, 30), 115)

    def test_recorded_rep_uses_media_time_and_reports_form(self):
        cv2 = MagicMock()
        capture = cv2.VideoCapture.return_value
        capture.get.side_effect = [30, 4, 0, 100, 300, 500]
        frame = MagicMock()
        frame.shape = (540, 960, 3)
        capture.read.side_effect = [(True, frame)] * 4 + [(False, None)]
        poses = [
            Pose(t, {"left_shoulder": Point(1, 0), "left_elbow": Point(0, 0),
                     "left_wrist": Point(cos(radians(a)), sin(radians(a))),
                     "left_hip": Point(3, 1), "left_ankle": Point(5, 0)})
            for t, a in [(0, 150), (100, 90), (300, 120), (500, 150)]
        ]
        with patch.dict("sys.modules", cv2=cv2), patch("posefit.video.create_detector"), \
                patch("posefit.video.detect_pose", side_effect=poses):
            report = analyze(Path(__file__), "model", Pushup(start_angle=140))
        self.assertEqual(report["reps"], 1)
        self.assertEqual(report["active_seconds"], 0.5)
        self.assertEqual(report["attempts"][0]["errors"], ["hip_sag"])
        self.assertEqual(report["attempts"][0]["end_ms"], 500)
        capture.release.assert_called_once()
        standard = Pushup()
        self.assertFalse(any(standard.update(pose) for pose in poses))

    def test_invalid_angles(self):
        for value in (115, 181):
            with self.assertRaises(ValueError):
                Pushup(start_angle=value)
