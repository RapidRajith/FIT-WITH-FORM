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

    @property
    def required_landmarks(self):
        rear = "right" if self.side == "left" else "left"
        return (
            f"{self.side}_hip", f"{self.side}_knee", f"{self.side}_ankle",
            f"{self.side}_heel", f"{self.side}_foot_index", f"{rear}_ankle",
        )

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
        shoulder = pose.points(f"{self.side}_shoulder")
        if position is Position.TARGET and shoulder:
            dx = shoulder[0].x - hip.x
            dy = hip.y - shoulder[0].y
            if hypot(dx, dy) > 0:
                checks["lunge_forward_lean"] = degrees(atan2(facing * dx, dy)) > 40
        return self.cycle.update(pose.timestamp_ms, position, checks)
