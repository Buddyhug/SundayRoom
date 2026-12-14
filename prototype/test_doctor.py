import json
import tempfile
import unittest
from pathlib import Path

from Doctor import looks_credential_bearing, playlist_report, safe_host


class DoctorTests(unittest.TestCase):
    def test_playlist_report_redacts_hosts_and_matches_xmltv(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            m3u = root / "sample.m3u"
            xmltv = root / "sample.xmltv"
            m3u.write_text(
                '#EXTM3U\n#EXTINF:-1 tvg-id="redzone" group-title="Sports",RedZone\n'
                'https://provider.invalid/live/user/password/7.m3u8\n',
                encoding="utf-8",
            )
            xmltv.write_text(
                '<tv><channel id="redzone"><display-name>RedZone</display-name></channel></tv>',
                encoding="utf-8",
            )
            report = playlist_report(m3u, xmltv)

        self.assertTrue(report["ok"])
        self.assertEqual(report["hosts"], ["provider.invalid"])
        self.assertEqual(report["unmatched_guide_ids"], [])
        self.assertEqual(report["credential_bearing_urls"], 1)
        self.assertNotIn("password", json.dumps(report))

    def test_sensitive_query_is_detected_without_echoing_value(self):
        value = "https://provider.invalid/live.m3u8?token=secret-value"
        self.assertTrue(looks_credential_bearing(value))
        self.assertEqual(safe_host(value), "provider.invalid")


if __name__ == "__main__":
    unittest.main()
