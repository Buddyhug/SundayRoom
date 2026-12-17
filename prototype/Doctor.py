#!/usr/bin/env python3
"""Credential-safe diagnostics for Sunday Room fixtures and authorized streams."""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.parse import parse_qsl, urlsplit


SENSITIVE_QUERY_KEYS = {"password", "pass", "token", "access_token", "auth", "username", "user"}


def safe_host(value: str) -> str:
    parsed = urlsplit(value.strip())
    if parsed.scheme not in {"http", "https"} or not parsed.hostname:
        return "local-fixture"
    return parsed.hostname


def looks_credential_bearing(value: str) -> bool:
    parsed = urlsplit(value.strip())
    if parsed.username or parsed.password:
        return True
    if any(key.lower() in SENSITIVE_QUERY_KEYS for key, _ in parse_qsl(parsed.query, keep_blank_values=True)):
        return True
    segments = [segment for segment in parsed.path.split("/") if segment]
    return len(segments) >= 4 and segments[0].lower() in {"live", "movie", "series"}


def parse_m3u(path: Path) -> list[dict[str, str]]:
    channels: list[dict[str, str]] = []
    pending: dict[str, str] | None = None
    attribute_pattern = re.compile(r'([A-Za-z0-9_-]+)="([^"]*)"')
    for raw_line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        line = raw_line.strip()
        if not line:
            continue
        if line.upper().startswith("#EXTINF"):
            metadata = line.split(":", 1)[1] if ":" in line else ""
            comma = metadata.rfind(",")
            attributes = dict(attribute_pattern.findall(metadata[:comma] if comma >= 0 else metadata))
            name = metadata[comma + 1 :].strip() if comma >= 0 else "Unnamed channel"
            pending = {
                "id": attributes.get("tvg-id", "") or name,
                "name": attributes.get("tvg-name", "") or name,
                "group": attributes.get("group-title", "") or "Other",
            }
            continue
        if line.startswith("#") or pending is None:
            continue
        channels.append({**pending, "url": line})
        pending = None
    return channels


def parse_xmltv(path: Path) -> tuple[set[str], int]:
    root = ET.fromstring(path.read_text(encoding="utf-8-sig", errors="replace"))
    channel_ids = {node.get("id", "").strip() for node in root.findall("channel") if node.get("id", "").strip()}
    program_count = sum(1 for node in root.findall("programme") if node.get("channel", "").strip())
    return channel_ids, program_count


def playlist_report(m3u_path: Path, xmltv_path: Path | None = None) -> dict:
    channels = parse_m3u(m3u_path)
    urls = [channel["url"] for channel in channels]
    duplicate_urls = len(urls) - len(set(urls))
    blank_urls = sum(1 for url in urls if not url.strip())
    credential_bearing = sum(1 for url in urls if looks_credential_bearing(url))
    report = {
        "ok": blank_urls == 0 and duplicate_urls == 0,
        "channels": len(channels),
        "groups": sorted({channel["group"] for channel in channels}),
        "duplicate_urls": duplicate_urls,
        "blank_urls": blank_urls,
        "credential_bearing_urls": credential_bearing,
        "hosts": sorted({safe_host(url) for url in urls}),
    }
    if xmltv_path:
        guide_ids, program_count = parse_xmltv(xmltv_path)
        report["guide_channels"] = len(guide_ids)
        report["guide_programs"] = program_count
        report["unmatched_guide_ids"] = sorted(
            channel["id"] for channel in channels if channel["id"] not in guide_ids
        )
    return report


def stream_report(target: str, ffprobe: str = "ffprobe") -> tuple[int, dict]:
    executable = shutil.which(ffprobe) or ffprobe
    command = [
        executable,
        "-v",
        "error",
        "-show_entries",
        "format=format_name,duration:stream=index,codec_name,codec_type,width,height,channels",
        "-of",
        "json",
        "-i",
        target,
    ]
    try:
        result = subprocess.run(command, capture_output=True, text=True, timeout=30, check=False)
    except (OSError, subprocess.TimeoutExpired) as error:
        return 2, {"ok": False, "error": type(error).__name__}
    if result.returncode != 0:
        return 1, {"ok": False, "error": "ffprobe_failed", "target_host": safe_host(target)}
    try:
        payload = json.loads(result.stdout)
    except json.JSONDecodeError:
        return 1, {"ok": False, "error": "invalid_ffprobe_output", "target_host": safe_host(target)}
    return 0, {
        "ok": True,
        "target_host": safe_host(target),
        "format": payload.get("format", {}).get("format_name"),
        "duration": payload.get("format", {}).get("duration"),
        "streams": [
            {
                key: stream[key]
                for key in ("index", "codec_name", "codec_type", "width", "height", "channels")
                if key in stream
            }
            for stream in payload.get("streams", [])
        ],
    }


def shield_report(
    adb: str,
    serial: str | None = None,
    package: str = "com.sundayroom.app",
) -> tuple[int, dict]:
    adb_prefix = [adb, "-s", serial] if serial else [adb]
    try:
        state = subprocess.run([*adb_prefix, "get-state"], capture_output=True, text=True, timeout=10, check=False)
        if state.returncode != 0 or state.stdout.strip() != "device":
            return 2, {"ok": False, "error": "shield_not_ready", "state": state.stdout.strip() or "offline"}
        subprocess.run([*adb_prefix, "shell", "am", "force-stop", package], check=False, timeout=10)
        subprocess.run([*adb_prefix, "shell", "monkey", "-p", package, "1"], capture_output=True, timeout=15, check=False)
        dump = None
        ui = None
        for _ in range(5):
            time.sleep(1)
            dump = subprocess.run(
                [*adb_prefix, "shell", "uiautomator", "dump", "/sdcard/sunday_room_doctor.xml"],
                capture_output=True,
                timeout=15,
                check=False,
            )
            ui = subprocess.run(
                [*adb_prefix, "shell", "cat", "/sdcard/sunday_room_doctor.xml"],
                capture_output=True,
                text=True,
                timeout=15,
                check=False,
            )
            if package in ui.stdout and "Game Day" in ui.stdout:
                break
    except (OSError, subprocess.TimeoutExpired) as error:
        return 2, {"ok": False, "error": type(error).__name__}
    xml = ui.stdout if ui is not None else ""
    ok = dump is not None and dump.returncode == 0 and package in xml and "Game Day" in xml
    return (0 if ok else 1), {
        "ok": ok,
        "package_visible": package in xml,
        "game_day_visible": "Game Day" in xml,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    subparsers = parser.add_subparsers(dest="command", required=True)
    playlist = subparsers.add_parser("playlist")
    playlist.add_argument("m3u", type=Path)
    playlist.add_argument("--xmltv", type=Path)
    playlist.add_argument("--json", action="store_true")
    stream = subparsers.add_parser("stream")
    stream.add_argument("--url-stdin", action="store_true")
    stream.add_argument("--fixture", type=Path)
    stream.add_argument("--ffprobe", default="ffprobe")
    stream.add_argument("--json", action="store_true")
    shield = subparsers.add_parser("shield")
    shield.add_argument("--adb", default="adb")
    shield.add_argument("--serial", help="ADB serial when more than one device is connected.")
    shield.add_argument("--package", default="com.sundayroom.app", help="Installed app package to launch.")
    shield.add_argument("--json", action="store_true")
    args = parser.parse_args(argv)

    if args.command == "playlist":
        report = playlist_report(args.m3u, args.xmltv)
        code = 0 if report["ok"] else 1
    elif args.command == "stream":
        if bool(args.url_stdin) == bool(args.fixture):
            parser.error("stream requires exactly one of --url-stdin or --fixture")
        target = args.fixture.as_posix() if args.fixture else sys.stdin.read().strip()
        if not target:
            parser.error("stream target is empty")
        code, report = stream_report(target, args.ffprobe)
    else:
        code, report = shield_report(args.adb, args.serial, args.package)

    if args.json or args.command != "shield":
        print(json.dumps(report, indent=2, sort_keys=True))
    else:
        print("Shield OK" if report["ok"] else "Shield check failed")
    return code


if __name__ == "__main__":
    raise SystemExit(main())
