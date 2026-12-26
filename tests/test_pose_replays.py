"""Shared Android/Python regression cases. All poses are synthetic."""
import json
from pathlib import Path
import unittest

from posefit.core import Point, Pose
from posefit.pullup import Pullup
from posefit.pushup import Pushup
from posefit.squat import Squat
from posefit.lunge import Lunge
from posefit.split_squat import BulgarianSplitSquat


class ReplayTests(unittest.TestCase):
    def test_shared_events(self):
        path = Path(__file__).parent / "fixtures" / "pose_replays.json"
        cases = json.loads(path.read_text(encoding="utf-8"))
        self.assertTrue(cases)
        for case in cases:
            with self.subTest(case=case["name"]):
                variant = case.get("variant", "standard")
                if case["exercise"] == "pullup":
                    analyzer = Pullup(case["bar_y"], case["side"], variant=variant)
                elif case["exercise"] in ("lunge", "split"):
                    analyzer = (Lunge if case["exercise"] == "lunge" else BulgarianSplitSquat)(case["side"])
                else:
                    factory = {"squat": Squat, "pushup": Pushup}[case["exercise"]]
                    analyzer = factory(case["side"], view=case["view"], variant=variant)
                for _ in range(2):
                    actual = []
                    for frame in case["frames"]:
                        pose = Pose(frame["ms"], {k: Point(*v) for k, v in frame["points"].items()})
                        rep = analyzer.update(pose)
                        if rep:
                            actual.append(dict(ms=pose.timestamp_ms, outcome=rep.outcome.name,
                                               assessed=sorted(rep.assessed), errors=sorted(rep.errors)))
                    self.assertEqual(actual, case["events"])
                    analyzer.reset()
