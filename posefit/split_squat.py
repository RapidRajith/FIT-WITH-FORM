"""Track a side-view rear-foot-elevated split squat."""

from math import atan2, degrees, hypot

from .core import Cycle, Position, angle, track_angle


class BulgarianSplitSquat:
    def __init__(self, side="left", *, target=None):
        self.side = side
        self.target = 105 if target is None else target
        rear = "right" if side == "left" else "left"
        self.required_landmarks = (
            f"{side}_hip", f"{side}_knee", f"{side}_ankle",
            f"{side}_heel", f"{side}_foot_index", f"{rear}_ankle",
        )
        self.shoulder = f"{side}_shoulder"
        self.cycle = Cycle()

    def reset(self):
        self.cycle.reset()

    def update(self, pose):
        points = pose.points(*self.required_landmarks)
        if points is None:
            return self.cycle.update(pose.timestamp_ms, None)

        hip, knee, ankle, heel, toe, rear = points
        bend = angle(hip, knee, ankle)
        shin = hypot(knee.x - ankle.x, knee.y - ankle.y)
        foot_direction = toe.x - heel.x
        facing = 1 if foot_direction > 0 else -1
        if (
            bend is None or abs(foot_direction) < 0.12 * shin
            or facing * (ankle.x - rear.x) < 0.5 * shin
            or ankle.y - rear.y < 0.2 * shin
        ):
            return self.cycle.update(pose.timestamp_ms, None)

        if bend >= 155:
            return self.cycle.update(pose.timestamp_ms, Position.START)

        checks = {"split_squat_heel_lift": toe.y - heel.y > 0.2 * shin}
        shoulder = pose.point(self.shoulder)
        if shoulder and (shoulder.x, shoulder.y) != (hip.x, hip.y):
            lean = degrees(atan2(facing * (shoulder.x - hip.x), hip.y - shoulder.y))
            checks["split_squat_forward_lean"] = lean > 50

        return track_angle(self.cycle, pose.timestamp_ms, bend,
                           start=155, departure=145, target=self.target, checks=checks)
