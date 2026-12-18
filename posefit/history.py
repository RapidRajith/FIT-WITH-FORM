"""Local workout summaries stored without camera frames."""

import argparse
from contextlib import closing
from datetime import datetime, timezone
import json
from pathlib import Path
import sqlite3

from .analytics import summarize


def connect(path):
    db = sqlite3.connect(path)
    try:
        db.execute("""
            CREATE TABLE IF NOT EXISTS workouts (
                id INTEGER PRIMARY KEY,
                finished_at TEXT NOT NULL,
                exercise TEXT NOT NULL,
                view TEXT NOT NULL,
                summary TEXT NOT NULL
            )
        """)
    except sqlite3.Error:
        db.close()
        raise
    return db


def save(path, exercise, view, summary):
    path.parent.mkdir(parents=True, exist_ok=True)
    with closing(connect(path)) as db, db:
        db.execute(
            "INSERT INTO workouts (finished_at, exercise, view, summary) VALUES (?, ?, ?, ?)",
            (datetime.now(timezone.utc).isoformat(), exercise, view, json.dumps(summary)),
        )


def read(path, limit=None):
    if not path.exists():
        return []
    with closing(connect(path)) as db:
        rows = db.execute(
            "SELECT finished_at, exercise, view, summary FROM workouts ORDER BY id DESC LIMIT ?",
            (-1 if limit is None else limit,),
        )
        return [
            {"finished_at": finished_at, "exercise": exercise, "view": view, "summary": json.loads(summary)}
            for finished_at, exercise, view, summary in rows
        ]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("database", type=Path)
    parser.add_argument("--limit", type=int, default=20)
    parser.add_argument("--stats", action="store_true", help="Aggregate workouts by exercise, view and variation")
    args = parser.parse_args()
    if args.limit < 1:
        parser.error("--limit must be positive")
    try:
        rows = read(args.database, None if args.stats else args.limit)
        print(json.dumps(summarize(rows) if args.stats else rows, indent=2))
    except (OSError, sqlite3.Error, ValueError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
