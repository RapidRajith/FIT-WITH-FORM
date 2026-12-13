import unittest

from posefit.core import Cycle, Outcome, Point, Position, Pose, angle


class CycleTests(unittest.TestCase):
    def run_cycle(self, *positions):
        tracker = Cycle()
        return [
            result.outcome
            for index, position in enumerate(positions)
            if (result := tracker.update(index * 150, position)) is not None
        ]

    def test_movement_paths(self):
        start, mid, target = Position.START, Position.BETWEEN, Position.TARGET
        self.assertEqual(self.run_cycle(start, mid, target, mid, start), [Outcome.COMPLETED])
        self.assertEqual(self.run_cycle(start, mid, mid, start), [Outcome.INCOMPLETE])
        self.assertEqual(self.run_cycle(start, mid, target, None, mid, start), [Outcome.UNASSESSABLE])
        self.assertEqual(self.run_cycle(target, mid, start, start), [])

    def test_gap_and_stale_frame(self):
        tracker = Cycle()
        tracker.update(0, Position.START)
        tracker.update(200, Position.BETWEEN)
        self.assertIsNone(tracker.update(100, Position.START))
        self.assertEqual(tracker.update(900, Position.START).outcome, Outcome.UNASSESSABLE)

    def test_geometry_and_invalid_observation(self):
        self.assertEqual(angle(Point(1, 0), Point(0, 0), Point(0, 1)), 90)
        self.assertIsNone(angle(Point(0, 0), Point(0, 0), Point(0, 1)))
        self.assertIsNone(Pose(0, {"hip": Point(0, 0, 0.1)}).points("hip"))
