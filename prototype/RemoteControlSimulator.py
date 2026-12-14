"""Exercise the Shield Game Day remote-navigation contract without provider data."""
import argparse
import json
from dataclasses import dataclass, field
from pathlib import Path


class RemoteControlError(ValueError):
    pass


@dataclass
class RemoteControlState:
    screen: str = "game_day"
    focus: str = "broadcast_card"
    current_channel: str | None = None
    player_id: str = "media3-player-1"
    provider_connections: int = 0
    retunes: int = 0
    layout_changes: int = 0
    playing: bool = False
    events: list[str] = field(default_factory=list)

    def apply(self, event: str, value: str | None = None) -> None:
        if event == "select_channel":
            if not value:
                raise RemoteControlError("select_channel requires a channel label")
            if self.current_channel != value:
                self.current_channel = value
                self.retunes += 1
                self.provider_connections = 1
                self.playing = True
            self.screen = "expanded"
            self.focus = "expanded_root"
        elif event == "expand":
            self._require_playing()
            if self.screen != "game_day":
                raise RemoteControlError("expand requires the Game Day card")
            self.screen = "expanded"
            self.focus = "expanded_root"
            self.layout_changes += 1
        elif event == "guide":
            self._require_playing()
            if self.screen != "expanded":
                raise RemoteControlError("guide requires the expanded broadcast")
            self.screen = "guide"
            self.focus = f"guide:{self.current_channel}"
            self.layout_changes += 1
        elif event == "browse":
            self._require_playing()
            if self.screen != "guide" or not value:
                raise RemoteControlError("browse requires a guide channel")
            self.focus = f"guide:{value}"
        elif event == "select_guide":
            self._require_playing()
            if self.screen != "guide" or not value:
                raise RemoteControlError("select_guide requires a guide channel")
            if self.current_channel != value:
                self.current_channel = value
                self.retunes += 1
                self.provider_connections = 1
            self.screen = "expanded"
            self.focus = "expanded_root"
        elif event == "back":
            if self.screen not in {"expanded", "guide"}:
                raise RemoteControlError("back requires the expanded broadcast or guide")
            self.screen = "game_day"
            self.focus = "broadcast_card"
            self.layout_changes += 1
        else:
            raise RemoteControlError(f"unknown event: {event}")
        self.events.append(event if value is None else f"{event}:{value}")
        self.assert_invariants()

    def _require_playing(self) -> None:
        if not self.playing or self.current_channel is None:
            raise RemoteControlError("a channel must be playing first")

    def assert_invariants(self) -> None:
        if self.player_id != "media3-player-1":
            raise RemoteControlError("the Media3 player identity changed")
        if self.playing and self.provider_connections != 1:
            raise RemoteControlError("layout navigation created more than one provider connection")
        if self.screen == "game_day" and self.focus != "broadcast_card":
            raise RemoteControlError("Game Day did not restore broadcast-card focus")


def run_acceptance(repeat: int = 5) -> dict:
    if repeat < 1 or repeat > 50:
        raise RemoteControlError("repeat must be between 1 and 50")
    state = RemoteControlState()
    state.apply("select_channel", "sample-redzone")
    state.apply("back")
    player_id = state.player_id
    initial_retunes = state.retunes
    initial_channel = state.current_channel
    browse_preserved = True
    for _ in range(repeat):
        state.apply("expand")
        state.apply("guide")
        state.apply("browse", "sample-giants")
        browse_preserved = browse_preserved and state.current_channel == initial_channel and state.retunes == initial_retunes
        state.apply("back")
    state.apply("expand")
    state.apply("guide")
    state.apply("browse", "sample-giants")
    state.apply("select_guide", "sample-giants")
    selected_channel = state.current_channel == "sample-giants" and state.retunes == initial_retunes + 1
    state.apply("back")
    return {
        "ok": browse_preserved and selected_channel and state.player_id == player_id and state.provider_connections == 1 and state.focus == "broadcast_card",
        "cycles": repeat,
        "browse_preserved_channel": browse_preserved,
        "select_tuned_channel": selected_channel,
        "player_identity_preserved": state.player_id == player_id,
        "provider_connections": state.provider_connections,
        "retunes": state.retunes,
        "final_screen": state.screen,
        "final_focus": state.focus,
        "event_count": len(state.events),
    }


def run_events(events: list[dict]) -> dict:
    state = RemoteControlState()
    for item in events:
        if not isinstance(item, dict) or not isinstance(item.get("event"), str):
            raise RemoteControlError("each event must contain an event name")
        state.apply(item["event"], item.get("value"))
    return {
        "ok": True,
        "event_count": len(state.events),
        "screen": state.screen,
        "focus": state.focus,
        "channel": state.current_channel,
        "player_identity_preserved": state.player_id == "media3-player-1",
        "provider_connections": state.provider_connections,
        "retunes": state.retunes,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Run the credential-safe Sunday Room remote-control simulator.")
    parser.add_argument("--repeat", type=int, default=5, help="Number of card/full-screen/guide/back cycles.")
    parser.add_argument("--events", type=Path, help="JSON list of {event, value} fixture events.")
    parser.add_argument("--json", action="store_true", help="Print a machine-readable report.")
    args = parser.parse_args()
    try:
        report = run_events(json.loads(args.events.read_text(encoding="utf-8"))) if args.events else run_acceptance(args.repeat)
    except (OSError, json.JSONDecodeError, RemoteControlError) as error:
        report = {"ok": False, "error": str(error)}
    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report.get("ok") else 1


if __name__ == "__main__":
    raise SystemExit(main())
