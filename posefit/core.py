"""Shared pose and repetition primitives."""

from dataclasses import dataclass
from enum import Enum, auto
from math import atan2, degrees, isfinite


@dataclass(frozen=True, slots=True)
class Point:
    x: float
    y: float
    confidence: float = 1.0


@dataclass(frozen=True, slots=True)
class Pose:
    timestamp_ms: int
    landmarks: dict[str, Point]

    def point(self, name: str) -> Point | None:
        point = self.landmarks.get(name)
        if point is not None and point.confidence >= 0.6 and (
            isfinite(point.confidence) and isfinite(point.x) and isfinite(point.y)
        ):
            return point
        return None

    def points(self, *names: str) -> tuple[Point, ...] | None:
        found = []
        for name in names:
            point = self.point(name)
            if point is None:
                return None
            found.append(point)
        return tuple(found)


def angle(a: Point, vertex: Point, c: Point) -> float | None:
    ax, ay = a.x - vertex.x, a.y - vertex.y
    cx, cy = c.x - vertex.x, c.y - vertex.y
    if (ax == 0 and ay == 0) or (cx == 0 and cy == 0):
        return None
    return degrees(atan2(abs(ax * cy - ay * cx), ax * cx + ay * cy))


class Position(Enum):
    START = auto()
    BETWEEN = auto()
    TARGET = auto()


class Outcome(Enum):
    COMPLETED = auto()
    INCOMPLETE = auto()
    UNASSESSABLE = auto()


@dataclass(frozen=True)
class Rep:
    outcome: Outcome
    errors: frozenset[str] = frozenset()
    assessed: frozenset[str] = frozenset()


class Cycle:
    """Require a start, departure, target, return and settled start."""

    def __init__(self, min_duration_ms: int = 250, max_gap_ms: int = 500,
                 min_target_hold_ms: int = 0):
        self.min_duration_ms = min_duration_ms
        self.max_gap_ms = max_gap_ms
        self.min_target_hold_ms = min_target_hold_ms
        self.reset()

    def reset(self):
        self.last_ms = None
        self.departed_ms = None
        self.ready = self.target = self.returning = False
        self.target_since_ms = None
        self.errors = set()
        self.assessed = set()

    def update(self, timestamp_ms, position, checks=None):
        if self.last_ms is not None and timestamp_ms <= self.last_ms:
            return None
        interrupted = position is None or (
            self.last_ms is not None and timestamp_ms - self.last_ms > self.max_gap_ms
        )
        if interrupted:
            active = self.departed_ms is not None
            self.reset()
            self.last_ms = timestamp_ms
            self.ready = position is Position.START
            return Rep(Outcome.UNASSESSABLE) if active else None

        self.last_ms = timestamp_ms
        if not self.ready:
            self.ready = position is Position.START
            return None

        if position is Position.START:
            if self.departed_ms is None:
                return None
            result = None
            if timestamp_ms - self.departed_ms >= self.min_duration_ms:
                outcome = Outcome.COMPLETED if self.returning else Outcome.INCOMPLETE
                result = Rep(outcome, frozenset(self.errors), frozenset(self.assessed))
            self.reset()
            self.last_ms = timestamp_ms
            self.ready = True
            return result

        if self.departed_ms is None:
            self.departed_ms = timestamp_ms

        if position is Position.TARGET:
            if self.target_since_ms is None:
                self.target_since_ms = timestamp_ms
            self.target |= timestamp_ms - self.target_since_ms >= self.min_target_hold_ms
        else:
            self.target_since_ms = None
        self.returning = self.target and position is Position.BETWEEN
        for name, failed in (checks or {}).items():
            if failed is not None:
                self.assessed.add(name)
                if failed:
                    self.errors.add(name)
        return None


def position_for_angle(value, start, target, departure):
    if value is None:
        return None
    if value >= start:
        return Position.START
    if value <= target:
        return Position.TARGET
    if value <= departure:
        return Position.BETWEEN
    return None


def track_angle(cycle, timestamp_ms, value, *, start, target, departure, checks):
    if value is not None and departure < value < start:
        position = Position.BETWEEN if cycle.departed_ms is not None else Position.START
    else:
        position = position_for_angle(value, start, target, departure)
    return cycle.update(timestamp_ms, position, checks)
