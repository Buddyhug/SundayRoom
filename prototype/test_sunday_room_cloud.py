"""Exercise the optional self-hosted cloud contract without provider data."""
import json
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from pathlib import Path

from SundayRoomCloud import CloudStore, Handler, ThreadingHTTPServer


class CloudContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.directory = tempfile.TemporaryDirectory()
        Handler.store = CloudStore(Path(cls.directory.name) / "cloud.sqlite3")
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.base = f"http://127.0.0.1:{cls.server.server_port}"

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=2)
        Handler.store.connection.close()
        cls.directory.cleanup()

    def request(self, method, path, value=None, token=None, household=None):
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        if household:
            headers["X-SundayRoom-Household"] = household
        request = urllib.request.Request(
            self.base + path,
            data=json.dumps(value).encode() if value is not None else None,
            headers=headers,
            method=method,
        )
        try:
            with urllib.request.urlopen(request, timeout=3) as response:
                return response.status, json.loads(response.read())
        except urllib.error.HTTPError as error:
            return error.code, json.loads(error.read())

    def register(self, suffix):
        return self.request("POST", "/api/v1/auth/register", {
            "email": f"cloud-{suffix}@example.test",
            "password": "test-password-123",
            "householdName": "Test Home",
        })

    def test_health_and_pairing_revocation(self):
        status, health = self.request("GET", "/healthz")
        self.assertEqual(status, 200)
        self.assertTrue(health["ok"])
        status, session = self.register("pairing")
        self.assertEqual(status, 201)
        status, paired = self.request("POST", "/api/v1/devices/pair", {
            "deviceId": "shield-test", "label": "Shield fixture",
        }, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertTrue(paired["paired"])
        device_token = paired["deviceToken"]
        status, device_view = self.request("GET", "/api/v1/households", token=device_token, household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(device_view["household"]["householdId"], session["householdId"])
        status, devices = self.request("GET", "/api/v1/devices", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertFalse(devices["devices"][0]["revoked"])
        change = {
            "apiVersion": "sundayroom.v1", "entityType": "FAVORITE", "entityId": "device-write",
            "profileId": "home", "version": {"revision": 1, "changedAtMs": 1, "deviceId": "shield-test"},
            "payload": '{"title":"Fixture"}', "deletedAtMs": None,
        }
        status, write = self.request("POST", "/api/v1/sync/push", {
            "profileId": "home", "changes": [change], "resets": [],
        }, device_token, session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(write["acknowledgedChanges"][0]["entityId"], "device-write")
        status, revoked = self.request("POST", "/api/v1/devices/revoke", {"deviceId": "shield-test"}, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertTrue(revoked["revoked"])
        status, denied = self.request("GET", "/api/v1/households", token=device_token, household=session["householdId"])
        self.assertEqual(status, 401)
        self.assertEqual(denied["error"], "unauthorized")
        status, queued_write = self.request("POST", "/api/v1/sync/push", {
            "profileId": "home", "changes": [change], "resets": [],
        }, device_token, session["householdId"])
        self.assertEqual(status, 401)

    def test_local_browser_cloud_preflight_is_non_credentialed_and_origin_bound(self):
        request = urllib.request.Request(
            self.base + "/api/v1/studio/state",
            headers={
                "Origin": "http://localhost:3000",
                "Access-Control-Request-Method": "POST",
                "Access-Control-Request-Headers": "authorization,content-type,x-sundayroom-household",
            },
            method="OPTIONS",
        )
        with urllib.request.urlopen(request, timeout=3) as response:
            self.assertEqual(response.status, 204)
            self.assertEqual(response.headers.get("Access-Control-Allow-Origin"), "http://localhost:3000")
            self.assertNotIn("Access-Control-Allow-Credentials", response.headers)
            self.assertIn("Authorization", response.headers.get("Access-Control-Allow-Headers", ""))

        rejected = urllib.request.Request(
            self.base + "/api/v1/studio/state",
            headers={"Origin": "https://public.example.test"},
            method="OPTIONS",
        )
        with urllib.request.urlopen(rejected, timeout=3) as response:
            self.assertIsNone(response.headers.get("Access-Control-Allow-Origin"))

    def test_rotation_profiles_logout_and_account_delete(self):
        _, session = self.register("lifecycle")
        status, rotated = self.request("POST", "/api/v1/auth/rotate", {}, token=session["token"])
        self.assertEqual(status, 200)
        status, denied = self.request("GET", "/api/v1/households", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 401)
        status, household = self.request("GET", "/api/v1/households", token=rotated["token"], household=rotated["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(len(household["profiles"]), 1)
        status, created = self.request("POST", "/api/v1/households/profiles", {
            "profileId": "guest", "name": "Guest",
        }, token=rotated["token"], household=rotated["householdId"])
        self.assertEqual(status, 201)
        self.assertTrue(created["created"])
        status, deleted = self.request("POST", "/api/v1/households/profiles/delete", {
            "profileId": "guest",
        }, token=rotated["token"], household=rotated["householdId"])
        self.assertEqual(status, 200)
        self.assertTrue(deleted["deleted"])
        status, last_profile = self.request("POST", "/api/v1/households/profiles/delete", {
            "profileId": "home",
        }, token=rotated["token"], household=rotated["householdId"])
        self.assertEqual(status, 400)
        self.assertEqual(last_profile["error"], "last_profile")
        status, logged_out = self.request("POST", "/api/v1/auth/logout", {}, token=rotated["token"])
        self.assertEqual(status, 200)
        self.assertTrue(logged_out["loggedOut"])
        _, deleted_session = self.register("delete-account")
        status, deleted_account = self.request("POST", "/api/v1/account/delete", {
            "confirmation": "DELETE",
        }, token=deleted_session["token"])
        self.assertEqual(status, 200)
        self.assertTrue(deleted_account["deleted"])
        status, denied_account = self.request("GET", "/api/v1/households", token=deleted_session["token"], household=deleted_session["householdId"])
        self.assertEqual(status, 401)

    def test_sync_is_deterministic_and_rejects_provider_payloads(self):
        _, session = self.register("sync")
        entity = {
            "apiVersion": "sundayroom.v1", "entityType": "FAVORITE", "entityId": "movie-1",
            "profileId": "home", "version": {"revision": 1, "changedAtMs": 10, "deviceId": "shield"},
            "payload": '{"title":"Fixture Movie"}', "deletedAtMs": None,
        }
        status, pushed = self.request("POST", "/api/v1/sync/push", {
            "profileId": "home", "changes": [entity], "resets": [],
        }, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(pushed["acknowledgedChanges"][0]["entityId"], "movie-1")
        status, pulled = self.request("POST", "/api/v1/sync/pull", {
            "profileId": "home", "cursor": 0,
        }, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(len(pulled["changes"]), 1)
        unsafe = dict(entity, payload='{"playbackUrl":"https://example.invalid/live"}')
        status, error = self.request("POST", "/api/v1/sync/push", {
            "profileId": "home", "changes": [unsafe], "resets": [],
        }, session["token"], session["householdId"])
        self.assertEqual(status, 400)
        self.assertEqual(error["error"], "")

    def test_profile_safe_channel_progress_and_reset_round_trip(self):
        _, session = self.register("profile-state")
        channel_payload = "sundayroom.v1|channel|" + json.dumps({
            "id": "channel:fixture",
            "name": "Sunday Favorites",
            "items": ["sr1:media:series:1", "sr1:media:movie:2"],
        }, separators=(",", ":")).encode().hex()
        changes = [
            {
                "apiVersion": "sundayroom.v1", "entityType": "CHANNEL_CUSTOMIZATION",
                "entityId": "channel:fixture", "profileId": "home",
                "version": {"revision": 1, "changedAtMs": 100, "deviceId": "browser"},
                "payload": channel_payload, "deletedAtMs": None,
            },
            {
                "apiVersion": "sundayroom.v1", "entityType": "WATCH_STATE",
                "entityId": "progress:sr1:media:series:1", "profileId": "home",
                "version": {"revision": 2, "changedAtMs": 101, "deviceId": "browser"},
                "payload": "sundayroom.v1|progress|sr1:media:series:1|2", "deletedAtMs": None,
            },
        ]
        status, pushed = self.request("POST", "/api/v1/sync/push", {
            "profileId": "home", "changes": changes, "resets": [{
                "profileId": "home", "scope": "WATCH_PROGRESS", "resetAtMs": 200,
                "issuedAtMs": 201, "deviceId": "browser",
            }],
        }, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(len(pushed["acknowledgedChanges"]), 2)
        self.assertEqual(pushed["acknowledgedResets"][0]["scope"], "WATCH_PROGRESS")
        status, pulled = self.request("POST", "/api/v1/sync/pull", {
            "profileId": "home", "cursor": 0,
        }, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual({item["entityType"] for item in pulled["changes"]}, {"CHANNEL_CUSTOMIZATION", "WATCH_STATE"})
        self.assertEqual(pulled["resets"][0]["scope"], "WATCH_PROGRESS")
        self.assertTrue(all("://" not in item["payload"] for item in pulled["changes"]))

    def test_backup_stores_only_encrypted_envelope(self):
        _, session = self.register("backup")
        backup = {
            "backupId": "backup-1", "algorithm": "AES-256-GCM", "keyRef": "device-key-1",
            "ciphertextBase64": "A" * 40, "createdAtMs": 123,
        }
        status, saved = self.request("POST", "/api/v1/backups", backup, session["token"], session["householdId"])
        self.assertEqual(status, 201)
        self.assertTrue(saved["stored"])
        status, listed = self.request("GET", "/api/v1/backups", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertNotIn("ciphertextBase64", listed["backups"][0])
        status, downloaded = self.request("GET", "/api/v1/backups/backup-1", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(downloaded["algorithm"], "AES-256-GCM")

    def test_studio_state_is_versioned_restorable_and_credential_safe(self):
        _, session = self.register("studio")
        first = {
            "apiVersion": "sundayroom.v1",
            "rules": [{"id": "sports", "name": "Sports", "rules": {
                "search": "redzone", "group": "Sports", "language": "english", "subtitles": "english",
                "sort": "favorite", "source": "provider-a", "excludeAdult": True, "dedupe": True, "favoritesOnly": True,
            }}],
            "customizations": [{"contentId": "sr1:channel:provider-a:redzone", "name": "Sunday Room RedZone",
                "group": "Sunday Sports", "guideChannelId": "redzone", "hidden": False, "favorite": True,
                "logoUrl": "https://cdn.example.test/logo.png"}],
            "sourceHealth": {"provider-a": "healthy"},
        }
        status, published = self.request("POST", "/api/v1/studio/state", {**first, "expectedRevision": 0}, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(published["revision"], 1)
        status, current = self.request("GET", "/api/v1/studio/state", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(current["customizations"][0]["name"], "Sunday Room RedZone")
        status, conflict = self.request("POST", "/api/v1/studio/state", {**first, "expectedRevision": 0}, session["token"], session["householdId"])
        self.assertEqual(status, 409)
        self.assertEqual(conflict["currentRevision"], 1)
        second = {**first, "rules": [], "expectedRevision": 1}
        status, published_again = self.request("POST", "/api/v1/studio/state", second, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(published_again["revision"], 2)
        status, history = self.request("GET", "/api/v1/studio/state/history", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual([item["revision"] for item in history["history"]], [1])
        status, restored = self.request("POST", "/api/v1/studio/state/restore", {"revision": 1, "expectedRevision": 2}, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(restored["revision"], 3)
        self.assertEqual(restored["rules"][0]["name"], "Sports")
        unsafe = {**first, "expectedRevision": 3, "customizations": [{**first["customizations"][0], "contentId": "https://provider.example/live"}]}
        status, error = self.request("POST", "/api/v1/studio/state", unsafe, session["token"], session["householdId"])
        self.assertEqual(status, 400)
        self.assertIn(error["error"], {"unsafe_studio_state", "invalid_studio_state"})

    def test_catalog_is_versioned_restorable_and_rejects_playback_urls(self):
        _, session = self.register("catalog")
        first = {
            "apiVersion": "sundayroom.v1", "sourceRevision": "source-a", "fetchedAtMs": 10,
            "channels": [{
                "providerId": "provider-a", "sourceId": "channel-1", "name": "RedZone",
                "group": "Sports", "logoUrl": "https://cdn.example.test/redzone.png",
                "guideChannelId": "redzone", "language": "en", "hasEnglishSubtitles": True, "isAdult": False,
            }],
        }
        status, published = self.request("POST", "/api/v1/catalog", {**first, "expectedRevision": 0}, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(published["revision"], 1)
        status, current = self.request("GET", "/api/v1/catalog", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(current["channels"][0]["contentId"], "sr1:channel:provider-a:channel-1")
        status, conflict = self.request("POST", "/api/v1/catalog", {**first, "expectedRevision": 0}, session["token"], session["householdId"])
        self.assertEqual(status, 409)
        self.assertEqual(conflict["currentRevision"], 1)
        second = {**first, "sourceRevision": "source-b", "fetchedAtMs": 20, "channels": [{**first["channels"][0], "name": "RedZone Updated"}], "expectedRevision": 1}
        status, published_again = self.request("POST", "/api/v1/catalog", second, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(published_again["revision"], 2)
        status, history = self.request("GET", "/api/v1/catalog/history", token=session["token"], household=session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual([item["revision"] for item in history["history"]], [1])
        status, restored = self.request("POST", "/api/v1/catalog/restore", {
            "revision": 1, "expectedRevision": 2,
        }, session["token"], session["householdId"])
        self.assertEqual(status, 200)
        self.assertEqual(restored["revision"], 3)
        self.assertEqual(restored["channels"][0]["name"], "RedZone")
        unsafe = {**first, "expectedRevision": 3, "channels": [{**first["channels"][0], "sourceId": "https://provider.example/live"}]}
        status, error = self.request("POST", "/api/v1/catalog", unsafe, session["token"], session["householdId"])
        self.assertEqual(status, 400)
        self.assertIn(error["error"], {"unsafe_catalog", "invalid_catalog"})


if __name__ == "__main__":
    unittest.main()
