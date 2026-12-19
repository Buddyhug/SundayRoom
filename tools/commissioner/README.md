# Commissioner boards

Run `python tools/commissioner/build.py season.json commissioner.html`, then open
the generated HTML in your browser. It is self-contained, offline, and makes no
requests to a fantasy provider. Keep personal snapshots and generated boards
outside Git.

The input is a JSON object with optional `league` and `year`, `teams` rows
of [numeric ID, name, rank, record, points for, points against], and `games`
containing one array per finalized week. Each game row is [home ID, away ID,
home score, away score]. Supply 2–20 teams and 1–20 consecutive, fully scored
weeks; each team must appear exactly once per week. Standings are supplied by
the commissioner; scoring boards use the game rows, rounded to cents.

Choose awards, standings, results, all-play rankings, weekly award counts,
or guillotine. Guillotine starts at week 3 by default (editable), chops only
the lowest surviving team and pauses at a tie. All-play ranks by wins plus
half of ties; the award tally credits all tied high/low scores.

The optional ledger uses the $5-per-billable-move rule: enter confirmed counts,
payments received and prize offsets manually. It never infers fees from fantasy
transactions. Unconfirmed counts stay unknown. Numbers exist only in browser
memory, and the TV bundle excludes them unless expressly enabled. PNG and
copied text reflect the current board, including ledger entries if selected.

Save a PNG for league chat, copy recap text, or export JSON for the Shield's
Commissioner Boards import. Exports are checked against the TV import size
and row limits. Extremely large tied-score boards may exceed those limits;
use a smaller snapshot if necessary. No automatic publishing or live refresh.

### Update an already installed Shield board (no APK required)

Run `python tools/commissioner/install_board.py commissioner.json`
from a PC with ADB connected to your Shield. The helper checks the model and board bounds, and streams the new JSON
to private app storage. It refuses ambiguous device or package selection; use
`--serial` or `--adb` if needed, and `--package com.sundayroom.app.tv.preview`
when multiple SundayRoom packages are installed. This requires a debuggable SundayRoom build
which already contains the Commissioner screen. It does not install or
uninstall an app, start playback, or expose the board on shared device
storage. Close and reopen the Commissioner screen to see the update.

TV exports include the selected guillotine window plus valid week 3 and week 4 start options. The board chooser on Shield opens any imported page directly. Scores are snapshots, and tied eliminations require commissioner review.
