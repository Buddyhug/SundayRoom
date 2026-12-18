import tempfile
import threading
import unittest
from pathlib import Path

import CompanionLanAcceptance as acceptance
import Start_Sunday_Room as app


class CompanionLanAcceptanceTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.previous_token = app.TOKEN
        cls.previous_store = app.store
        cls.previous_sync_store = app.sync_store
        cls.tempdir = tempfile.TemporaryDirectory(prefix="sundayroom-lan-test-")
        app.TOKEN = "acceptance-room-token"
        state_path = Path(cls.tempdir.name) / "companion-state.json"
        app.store = app.CompanionStore(state_path)
        app.sync_store = app.SyncStore(app.sync_state_path(state_path))
        app.events.clear()
        cls.server = app.ThreadingHTTPServer(("127.0.0.1", 0), app.Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=2)
        app.TOKEN = cls.previous_token
        app.store = cls.previous_store
        app.sync_store = cls.previous_sync_store
        cls.tempdir.cleanup()

    def test_acceptance_covers_room_pairing_and_revocation_without_leaking_tokens(self):
        report = acceptance.run_acceptance(
            f"http://127.0.0.1:{self.server.server_port}",
            app.TOKEN,
        )

        self.assertTrue(report["ok"], report)
        self.assertEqual(report["check_count"], report["passed"])
        self.assertTrue(report["redacted"])
        self.assertNotIn(app.TOKEN, str(report))
        self.assertNotIn("deviceToken", str(report))

    def test_parser_rejects_studio_links_and_credentials(self):
        with self.assertRaises(ValueError):
            acceptance.parse_room_link("http://127.0.0.1:57095/studio?room=abc")
        with self.assertRaises(ValueError):
            acceptance.parse_room_link("http://user:password@127.0.0.1:57095/?room=abc")
