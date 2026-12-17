import json
import subprocess
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

from OpenSubtitlesTester import fetch_live, summarize_response


FIXTURE = Path(__file__).with_name("opensubtitles_fixture.json")


class FakeResponse:
    status = 200

    def __init__(self, payload):
        self.payload = payload

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return False

    def read(self, _limit):
        return json.dumps(self.payload).encode("utf-8")


class OpenSubtitlesTesterTests(unittest.TestCase):
    def test_fixture_filters_machine_translation_and_keeps_language_boundary(self):
        report = summarize_response(json.loads(FIXTURE.read_text(encoding="utf-8")))
        self.assertTrue(report["ok"])
        self.assertEqual(2, report["candidate_count"])
        self.assertEqual(1, report["usable_file_count"])
        self.assertEqual(1, report["machine_translated_count"])
        self.assertEqual(["en"], report["languages"])

    def test_unsafe_payload_is_rejected_without_echoing_secret_fields(self):
        report = summarize_response({"data": [{"attributes": {"language": "en", "url": "https://secret.invalid"}}]})
        self.assertFalse(report["ok"])
        self.assertEqual("unsafe_payload_rejected", report["error"])
        self.assertNotIn("secret.invalid", json.dumps(report))
        self.assertTrue(report["redacted"])

    def test_live_request_uses_api_key_header_and_returns_redacted_counts(self):
        captured = {}

        def opener(request, timeout):
            captured["request"] = request
            captured["timeout"] = timeout
            return FakeResponse(json.loads(FIXTURE.read_text(encoding="utf-8")))

        report = fetch_live("session-secret", "Fixture title", year=2024, opener=opener)
        self.assertTrue(report["ok"])
        self.assertEqual("session-secret", captured["request"].get_header("Api-key"))
        self.assertEqual(15, captured["timeout"])
        encoded = json.dumps(report).lower()
        self.assertNotIn("session-secret", encoded)
        self.assertNotIn("fixture title", encoded)
        self.assertNotIn("api.opensubtitles.com", encoded)

    def test_cli_fixture_is_machine_readable_and_redacted(self):
        script = Path(__file__).with_name("OpenSubtitlesTester.py")
        result = subprocess.run(
            [sys.executable, str(script), "--fixture", str(FIXTURE), "--json"],
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(0, result.returncode)
        self.assertTrue(json.loads(result.stdout)["ok"])
        self.assertNotIn("fixture-english", result.stdout)
        self.assertNotIn("https://", result.stdout.lower())

    def test_live_key_is_not_read_when_title_is_missing(self):
        with patch.dict("os.environ", {"OPENSUBTITLES_API_KEY": "session-secret"}):
            script = Path(__file__).with_name("OpenSubtitlesTester.py")
            result = subprocess.run(
                [sys.executable, str(script), "--live", "--json"],
                check=False,
                capture_output=True,
                text=True,
            )
        self.assertNotEqual(0, result.returncode)
        self.assertEqual("title_missing", json.loads(result.stdout)["error"])
        self.assertNotIn("session-secret", result.stdout)


if __name__ == "__main__":
    unittest.main()
