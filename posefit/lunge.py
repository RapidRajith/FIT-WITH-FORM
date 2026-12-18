"""Analyze a side-view lunge with one designated lead leg."""

from math import atan2, degrees, hypot

from .core import Cycle, Position, angle


class Lunge:
    def __init__(self, side="left", *, view="side", target=None):
        if view != "side":
            raise ValueError("Lunges require a side camera view")
        self.side = side
        self.target = 110 if target is None else target
        self.cycle = Cycle()
        rear = "right" if side == "left" else "left"
        self.required_landmarks = (
            f"{side}_hip", f"{side}_knee", f"{side}_ankle",
            f"{side}_heel", f"{side}_foot_index", f"{rear}_ankle",
        )
        self.shoulder = f"{side}_shoulder"

    def reset(self):
        self.cycle.reset()

    def update(self, pose):
        points = pose.points(*self.required_landmarks)
        if points is None:
            return self.cycle.update(pose.timestamp_ms, None)

        hip, knee, ankle, heel, toe, rear_ankle = points
        bend = angle(hip, knee, ankle)
        shin = hypot(knee.x - ankle.x, knee.y - ankle.y)
        foot_direction = toe.x - heel.x
        if bend is None or abs(foot_direction) < 0.12 * shin:
            return self.cycle.update(pose.timestamp_ms, None)

        facing = 1 if foot_direction > 0 else -1
        split = facing * (ankle.x - rear_ankle.x) / shin
        position = Position.START
        if split > 0.35:
            position = Position.BETWEEN
            if split >= 0.8 and bend <= self.target:
                position = Position.TARGET
        elif bend < 155:
            # A bend with the feet together does not start or close a lunge.
            return self.cycle.update(pose.timestamp_ms, None)

        checks = {}
        if position is Position.TARGET:
            shoulder = pose.point(self.shoulder)
            if shoulder and (shoulder.x, shoulder.y) != (hip.x, hip.y):
                lean = degrees(atan2(facing * (shoulder.x - hip.x), hip.y - shoulder.y))
                checks["lunge_forward_lean"] = lean > 40
        return self.cycle.update(pose.timestamp_ms, position, checks)
