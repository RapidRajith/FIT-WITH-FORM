import unittest

from posefit.core import Outcome, Point, Pose
from posefit.squat import Squat


class SquatTests(unittest.TestCase):
    def test_cycle_flags_shallow_bottom_and_omits_unseen_heel(self):
        analyzer = Squat()
        hips = [(1, 0), (0, 0), (0, 0.9), (0, 0), (1, 0)]
        # Start hip is placed above the knee on the ankle-knee axis.
        hips[0] = hips[-1] = (1, -1)
        result = None
        for timestamp, hip in enumerate(hips):
            result = analyzer.update(Pose(timestamp * 150, {
                "left_hip": Point(*hip),
                "left_knee": Point(1, 1),
                "left_ankle": Point(1, 2),
            }))
        self.assertEqual(result.outcome, Outcome.COMPLETED)
        self.assertIn("insufficient_depth", result.errors)
        self.assertNotIn("heel_lift", result.assessed)

    def test_front_view_compares_knees_to_standing_stance(self):
        for narrow, expected in ((False, False), (True, True)):
            for mirror in (-1, 1):
                analyzer = Squat(view="front")
                for index, hip_y in enumerate((0, 25, 48, 25, 0)):
                    knee_x = 5 if narrow and index == 2 else 10
                    landmarks = {}
                    for side, sign in (("left", -mirror), ("right", mirror)):
                        landmarks[f"{side}_hip"] = Point(sign * 10, hip_y)
                        landmarks[f"{side}_knee"] = Point(sign * knee_x, 50)
                        landmarks[f"{side}_ankle"] = Point(sign * 10, 100)
                    result = analyzer.update(Pose(index * 150, landmarks))
                self.assertEqual(result.outcome, Outcome.COMPLETED)
                self.assertIn("knees_inward", result.assessed)
                self.assertEqual("knees_inward" in result.errors, expected)

    def test_front_view_occlusion_suspends_active_rep(self):
        analyzer = Squat(view="front")
        for index, hip_y in enumerate((0, 25)):
            landmarks = {}
            for side, x in (("left", -10), ("right", 10)):
                landmarks[f"{side}_hip"] = Point(x, hip_y)
                landmarks[f"{side}_knee"] = Point(x, 50)
                landmarks[f"{side}_ankle"] = Point(x, 100)
            analyzer.update(Pose(index * 150, landmarks))
        del landmarks["right_knee"]
        result = analyzer.update(Pose(300, landmarks))
        self.assertEqual(result.outcome, Outcome.UNASSESSABLE)
        self.assertFalse(result.assessed)
