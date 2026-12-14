"""Frontal pull-up analysis with a manually calibrated bar."""

from math import hypot

from .core import Cycle, Position, angle


class Pullup:
    def __init__(self, bar_y, side="left", *, target=105):
        self.bar_y = bar_y
        self.target = target
        self.side = side
        self.cycle = Cycle()
        self.hang_offset = None

    def reset(self):
        self.cycle.reset()
        self.hang_offset = None

    def update(self, pose):
        arm = pose.points(*(f"{self.side}_{joint}" for joint in ("shoulder", "elbow", "wrist")))
        mouth = pose.points("left_mouth", "right_mouth")
        bend = angle(*arm) if arm else None
        if bend is None or not mouth:
            self.hang_offset = None
            return self.cycle.update(pose.timestamp_ms, None)

        shoulder, elbow, wrist = arm
        scale = hypot(shoulder.x - elbow.x, shoulder.y - elbow.y)
        chin_proxy = sum(point.y for point in mouth) / len(mouth) + 0.18 * scale
        offset = shoulder.x - wrist.x
        checks = {}
        if bend >= 160:
            position = Position.START
            self.hang_offset = offset
        elif bend <= self.target and chin_proxy <= self.bar_y:
            position = Position.TARGET
        elif bend <= 145 or self.cycle.departed_ms is not None:
            position = Position.BETWEEN
        else:
            position = Position.START

        if self.hang_offset is not None:
            checks["lateral_swing"] = abs(offset - self.hang_offset) > 0.6 * scale
        other = "right" if self.side == "left" else "left"
        other_arm = pose.points(*(f"{other}_{joint}" for joint in ("shoulder", "elbow", "wrist")))
        other_bend = angle(*other_arm) if other_arm else None
        if other_bend is not None:
            checks["uneven_pull"] = abs(bend - other_bend) > 20
        return self.cycle.update(pose.timestamp_ms, position, checks)
