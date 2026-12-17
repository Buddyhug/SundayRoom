"""Run a redacted acceptance check against the local SundayRoom companion."""

from __future__ import annotations

import argparse
import json
import os
import secrets
import tempfile
import threading
from http.client import HTTPResponse
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import Request, build_opener


DEFAULT_ROOM_LINK = Path(os.environ.get("TEMP") or Path.home()) / "sundayroom-room-link.txt"


def parse_room_link(value: str) -> tuple[str, str]:
    """Return a credential-free base URL and the room token from a handoff URL."""
    parsed = urlsplit(value.strip())
    if parsed.scheme.lower() not in {"http", "https"}:
        raise ValueError("room link must use HTTP or HTTPS")
    if parsed.username or parsed.password or parsed.fragment or not parsed.hostname:
        raise ValueError("room link contains an unsafe authority or fragment")
    query = parse_qs(parsed.query, keep_blank_values=True)
    tokens = query.get("room", [])
    if len(tokens) != 1 or not tokens[0] or len(tokens[0]) > 128 or any(char.isspace() for char in tokens[0]):
        raise ValueError("room link must contain one bounded room token")
    if parsed.path not in {"", "/"}:
        raise ValueError("room link must point to the companion root")
    return f"{parsed.scheme.lower()}://{parsed.netloc}", tokens[0]


def read_room_link(path: Path) -> tuple[str, str]:
    """Read the root handoff URL without printing its token."""
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        try:
            return parse_room_link(line)
        except ValueError:
            continue
    raise ValueError("room-link handoff has no usable root URL")


def _request(
    opener,
    base_url: str,
    path: str,
    method: str = "GET",
    token: str | None = None,
    headers: dict[str, str] | None = None,
    payload: dict | None = None,
) -> tuple[int, object]:
    query = {"room": token} if token is not None else {}
    url = f"{base_url.rstrip('/')}{path}"
    if query:
        url += "?" + urlencode(query)
    body = None if payload is None else json.dumps(payload, separators=(",", ":")).encode("utf-8")
    request_headers = {"Accept": "application/json", **(headers or {})}
    if body is not None:
        request_headers["Content-Type"] = "application/json"
    request = Request(url, data=body, headers=request_headers, method=method)
    try:
        with opener.open(request, timeout=4) as response:
            return response.status, _decode_json(response)
    except HTTPError as error:
        # The report keeps only the status code. The response body may contain
        # implementation details or a room token and is intentionally ignored.
        return error.code, {}
    except (OSError, URLError):
        return 0, {}


def _decode_json(response: HTTPResponse) -> object:
    raw = response.read(64 * 1024)
    if not raw:
        return {}
    try:
        return json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError):
        return {}


def _check(checks: list[dict], name: str, ok: bool, status: int | None = None) -> None:
    item = {"name": name, "ok": bool(ok)}
    if status is not None:
        item["status"] = status
    checks.append(item)


def run_acceptance(base_url: str, room_token: str, opener=None) -> dict:
    """Exercise the complete metadata-only room and paired-device boundary."""
    opener = opener or build_opener()
    checks: list[dict] = []
    device_id = f"lan-acceptance-{secrets.token_hex(4)}"
    device_token: str | None = None
    pair_created = False

    status, health = _request(opener, base_url, "/healthz")
    _check(checks, "health_status", status == 200 and isinstance(health, dict) and health.get("status") == "ok", status)

    status, roadmap = _request(opener, base_url, "/api/roadmap")
    roadmap_text = json.dumps(roadmap, sort_keys=True)
    _check(
        checks,
        "roadmap_checkpoint",
        status == 200
        and isinstance(roadmap, dict)
        and roadmap.get("apiVersion") == "sundayroom.roadmap.v1"
        and room_token not in roadmap_text,
        status,
    )

    status, _ = _request(opener, base_url, "/api/state")
    _check(checks, "room_scope_required", status == 404, status)

    status, state = _request(opener, base_url, "/api/state", token=room_token)
    _check(
        checks,
        "room_state_read",
        status == 200 and isinstance(state, dict) and isinstance(state.get("playback"), dict),
        status,
    )

    initial_state = {"channel": "LAN acceptance", "isPlaying": True, "positionMs": 42_000}
    status, updated = _request(
        opener,
        base_url,
        "/api/state",
        method="POST",
        token=room_token,
        payload={"playback": initial_state},
    )
    _check(
        checks,
        "room_state_write",
        status == 200 and isinstance(updated, dict) and updated.get("playback") == initial_state,
        status,
    )

    status, catalog = _request(opener, base_url, "/api/catalog", token=room_token)
    catalog_text = json.dumps(catalog, sort_keys=True)
    catalog_lower = catalog_text.lower()
    _check(
        checks,
        "catalog_metadata_only",
        status == 200 and "playback_url" not in catalog_lower and "playbackurl" not in catalog_lower,
        status,
    )

    try:
        status, paired = _request(
            opener,
            base_url,
            "/api/devices/pair",
            method="POST",
            token=room_token,
            payload={"deviceId": device_id, "label": "LAN acceptance", "householdId": "default-household"},
        )
        pair_created = status == 201
        device_token = paired.get("deviceToken") if isinstance(paired, dict) else None
        _check(
            checks,
            "device_pairing",
            status == 201 and isinstance(device_token, str) and bool(device_token),
            status,
        )

        paired_headers = {"X-SundayRoom-Device": device_token or "invalid"}
        status, paired_state = _request(opener, base_url, "/api/state", headers=paired_headers)
        _check(
            checks,
            "paired_state_read",
            status == 200 and isinstance(paired_state, dict) and isinstance(paired_state.get("playback"), dict),
            status,
        )

        paired_update = {"channel": "LAN paired acceptance", "isPlaying": False, "positionMs": 43_000}
        status, paired_result = _request(
            opener,
            base_url,
            "/api/state",
            method="POST",
            headers=paired_headers,
            payload={"playback": paired_update},
        )
        _check(
            checks,
            "paired_state_write",
            status == 200 and isinstance(paired_result, dict) and paired_result.get("playback") == paired_update,
            status,
        )
    finally:
        if pair_created:
            status, _ = _request(
                opener,
                base_url,
                "/api/devices/revoke",
                method="POST",
                token=room_token,
                payload={"deviceId": device_id},
            )
            _check(checks, "device_revocation", status == 200, status)
        if device_token:
            status, _ = _request(
                opener,
                base_url,
                "/api/state",
                headers={"X-SundayRoom-Device": device_token},
            )
            _check(checks, "revoked_device_blocked", status == 404, status)

    return {
        "endpoint": base_url,
        "checks": checks,
        "check_count": len(checks),
        "passed": sum(item["ok"] for item in checks),
        "failed": sum(not item["ok"] for item in checks),
        "ok": all(item["ok"] for item in checks),
        "redacted": True,
    }


def _self_test() -> dict:
    import Start_Sunday_Room as app

    with tempfile.TemporaryDirectory(prefix="sundayroom-lan-") as directory:
        app.TOKEN = secrets.token_hex(16)
        app.store = app.CompanionStore(Path(directory) / "companion-state.json")
        app.sync_store = app.SyncStore(app.sync_state_path(Path(directory) / "companion-state.json"))
        app.events.clear()
        server = app.ThreadingHTTPServer(("127.0.0.1", 0), app.Handler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            return run_acceptance(f"http://127.0.0.1:{server.server_port}", app.TOKEN)
        finally:
            server.shutdown()
            server.server_close()
            thread.join(timeout=2)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", help="room URL copied from sundayroom-room-link.txt")
    parser.add_argument("--room-link-file", type=Path, default=DEFAULT_ROOM_LINK)
    parser.add_argument("--self-test", action="store_true", help="run against a temporary local companion")
    parser.add_argument("--json", action="store_true", help="print compact machine-readable output")
    args = parser.parse_args()

    try:
        if args.self_test:
            report = _self_test()
        else:
            base_url, token = parse_room_link(args.url) if args.url else read_room_link(args.room_link_file)
            report = run_acceptance(base_url, token)
    except (OSError, ValueError) as error:
        report = {
            "ok": False,
            "checks": [],
            "check_count": 0,
            "passed": 0,
            "failed": 1,
            "error": type(error).__name__,
            "redacted": True,
        }
    output = json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True)
    print(output)
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
