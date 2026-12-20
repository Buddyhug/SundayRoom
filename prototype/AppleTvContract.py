"""Validate the credential-safe native Apple TV source contract."""
import argparse
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def _check(name: str, ok: bool) -> dict:
    return {"name": name, "ok": ok}


def source_checks(root: Path = ROOT) -> list[dict]:
    spec = (root / "apple-tv" / "project.yml").read_text(encoding="utf-8")
    game_day = (root / "apple-tv" / "SundayRoomTV" / "GameDayView.swift").read_text(encoding="utf-8")
    guide = (root / "apple-tv" / "SundayRoomTV" / "GuideState.swift").read_text(encoding="utf-8")
    return [
        _check("apple_tv_platform", "platform: tvOS" in spec),
        _check("apple_tv_bundle_identifier", "PRODUCT_BUNDLE_IDENTIFIER: com.sundayroom.tv" in spec),
        _check("apple_tv_avplayer", "let player = AVPlayer()" in game_day),
        _check("apple_tv_single_player_owner", game_day.count("@StateObject private var playback = GameDayPlayer()") == 1),
        _check("apple_tv_expanded_surface", ".fullScreenCover(isPresented: $showingPlayer" in game_day),
        _check("apple_tv_expanded_matchup_sidebar", "private var expandedMatchupSidebar: some View" in game_day and "matchupTeam(\"Your team\"" in game_day and "matchupTeam(\"Opponent\"" in game_day),
        _check("apple_tv_expanded_player_reuses_owner", "VideoPlayer(player: playback.player)" in game_day and "showingPlayer = false" in game_day),
        _check("apple_tv_native_caption_selection", "mediaSelectionGroup(forMediaCharacteristic: .legible)" in game_day and "item.select(group.options[index], in: group)" in game_day and ".sheet(isPresented: $showingCaptions)" in game_day),
        _check("apple_tv_remote_back", ".onExitCommand" in game_day),
        _check("apple_tv_guide_selection_state", "mutating func select(_ id: String) -> GuideSelection" in guide),
        _check("apple_tv_guide_no_retune_browse", "guard let url = channel.streamURL" in guide and "if playingID == id" in guide),
        _check("apple_tv_m3u_source", (root / "apple-tv" / "SundayRoomTV" / "M3UPlaylist.swift").is_file()),
        _check("apple_tv_xmltv_source", (root / "apple-tv" / "SundayRoomTV" / "XMLTVGuide.swift").is_file()),
    ]


def run_contract(root: Path = ROOT) -> dict:
    checks = source_checks(root)
    return {"ok": all(check["ok"] for check in checks), "checks": checks, "redacted": True}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=ROOT)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    report = run_contract(args.repo)
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
