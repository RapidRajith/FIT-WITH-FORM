import io
import json
import unittest
from contextlib import redirect_stdout
from unittest.mock import Mock, patch

from posefit.__main__ import main
from posefit.core import Outcome, Point, Pose
from posefit.lunge import Lunge


def poses(*, depth=60, direction=1, occluded=False, lean=False):
    for index, (x, hip_y, rear_x) in enumerate((
        (0, 0, 0), (-15, 15, -40), (-depth, 50, -55), (-15, 15, -40), (0, 0, 0),
    )):
        yield Pose(index * 150, {
            "left_hip": Point(direction * x, hip_y),
            "left_knee": Point(0, 50),
            "left_ankle": Point(0, 100),
            "left_heel": Point(-5 * direction, 102),
            "left_foot_index": Point(12 * direction, 103),
            "left_shoulder": Point(direction * (x + (45 if lean and index == 2 else 10)), hip_y - 40),
            "right_ankle": Point(direction * rear_x, 100, 0.1 if occluded and index == 2 else 1),
        })


class LungeTests(unittest.TestCase):
    def test_complete_incomplete_and_occluded_cycles(self):
        scenarios = (
            ({}, Outcome.COMPLETED),
            ({"direction": -1}, Outcome.COMPLETED),
            ({"depth": 0}, Outcome.UNASSESSABLE),

            ({"occluded": True}, Outcome.UNASSESSABLE),
        )
        for kwargs, outcome in scenarios:
            with self.subTest(**kwargs):
                analyzer = Lunge()
                events = [rep for pose in poses(**kwargs) if (rep := analyzer.update(pose))]
                self.assertEqual([rep.outcome for rep in events], [outcome])

    def test_flags_forward_torso_lean_at_target(self):
        analyzer = Lunge()
        events = [rep for pose in poses(lean=True) if (rep := analyzer.update(pose))]
        self.assertEqual(events[0].outcome, Outcome.COMPLETED)
        self.assertEqual(events[0].errors, {"lunge_forward_lean"})

    def test_shallow_cycle(self):
        analyzer = Lunge(target=80)
        events = [rep for pose in poses() if (rep := analyzer.update(pose))]
        self.assertEqual([rep.outcome for rep in events], [Outcome.INCOMPLETE])

    def test_cli_reports_completed_lunge(self):
        def replay(_model, _index, render, _key_pressed, _calibrate):
            for pose in poses():
                render(Mock(), None, pose)

        output = io.StringIO()
        with patch("posefit.__main__.run_camera", side_effect=replay), redirect_stdout(output):
            self.assertEqual(main(["lunge", "--model", "lite.task", "--score"]), 0)
        summary = json.loads(output.getvalue())
        self.assertEqual(summary["completed_without_detected_errors"], 1)
        self.assertEqual(summary["scored_reps"], 1)
