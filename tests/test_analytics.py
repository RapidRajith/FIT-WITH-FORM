import unittest

from posefit.analytics import summarize


class AnalyticsTests(unittest.TestCase):
    def test_groups_by_view_and_weights_only_scored_reps(self):
        def workout(view, summary):
            return {"exercise": "squat", "view": view, "summary": summary}

        front, side = summarize([
            workout("side", {"completed_without_detected_errors": 2, "incomplete": 1}),
            workout("front", {
                "completed_with_detected_errors": 1, "detected_errors": {"knees_inward": 1},
                "observed_form_score": 50, "scored_reps": 1,
            }),
            workout("front", {
                "completed_without_detected_errors": 3, "observed_form_score": 100, "scored_reps": 3,
            }),
        ])
        self.assertEqual(front["completed"], 4)
        self.assertEqual(front["observed_form_score"], 87.5)
        self.assertEqual(front["detected_errors"], {"knees_inward": 1})
        self.assertEqual(side["incomplete"], 1)
        self.assertIsNone(side["observed_form_score"])
