"""Side-view squat and calibrated front-view knee tracking."""

from collections import deque
from math import atan2, degrees, hypot
from statistics import median

from .core import Cycle, Point, Position, angle, track_angle


class Squat:
    def __init__(self, side="left", *, view="side", target=None, variant="standard"):
        self.side = side
        self.view = view
        self.leg = (f"{side}_hip", f"{side}_knee", f"{side}_ankle")
        self.shoulder = f"{side}_shoulder"
        self.foot = (f"{side}_heel", f"{side}_foot_index")
        self.front_legs = (
            ("left_hip", "left_knee", "left_ankle"),
            ("right_hip", "right_knee", "right_ankle"),
        )
        self.target = target if target is not None else (105 if view == 'side' else 0.30)
        self.cycle = Cycle(min_target_hold_ms=1000 if variant == "pause" else 0)
        self.samples = deque(maxlen=3)
        self.reset()

    def reset(self):
        self.cycle.reset()
        self.stance = None
        self.samples.clear()
        self.stance_label = "calibrating"
        self.rep_stance = None
        self.drop = None

    def _smooth(self, timestamp, legs):
        self.samples.append((timestamp, legs))
        while timestamp - self.samples[0][0] > 100:
            self.samples.popleft()
        if len(self.samples) < 3:
            return legs
        return tuple(tuple(
            Point(median(frame[i][j].x for _, frame in self.samples),
                  median(frame[i][j].y for _, frame in self.samples))
            for j in range(3)) for i in range(2))

    def _calibrate(self, height, span, offsets, thigh):
        # Only update scale and knee alignment at standing height.
        if self.stance:
            old_height, _, _, old_thigh = self.stance
            height = max(height, old_height * 0.99)
            thigh = 0.8 * old_thigh + 0.2 * thigh
        self.stance = height, span, offsets, thigh
        ratio = span / height
        # Hysteresis keeps borderline stances from flickering between labels.
        narrow = 0.35 if self.stance_label == "narrow" else 0.30
        wide = 0.55 if self.stance_label == "wide" else 0.60
        self.stance_label = "narrow" if ratio < narrow else "wide" if ratio > wide else "standard"

    def update(self, pose):
        if self.view == 'front':
            return self.update_front(pose)
        points = pose.points(*self.leg)
        knee_angle = angle(*points) if points else None
        if knee_angle is None:
            return self.cycle.update(pose.timestamp_ms, None)
        if knee_angle >= 160:
            return self.cycle.update(pose.timestamp_ms, Position.START)

        hip, knee, ankle = points
        checks = {}
        if knee_angle <= self.target:
            checks["insufficient_depth"] = hip.y < knee.y
        shoulder = pose.point(self.shoulder)
        if shoulder and (shoulder.x, shoulder.y) != (hip.x, hip.y):
            lean = degrees(atan2(abs(shoulder.x - hip.x), hip.y - shoulder.y))
            checks["torso_lean"] = lean > 50
        foot = pose.points(*self.foot)
        if foot:
            heel, toe = foot
            shin = hypot(knee.x - ankle.x, knee.y - ankle.y)
            checks["heel_lift"] = toe.y - heel.y > 0.2 * shin
        return track_angle(self.cycle, pose.timestamp_ms, knee_angle,
                           start=160, departure=145, target=self.target, checks=checks)

    def update_front(self, pose):
        if self.cycle.last_ms is not None and pose.timestamp_ms <= self.cycle.last_ms:
            return None
        legs = [pose.points(*leg) for leg in self.front_legs]
        if any(leg is None for leg in legs):
            self.samples.clear()
            self.drop = None
            self.stance = None
            self.stance_label = "calibrating"
            return self.cycle.update(pose.timestamp_ms, None)

        legs = self._smooth(pose.timestamp_ms, legs)
        left, right = legs
        ankle_span = abs(left[2].x - right[2].x)
        left_to_right = 1 if left[2].x < right[2].x else -1
        hip_height = sum(ankle.y - hip.y for hip, _, ankle in legs) / 2
        hip_above_knee = sum(knee.y - hip.y for hip, knee, _ in legs) / 2
        if ankle_span <= 0 or hip_height <= 0:
            self.drop = None
            return self.cycle.update(pose.timestamp_ms, None)

        inward_offsets = (
            left_to_right * (left[1].x - left[2].x),
            left_to_right * (right[2].x - right[1].x),
        )
        if self.stance is None:
            if hip_above_knee < 0.35 * hip_height or ankle_span < 0.15 * hip_height:
                return self.cycle.update(pose.timestamp_ms, None)
            self._calibrate(hip_height, ankle_span, inward_offsets, hip_above_knee)
            self.drop = 0
            return self.cycle.update(pose.timestamp_ms, Position.START)

        standing_height, standing_span, standing_offsets, thigh = self.stance
        drop = (standing_height - hip_height) / standing_height
        self.drop = max(0, drop)
        departure = 0.10 if self.cycle.departed_ms is not None else 0.16
        # A high camera can project the hips above the knees even at depth.
        # Allow more separation only when hip height has at least halved.
        separation = thigh / 3 if drop >= 0.50 else thigh / 4
        depth_limit = separation + max(0, 0.30 - self.target) * standing_height
        if drop < departure:
            position = Position.START
            if drop < 0.05 and hip_above_knee >= 0.35 * hip_height:
                self._calibrate(hip_height, ankle_span, inward_offsets, hip_above_knee)
        elif drop >= self.target and hip_above_knee <= depth_limit:
            position = Position.TARGET
        else:
            position = Position.BETWEEN

        checks = {}
        if position is not Position.START and self.cycle.departed_ms is None:
            self.rep_stance = self.stance_label
        # Perspective can change apparent foot spacing during a rep. Skip
        # unreliable alignment checks without losing valid vertical motion.
        if position is not Position.START and 0.5 <= ankle_span / standing_span <= 1.6:
            tolerance = max(0.12 * standing_span, 0.04 * standing_height)
            checks["knees_inward"] = any(
                current - baseline > tolerance
                for current, baseline in zip(inward_offsets, standing_offsets)
            )
        return self.cycle.update(pose.timestamp_ms, position, checks)
