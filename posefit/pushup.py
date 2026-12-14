"""Side-view push-ups and frontal movement symmetry."""

from math import hypot

from .core import Cycle, Position, angle, track_angle


class Pushup:
    def __init__(self, side="left", *, view="side", target=None):
        self.side = side
        self.view = view
        self.target = target if target is not None else (100 if view == 'side' else 0.45)
        self.cycle = Cycle()
        self.top = None

    def reset(self):
        self.cycle.reset()
        self.top = None

    def update(self, pose):
        if self.view == 'front':
            return self.update_front(pose)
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
                           start=160, departure=145, target=self.target, checks=checks)

    def update_front(self, pose):
        arms = [
            pose.points(*(f"{side}_{joint}" for joint in ("shoulder", "elbow", "wrist")))
            for side in ("left", "right")
        ]
        if any(arm is None for arm in arms):
            return self.cycle.update(pose.timestamp_ms, None)

        heights = tuple(wrist.y - shoulder.y for shoulder, _, wrist in arms)
        shoulder_width = abs(arms[0][0].x - arms[1][0].x)
        if shoulder_width <= 0 or min(heights) <= 0:
            return self.cycle.update(pose.timestamp_ms, None)
        if self.top is None:
            angles = [angle(*arm) for arm in arms]
            if any(value is None or value < 155 for value in angles):
                return self.cycle.update(pose.timestamp_ms, None)
            self.top = heights, shoulder_width

        top_heights, top_width = self.top
        if not 0.7 <= shoulder_width / top_width <= 1.3:
            return self.cycle.update(pose.timestamp_ms, None)

        left_drop, right_drop = (
            (top - current) / top for top, current in zip(top_heights, heights)
        )
        average_drop = (left_drop + right_drop) / 2
        departure = 0.08 if self.cycle.departed_ms is not None else 0.16
        if max(left_drop, right_drop) < departure:
            position = Position.START
        elif average_drop >= self.target:
            position = Position.TARGET
        else:
            position = Position.BETWEEN

        checks = {}
        if position is not Position.START:
            checks["uneven_pushup"] = abs(left_drop - right_drop) > 0.16
        return self.cycle.update(pose.timestamp_ms, position, checks)
