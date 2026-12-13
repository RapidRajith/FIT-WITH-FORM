import unittest
from types import SimpleNamespace

from posefit.core import Cycle, Position
from posefit.session import Session
from posefit.webcam import convert_pose


class SessionTests(unittest.TestCase):
    def test_pause_discards_partial_rep_and_reset_clears_totals(self):
        class Analyzer(Cycle):
            def update(self, pose):
                return super().update(*pose)

        session = Session(Analyzer())
        start, between, target = Position.START, Position.BETWEEN, Position.TARGET
        session.update((0, start))
        session.update((150, between))
        session.toggle_pause()
        session.update((300, target))
        session.toggle_pause()
        session.update((450, between))
        session.update((600, start))
        self.assertEqual(sum(session.counts.values()), 0)
        for index, position in enumerate((between, target, between, start), start=5):
            session.update((150 * index, position))
        self.assertEqual(session.summary()["completed_without_detected_errors"], 1)
        session.reset()
        self.assertEqual(session.summary()["completed_without_detected_errors"], 0)

    def test_convert_pose_preserves_image_aspect_ratio_and_confidence(self):
        landmark = SimpleNamespace(x=0.5, y=0.5, visibility=0.8, presence=0.9)
        pose = convert_pose(SimpleNamespace(pose_landmarks=[[landmark]]), 641, 481, 123)
        point, = pose.points("nose")
        self.assertEqual((point.x, point.y, point.confidence), (320, 240, 0.8))
        self.assertEqual(pose.timestamp_ms, 123)
