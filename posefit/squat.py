"""Side-view squat analysis."""

from math import atan2, degrees, hypot

from .core import Cycle, angle, track_angle


class Squat:
    def __init__(self, side="left"):
        self.side = side
        self.cycle = Cycle()

    def reset(self):
        self.cycle.reset()

    def update(self, pose):
        points = pose.points(*(f"{self.side}_{joint}" for joint in ("hip", "knee", "ankle")))
        knee_angle = angle(*points) if points else None
        checks = {}
        if points:
            hip, knee, ankle = points
            if knee_angle is not None and knee_angle <= 105:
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
                           start=160, departure=145, target=105, checks=checks)
