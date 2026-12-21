import unittest

from posefit.core import Outcome, Point, Pose
from posefit.squat import Squat


class SquatTests(unittest.TestCase):
    @staticmethod
    def front(ms, hip_y, span=40, knee_y=50):
        return Pose(ms, {
            f"{side}_{joint}": Point(x, y)
            for side, x in (("left", -span / 2), ("right", span / 2))
            for joint, y in (("hip", hip_y), ("knee", knee_y), ("ankle", 100))
        })

    def test_stance_changes_between_reps_and_foot_spacing_during_descent(self):
        analyzer = Squat(view="front")
        for i, (span, label) in enumerate(((20, "narrow"), (40, "standard"), (70, "wide"))):
            for j, hip_y in enumerate((0, 25, 48, 25, 0)):
                width = span * 0.65 if j == 2 else span
                result = analyzer.update(self.front(i * 750 + j * 150, hip_y, width))
            self.assertEqual(result.outcome, Outcome.COMPLETED)
            self.assertEqual(analyzer.rep_stance, label)

    def test_single_frame_dip_filtered_and_shallow_rep_incomplete(self):
        analyzer = Squat(view="front")
        for i, height in enumerate((0, 0, 55, 0, 0)):
            self.assertIsNone(analyzer.update(self.front(i * 40, height)))
        self.assertIsNone(analyzer.cycle.departed_ms)
        for i, height in enumerate((25, 35, 25, 0)):
            result = analyzer.update(self.front(400 + i * 150, height))
        self.assertEqual(result.outcome, Outcome.INCOMPLETE)

    def test_perspective_allowance_requires_large_drop_and_respects_custom_target(self):
        for target, expected in ((0.30, Outcome.COMPLETED), (0.60, Outcome.INCOMPLETE)):
            analyzer = Squat(view="front", target=target)
            for i, y in enumerate((0, 25, 52, 25, 0)):
                result = analyzer.update(self.front(i * 150, y, knee_y=67 if i == 2 else 50))
            self.assertEqual(result.outcome, expected)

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
