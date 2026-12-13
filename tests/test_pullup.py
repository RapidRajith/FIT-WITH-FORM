import unittest

from posefit.core import Outcome, Point, Pose
from posefit.pullup import Pullup


class PullupTests(unittest.TestCase):
    def replay(self, top_y):
        analyzer = Pullup(bar_y=0)
        for index, shoulder in enumerate(((0, 2), (1, 2), (1, 1.1), (1, 2), (0, 2))):
            result = analyzer.update(Pose(index * 150, {
                "left_shoulder": Point(*shoulder),
                "left_elbow": Point(0, 1),
                "left_wrist": Point(0, 0),
                "left_mouth": Point(0, top_y),
                "right_mouth": Point(1, top_y),
            }))
        return result

    def test_bar_height_changes_rep_outcome(self):
        self.assertEqual(self.replay(-0.5).outcome, Outcome.COMPLETED)
        self.assertEqual(self.replay(0.5).outcome, Outcome.INCOMPLETE)
