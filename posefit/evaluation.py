"""Score labelled, participant-separated repetition event exports."""

import argparse
import json
from pathlib import Path
from statistics import mean


def match_events(expected, detected, tolerance_ms):
    """Pair sorted events chronologically within the inclusive tolerance."""
    expected = iter(sorted(expected))
    detected = iter(sorted(detected))
    truth = next(expected, None)
    prediction = next(detected, None)
    matches = 0
    while truth is not None and prediction is not None:
        if prediction < truth - tolerance_ms:
            prediction = next(detected, None)
        elif truth < prediction - tolerance_ms:
            truth = next(expected, None)
        else:
            matches += 1
            truth = next(expected, None)
            prediction = next(detected, None)
    return matches


def evaluate(sessions, tolerance_ms=300):
    if tolerance_ms < 0:
        raise ValueError("Event tolerance must be nonnegative")
    participants = {}
    differences = []
    matches = predictions = annotations = 0
    for session in sessions:
        participant = session["participant_id"]
        split = session["split"]
        if not participant or split not in {"train", "validation", "test"}:
            raise ValueError("Each session needs a participant ID and a valid split")
        if participants.setdefault(participant, split) != split:
            raise ValueError(f"Participant {participant} appears in multiple splits")
        if split != "test":
            continue
        expected = session["expected_completed_ms"]
        detected = session["detected_completed_ms"]
        for timestamp in (*expected, *detected):
            if type(timestamp) is not int or timestamp < 0:
                raise ValueError("Event timestamps must be nonnegative integer milliseconds")
        differences.append(abs(len(expected) - len(detected)))
        matches += match_events(expected, detected, tolerance_ms)
        predictions += len(detected)
        annotations += len(expected)
    if not differences:
        raise ValueError("The export contains no test sessions")
    return {
        "test_sessions": len(differences),
        "count_mae": mean(differences),
        "matched_events": matches,
        "event_precision": matches / predictions if predictions else None,
        "event_recall": matches / annotations if annotations else None,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    parser.add_argument("--tolerance-ms", type=int, default=300)
    args = parser.parse_args()
    try:
        sessions = json.loads(args.input.read_text(encoding="utf-8"))
        report = evaluate(sessions, args.tolerance_ms)
    except (OSError, ValueError, TypeError, KeyError) as exc:
        parser.error(str(exc))
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
