import unittest
from math import sin, cos, radians

from posefit.core import Outcome, Point, Pose
from posefit.pullup import Pullup


class PullupTests(unittest.TestCase):
    def frame(self, ms, left, right):
        points = {"left_mouth": Point(0, -1), "right_mouth": Point(1, -1)}
        for side, value in (("left", left), ("right", right)):
            points[side + "_shoulder"] = Point(0, 1)
            points[side + "_elbow"] = Point(0, 0)
            points[side + "_wrist"] = Point(sin(radians(value)), cos(radians(value)))
        return Pose(ms, points)

    def test_noise_is_filtered_but_sustained_gap_is_flagged(self):
        for duration, flagged in [(1, False), (3, False), (7, True)]:
            analyzer = Pullup(0)
            outcomes = []
            for i, bend in enumerate([180]*4 + [130]*4 + [90]*10 + [130]*4 + [180]*4):
                other = bend + 40 if 9 <= i < 9 + duration else bend
                result = analyzer.update(self.frame(i * 33, bend, other))
                if result:
                    outcomes.append(result)
            self.assertEqual(len(outcomes), 1)
            self.assertEqual(outcomes[0].outcome, Outcome.COMPLETED)
            self.assertEqual("uneven_pull" in outcomes[0].errors, flagged)
            self.assertEqual("uneven_pull" in analyzer.last_reasons, flagged)

    def test_hang_calibration_and_reset(self):
        analyzer = Pullup(0)
        for i, bend in enumerate([156, 125, 85, 120, 152]):
            result = analyzer.update(self.frame(i * 150, bend, bend - 6))
        self.assertEqual(result.outcome, Outcome.COMPLETED)
        self.assertEqual(analyzer.return_angle, 150)
        self.assertEqual(analyzer.bias, 6)
        analyzer.reset()
        self.assertEqual(analyzer.return_angle, 160)
        self.assertFalse(analyzer.angles)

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
