import unittest

from posefit.evaluation import evaluate, match_events


class EvaluationTests(unittest.TestCase):
    def test_event_precision_and_recall_penalize_duplicate_predictions(self):
        report = evaluate([{
            "participant_id": "test-01",
            "split": "test",
            "expected_completed_ms": [1000, 2000],
            "detected_completed_ms": [900, 1050, 3200],
        }])
        self.assertEqual(report["count_mae"], 1)
        self.assertEqual(report["event_precision"], 1 / 3)
        self.assertEqual(report["event_recall"], 1 / 2)
        self.assertEqual(match_events([1200, 1000], [1300, 900], 100), 2)

    def test_participant_leakage_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "multiple splits"):
            evaluate([
                {"participant_id": "p1", "split": "train"},
                {"participant_id": "p1", "split": "test"},
            ])
