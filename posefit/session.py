"""Workout lifecycle and repetition totals."""

from collections import Counter
from time import monotonic

from .core import Outcome


class Session:
    def __init__(self, analyzer=None, clock=monotonic, *, scoring=False):
        self.analyzer = analyzer
        self.clock = clock
        self.scoring = scoring
        self.reset()

    def reset(self):
        self.counts = Counter()
        self.errors = Counter()
        self.scored_reps = 0
        self.score_sum = 0.0
        self.latest = None
        self.elapsed = 0.0
        self.started = self.clock()
        if self.analyzer:
            self.analyzer.reset()

    def toggle_pause(self):
        if self.started is None:
            self.started = self.clock()
        else:
            self.elapsed += self.clock() - self.started
            self.started = None
            self.latest = None
            if self.analyzer:
                self.analyzer.reset()

    def update(self, pose):
        if self.started is None or self.analyzer is None:
            return
        result = self.analyzer.update(pose)
        if result is None:
            return
        self.latest = result
        label = result.outcome.name.lower()
        if result.outcome is Outcome.COMPLETED and result.errors:
            label = "flagged"
        self.counts[label] += 1
        self.errors.update(result.errors)
        if self.scoring and result.outcome is Outcome.COMPLETED and result.assessed:
            self.scored_reps += 1
            self.score_sum += 100 * (1 - len(result.errors & result.assessed) / len(result.assessed))
        return result

    def summary(self):
        duration = self.elapsed
        if self.started is not None:
            duration += self.clock() - self.started
        summary = {
            "active_seconds": round(duration, 1),
            "completed_without_detected_errors": self.counts["completed"],
            "completed_with_detected_errors": self.counts["flagged"],
            "incomplete": self.counts["incomplete"],
            "unassessable": self.counts["unassessable"],
            "detected_errors": dict(self.errors),
        }

        if self.scoring:
            summary["scored_reps"] = self.scored_reps
            summary["observed_form_score"] = self.observed_form_score
        return summary

    @property
    def observed_form_score(self):
        return round(self.score_sum / self.scored_reps, 1) if self.scored_reps else None
