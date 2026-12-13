"""Side-view push-up analysis."""

from math import hypot

from .core import Cycle, angle, track_angle


class Pushup:
    def __init__(self, side="left"):
        self.side = side
        self.cycle = Cycle()

    def reset(self):
        self.cycle.reset()

    def update(self, pose):
        arm = pose.points(*(f"{self.side}_{joint}" for joint in ("shoulder", "elbow", "wrist")))
        elbow_angle = angle(*arm) if arm else None
        body = pose.points(*(f"{self.side}_{joint}" for joint in ("shoulder", "hip", "ankle")))
        checks = {}
        if body:
            shoulder, hip, ankle = body
            dx, dy = ankle.x - shoulder.x, ankle.y - shoulder.y
            length = hypot(dx, dy)
            if length and abs(dx) >= 0.6 * length:
                displacement = (abs(dx) * (hip.y - shoulder.y)
                                - dy * (hip.x - shoulder.x) * (1 if dx > 0 else -1)) / length**2
                checks = {"hip_sag": displacement > 0.08, "hip_pike": displacement < -0.08}
        return track_angle(self.cycle, pose.timestamp_ms, elbow_angle,
                           start=160, departure=145, target=100, checks=checks)
