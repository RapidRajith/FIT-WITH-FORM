"""Aggregate local workouts by exercise, camera view and variation."""

from collections import Counter


def summarize(workouts):
    groups = {}
    for workout in workouts:
        summary = workout["summary"]
        key = (workout["exercise"], workout["view"], summary.get("variant", "standard"))
        if key not in groups:
            groups[key] = {
                "sessions": 0, "active_seconds": 0.0, "completed": 0,
                "flagged": 0, "incomplete": 0, "unassessable": 0,
                "detected_errors": Counter(), "scored_reps": 0, "weighted_score": 0.0,
            }
        group = groups[key]
        group["sessions"] += 1
        group["active_seconds"] += summary.get("active_seconds", 0)
        flagged = summary.get("completed_with_detected_errors", 0)
        group["completed"] += flagged + summary.get("completed_without_detected_errors", 0)
        group["flagged"] += flagged
        group["incomplete"] += summary.get("incomplete", 0)
        group["unassessable"] += summary.get("unassessable", 0)
        group["detected_errors"].update(summary.get("detected_errors", {}))
        score = summary.get("observed_form_score")
        if score is not None:
            scored_reps = summary.get("scored_reps", 0)
            group["scored_reps"] += scored_reps
            group["weighted_score"] += scored_reps * score

    report = []
    for (exercise, view, variant), totals in sorted(groups.items()):
        weighted_score = totals.pop("weighted_score")
        scored_reps = totals["scored_reps"]
        totals["active_seconds"] = round(totals["active_seconds"], 1)
        totals["observed_form_score"] = round(weighted_score / scored_reps, 1) if scored_reps else None
        entry = {"exercise": exercise, "view": view, **totals}
        if variant != "standard":
            entry["variant"] = variant
        report.append(entry)
    return report
