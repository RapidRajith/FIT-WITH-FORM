import unittest
from unittest.mock import Mock

from posefit.core import Outcome, Rep
from posefit.session import Session
from posefit.pushup import Pushup
from test_workout_replay import pushup_frames
from posefit.core import Pose


class ScoringTests(unittest.TestCase):
    def test_only_observed_checks_on_completed_reps_are_scored(self):
        analyzer = Mock()
        analyzer.update.side_effect = (
            Rep(Outcome.COMPLETED),
            Rep(Outcome.INCOMPLETE, frozenset({"sag"}), frozenset({"sag"})),
            Rep(Outcome.COMPLETED, frozenset({"sag"}), frozenset({"sag", "pike"})),
        )
        session = Session(analyzer, scoring=True)
        self.assertIsNone(session.summary()["observed_form_score"])
        for _ in range(3):
            session.update(None)
        self.assertEqual(session.summary()["scored_reps"], 1)
        self.assertEqual(session.summary()["observed_form_score"], 50)
        session.reset()
        self.assertIsNone(session.summary()["observed_form_score"])

    def test_personal_target_changes_completion(self):
        for target, expected in ((0.45, Outcome.COMPLETED), (0.65, Outcome.INCOMPLETE)):
            analyzer = Pushup(view="front", target=target)
            for index, points in enumerate(pushup_frames()):
                result = analyzer.update(Pose(index * 150, points))
            self.assertEqual(result.outcome, expected)
