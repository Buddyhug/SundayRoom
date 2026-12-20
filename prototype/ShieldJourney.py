"""Run a credential-safe remote-control journey on a connected Shield."""
from __future__ import annotations

import argparse
import html
import json
import subprocess
import time
import xml.etree.ElementTree as ElementTree
from pathlib import Path


PACKAGE = "com.sundayroom.app"
REMOTE_XML = "/sdcard/sunday_room_journey.xml"
DEVICE_SERIAL = None
# The guide can now initialize provider, subtitle, and playback metadata on
# first entry. Keep the acceptance journey tolerant of that cold-start work.
GUIDE_TRANSITION_TIMEOUT = 45.0
LAUNCH_TIMEOUT = 60.0
UI_DUMP_ATTEMPTS = 10
UI_DUMP_RETRY_DELAY = 0.5
UI_DUMP_TIMEOUT = 8
LAUNCH_SETTLE_DELAY = 2.0


class JourneyError(RuntimeError):
    pass


def _run(adb: str, args: list[str], timeout: int = 20) -> subprocess.CompletedProcess[str]:
    command = [adb]
    if DEVICE_SERIAL:
        command.extend(["-s", DEVICE_SERIAL])
    command.extend(args)
    return subprocess.run(
        command,
        capture_output=True,
        text=True,
        timeout=timeout,
        check=False,
    )


def _nodes(adb: str) -> list[dict[str, str]]:
    read = None
    dump = None
    for _ in range(UI_DUMP_ATTEMPTS):
        _run(adb, ["shell", "rm", "-f", REMOTE_XML], timeout=10)
        dump = _run(
            adb,
            ["shell", "uiautomator", "dump", "--compressed", REMOTE_XML],
            timeout=UI_DUMP_TIMEOUT,
        )
        candidate = _run(adb, ["shell", "cat", REMOTE_XML], timeout=UI_DUMP_TIMEOUT)
        if dump.returncode == 0 and candidate.returncode == 0 and candidate.stdout.strip().startswith("<?xml"):
            read = candidate
            break
        time.sleep(UI_DUMP_RETRY_DELAY)
    if read is None:
        raise JourneyError("ui_dump_failed" if dump and dump.returncode != 0 else "ui_read_failed")
    try:
        root = ElementTree.fromstring(read.stdout)
    except ElementTree.ParseError as error:
        raise JourneyError("ui_parse_failed") from error
    result = []
    for node in root.iter("node"):
        attributes = node.attrib
        result.append(
            {
                "class": attributes.get("class", ""),
                "text": html.unescape(attributes.get("text", "")),
                "resource_id": attributes.get("resource-id", ""),
                "focused": attributes.get("focused", "false"),
                "clickable": attributes.get("clickable", "false"),
            }
        )
    return result


def _texts(nodes: list[dict[str, str]]) -> list[str]:
    return [node["text"] for node in nodes if node["text"]]


def _has(nodes: list[dict[str, str]], fragment: str) -> bool:
    return any(fragment in text for text in _texts(nodes))


def _focused(nodes: list[dict[str, str]]) -> dict[str, str] | None:
    return next((node for node in nodes if node["focused"] == "true"), None)


def _has_resource(nodes: list[dict[str, str]], resource_suffix: str) -> bool:
    return any(node["resource_id"].endswith(resource_suffix) for node in nodes)


def _guide_action_focused(nodes: list[dict[str, str]]) -> bool:
    focused = _focused(nodes)
    return bool(
        focused
        and (
            focused["resource_id"].endswith("shield_open_live_guide")
            or focused["text"] == "Open Live Guide"
        )
    )


def _player_focus(nodes: list[dict[str, str]]) -> bool:
    node = _focused(nodes)
    return bool(
        node
        and node["clickable"] == "true"
        and not node["text"]
        and (
            not node["resource_id"]
            or node["resource_id"].endswith("shield_broadcast_surface")
        )
    )


def _wait_for(adb: str, predicate, timeout: float = 45.0) -> list[dict[str, str]]:
    deadline = time.monotonic() + timeout
    last_dump_error = None
    while time.monotonic() < deadline:
        try:
            nodes = _nodes(adb)
        except JourneyError as error:
            last_dump_error = error
            time.sleep(UI_DUMP_RETRY_DELAY)
            continue
        if predicate(nodes):
            return nodes
        time.sleep(0.4)
    if last_dump_error is not None:
        raise JourneyError("ui_timeout") from last_dump_error
    raise JourneyError("ui_timeout")


def _press(adb: str, key: str, delay: float = 0.5) -> None:
    result = _run(adb, ["shell", "input", "keyevent", key])
    if result.returncode != 0:
        raise JourneyError("key_event_failed")
    time.sleep(delay)


def _launch(adb: str) -> list[dict[str, str]]:
    if _run(adb, ["get-state"], timeout=10).stdout.strip() != "device":
        raise JourneyError("shield_not_ready")
    _run(adb, ["shell", "am", "force-stop", PACKAGE], timeout=10)
    # Let Android finish tearing down the previous activity before relaunching
    # during repeated acceptance cycles.
    time.sleep(1.0)
    launched = _run(adb, ["shell", "am", "start", "-n", f"{PACKAGE}/.MainActivity"], timeout=15)
    if launched.returncode != 0:
        raise JourneyError("app_launch_failed")
    time.sleep(LAUNCH_SETTLE_DELAY)
    return _wait_for(
        adb,
        lambda nodes: _has(nodes, "Game Day")
        and _has(nodes, "Saquon Dis")
        and _player_focus(nodes),
        timeout=LAUNCH_TIMEOUT,
    )


def _expand(adb: str) -> list[dict[str, str]]:
    _press(adb, "KEYCODE_DPAD_CENTER")
    try:
        expanded = _wait_for(adb, lambda nodes: _has(nodes, "Broadcast expanded"))
    except JourneyError:
        # A relaunch can leave the first key event queued behind the initial
        # focus transaction. Retry once instead of failing the whole journey.
        _press(adb, "KEYCODE_DPAD_CENTER")
        expanded = _wait_for(adb, lambda nodes: _has(nodes, "Broadcast expanded"))
    expanded = _wait_for(adb, lambda nodes: _has(nodes, "BirdsFlyHigh"))
    # Repeated cold starts can leave focus on the card rather than the first
    # expanded-sidebar action even though expansion itself has completed.
    if not _guide_action_focused(expanded):
        _press(adb, "KEYCODE_DPAD_RIGHT", delay=0.25)
    return _wait_for(
        adb,
        _guide_action_focused,
        timeout=GUIDE_TRANSITION_TIMEOUT,
    )


def _open_guide(adb: str) -> list[dict[str, str]]:
    current = _nodes(adb)
    if _guide_action_focused(current):
        _press(adb, "KEYCODE_ENTER")
        return _wait_for(
            adb,
            lambda nodes: _has(nodes, "CHANNEL-BY-TIME"),
            timeout=GUIDE_TRANSITION_TIMEOUT,
        )
    for _ in range(4):
        _press(adb, "KEYCODE_DPAD_DOWN")
        if not _guide_action_focused(_nodes(adb)):
            continue
        for select_key in ("KEYCODE_DPAD_CENTER", "KEYCODE_ENTER"):
            _press(adb, select_key)
            try:
                return _wait_for(
                    adb,
                    lambda nodes: _has(nodes, "CHANNEL-BY-TIME"),
                    timeout=GUIDE_TRANSITION_TIMEOUT,
                )
            except JourneyError:
                continue
        break
    _press(adb, "KEYCODE_BACK")
    _wait_for(adb, lambda nodes: _has(nodes, "Game Day") and _player_focus(nodes))
    _press(adb, "KEYCODE_DPAD_RIGHT")
    _wait_for(adb, _guide_action_focused)
    _press(adb, "KEYCODE_ENTER")
    return _wait_for(adb, lambda nodes: _has(nodes, "CHANNEL-BY-TIME"))


def _is_guide_cell(text: str) -> bool:
    return text.startswith("No XMLTV data") or "\n" in text or "NOW  ·" in text or "NEXT  ·" in text


def _browse_and_select(adb: str) -> tuple[bool, bool]:
    initial = _wait_for(
        adb,
        lambda nodes: any(_is_guide_cell(text) for text in _texts(nodes)),
    )
    initial_focus = (_focused(initial) or {}).get("text", "")
    browse_seen = False
    selected = False
    for _ in range(20):
        _press(adb, "KEYCODE_DPAD_DOWN", delay=0.35)
        nodes = _nodes(adb)
        focused_text = (_focused(nodes) or {}).get("text", "")
        if _is_guide_cell(focused_text) and focused_text != initial_focus:
            browse_seen = (
                _has(nodes, "CHANNEL-BY-TIME")
                and not _has(nodes, "Connecting to")
                and not _has(nodes, "Tuned to ")
                and not _has(nodes, "Checking provider")
            )
            if browse_seen:
                _press(adb, "KEYCODE_DPAD_CENTER")
                time.sleep(1.0)
                after_select = _nodes(adb)
                provider_prompt = _has(after_select, "Provider connections are full")
                selected = provider_prompt or (
                    _has(after_select, "CHANNEL-BY-TIME")
                    and (_focused(after_select) or {}).get("text", "") != focused_text
                ) or (
                    _player_focus(after_select)
                    and not _has(after_select, "Connecting to")
                    and not _has(after_select, "Tuned to ")
                )
                if provider_prompt:
                    _press(adb, "KEYCODE_BACK")
                    _wait_for(
                        adb,
                        lambda current: _has(current, "CHANNEL-BY-TIME"),
                        timeout=GUIDE_TRANSITION_TIMEOUT,
                    )
                break
    return browse_seen, selected


def run_journey(adb: str, cycles: int = 5, serial: str | None = None) -> dict:
    if cycles < 1:
        raise ValueError("cycles must be positive")
    global DEVICE_SERIAL
    DEVICE_SERIAL = serial
    checks = []
    phase = "launch"
    try:
        nodes = _launch(adb)
        checks.append({"name": "launch_game_day", "ok": _has(nodes, "Game Day") and _has(nodes, "Saquon Dis")})
        for cycle in range(1, cycles + 1):
            phase = f"cycle_{cycle}_launch"
            if cycle > 1:
                _launch(adb)
            phase = f"cycle_{cycle}_expand"
            expanded = _expand(adb)
            checks.append(
                {
                    "name": f"cycle_{cycle}_expanded_sidebar",
                    "ok": _has(expanded, "Broadcast expanded")
                    and _has(expanded, "Saquon Dis")
                    and _has(expanded, "BirdsFlyHigh"),
                }
            )
            phase = f"cycle_{cycle}_open_guide"
            _open_guide(adb)
            phase = f"cycle_{cycle}_browse_and_select"
            browse_ok, select_ok = _browse_and_select(adb)
            checks.append({"name": f"cycle_{cycle}_guide_browse_no_retune", "ok": browse_ok})
            checks.append({"name": f"cycle_{cycle}_guide_select", "ok": select_ok})
            phase = f"cycle_{cycle}_back_to_expanded"
            _press(adb, "KEYCODE_BACK")
            expanded_return = _wait_for(
                adb,
                lambda current: _has(current, "Broadcast expanded")
                and _guide_action_focused(current),
            )
            checks.append(
                {
                    "name": f"cycle_{cycle}_guide_back_restores_expanded_focus",
                    "ok": _has(expanded_return, "Broadcast expanded")
                    and _guide_action_focused(expanded_return),
                }
            )
            phase = f"cycle_{cycle}_back_to_card"
            _press(adb, "KEYCODE_BACK")
            card = _wait_for(adb, lambda current: _has(current, "Game Day") and _player_focus(current))
            checks.append(
                {
                    "name": f"cycle_{cycle}_back_restores_card_focus",
                    "ok": _has(card, "Game Day") and _player_focus(card),
                }
            )
            checks.append(
                {
                    "name": f"cycle_{cycle}_player_surface_present",
                    "ok": _has_resource(card, "shield_broadcast_surface")
                    or _has_resource(card, "exo_content_frame"),
                }
            )
            if not select_ok:
                break
        ok = all(check["ok"] for check in checks) and len(checks) == 1 + cycles * 6
        return {"ok": ok, "cycles": cycles, "checks": checks, "redacted": True}
    except (JourneyError, OSError, subprocess.TimeoutExpired) as error:
        return {
            "ok": False,
            "cycles": cycles,
            "checks": checks,
            "error": (
                f"{phase}:{error}"
                if isinstance(error, JourneyError)
                else f"{phase}:{type(error).__name__}"
            ),
            "redacted": True,
        }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--cycles", type=int, default=5)
    parser.add_argument("--serial", help="ADB serial when more than one device is connected.")
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    report = run_journey(args.adb, args.cycles, args.serial)
    print(json.dumps(report, indent=None if args.json else 2, sort_keys=True))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
