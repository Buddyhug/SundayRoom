"""Build a self-contained commissioner page from a validated final-game snapshot."""
import json
import math
from pathlib import Path
import sys


def validate(data):
    teams, games = data['teams'], data['games']
    if not 2 <= len(teams) <= 20 or not 1 <= len(games) <= 20:
        raise ValueError("Expected 2–20 teams and 1–20 weeks")
    ids = set()
    for tid, name, rank, record, points, against in teams:
        if (type(tid) is not int or not 0 < tid < 2**53 or tid in ids or
                not isinstance(name, str) or not 0 < len(name.strip()) <= 64 or
                type(rank) is not int or not 1 <= rank <= len(teams) or
                not isinstance(record, str) or len(record) > 20):
            raise ValueError("Invalid team row")
        ids.add(tid)
        validate_scores(points, against)
    for i, week in enumerate(games, 1):
        seen = set()
        for home, away, x, y in week:
            if (type(home) is not int or type(away) is not int or
                    home == away or home in seen or away in seen):
                raise ValueError(f"Invalid or duplicate team in week {i}")
            seen.update((home, away))
            validate_scores(x, y)
        if seen != ids:
            raise ValueError(f"Expected one result per team in week {i}")
    year = data.get('year', 2026)
    league = data.get('league', 'Fantasy League')
    if type(year) is not int or not 1900 <= year <= 2100 or not isinstance(league, str) or not 1 <= len(league) <= 45:
        raise ValueError("Invalid season or league")
    # Only project expected fields into the shareable document.
    return dict(teams=sorted(teams, key=lambda t: t[2]), games=games, year=year, league=league)


def validate_scores(*values):
    if any(type(v) not in (float, int) or not math.isfinite(v) or abs(v) > 1000000 for v in values):
        raise ValueError("Final numeric scores required")


def build(data):
    template = Path(__file__).with_name("board.html.in").read_text(encoding="utf-8")
    return template.replace("DATAHERE", json.dumps(validate(data)).replace("<", r"\u003c"))


if __name__ == "__main__":
    source, target = map(Path, sys.argv[1:])
    target.write_text(build(json.loads(source.read_text(encoding="utf-8"))), encoding="utf-8")
