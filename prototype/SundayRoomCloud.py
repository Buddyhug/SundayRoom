"""Optional self-hosted metadata cloud for SundayRoom.

This service stores account, household, device, sync metadata, and already-encrypted
backup envelopes. It deliberately rejects provider URLs and credentials.
"""
import argparse
import base64
import hashlib
import hmac
import json
import re
import secrets
import sqlite3
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse

from SyncService import SyncServiceError, _merge_reset, _normalize_entity, _normalize_reset, merge_entity


API_VERSION = "sundayroom.v1"
SESSION_MS = 30 * 24 * 60 * 60 * 1000
MAX_BODY = 512 * 1024
EMAIL = re.compile(r"^[^@\s]{1,120}@[^@\s]{1,120}$")


class CloudError(ValueError):
    pass


def now_ms():
    return int(time.time() * 1000)


def required(value, name, limit=160):
    if not isinstance(value, str) or not value.strip() or len(value.strip()) > limit:
        raise CloudError(f"invalid_{name}")
    return value.strip()


def password_hash(password, salt=None):
    if not isinstance(password, str) or len(password) < 12 or len(password) > 256:
        raise CloudError("invalid_password")
    salt = salt or secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt, 120_000)
    return salt.hex(), digest.hex()


def backup_envelope(value):
    if not isinstance(value, dict):
        raise CloudError("invalid_backup")
    backup_id = required(value.get("backupId"), "backup_id", 100)
    algorithm = required(value.get("algorithm"), "algorithm", 40)
    key_ref = required(value.get("keyRef"), "key_ref", 160)
    ciphertext = required(value.get("ciphertextBase64"), "ciphertext", MAX_BODY)
    if algorithm != "AES-256-GCM" or not re.fullmatch(r"[A-Za-z0-9+/=_-]{32,}", ciphertext):
        raise CloudError("invalid_backup")
    try:
        base64.b64decode(ciphertext + "===", validate=False)
    except ValueError as error:
        raise CloudError("invalid_backup") from error
    created = value.get("createdAtMs", now_ms())
    if isinstance(created, bool) or not isinstance(created, int) or created < 0:
        raise CloudError("invalid_backup")
    return {"backupId": backup_id, "algorithm": algorithm, "keyRef": key_ref,
            "ciphertextBase64": ciphertext, "createdAtMs": created}


def error_status(error):
    value = str(error)
    if value == "unauthorized":
        return 401
    if value == "forbidden":
        return 403
    if value.endswith("_not_found") or value == "not_found":
        return 404
    if value.endswith("_exists"):
        return 409
    return 400


class CloudStore:
    def __init__(self, path):
        self.path = str(path)
        self.lock = threading.RLock()
        self.connection = sqlite3.connect(self.path, check_same_thread=False)
        self.connection.row_factory = sqlite3.Row
        self._schema()

    def _schema(self):
        with self.lock, self.connection:
            self.connection.executescript("""
                CREATE TABLE IF NOT EXISTS accounts (
                    id TEXT PRIMARY KEY, email TEXT UNIQUE NOT NULL, salt TEXT NOT NULL,
                    password_hash TEXT NOT NULL, created_ms INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS households (
                    id TEXT PRIMARY KEY, account_id TEXT NOT NULL, name TEXT NOT NULL,
                    created_ms INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS profiles (
                    id TEXT NOT NULL, household_id TEXT NOT NULL, name TEXT NOT NULL,
                    created_ms INTEGER NOT NULL, PRIMARY KEY (household_id, id)
                );
                CREATE TABLE IF NOT EXISTS devices (
                    id TEXT PRIMARY KEY, household_id TEXT NOT NULL, label TEXT NOT NULL,
                    revoked INTEGER NOT NULL DEFAULT 0, created_ms INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS sessions (
                    token TEXT PRIMARY KEY, account_id TEXT NOT NULL, expires_ms INTEGER NOT NULL,
                    device_id TEXT
                );
                CREATE TABLE IF NOT EXISTS entities (
                    household_id TEXT NOT NULL, profile_id TEXT NOT NULL, entity_key TEXT NOT NULL,
                    value TEXT NOT NULL, PRIMARY KEY (household_id, profile_id, entity_key)
                );
                CREATE TABLE IF NOT EXISTS resets (
                    household_id TEXT NOT NULL, profile_id TEXT NOT NULL, scope TEXT NOT NULL,
                    value TEXT NOT NULL, PRIMARY KEY (household_id, profile_id, scope)
                );
                CREATE TABLE IF NOT EXISTS events (
                    sequence INTEGER PRIMARY KEY AUTOINCREMENT, household_id TEXT NOT NULL,
                    profile_id TEXT NOT NULL, kind TEXT NOT NULL, value TEXT NOT NULL
                );
                CREATE TABLE IF NOT EXISTS backups (
                    household_id TEXT NOT NULL, backup_id TEXT NOT NULL, algorithm TEXT NOT NULL,
                    key_ref TEXT NOT NULL, ciphertext TEXT NOT NULL, created_ms INTEGER NOT NULL,
                    PRIMARY KEY (household_id, backup_id)
                );
            """)
            session_columns = {row["name"] for row in self.connection.execute("PRAGMA table_info(sessions)")}
            if "device_id" not in session_columns:
                self.connection.execute("ALTER TABLE sessions ADD COLUMN device_id TEXT")

    def _session_context(self, token):
        row = self.connection.execute(
            "SELECT account_id, device_id FROM sessions WHERE token = ? AND expires_ms > ?",
            (token, now_ms()),
        ).fetchone()
        if not row:
            raise CloudError("unauthorized")
        return row["account_id"], row["device_id"]

    def _session_account(self, token):
        return self._session_context(token)[0]

    def register(self, email, password, household_name="Home"):
        email = required(email, "email", 240).lower()
        if not EMAIL.fullmatch(email):
            raise CloudError("invalid_email")
        salt, digest = password_hash(password)
        account_id = secrets.token_urlsafe(12)
        household_id = secrets.token_urlsafe(12)
        with self.lock, self.connection:
            try:
                self.connection.execute(
                    "INSERT INTO accounts VALUES (?, ?, ?, ?, ?)",
                    (account_id, email, salt, digest, now_ms()),
                )
            except sqlite3.IntegrityError as error:
                raise CloudError("account_exists") from error
            self.connection.execute(
                "INSERT INTO households VALUES (?, ?, ?, ?)",
                (household_id, account_id, required(household_name, "household", 100), now_ms()),
            )
            self.connection.execute(
                "INSERT INTO profiles VALUES (?, ?, ?, ?)",
                ("home", household_id, "Home", now_ms()),
            )
        return self._session(account_id, household_id)

    def login(self, email, password):
        if not isinstance(email, str) or not isinstance(password, str):
            raise CloudError("unauthorized")
        with self.lock:
            row = self.connection.execute("SELECT * FROM accounts WHERE email = ?", (email.lower(),)).fetchone()
            if not row:
                raise CloudError("unauthorized")
            salt = bytes.fromhex(row["salt"])
            digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt, 120_000).hex()
            if not hmac.compare_digest(digest, row["password_hash"]):
                raise CloudError("unauthorized")
            household = self.connection.execute(
                "SELECT id FROM households WHERE account_id = ? ORDER BY created_ms LIMIT 1", (row["id"],)
            ).fetchone()
            return self._session(row["id"], household["id"] if household else None)

    def _session(self, account_id, household_id, device_id=None):
        token = secrets.token_urlsafe(32)
        with self.lock, self.connection:
            self.connection.execute("INSERT INTO sessions VALUES (?, ?, ?, ?)", (token, account_id, now_ms() + SESSION_MS, device_id))
        return {"apiVersion": API_VERSION, "token": token, "householdId": household_id}

    def rotate(self, token):
        with self.lock:
            account_id, device_id = self._session_context(token)
            row = self.connection.execute(
                "SELECT id FROM households WHERE account_id = ? ORDER BY created_ms LIMIT 1", (account_id,)
            ).fetchone()
            self.connection.execute("DELETE FROM sessions WHERE token = ?", (token,))
            return self._session(account_id, row["id"] if row else None, device_id)

    def logout(self, token):
        with self.lock, self.connection:
            self.connection.execute("DELETE FROM sessions WHERE token = ?", (token,))
        return {"apiVersion": API_VERSION, "loggedOut": True}

    def delete_account(self, token, confirmation):
        if confirmation != "DELETE":
            raise CloudError("confirmation_required")
        with self.lock, self.connection:
            account_id, _ = self._session_context(token)
            households = [row["id"] for row in self.connection.execute(
                "SELECT id FROM households WHERE account_id = ?", (account_id,)
            ).fetchall()]
            for household_id in households:
                for table in ("profiles", "devices", "entities", "resets", "events", "backups"):
                    self.connection.execute(f"DELETE FROM {table} WHERE household_id = ?", (household_id,))
                self.connection.execute("DELETE FROM households WHERE id = ?", (household_id,))
            self.connection.execute("DELETE FROM sessions WHERE account_id = ?", (account_id,))
            self.connection.execute("DELETE FROM accounts WHERE id = ?", (account_id,))
        return {"apiVersion": API_VERSION, "deleted": True}

    def household_allowed(self, token, household_id):
        household_id = required(household_id, "household_id", 100)
        with self.lock:
            account_id, device_id = self._session_context(token)
            row = self.connection.execute(
                "SELECT 1 FROM households WHERE id = ? AND account_id = ?", (household_id, account_id)
            ).fetchone()
            if not row:
                raise CloudError("forbidden")
            if device_id:
                device = self.connection.execute(
                    "SELECT 1 FROM devices WHERE id = ? AND household_id = ? AND revoked = 0",
                    (device_id, household_id),
                ).fetchone()
                if not device:
                    raise CloudError("forbidden")
        return household_id

    def devices(self, token, household_id):
        household_id = self.household_allowed(token, household_id)
        rows = self.connection.execute(
            "SELECT id, label, revoked, created_ms FROM devices WHERE household_id = ? ORDER BY created_ms",
            (household_id,),
        ).fetchall()
        return [{"deviceId": row["id"], "label": row["label"], "revoked": bool(row["revoked"]),
                 "createdAtMs": row["created_ms"]} for row in rows]

    def household(self, token, household_id):
        household_id = self.household_allowed(token, household_id)
        with self.lock:
            household = self.connection.execute(
                "SELECT id, name, created_ms FROM households WHERE id = ?", (household_id,)
            ).fetchone()
            profiles = self.connection.execute(
                "SELECT id, name, created_ms FROM profiles WHERE household_id = ? ORDER BY created_ms, id",
                (household_id,),
            ).fetchall()
        return {
            "apiVersion": API_VERSION,
            "household": {"householdId": household["id"], "name": household["name"], "createdAtMs": household["created_ms"]},
            "profiles": [{"profileId": row["id"], "name": row["name"], "createdAtMs": row["created_ms"]} for row in profiles],
            "devices": self.devices(token, household_id),
        }

    def create_profile(self, token, household_id, profile_id, name):
        household_id = self.household_allowed(token, household_id)
        profile_id = required(profile_id, "profile_id", 80)
        if not re.fullmatch(r"[A-Za-z0-9._-]+", profile_id):
            raise CloudError("invalid_profile_id")
        name = required(name, "profile_name", 100)
        with self.lock, self.connection:
            try:
                self.connection.execute("INSERT INTO profiles VALUES (?, ?, ?, ?)", (profile_id, household_id, name, now_ms()))
            except sqlite3.IntegrityError as error:
                raise CloudError("profile_exists") from error
        return {"apiVersion": API_VERSION, "profileId": profile_id, "created": True}

    def _require_profile(self, household_id, profile_id):
        profile_id = required(profile_id, "profile_id", 80)
        row = self.connection.execute(
            "SELECT 1 FROM profiles WHERE household_id = ? AND id = ?", (household_id, profile_id)
        ).fetchone()
        if not row:
            raise CloudError("profile_not_found")
        return profile_id

    def delete_profile(self, token, household_id, profile_id):
        household_id = self.household_allowed(token, household_id)
        profile_id = required(profile_id, "profile_id", 80)
        with self.lock, self.connection:
            count = self.connection.execute("SELECT COUNT(*) AS count FROM profiles WHERE household_id = ?", (household_id,)).fetchone()["count"]
            if count <= 1:
                raise CloudError("last_profile")
            result = self.connection.execute("DELETE FROM profiles WHERE household_id = ? AND id = ?", (household_id, profile_id))
            if result.rowcount != 1:
                raise CloudError("profile_not_found")
            self.connection.execute("DELETE FROM entities WHERE household_id = ? AND profile_id = ?", (household_id, profile_id))
            self.connection.execute("DELETE FROM resets WHERE household_id = ? AND profile_id = ?", (household_id, profile_id))
            self.connection.execute("DELETE FROM events WHERE household_id = ? AND profile_id = ?", (household_id, profile_id))
        return {"apiVersion": API_VERSION, "profileId": profile_id, "deleted": True}

    def pair(self, token, household_id, device_id, label):
        household_id = self.household_allowed(token, household_id)
        device_id = required(device_id, "device_id", 80)
        label = required(label, "label", 120)
        with self.lock, self.connection:
            self.connection.execute(
                "INSERT OR REPLACE INTO devices VALUES (?, ?, ?, 0, ?)",
                (device_id, household_id, label, now_ms()),
            )
        account_id = self._session_account(token)
        session = self._session(account_id, household_id, device_id)
        return {"apiVersion": API_VERSION, "deviceId": device_id, "paired": True, "deviceToken": session["token"]}

    def revoke(self, token, household_id, device_id):
        household_id = self.household_allowed(token, household_id)
        with self.lock, self.connection:
            result = self.connection.execute(
                "UPDATE devices SET revoked = 1 WHERE household_id = ? AND id = ?", (household_id, device_id)
            )
            self.connection.execute("DELETE FROM sessions WHERE device_id = ?", (device_id,))
        if result.rowcount != 1:
            raise CloudError("device_not_found")
        return {"apiVersion": API_VERSION, "deviceId": device_id, "revoked": True}

    def sync_pull(self, token, household_id, profile_id, cursor=0):
        household_id = self.household_allowed(token, household_id)
        try:
            cursor = int(cursor or 0)
        except (TypeError, ValueError) as error:
            raise CloudError("invalid_cursor") from error
        if cursor < 0:
            raise CloudError("invalid_cursor")
        with self.lock:
            profile_id = self._require_profile(household_id, profile_id)
            rows = self.connection.execute(
                "SELECT sequence, kind, value FROM events WHERE household_id = ? AND profile_id = ? AND sequence > ? ORDER BY sequence",
                (household_id, profile_id, cursor),
            ).fetchall()
            latest = self.connection.execute(
                "SELECT COALESCE(MAX(sequence), ?) AS cursor FROM events WHERE household_id = ? AND profile_id = ?",
                (cursor, household_id, profile_id),
            ).fetchone()["cursor"]
        return {"apiVersion": API_VERSION, "cursor": str(latest),
                "changes": [json.loads(row["value"]) for row in rows if row["kind"] == "change"],
                "resets": [json.loads(row["value"]) for row in rows if row["kind"] == "reset"]}

    def sync_push(self, token, household_id, profile_id, changes, resets):
        household_id = self.household_allowed(token, household_id)
        with self.lock:
            profile_id = self._require_profile(household_id, profile_id)
        if not isinstance(changes, list) or not isinstance(resets, list) or len(changes) > 1000 or len(resets) > 1000:
            raise CloudError("invalid_sync_batch")
        try:
            changes = [_normalize_entity(item, profile_id) for item in changes]
            resets = [_normalize_reset(item, profile_id) for item in resets]
        except SyncServiceError as error:
            raise CloudError("") from error
        acknowledged, reset_acknowledged = [], []
        with self.lock, self.connection:
            for item in changes:
                key = f"{item['entityType']}:{item['entityId']}"
                row = self.connection.execute(
                    "SELECT value FROM entities WHERE household_id = ? AND profile_id = ? AND entity_key = ?",
                    (household_id, profile_id, key),
                ).fetchone()
                current = json.loads(row["value"]) if row else None
                winner = merge_entity(current, item)
                if current != winner:
                    self.connection.execute(
                        "INSERT OR REPLACE INTO entities VALUES (?, ?, ?, ?)",
                        (household_id, profile_id, key, json.dumps(winner, separators=(",", ":"))),
                    )
                    self.connection.execute(
                        "INSERT INTO events(household_id, profile_id, kind, value) VALUES (?, ?, 'change', ?)",
                        (household_id, profile_id, json.dumps(winner, separators=(",", ":"))),
                    )
                acknowledged.append(winner)
            for item in resets:
                row = self.connection.execute(
                    "SELECT value FROM resets WHERE household_id = ? AND profile_id = ? AND scope = ?",
                    (household_id, profile_id, item["scope"]),
                ).fetchone()
                current = json.loads(row["value"]) if row else None
                winner = _merge_reset(current, item)
                if current != winner:
                    self.connection.execute(
                        "INSERT OR REPLACE INTO resets VALUES (?, ?, ?, ?)",
                        (household_id, profile_id, item["scope"], json.dumps(winner, separators=(",", ":"))),
                    )
                    self.connection.execute(
                        "INSERT INTO events(household_id, profile_id, kind, value) VALUES (?, ?, 'reset', ?)",
                        (household_id, profile_id, json.dumps(winner, separators=(",", ":"))),
                    )
                reset_acknowledged.append(winner)
        return {"apiVersion": API_VERSION, "acknowledgedChanges": acknowledged,
                "acknowledgedResets": reset_acknowledged,
                "serverPage": self.sync_pull(token, household_id, profile_id, 0)}

    def save_backup(self, token, household_id, value):
        household_id = self.household_allowed(token, household_id)
        envelope = backup_envelope(value)
        with self.lock, self.connection:
            self.connection.execute(
                "INSERT OR REPLACE INTO backups VALUES (?, ?, ?, ?, ?, ?)",
                (household_id, envelope["backupId"], envelope["algorithm"], envelope["keyRef"],
                 envelope["ciphertextBase64"], envelope["createdAtMs"]),
            )
        return {"apiVersion": API_VERSION, "backupId": envelope["backupId"], "stored": True}

    def backups(self, token, household_id, backup_id=None):
        household_id = self.household_allowed(token, household_id)
        if backup_id:
            row = self.connection.execute(
                "SELECT * FROM backups WHERE household_id = ? AND backup_id = ?", (household_id, backup_id)
            ).fetchone()
            if not row:
                raise CloudError("backup_not_found")
            return {"apiVersion": API_VERSION, "backupId": row["backup_id"], "algorithm": row["algorithm"],
                    "keyRef": row["key_ref"], "ciphertextBase64": row["ciphertext"], "createdAtMs": row["created_ms"]}
        rows = self.connection.execute(
            "SELECT backup_id, algorithm, key_ref, created_ms FROM backups WHERE household_id = ? ORDER BY created_ms DESC",
            (household_id,),
        ).fetchall()
        return {"apiVersion": API_VERSION, "backups": [
            {"backupId": row["backup_id"], "algorithm": row["algorithm"], "keyRef": row["key_ref"], "createdAtMs": row["created_ms"]}
            for row in rows
        ]}


class Handler(BaseHTTPRequestHandler):
    store = None

    def log_message(self, *_):
        return

    def _send(self, status, value):
        body = json.dumps(value, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _auth(self):
        value = self.headers.get("Authorization", "")
        if not value.startswith("Bearer "):
            raise CloudError("unauthorized")
        return value[7:].strip()

    def _body(self):
        size = int(self.headers.get("Content-Length", "0"))
        if size <= 0 or size > MAX_BODY:
            raise CloudError("invalid_body")
        try:
            value = json.loads(self.rfile.read(size))
        except json.JSONDecodeError as error:
            raise CloudError("invalid_json") from error
        if not isinstance(value, dict):
            raise CloudError("invalid_json")
        return value

    def _household(self, body=None):
        return (body or {}).get("householdId") or self.headers.get("X-SundayRoom-Household")

    def do_GET(self):
        try:
            path = urlparse(self.path).path.rstrip("/")
            if path == "/healthz":
                return self._send(200, {"ok": True, "apiVersion": API_VERSION, "redacted": True})
            token = self._auth()
            household = self._household()
            if path == "/api/v1/households":
                return self._send(200, self.store.household(token, household))
            if path == "/api/v1/devices":
                return self._send(200, {"apiVersion": API_VERSION, "devices": self.store.devices(token, household)})
            if path == "/api/v1/backups":
                return self._send(200, self.store.backups(token, household))
            if path.startswith("/api/v1/backups/"):
                return self._send(200, self.store.backups(token, household, path.rsplit("/", 1)[1]))
            raise CloudError("not_found")
        except CloudError as error:
            return self._send(error_status(error), {"error": str(error), "redacted": True})

    def do_POST(self):
        try:
            path = urlparse(self.path).path.rstrip("/")
            body = self._body()
            if path == "/api/v1/auth/register":
                return self._send(201, self.store.register(body.get("email"), body.get("password"), body.get("householdName", "Home")))
            if path == "/api/v1/auth/login":
                return self._send(200, self.store.login(body.get("email", ""), body.get("password", "")))
            token = self._auth()
            household = self._household(body)
            if path == "/api/v1/auth/rotate":
                return self._send(200, self.store.rotate(token))
            if path == "/api/v1/auth/logout":
                return self._send(200, self.store.logout(token))
            if path == "/api/v1/account/delete":
                return self._send(200, self.store.delete_account(token, body.get("confirmation")))
            if path == "/api/v1/households/profiles":
                return self._send(201, self.store.create_profile(token, household, body.get("profileId"), body.get("name")))
            if path == "/api/v1/households/profiles/delete":
                return self._send(200, self.store.delete_profile(token, household, body.get("profileId")))
            if path == "/api/v1/devices/pair":
                return self._send(200, self.store.pair(token, household, body.get("deviceId"), body.get("label")))
            if path == "/api/v1/devices/revoke":
                return self._send(200, self.store.revoke(token, household, body.get("deviceId")))
            if path == "/api/v1/sync/pull":
                return self._send(200, self.store.sync_pull(token, household, body.get("profileId"), body.get("cursor", 0)))
            if path == "/api/v1/sync/push":
                return self._send(200, self.store.sync_push(token, household, body.get("profileId"), body.get("changes", []), body.get("resets", [])))
            if path == "/api/v1/backups":
                return self._send(201, self.store.save_backup(token, household, body))
            raise CloudError("not_found")
        except CloudError as error:
            return self._send(error_status(error), {"error": str(error), "redacted": True})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=3010)
    parser.add_argument("--db", type=Path, default=Path("work/cloud/sundayroom.sqlite3"))
    args = parser.parse_args()
    args.db.parent.mkdir(parents=True, exist_ok=True)
    Handler.store = CloudStore(args.db)
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    print(json.dumps({"ok": True, "host": args.host, "port": args.port, "apiVersion": API_VERSION, "redacted": True}))
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
