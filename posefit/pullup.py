"""Frontal pull-up analysis with a manually calibrated bar."""

from collections import deque
from math import hypot
from statistics import median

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
        self.reset()

    def reset(self):
        self.cycle.reset()
        self._clear_tracking()

    def _clear_tracking(self):
        self.hang = None
        self.samples = deque()
        self.pending = {}
        self.angles = {}
        self.stage = "Find hang"
        self.peak = 0
        self.return_angle = 160
        self.bias = 0
        self.reasons = {}
        self.last_reasons = {}

    def _persistent(self, name, failed, now, reason):
        if not failed:
            self.pending.pop(name, None)
            return False
        since = self.pending.setdefault(name, now)
        if now - since < 130:
            return False
        self.reasons.setdefault(name, reason)
        return True

    def feedback(self):
        values = [f"{side[0].upper()} {self.angles[side]:.0f} deg" if side in self.angles
                  else f"{side[0].upper()} --" for side in ("left", "right")]
        lines = [f"{self.stage}   {' / '.join(values)}   Hang >= {self.return_angle:.0f} deg"]
        if self.reasons:
            lines.append("Now: " + ", ".join(self.reasons.values()))
        return lines

    def update(self, pose):
        now = pose.timestamp_ms
        last = self.cycle.last_ms
        if last is not None:
            if now <= last:
                return None
            if now - last > 200:
                self.pending.clear()
            if now - last > self.cycle.max_gap_ms:
                self._clear_tracking()
        arm = pose.points(*self.arm)
        mouth = pose.points("left_mouth", "right_mouth") if self.variant == "standard" else None
        bend = angle(*arm) if arm else None
        if bend is None or (self.variant == "standard" and mouth is None):
            self._clear_tracking()
            return self.cycle.update(pose.timestamp_ms, None)

        other_arm = pose.points(*self.other_arm)
        other_bend = angle(*other_arm) if other_arm else None
        self.samples.append((now, bend, other_bend))
        while now - self.samples[0][0] > 90:
            self.samples.popleft()
        bend = median(s[1] for s in self.samples)
        self.angles = {self.side: bend}
        if other_bend is not None:
            other_bend = median(s[2] for s in self.samples if s[2] is not None)
            self.angles["right" if self.side == "left" else "left"] = other_bend
        else:
            self.pending.pop("uneven_pull", None)

        shoulder, elbow, wrist = arm
        scale = hypot(shoulder.x - elbow.x, shoulder.y - elbow.y)
        offset = shoulder.x - wrist.x
        # Calibrate from near-straight hangs only. Never learn from partial pulls.
        if bend >= self.return_angle or (not self.cycle.ready and bend >= 150):
            self.peak = max(self.peak, bend)
            self.return_angle = max(150, min(160, self.peak - 8))
            self.bias = max(-8, min(8, bend - other_bend)) if other_bend is not None else 0
            self.hang = (offset, scale)
            self.stage = "Hang"
            result = self.cycle.update(now, Position.START)
            if result:
                self.last_reasons = self.reasons.copy()
            self.reasons.clear()
            self.pending.clear()
            return result

        # The chest-to-bar variant uses shoulder height as a visible proxy.
        top_height = shoulder.y
        if mouth:
            top_height = (mouth[0].y + mouth[1].y) / 2 + 0.18 * scale
        checks = {}
        if bend <= self.target and top_height <= self.bar_y:
            position = Position.TARGET
        elif bend <= self.return_angle - 15 or self.cycle.departed_ms is not None:
            position = Position.BETWEEN
        else:
            self.stage = "Hang" if self.cycle.ready else "Find hang"
            return self.cycle.update(now, Position.START if self.cycle.ready else Position.BETWEEN)

        if not self.cycle.ready:
            return self.cycle.update(now, position)
        self.stage = ("Top" if position is Position.TARGET else
                      "Lowering" if self.cycle.target else "Pulling")
        if self.hang is not None and self.hang[1] > 0:
            hang_offset, hang_scale = self.hang
            shift = abs(offset - hang_offset) / hang_scale
            checks["lateral_swing"] = self._persistent(
                "lateral_swing", shift > 0.6, now, f"swing {shift:.2f} > 0.60 arm")
        if other_bend is not None:
            gap = abs(bend - other_bend - self.bias)
            checks["uneven_pull"] = self._persistent(
                "uneven_pull", gap > 20, now, f"uneven {gap:.1f} > 20 deg")
        return self.cycle.update(pose.timestamp_ms, position, checks)
