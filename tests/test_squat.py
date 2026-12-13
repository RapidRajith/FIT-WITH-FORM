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
