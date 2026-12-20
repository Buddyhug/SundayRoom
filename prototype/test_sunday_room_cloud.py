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


if __name__ == "__main__":
    unittest.main()
