"""python build.py season.json output.html

Supply a 14-week season snapshot with teams [[numeric id, name, rank, record,
points for, points against], ...] in rank order and games as an array of 14
weekly arrays of [home id, away id, home score, away score]. Keep actual
league snapshots outside version control. Edit the headline before export.
"""
import json
from pathlib import Path
import sys

if __name__ == "__main__":
    source, target = map(Path, sys.argv[1:])
    data = json.loads(source.read_text(encoding="utf-8"))
    if len(data["games"]) != 14 or not data["teams"]:
        raise ValueError("Expected teams and 14 finalized weeks")
    template = Path(__file__).with_name("board.html.in").read_text(encoding="utf-8")
    Path(target).write_text(template.replace("DATAHERE", json.dumps(data).replace("<", r"\u003c")), encoding="utf-8")
