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
from urllib.parse import urlparse, urlsplit

from SyncService import SyncServiceError, _merge_reset, _normalize_entity, _normalize_reset, merge_entity


API_VERSION = "sundayroom.v1"
SESSION_MS = 30 * 24 * 60 * 60 * 1000
MAX_BODY = 512 * 1024
EMAIL = re.compile(r"^[^@\s]{1,120}@[^@\s]{1,120}$")
MAX_CATALOG_CHANNELS = 5_000
MAX_CATALOG_HISTORY = 20
MAX_STUDIO_CUSTOMIZATIONS = 5_000
MAX_STUDIO_RULES = 500
MAX_STUDIO_HISTORY = 20
STUDIO_HEALTH_VALUES = {"auto", "healthy", "degraded", "offline"}
LOCAL_ORIGIN = re.compile(
    r"^https?://(?:localhost|127\.0\.0\.1|10(?:\.\d{1,3}){3}|192\.168(?:\.\d{1,3}){2}|172\.(?:1[6-9]|2\d|3[0-1])(?:\.\d{1,3}){2})(?::\d{1,5})?$",
    re.IGNORECASE,
)


class CloudError(ValueError):
    pass


class CatalogConflict(CloudError):
    def __init__(self, current_revision):
        super().__init__("catalog_conflict")
        self.current_revision = current_revision


def now_ms():
    return int(time.time() * 1000)


def required(value, name, limit=160):
    if not isinstance(value, str) or not value.strip() or len(value.strip()) > limit:
        raise CloudError(f"invalid_{name}")
    return value.strip()


def stable_channel_id(provider_id, source_id):
    def normalize(value):
        return re.sub(r"[^a-z0-9._~-]+", "-", value.strip().lower()).strip("-") or "unknown"

    if "://" in provider_id or "://" in source_id:
        raise CloudError("unsafe_catalog")
    return f"sr1:channel:{normalize(provider_id)}:{normalize(source_id)}"


def metadata_url(value):
    if value in (None, ""):
        return None
    if not isinstance(value, str) or len(value) > 2_048:
        raise CloudError("unsafe_catalog")
    parsed = urlsplit(value)
    if parsed.scheme.lower() not in {"http", "https"} or not parsed.hostname or parsed.username or parsed.password:
        raise CloudError("unsafe_catalog")
    query_keys = {
        part.split("=", 1)[0].lower()
        for part in parsed.query.split("&")
        if "=" in part
    }
    if query_keys & {"username", "password", "token", "access_token", "refresh_token", "api_key", "apikey", "auth"}:
        raise CloudError("unsafe_catalog")
    return value


def catalog_channel(value):
    if not isinstance(value, dict):
        raise CloudError("invalid_catalog")
    allowed = {
        "contentId", "providerId", "sourceId", "name", "group", "logoUrl",
        "guideChannelId", "language", "hasEnglishSubtitles", "isAdult",
    }
    if set(value) - allowed:
        raise CloudError("unsafe_catalog")
    provider_id = required(value.get("providerId"), "provider_id", 120)
    source_id = required(value.get("sourceId"), "source_id", 240)
    name = required(value.get("name"), "name", 240)
    group = required(value.get("group", "Other"), "group", 120)
    language = required(value.get("language", "UNKNOWN"), "language", 32)
    guide_id = value.get("guideChannelId")
    if guide_id is not None and (not isinstance(guide_id, str) or len(guide_id.strip()) > 240):
        raise CloudError("invalid_catalog")
    subtitles = value.get("hasEnglishSubtitles", False)
    adult = value.get("isAdult", False)
    if not isinstance(subtitles, bool) or not isinstance(adult, bool):
        raise CloudError("invalid_catalog")
    content_id = value.get("contentId") or stable_channel_id(provider_id, source_id)
    if not isinstance(content_id, str) or content_id != stable_channel_id(provider_id, source_id):
        raise CloudError("invalid_catalog")
    return {
        "contentId": content_id,
        "providerId": provider_id,
        "sourceId": source_id,
        "name": name,
        "group": group,
        "logoUrl": metadata_url(value.get("logoUrl")),
        "guideChannelId": guide_id.strip() if isinstance(guide_id, str) and guide_id.strip() else None,
        "language": language,
        "hasEnglishSubtitles": subtitles,
        "isAdult": adult,
    }


def cloud_catalog(value):
    if not isinstance(value, dict) or value.get("apiVersion", API_VERSION) != API_VERSION:
        raise CloudError("invalid_catalog")
    source_revision = value.get("sourceRevision", "")
    fetched_at = value.get("fetchedAtMs", 0)
    channels = value.get("channels", [])
    if not isinstance(source_revision, str) or len(source_revision) > 240 or "://" in source_revision:
        raise CloudError("unsafe_catalog")
    if isinstance(fetched_at, bool) or not isinstance(fetched_at, int) or fetched_at < 0:
        raise CloudError("invalid_catalog")
    if not isinstance(channels, list) or len(channels) > MAX_CATALOG_CHANNELS:
        raise CloudError("invalid_catalog")
    normalized = [catalog_channel(channel) for channel in channels]
    if len({channel["contentId"] for channel in normalized}) != len(normalized):
        raise CloudError("invalid_catalog")
    return {
        "apiVersion": API_VERSION,
        "revision": 0,
        "sourceRevision": source_revision.strip(),
        "fetchedAtMs": fetched_at,
        "channels": normalized,
    }


def _studio_text(value, limit, optional=False):
    if value in (None, "") and optional:
        return ""
    return required(value, "studio_text", limit)


def _studio_id(value, limit=240):
    value = _studio_text(value, limit)
    if "://" in value or not re.fullmatch(r"[A-Za-z0-9._:~-]+", value):
        raise CloudError("unsafe_studio_state")
    return value


def studio_logo(value):
    return metadata_url(value) if value else None


def studio_customization(value):
    if not isinstance(value, dict):
        raise CloudError("invalid_studio_state")
    allowed = {"contentId", "name", "group", "guideChannelId", "hidden", "favorite", "logoUrl"}
    if set(value) - allowed:
        raise CloudError("unsafe_studio_state")
    return {
        "contentId": _studio_id(value.get("contentId")),
        "name": _studio_text(value.get("name"), 240, optional=True),
        "group": _studio_text(value.get("group"), 160, optional=True),
        "guideChannelId": _studio_text(value.get("guideChannelId"), 240, optional=True),
        "hidden": value.get("hidden") is True,
        "favorite": value.get("favorite") is True,
        "logoUrl": studio_logo(value.get("logoUrl")),
    }


def studio_rules(value):
    if not isinstance(value, dict):
        raise CloudError("invalid_studio_state")
    allowed = {"id", "name", "rules"}
    if set(value) - allowed or not isinstance(value.get("rules"), dict):
        raise CloudError("unsafe_studio_state")
    rules = value["rules"]
    if set(rules) - {"search", "group", "language", "subtitles", "sort", "source", "excludeAdult", "dedupe", "favoritesOnly"}:
        raise CloudError("unsafe_studio_state")
    language = rules.get("language", "")
    subtitles = rules.get("subtitles", "")
    sort = rules.get("sort", "source")
    if language not in {"", "english", "spanish", "foreign", "unknown"} or subtitles not in {"", "english", "none"}:
        raise CloudError("invalid_studio_state")
    if sort not in {"source", "name", "group", "favorite"}:
        raise CloudError("invalid_studio_state")
    return {
        "id": _studio_id(value.get("id"), 160),
        "name": _studio_text(value.get("name"), 80),
        "rules": {
            "search": _studio_text(rules.get("search"), 200, optional=True),
            "group": _studio_text(rules.get("group"), 160, optional=True),
            "language": language,
            "subtitles": subtitles,
            "sort": sort,
            "source": _studio_text(rules.get("source"), 160, optional=True),
            "excludeAdult": rules.get("excludeAdult") is not False,
            "dedupe": rules.get("dedupe") is not False,
            "favoritesOnly": rules.get("favoritesOnly") is True,
        },
    }


def studio_state(value):
    if not isinstance(value, dict) or value.get("apiVersion", API_VERSION) != API_VERSION:
        raise CloudError("invalid_studio_state")
    customizations = value.get("customizations", [])
    rules = value.get("rules", [])
    health = value.get("sourceHealth", {})
    if not isinstance(customizations, list) or len(customizations) > MAX_STUDIO_CUSTOMIZATIONS:
        raise CloudError("invalid_studio_state")
    if not isinstance(rules, list) or len(rules) > MAX_STUDIO_RULES:
        raise CloudError("invalid_studio_state")
    if not isinstance(health, dict) or len(health) > MAX_STUDIO_CUSTOMIZATIONS:
        raise CloudError("invalid_studio_state")
    normalized_customizations = [studio_customization(item) for item in customizations]
    if len({item["contentId"] for item in normalized_customizations}) != len(normalized_customizations):
        raise CloudError("invalid_studio_state")
    normalized_rules = [studio_rules(item) for item in rules]
    if len({item["id"] for item in normalized_rules}) != len(normalized_rules):
        raise CloudError("invalid_studio_state")
    normalized_health = {}
    for provider_id, status in health.items():
        normalized_health[_studio_id(provider_id, 160)] = required(status, "health", 20)
        if normalized_health[_studio_id(provider_id, 160)] not in STUDIO_HEALTH_VALUES:
            raise CloudError("invalid_studio_state")
    return {
        "apiVersion": API_VERSION,
        "revision": 0,
        "rules": normalized_rules,
        "customizations": normalized_customizations,
        "sourceHealth": normalized_health,
    }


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
    if value == "catalog_conflict":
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
                CREATE TABLE IF NOT EXISTS catalogs (
                    household_id TEXT PRIMARY KEY, revision INTEGER NOT NULL,
                    source_revision TEXT NOT NULL, fetched_ms INTEGER NOT NULL, channels TEXT NOT NULL
                );
                CREATE TABLE IF NOT EXISTS catalog_history (
                    household_id TEXT NOT NULL, revision INTEGER NOT NULL, catalog TEXT NOT NULL,
                    PRIMARY KEY (household_id, revision)
                );
                CREATE TABLE IF NOT EXISTS studio_states (
                    household_id TEXT PRIMARY KEY, revision INTEGER NOT NULL, state TEXT NOT NULL
                );
                CREATE TABLE IF NOT EXISTS studio_state_history (
                    household_id TEXT NOT NULL, revision INTEGER NOT NULL, state TEXT NOT NULL,
                    PRIMARY KEY (household_id, revision)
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
                for table in ("profiles", "devices", "entities", "resets", "events", "backups", "catalogs", "catalog_history", "studio_states", "studio_state_history"):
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

    def catalog(self, token, household_id):
        household_id = self.household_allowed(token, household_id)
        with self.lock, self.connection:
            row = self.connection.execute(
                "SELECT revision, source_revision, fetched_ms, channels FROM catalogs WHERE household_id = ?",
                (household_id,),
            ).fetchone()
            if row is None:
                return {"apiVersion": API_VERSION, "revision": 0, "sourceRevision": "", "fetchedAtMs": 0, "channels": []}
            return {
                "apiVersion": API_VERSION,
                "revision": row["revision"],
                "sourceRevision": row["source_revision"],
                "fetchedAtMs": row["fetched_ms"],
                "channels": json.loads(row["channels"]),
            }

    def catalog_history(self, token, household_id):
        household_id = self.household_allowed(token, household_id)
        with self.lock:
            rows = self.connection.execute(
                "SELECT revision, catalog FROM catalog_history WHERE household_id = ? ORDER BY revision DESC",
                (household_id,),
            ).fetchall()
        return [
            {
                "apiVersion": API_VERSION,
                "revision": row["revision"],
                "sourceRevision": json.loads(row["catalog"])["sourceRevision"],
                "fetchedAtMs": json.loads(row["catalog"])["fetchedAtMs"],
                "channelCount": len(json.loads(row["catalog"])["channels"]),
            }
            for row in rows
        ]

    def update_catalog(self, token, household_id, value, expected_revision=None):
        household_id = self.household_allowed(token, household_id)
        normalized = cloud_catalog(value)
        if expected_revision is not None and (
            isinstance(expected_revision, bool) or not isinstance(expected_revision, int) or expected_revision < 0
        ):
            raise CloudError("invalid_revision")
        with self.lock, self.connection:
            current = self.connection.execute(
                "SELECT revision, source_revision, fetched_ms, channels FROM catalogs WHERE household_id = ?",
                (household_id,),
            ).fetchone()
            current_revision = current["revision"] if current else 0
            if expected_revision is not None and expected_revision != current_revision:
                raise CatalogConflict(current_revision)
            if current:
                previous = {
                    "apiVersion": API_VERSION,
                    "revision": current_revision,
                    "sourceRevision": current["source_revision"],
                    "fetchedAtMs": current["fetched_ms"],
                    "channels": json.loads(current["channels"]),
                }
                self.connection.execute(
                    "INSERT OR REPLACE INTO catalog_history VALUES (?, ?, ?)",
                    (household_id, current_revision, json.dumps(previous, separators=(",", ":"))),
                )
                history = self.connection.execute(
                    "SELECT revision FROM catalog_history WHERE household_id = ? ORDER BY revision DESC",
                    (household_id,),
                ).fetchall()
                for row in history[MAX_CATALOG_HISTORY:]:
                    self.connection.execute(
                        "DELETE FROM catalog_history WHERE household_id = ? AND revision = ?",
                        (household_id, row["revision"]),
                    )
            revision = current_revision + 1
            self.connection.execute(
                "INSERT OR REPLACE INTO catalogs VALUES (?, ?, ?, ?, ?)",
                (household_id, revision, normalized["sourceRevision"], normalized["fetchedAtMs"],
                 json.dumps(normalized["channels"], separators=(",", ":"))),
            )
        normalized["revision"] = revision
        return normalized

    def restore_catalog(self, token, household_id, revision, expected_revision=None):
        household_id = self.household_allowed(token, household_id)
        if isinstance(revision, bool) or not isinstance(revision, int) or revision < 1:
            raise CloudError("invalid_revision")
        with self.lock:
            row = self.connection.execute(
                "SELECT catalog FROM catalog_history WHERE household_id = ? AND revision = ?",
                (household_id, revision),
            ).fetchone()
            if row is None:
                raise CloudError("catalog_revision_not_found")
            saved = json.loads(row["catalog"])
        return self.update_catalog(token, household_id, {
            "apiVersion": API_VERSION,
            "sourceRevision": saved["sourceRevision"],
            "fetchedAtMs": saved["fetchedAtMs"],
            "channels": saved["channels"],
        }, expected_revision)

    def studio_state(self, token, household_id):
        household_id = self.household_allowed(token, household_id)
        with self.lock, self.connection:
            row = self.connection.execute(
                "SELECT revision, state FROM studio_states WHERE household_id = ?", (household_id,)
            ).fetchone()
            if row is None:
                return {"apiVersion": API_VERSION, "revision": 0, "rules": [], "customizations": [], "sourceHealth": {}}
            value = json.loads(row["state"])
            value["revision"] = row["revision"]
            return value

    def studio_state_history(self, token, household_id):
        household_id = self.household_allowed(token, household_id)
        with self.lock:
            rows = self.connection.execute(
                "SELECT revision, state FROM studio_state_history WHERE household_id = ? ORDER BY revision DESC",
                (household_id,),
            ).fetchall()
        return [{
            "apiVersion": API_VERSION,
            "revision": row["revision"],
            "ruleCount": len(json.loads(row["state"])["rules"]),
            "customizationCount": len(json.loads(row["state"])["customizations"]),
            "sourceCount": len(json.loads(row["state"])["sourceHealth"]),
        } for row in rows]

    def update_studio_state(self, token, household_id, value, expected_revision=None):
        household_id = self.household_allowed(token, household_id)
        normalized = studio_state(value)
        if expected_revision is not None and (
            isinstance(expected_revision, bool) or not isinstance(expected_revision, int) or expected_revision < 0
        ):
            raise CloudError("invalid_revision")
        with self.lock, self.connection:
            current = self.connection.execute(
                "SELECT revision, state FROM studio_states WHERE household_id = ?", (household_id,)
            ).fetchone()
            current_revision = current["revision"] if current else 0
            if expected_revision is not None and expected_revision != current_revision:
                raise CatalogConflict(current_revision)
            if current:
                self.connection.execute(
                    "INSERT OR REPLACE INTO studio_state_history VALUES (?, ?, ?)",
                    (household_id, current_revision, current["state"]),
                )
                history = self.connection.execute(
                    "SELECT revision FROM studio_state_history WHERE household_id = ? ORDER BY revision DESC",
                    (household_id,),
                ).fetchall()
                for row in history[MAX_STUDIO_HISTORY:]:
                    self.connection.execute(
                        "DELETE FROM studio_state_history WHERE household_id = ? AND revision = ?",
                        (household_id, row["revision"]),
                    )
            revision = current_revision + 1
            self.connection.execute(
                "INSERT OR REPLACE INTO studio_states VALUES (?, ?, ?)",
                (household_id, revision, json.dumps(normalized, separators=(",", ":"))),
            )
        normalized["revision"] = revision
        return normalized

    def restore_studio_state(self, token, household_id, revision, expected_revision=None):
        household_id = self.household_allowed(token, household_id)
        if isinstance(revision, bool) or not isinstance(revision, int) or revision < 1:
            raise CloudError("invalid_revision")
        with self.lock:
            row = self.connection.execute(
                "SELECT state FROM studio_state_history WHERE household_id = ? AND revision = ?",
                (household_id, revision),
            ).fetchone()
            if row is None:
                raise CloudError("studio_revision_not_found")
            saved = json.loads(row["state"])
        return self.update_studio_state(token, household_id, saved, expected_revision)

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
        body = b"" if status == 204 else json.dumps(value, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        origin = self.headers.get("Origin", "")
        if LOCAL_ORIGIN.fullmatch(origin):
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Authorization, Content-Type, X-SundayRoom-Household")
            self.send_header("Access-Control-Max-Age", "600")
            self.send_header("Vary", "Origin")
        self.end_headers()
        if body:
            self.wfile.write(body)

    def do_OPTIONS(self):
        path = urlparse(self.path).path.rstrip("/")
        if path.startswith("/api/"):
            return self._send(204, {})
        return self._send(404, {"error": "not_found", "redacted": True})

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
            if path == "/api/v1/catalog":
                return self._send(200, self.store.catalog(token, household))
            if path == "/api/v1/catalog/history":
                return self._send(200, {"apiVersion": API_VERSION, "history": self.store.catalog_history(token, household)})
            if path == "/api/v1/studio/state":
                return self._send(200, self.store.studio_state(token, household))
            if path == "/api/v1/studio/state/history":
                return self._send(200, {"apiVersion": API_VERSION, "history": self.store.studio_state_history(token, household)})
            if path == "/api/v1/devices":
                return self._send(200, {"apiVersion": API_VERSION, "devices": self.store.devices(token, household)})
            if path == "/api/v1/backups":
                return self._send(200, self.store.backups(token, household))
            if path.startswith("/api/v1/backups/"):
                return self._send(200, self.store.backups(token, household, path.rsplit("/", 1)[1]))
            raise CloudError("not_found")
        except CatalogConflict as error:
            return self._send(409, {"error": str(error), "currentRevision": error.current_revision, "redacted": True})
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
            if path == "/api/v1/catalog":
                value = dict(body)
                expected_revision = value.pop("expectedRevision", None)
                value.pop("householdId", None)
                return self._send(200, self.store.update_catalog(token, household, value, expected_revision))
            if path == "/api/v1/catalog/restore":
                return self._send(200, self.store.restore_catalog(token, household, body.get("revision"), body.get("expectedRevision")))
            if path == "/api/v1/studio/state":
                return self._send(200, self.store.update_studio_state(token, household, body, body.get("expectedRevision")))
            if path == "/api/v1/studio/state/restore":
                return self._send(200, self.store.restore_studio_state(token, household, body.get("revision"), body.get("expectedRevision")))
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
        except CatalogConflict as error:
            return self._send(409, {"error": str(error), "currentRevision": error.current_revision, "redacted": True})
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
