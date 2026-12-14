import tempfile
import unittest
from pathlib import Path

from posefit import history


class HistoryTests(unittest.TestCase):
    def test_round_trip_and_latest_first(self):
        with tempfile.TemporaryDirectory() as root:
            path = Path(root) / "workouts.sqlite"
            self.assertEqual(history.read(path), [])
            history.save(path, "squat", "side", {"incomplete": 2})
            history.save(path, "pushup", "front", {"incomplete": 1})
            rows = history.read(path)
            self.assertEqual([row["exercise"] for row in rows], ["pushup", "squat"])
            self.assertEqual(history.read(path, 1)[0]["summary"], {"incomplete": 1})
