import unittest
from math import cos, radians, sin
from pathlib import Path
from unittest.mock import MagicMock, patch

from posefit.core import Point, Pose
from posefit.pushup import Pushup
from posefit.video import analyze, frame_time


class VideoTests(unittest.TestCase):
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
