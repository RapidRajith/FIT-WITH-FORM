"""Side-view squat and calibrated front-view knee tracking."""

from math import atan2, degrees, hypot

from .core import Cycle, Position, angle, track_angle


class Squat:
    def __init__(self, side="left", *, view="side", target=None):
        self.side = side
        self.view = view
        self.target = target if target is not None else (105 if view == 'side' else 0.30)
        self.cycle = Cycle()
        self.stance = None

    def reset(self):
        self.cycle.reset()
        self.stance = None

    def update(self, pose):
        if self.view == 'front':
            return self.update_front(pose)
        points = pose.points(*(f"{self.side}_{joint}" for joint in ("hip", "knee", "ankle")))
        knee_angle = angle(*points) if points else None
        checks = {}
        if points:
            hip, knee, ankle = points
            if knee_angle is not None and knee_angle <= self.target:
                checks["insufficient_depth"] = hip.y < knee.y
            shoulder = pose.points(f"{self.side}_shoulder")
            if shoulder and shoulder[0] != hip:
                lean = degrees(atan2(abs(shoulder[0].x - hip.x), hip.y - shoulder[0].y))
                checks["torso_lean"] = lean > 50
            foot = pose.points(f"{self.side}_heel", f"{self.side}_foot_index")
            if foot:
                heel, toe = foot
                shin = hypot(knee.x - ankle.x, knee.y - ankle.y)
                if shin:
                    checks["heel_lift"] = toe.y - heel.y > 0.2 * shin
        return track_angle(self.cycle, pose.timestamp_ms, knee_angle,
                           start=160, departure=145, target=self.target, checks=checks)

    def update_front(self, pose):
        legs = [
            pose.points(*(f"{side}_{joint}" for joint in ("hip", "knee", "ankle")))
            for side in ("left", "right")
        ]
        if any(leg is None for leg in legs):
            return self.cycle.update(pose.timestamp_ms, None)

        left, right = legs
        ankle_span = abs(left[2].x - right[2].x)
        left_to_right = 1 if left[2].x < right[2].x else -1
        hip_height = sum(ankle.y - hip.y for hip, _, ankle in legs) / 2
        hip_above_knee = sum(knee.y - hip.y for hip, knee, _ in legs) / 2
        if ankle_span <= 0 or hip_height <= 0:
            return self.cycle.update(pose.timestamp_ms, None)

        inward_offsets = (
            left_to_right * (left[1].x - left[2].x) / ankle_span,
            left_to_right * (right[2].x - right[1].x) / ankle_span,
        )
        if self.stance is None:
            if hip_above_knee < 0.35 * hip_height or ankle_span < 0.15 * hip_height:
                return self.cycle.update(pose.timestamp_ms, None)
            self.stance = (hip_height, ankle_span, inward_offsets)

        standing_height, standing_span, standing_offsets = self.stance
        if abs(ankle_span / standing_span - 1) > 0.25:
            return self.cycle.update(pose.timestamp_ms, None)

        drop = (standing_height - hip_height) / standing_height
        departure = 0.10 if self.cycle.departed_ms is not None else 0.16
        if drop < departure:
            position = Position.START
        elif drop >= self.target and hip_above_knee <= (
            0.08 + max(0, 0.30 - self.target)
        ) * standing_height:
            position = Position.TARGET
        else:
            position = Position.BETWEEN

        checks = {}
        if position is not Position.START:
            checks["knees_inward"] = any(
                current - baseline > 0.12
                for current, baseline in zip(inward_offsets, standing_offsets)
            )
        return self.cycle.update(pose.timestamp_ms, position, checks)
