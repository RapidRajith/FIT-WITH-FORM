import unittest

from posefit.core import Outcome, Point, Pose
from posefit.pushup import Pushup


class PushupTests(unittest.TestCase):
    def test_sag_in_both_camera_directions(self):
        for direction in (-1, 1):
            analyzer = Pushup()
            result = None
            for index, shoulder_x in enumerate((0, -1, -1, -1, 0)):
                shoulder_y = 0.9 if index == 2 else 0
                result = analyzer.update(Pose(index * 150, {
                    "left_shoulder": Point(direction * shoulder_x, shoulder_y),
                    "left_elbow": Point(0, 1),
                    "left_wrist": Point(0, 2),
                    "left_hip": Point(direction * 2, 1),
                    "left_ankle": Point(direction * 4, 0),
                }))
            self.assertEqual(result.outcome, Outcome.COMPLETED)
            self.assertIn("hip_sag", result.errors)
