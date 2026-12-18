import io
import json
from pathlib import Path
import tempfile
import unittest
from contextlib import redirect_stdout
from unittest.mock import Mock, patch

from posefit.__main__ import main
from posefit.analytics import summarize
from posefit.core import Outcome, Point, Pose
from posefit.history import read
from posefit.pullup import Pullup
from posefit.pushup import Pushup
from posefit.split_squat import BulgarianSplitSquat
from posefit.squat import Squat


def legs(hip, side="left", mirror=1):
    other = "right" if side == "left" else "left"
    return {
        f"{side}_hip": Point(mirror * hip[0], hip[1]),
        f"{side}_knee": Point(0, 50),
        f"{side}_ankle": Point(0, 100),
        f"{side}_heel": Point(-5 * mirror, 100),
        f"{side}_foot_index": Point(12 * mirror, 100),
        f"{other}_ankle": Point(-55 * mirror, 70),
    }


def split_frames(side="left", mirror=1, hidden=False):
    for i, hip in enumerate(((0, 0), (-22, 20), (-40, 50), (-22, 20), (0, 0))):
        points = legs(hip, side, mirror)
        if hidden and i == 2:
            other = "right" if side == "left" else "left"
            del points[f"{other}_ankle"]
        yield Pose(i * 200, points)


class VariationTests(unittest.TestCase):
    def test_pause_squat_requires_a_continuous_bottom_hold(self):
        for holds, outcome in ((6, Outcome.COMPLETED), (3, Outcome.INCOMPLETE)):
            squat = Squat(variant="pause")
            positions = [(0, 0), (-22, 20)] + [(-40, 50)] * holds + [(-22, 20), (0, 0)]
            for index, hip in enumerate(positions):
                rep = squat.update(Pose(index * 200, legs(hip)))
            self.assertEqual(rep.outcome, outcome)

    def test_knee_pushup_assesses_hip_alignment_without_an_ankle(self):
        pushup = Pushup(variant="knee")
        for index, (x, y) in enumerate(((0, 0), (-1, 0), (-1, 0.9), (-1, 0), (0, 0))):
            rep = pushup.update(Pose(index * 150, {
                "left_shoulder": Point(x, y), "left_elbow": Point(0, 1),
                "left_wrist": Point(0, 2), "left_hip": Point(2, 1.5),
                "left_knee": Point(4, 0),
            }))
        self.assertEqual(rep.outcome, Outcome.COMPLETED)
        self.assertIn("hip_sag", rep.errors)

    def test_chest_to_bar_requires_a_higher_top_than_standard(self):
        for bar_y, outcome in ((1.2, Outcome.COMPLETED), (0.5, Outcome.INCOMPLETE)):
            pullup = Pullup(bar_y, variant="chest-to-bar")
            for index, (x, y) in enumerate(((0, 2), (1, 2), (1, 1.1), (1, 2), (0, 2))):
                rep = pullup.update(Pose(index * 150, {
                    "left_shoulder": Point(x, y), "left_elbow": Point(0, 1),
                    "left_wrist": Point(0, 0),
                }))
            self.assertEqual(rep.outcome, outcome)

    def test_split_squat_accepts_both_lead_legs_and_rejects_occlusion(self):
        for side, mirror, hidden in (("left", 1, False), ("right", -1, False), ("left", 1, True)):
            split_squat = BulgarianSplitSquat(side)
            outcomes = [
                rep.outcome for pose in split_frames(side, mirror, hidden)
                if (rep := split_squat.update(pose)) is not None
            ]
            self.assertEqual(outcomes, [Outcome.UNASSESSABLE if hidden else Outcome.COMPLETED])

    def test_split_squat_with_flat_rear_foot_does_not_count(self):
        split_squat = BulgarianSplitSquat()
        for pose in split_frames():
            points = {**pose.landmarks, "right_ankle": Point(-55, 100)}
            self.assertIsNone(split_squat.update(Pose(pose.timestamp_ms, points)))

    def test_weighted_split_squat_summary_and_history(self):
        def replay(_model, _index, render, _key_pressed, _calibrate):
            for pose in split_frames():
                render(Mock(), None, pose)

        output = io.StringIO()
        with tempfile.TemporaryDirectory() as directory:
            database = Path(directory) / "workouts.sqlite"
            with patch("posefit.__main__.run_camera", side_effect=replay), redirect_stdout(output):
                self.assertEqual(main([
                    "bulgarian-split-squat", "--model", "lite.task",
                    "--weight-kg", "16", "--history", str(database),
                ]), 0)
            summary = json.loads(output.getvalue())
            self.assertEqual(summary["completed_without_detected_errors"], 1)
            self.assertEqual(summary["external_load_kg"], 16)
            self.assertEqual(summary["lead_side"], "left")
            self.assertEqual(read(database)[0]["summary"], summary)

    def test_analytics_keeps_variations_separate_from_older_sessions(self):
        workouts = [
            {"exercise": "squat", "view": "side", "summary": summary}
            for summary in ({}, {"variant": "pause"})
        ]
        self.assertEqual({row.get("variant", "standard") for row in summarize(workouts)},
                         {"standard", "pause"})
