"""Side-view push-ups and frontal movement symmetry."""

from math import hypot

from .core import Cycle, Position, angle, track_angle


class Pushup:
    def __init__(self, side="left", *, view="side", target=None, variant="standard",
                 start_angle=160):
        if variant == "knee" and view != "side":
            raise ValueError("Knee push-ups require a side camera view")
        self.side = side
        self.view = view
        support_joint = "knee" if variant == "knee" else "ankle"
        self.arm = (f"{side}_shoulder", f"{side}_elbow", f"{side}_wrist")
        self.body = (f"{side}_shoulder", f"{side}_hip", f"{side}_{support_joint}")
        self.front_arms = (
            ("left_shoulder", "left_elbow", "left_wrist"),
            ("right_shoulder", "right_elbow", "right_wrist"),
        )
        self.target = target if target is not None else (100 if view == 'side' else 0.45)
        if view == "side" and not self.target < start_angle - 15 <= 165:
            raise ValueError("Start angle must exceed target by more than 15 degrees and be at most 180")
        self.start_angle = start_angle
        self.cycle = Cycle()
        self.top = None

    def reset(self):
        self.cycle.reset()
        self.top = None

    def update(self, pose):
        if self.view == 'front':
            return self.update_front(pose)
        arm = pose.points(*self.arm)
        elbow_angle = angle(*arm) if arm else None
        if elbow_angle is None:
            return self.cycle.update(pose.timestamp_ms, None)
        if elbow_angle >= self.start_angle:
            return self.cycle.update(pose.timestamp_ms, Position.START)
        body = pose.points(*self.body)
        checks = {}
        if body:
            shoulder, hip, support = body
            dx, dy = support.x - shoulder.x, support.y - shoulder.y
            length = hypot(dx, dy)
            if length and abs(dx) >= 0.6 * length:
                displacement = (abs(dx) * (hip.y - shoulder.y)
                                - dy * (hip.x - shoulder.x) * (1 if dx > 0 else -1)) / length**2
                checks = {"hip_sag": displacement > 0.08, "hip_pike": displacement < -0.08}
        return track_angle(self.cycle, pose.timestamp_ms, elbow_angle,
                           start=self.start_angle, departure=self.start_angle - 15,
                           target=self.target, checks=checks)

    def update_front(self, pose):
        arms = [pose.points(*arm) for arm in self.front_arms]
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
