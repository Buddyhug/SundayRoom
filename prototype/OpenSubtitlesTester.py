"""Run redacted OpenSubtitles acceptance checks without persisting credentials."""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Callable


DEFAULT_ENDPOINT = "https://api.opensubtitles.com/api/v1/subtitles"
MAX_RESPONSE_BYTES = 512 * 1024
MAX_FILE_ID = 2_147_483_647
SUPPORTED_LANGUAGES = {"en", "es", "nl"}
SENSITIVE_KEYS = {
    "api-key",
    "apikey",
    "authorization",
    "download",
    "download_link",
    "downloadlink",
    "password",
    "token",
    "url",
    "uri",
}


def _truthy(value: object) -> bool:
    if isinstance(value, bool):
        return value
    return str(value).strip().lower() in {"1", "true", "yes", "y"}


def _contains_unsafe_payload(value: object) -> bool:
    if isinstance(value, dict):
        for key, child in value.items():
            normalized = str(key).strip().lower().replace(" ", "_")
            if normalized in SENSITIVE_KEYS:
                return True
            if _contains_unsafe_payload(child):
                return True
    elif isinstance(value, list):
        return any(_contains_unsafe_payload(child) for child in value)
    elif isinstance(value, str):
        lowered = value.lower()
        return "https://" in lowered or "http://" in lowered
    return False


def _safe_summary(
    *,
    mode: str,
    ok: bool,
    candidate_count: int = 0,
    usable_file_count: int = 0,
    machine_translated_count: int = 0,
    duplicate_file_count: int = 0,
    languages: set[str] | None = None,
    error: str | None = None,
    http_status: int | None = None,
) -> dict:
    report = {
        "mode": mode,
        "ok": bool(ok),
        "candidate_count": candidate_count,
        "usable_file_count": usable_file_count,
        "machine_translated_count": machine_translated_count,
        "duplicate_file_count": duplicate_file_count,
        "languages": sorted(languages or set()),
        "redacted": True,
    }
    if error:
        report["error"] = error
    if http_status is not None:
        report["http_status"] = http_status
    return report


def summarize_response(payload: object, requested_language: str = "en", mode: str = "fixture") -> dict:
    """Validate only the bounded metadata needed by the Android adapter."""
    requested_language = requested_language.strip().lower()
    if requested_language not in SUPPORTED_LANGUAGES:
        return _safe_summary(mode=mode, ok=False, error="unsupported_language")
    if _contains_unsafe_payload(payload):
        return _safe_summary(mode=mode, ok=False, error="unsafe_payload_rejected")
    if not isinstance(payload, dict) or not isinstance(payload.get("data"), list):
        return _safe_summary(mode=mode, ok=False, error="invalid_response")

    candidate_count = 0
    usable_file_count = 0
    machine_translated_count = 0
    duplicate_file_count = 0
    languages: set[str] = set()
    file_ids: set[int] = set()

    for item in payload["data"]:
        if not isinstance(item, dict) or not isinstance(item.get("attributes"), dict):
            continue
        attributes = item["attributes"]
        language = str(attributes.get("language", "")).strip().lower()
        if language != requested_language:
            continue
        candidate_count += 1
        languages.add(language)
        machine_translated = any(
            _truthy(attributes.get(flag))
            for flag in ("machine_translated", "ai_translated", "auto_translation")
        )
        if machine_translated:
            machine_translated_count += 1
            continue
        files = attributes.get("files")
        if not isinstance(files, list):
            continue
        for subtitle_file in files:
            if not isinstance(subtitle_file, dict):
                continue
            file_id = subtitle_file.get("file_id")
            if not isinstance(file_id, int) or isinstance(file_id, bool):
                continue
            if not 0 < file_id <= MAX_FILE_ID:
                continue
            if file_id in file_ids:
                duplicate_file_count += 1
                continue
            file_ids.add(file_id)
            usable_file_count += 1

    return _safe_summary(
        mode=mode,
        ok=(
            candidate_count > 0
            and usable_file_count > 0
            and machine_translated_count < candidate_count
            and duplicate_file_count == 0
        ),
        candidate_count=candidate_count,
        usable_file_count=usable_file_count,
        machine_translated_count=machine_translated_count,
        duplicate_file_count=duplicate_file_count,
        languages=languages,
    )


def _read_bounded(response) -> bytes:
    body = response.read(MAX_RESPONSE_BYTES + 1)
    if len(body) > MAX_RESPONSE_BYTES:
        raise ValueError("response_too_large")
    return body


def fetch_live(
    api_key: str,
    title: str,
    language: str = "en",
    year: int | None = None,
    opener: Callable = urllib.request.urlopen,
) -> dict:
    """Run one bounded, read-only search; the key and query never enter the report."""
    if not api_key.strip():
        return _safe_summary(mode="live", ok=False, error="api_key_missing")
    if not title.strip():
        return _safe_summary(mode="live", ok=False, error="title_missing")
    if language.strip().lower() not in SUPPORTED_LANGUAGES:
        return _safe_summary(mode="live", ok=False, error="unsupported_language")
    if year is not None and not 1800 <= year <= 2200:
        return _safe_summary(mode="live", ok=False, error="invalid_year")

    query = {"languages": language.strip().lower(), "query": title.strip()}
    if year is not None:
        query["year"] = str(year)
    request = urllib.request.Request(
        f"{DEFAULT_ENDPOINT}?{urllib.parse.urlencode(query)}",
        headers={
            "Accept": "application/json",
            "Api-Key": api_key.strip(),
            "User-Agent": "SundayRoom/0.1",
        },
        method="GET",
    )
    try:
        with opener(request, timeout=15) as response:
            status = int(getattr(response, "status", 200))
            if status < 200 or status >= 300:
                return _safe_summary(mode="live", ok=False, error="http_error", http_status=status)
            payload = json.loads(_read_bounded(response).decode("utf-8"))
    except urllib.error.HTTPError as error:
        return _safe_summary(mode="live", ok=False, error="http_error", http_status=error.code)
    except urllib.error.URLError:
        return _safe_summary(mode="live", ok=False, error="network_error")
    except (UnicodeDecodeError, json.JSONDecodeError):
        return _safe_summary(mode="live", ok=False, error="invalid_response")
    except ValueError as error:
        return _safe_summary(mode="live", ok=False, error=str(error))
    except (OSError, TimeoutError):
        return _safe_summary(mode="live", ok=False, error="network_error")
    return summarize_response(payload, requested_language=language, mode="live")


def _read_api_key(args: argparse.Namespace) -> str:
    if args.api_key_stdin:
        return sys.stdin.read().strip()
    return os.environ.get(args.api_key_env, "").strip()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--fixture", type=Path, help="Local OpenSubtitles response fixture.")
    mode.add_argument("--live", action="store_true", help="Run one bounded read-only API search.")
    parser.add_argument("--language", choices=sorted(SUPPORTED_LANGUAGES), default="en")
    parser.add_argument("--title", help="Title for --live; never printed in the report.")
    parser.add_argument("--year", type=int, help="Optional release year for --live.")
    parser.add_argument("--api-key-env", default="OPENSUBTITLES_API_KEY", help="Environment variable for --live.")
    parser.add_argument("--api-key-stdin", action="store_true", help="Read the live key from stdin instead of an environment variable.")
    parser.add_argument("--json", action="store_true", help="Print compact machine-readable output.")
    args = parser.parse_args()

    try:
        if args.fixture:
            payload = json.loads(args.fixture.read_text(encoding="utf-8"))
            report = summarize_response(payload, requested_language=args.language)
        elif not args.title:
            report = _safe_summary(mode="live", ok=False, error="title_missing")
        else:
            report = fetch_live(_read_api_key(args), args.title, args.language, args.year)
    except (OSError, json.JSONDecodeError):
        report = _safe_summary(mode="fixture", ok=False, error="fixture_unreadable")

    print(json.dumps(report, separators=(",", ":") if args.json else None, sort_keys=True))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
