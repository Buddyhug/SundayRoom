"""Cross-platform SundayRoom palette checks, with no provider or network dependencies."""
import json
from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
ASSET = ROOT / "app/src/main/assets/room-themes.json"
THEMES = json.loads(ASSET.read_text(encoding="utf-8"))
DIVISIONS = {
    "NFC East": "DAL NYG PHI WAS",
    "NFC North": "CHI DET GB MIN",
    "NFC South": "ATL CAR NO TB",
    "NFC West": "ARI LAR SF SEA",
    "AFC East": "BUF MIA NE NYJ",
    "AFC North": "BAL CIN CLE PIT",
    "AFC South": "HOU IND JAX TEN",
    "AFC West": "DEN KC LV LAC",
}


def luminance(hex_value):
    channels = (int(hex_value[i:i + 2], 16) / 255 for i in (1, 3, 5))
    linear = (v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in channels)
    return sum(c * k for c, k in zip(linear, (0.2126, 0.7152, 0.0722)))


class RoomThemesTest(unittest.TestCase):
    def test_divisions_and_classic_default(self):
        self.assertEqual(THEMES[0]["id"], "classic")
        self.assertEqual(THEMES[1]["id"], "league")
        self.assertEqual(len(THEMES), 34)
        self.assertEqual(len({row["id"] for row in THEMES}), 34)
        self.assertEqual(len({row["name"] for row in THEMES}), 34)
        self.assertEqual(len({(row["primary"], row["secondary"]) for row in THEMES}), 34)
        for group, ids in DIVISIONS.items():
            self.assertCountEqual([r["id"] for r in THEMES if r["division"] == group], ids.split())

    def test_palette_and_control_contrast(self):
        for row in THEMES:
            with self.subTest(theme=row["id"]):
                for key in ("primary", "secondary", "accent", "background", "surface", "raised"):
                    self.assertRegex(row[key], r"^#[0-9A-F]{6}$")
                for layer in ("background", "surface", "raised"):
                    for ink in (row["accent"], "#F4F5ED", "#B6BDB4", "#D5FF66", "#D2BBFF", "#BFF65B", "#C9B9FF"):
                        self.assertGreaterEqual((luminance(ink)+.05) / (luminance(row[layer])+.05), 4.5)
                self.assertGreaterEqual((luminance(row["accent"])+.05) / (luminance("#090E18")+.05), 4.5)

    def test_offline_catalog_is_identical(self):
        html = (ROOT / "prototype/SundayRoom.html").read_text(encoding="utf-8")
        embedded = re.search(r'<script type="application/json" id="roomThemes">(.*?)</script>', html, re.S)
        self.assertIsNotNone(embedded)
        self.assertEqual(THEMES, json.loads(embedded[1]))
        spec = (ROOT / "apple-tv/project.yml").read_text(encoding="utf-8")
        self.assertIn("../app/src/main/assets/room-themes.json", spec)

    def test_applying_theme_does_not_replace_the_player(self):
        source = (ROOT / "app/src/main/java/com/sundayroom/app/MainActivity.kt").read_text(encoding="utf-8")
        for method in ("applyRoomTheme", "stylePlaybackControls", "repaintRoom"):
            block = source.split(f"private fun {method}(", 1)[1].split("\n    }", 1)[0]
            for action in ("buildUi(", "createPlayer(", "setMediaItem(", "playChannel(", "attachPlayer(", "prepare(", "release("):
                self.assertNotIn(action, block, method)
