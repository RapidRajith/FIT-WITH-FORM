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

    def test_front_view_assesses_balanced_and_uneven_descent(self):
        for uneven in (False, True):
            analyzer = Pushup(view="front")
            for index, drop in enumerate((0, 25, 60, 25, 0)):
                landmarks = self.front_landmarks(drop, drop - 25 if uneven and index == 2 else drop)
                result = analyzer.update(Pose(index * 150, landmarks))
            self.assertEqual(result.outcome, Outcome.COMPLETED)
            self.assertIn("uneven_pushup", result.assessed)
            self.assertEqual("uneven_pushup" in result.errors, uneven)

    def test_front_view_does_not_assess_symmetry_with_one_arm_hidden(self):
        analyzer = Pushup(view="front")
        analyzer.update(Pose(0, self.front_landmarks(0, 0)))
        analyzer.update(Pose(150, self.front_landmarks(25, 25)))
        landmarks = self.front_landmarks(55, 55)
        landmarks["right_elbow"] = Point(20, 65, 0.2)
        result = analyzer.update(Pose(300, landmarks))
        self.assertEqual(result.outcome, Outcome.UNASSESSABLE)
        self.assertFalse(result.assessed)

    @staticmethod
    def front_landmarks(left_drop, right_drop):
        landmarks = {}
        for side, x, drop in (("left", -20, left_drop), ("right", 20, right_drop)):
            landmarks[f"{side}_shoulder"] = Point(x, drop)
            landmarks[f"{side}_elbow"] = Point(x, (drop + 100) / 2)
            landmarks[f"{side}_wrist"] = Point(x, 100)
        return landmarks

