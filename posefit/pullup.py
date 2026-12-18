"""Frontal pull-up analysis with a manually calibrated bar."""

from math import hypot

from .core import Cycle, Position, angle


class Pullup:
    def __init__(self, bar_y, side="left", *, target=105, variant="standard"):
        self.bar_y = bar_y
        self.target = target
        self.side = side
        self.variant = variant
        other = "right" if side == "left" else "left"
        self.arm = (f"{side}_shoulder", f"{side}_elbow", f"{side}_wrist")
        self.other_arm = (f"{other}_shoulder", f"{other}_elbow", f"{other}_wrist")
        self.cycle = Cycle()
        self.hang = None

    def reset(self):
        self.cycle.reset()
        self.hang = None

    def update(self, pose):
        arm = pose.points(*self.arm)
        mouth = pose.points("left_mouth", "right_mouth") if self.variant == "standard" else None
        bend = angle(*arm) if arm else None
        if bend is None or (self.variant == "standard" and mouth is None):
            self.hang = None
            return self.cycle.update(pose.timestamp_ms, None)

        shoulder, elbow, wrist = arm
        scale = hypot(shoulder.x - elbow.x, shoulder.y - elbow.y)
        offset = shoulder.x - wrist.x
        if bend >= 160:
            self.hang = (offset, scale)
            return self.cycle.update(pose.timestamp_ms, Position.START)

        # The chest-to-bar variant uses shoulder height as a visible proxy.
        top_height = shoulder.y
        if mouth:
            top_height = (mouth[0].y + mouth[1].y) / 2 + 0.18 * scale
        checks = {}
        if bend <= self.target and top_height <= self.bar_y:
            position = Position.TARGET
        elif bend <= 145 or self.cycle.departed_ms is not None:
            position = Position.BETWEEN
        else:
            position = Position.START

        if self.hang is not None:
            hang_offset, hang_scale = self.hang
            checks["lateral_swing"] = abs(offset - hang_offset) > 0.6 * hang_scale
        other_arm = pose.points(*self.other_arm)
        other_bend = angle(*other_arm) if other_arm else None
        if other_bend is not None:
            checks["uneven_pull"] = abs(bend - other_bend) > 20
        return self.cycle.update(pose.timestamp_ms, position, checks)
