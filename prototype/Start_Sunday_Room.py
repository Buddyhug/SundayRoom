"""Start a private Sunday Room companion on the home network."""
import argparse
from dataclasses import asdict
from datetime import datetime
import hashlib
import hmac
from html import unescape
import json
import os
import re
import secrets
import socket
import threading
import time
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit
from xml.etree import ElementTree

from SyncService import SyncServiceError, SyncStore, sync_state_path
from RoadmapCheckpoint import read_checkpoint

HTML = Path(__file__).with_name('SundayRoom.html').read_bytes()
STUDIO_HTML = Path(__file__).with_name('PlaylistStudio.html').read_bytes()
SAMPLE_M3U = Path(__file__).parents[1].joinpath('app', 'src', 'main', 'assets', 'sample.m3u').read_bytes()
SAMPLE_XMLTV = Path(__file__).parents[1].joinpath('app', 'src', 'main', 'assets', 'sample.xmltv').read_bytes()
TOKEN = secrets.token_hex(16)
SERVER_VERSION = '0.9.0'
COMPANION_API_VERSION = 'sundayroom.v1'
CAPABILITY_API_VERSION = 'sundayroom.capabilities.v1'
ROADMAP_CHECKPOINT_PATH = Path(__file__).parents[1].joinpath('docs', 'Backlog.md')
MAX_CATALOG_CHANNELS = 5_000
MAX_CATALOG_BODY_BYTES = 2 * 1024 * 1024
MAX_MANIFEST_CHANNELS = 5_000
MAX_MANIFEST_ACKS = 64
MAX_CATALOG_HISTORY = 20
MAX_EXPORTS = 64
MAX_EXPORT_AUDIT = 256
MIN_EXPORT_TTL_MS = 60_000
MAX_EXPORT_TTL_MS = 7 * 24 * 60 * 60 * 1000
DEFAULT_EXPORT_TTL_MS = 24 * 60 * 60 * 1000
EXPORT_SCOPES = {'CATALOG_METADATA', 'PLAYLIST', 'GUIDE'}
EXPORT_FORMATS = {'JSON', 'M3U', 'XMLTV'}
EXPORT_PAIRS = {
    ('CATALOG_METADATA', 'JSON'),
    ('PLAYLIST', 'M3U'),
    ('GUIDE', 'XMLTV'),
}
MAX_EXPORT_CONTENT_BYTES = 8 * 1024 * 1024
MAX_EXPORT_BODY_BYTES = MAX_EXPORT_CONTENT_BYTES + 16 * 1024
MAX_BACKUPS = 20
MAX_BACKUP_HOUSEHOLDS = 32
MAX_BACKUP_RECORDS = MAX_BACKUPS * MAX_BACKUP_HOUSEHOLDS
MAX_BACKUP_ENVELOPE_BYTES = (512 * 1024 + 16) * 2
MAX_BACKUP_BODY_BYTES = MAX_BACKUP_ENVELOPE_BYTES + 4 * 1024
EXPORT_URL_KEYS = {
    'username', 'password', 'user', 'pass', 'token', 'auth', 'apikey',
    'api_key', 'access_token', 'refresh_token',
}
events = deque(maxlen=500)
lock = threading.Lock()


class CatalogConflict(Exception):
    def __init__(self, current_revision):
        super().__init__('catalog_conflict')
        self.current_revision = current_revision


class CatalogVersionNotFound(Exception):
    pass


class ExportNotFound(Exception):
    pass


class BackupConflict(Exception):
    def __init__(self, artifact_id):
        super().__init__('backup_conflict')
        self.artifact_id = artifact_id

FORBIDDEN_STATE_KEYS = {
    'url', 'uri', 'password', 'token', 'access_token', 'username',
    'playlist', 'stream', 'streamurl', 'playbackurl',
}


def json_bytes(payload):
    return json.dumps(payload, separators=(',', ':')).encode('utf-8')


def roadmap_snapshot():
    """Return only the redacted build-progress counters for local UI status."""
    checkpoint = asdict(read_checkpoint(ROADMAP_CHECKPOINT_PATH))
    checkpoint['apiVersion'] = 'sundayroom.roadmap.v1'
    return checkpoint


def capabilities_snapshot():
    """Return the local client foundation without provider or playback data."""
    foundation = ['live_playback', 'xmltv_guide', 'fantasy_sample_data']
    apple_foundation = foundation + ['voice_controls']
    return {
        'apiVersion': CAPABILITY_API_VERSION,
        'platforms': [
            {
                'id': 'NVIDIA_SHIELD',
                'surface': 'native_android_tv',
                'delivery': 'reference',
                'capabilities': foundation + [
                    'xtream_login',
                    'local_watch_state',
                    'watch_next',
                    'watch_room_timeline',
                    'personal_channel_schedule',
                    'dvr_planning',
                ],
            },
            {
                'id': 'ANDROID_TV',
                'surface': 'native_android_tv',
                'delivery': 'local',
                'capabilities': foundation + [
                    'xtream_login',
                    'local_watch_state',
                    'watch_next',
                    'watch_room_timeline',
                    'personal_channel_schedule',
                    'dvr_planning',
                ],
            },
            {
                'id': 'ANDROID_MOBILE',
                'surface': 'native_android_mobile',
                'delivery': 'local',
                'capabilities': foundation,
            },
            {
                'id': 'APPLE_TV',
                'surface': 'native_tvos',
                'delivery': 'local',
                'capabilities': apple_foundation,
            },
            {
                'id': 'APPLE_MOBILE',
                'surface': 'native_ios_ipados',
                'delivery': 'local',
                'capabilities': apple_foundation,
            },
            {
                'id': 'WEB_COMPANION',
                'surface': 'metadata_companion',
                'delivery': 'metadata_only',
                'capabilities': ['playlist_studio', 'catalog_metadata', 'roadmap_status'],
            },
        ],
    }


def room_token_path():
    return Path(os.environ.get('TEMP') or Path.home()) / 'sundayroom-room-token.txt'


def room_link_path():
    return Path(os.environ.get('TEMP') or Path.home()) / 'sundayroom-room-link.txt'


def write_room_token():
    path = room_token_path()
    try:
        path.write_text(TOKEN, encoding='utf-8')
    except OSError:
        return None
    return path


def write_room_link(host, port):
    path = room_link_path()
    try:
        path.write_text(
            f'http://{host}:{port}/?room={TOKEN}\n'
            f'http://{host}:{port}/studio?room={TOKEN}\n',
            encoding='utf-8',
        )
    except OSError:
        return None
    return path


def default_state():
    return {
        'version': 1,
        'updatedAtMs': 0,
        'playback': {
            'channel': 'NFL RedZone',
            'isPlaying': False,
            'positionMs': 0,
        },
        'catalog': default_catalog(),
        'catalogHistory': [],
        'devices': [],
        'exports': [],
        'exportAudit': [],
        'manifestAcks': [],
        'backups': [],
    }


def default_catalog():
    return {
        'apiVersion': COMPANION_API_VERSION,
        'revision': 0,
        'sourceRevision': '',
        'fetchedAtMs': 0,
        'channels': [],
    }


def validate_playback_state(item):
    if not isinstance(item, dict):
        raise ValueError()
    lowered_keys = {str(key).lower() for key in item}
    if lowered_keys & FORBIDDEN_STATE_KEYS:
        raise ValueError()
    channel = item.get('channel', 'NFL RedZone')
    is_playing = item.get('isPlaying', False)
    position_ms = item.get('positionMs', 0)
    if not isinstance(channel, str) or not 0 < len(channel.strip()) <= 120:
        raise ValueError()
    if not isinstance(is_playing, bool):
        raise ValueError()
    if isinstance(position_ms, bool) or not isinstance(position_ms, int) or not 0 <= position_ms <= 86_400_000:
        raise ValueError()
    return {
        'channel': channel.strip(),
        'isPlaying': is_playing,
        'positionMs': position_ms,
    }


def stable_channel_id(provider_id, source_id):
    def normalize(value):
        return re.sub(r'[^a-z0-9._~-]+', '-', value.strip().lower()).strip('-') or 'unknown'

    if '://' in provider_id or '://' in source_id:
        raise ValueError()
    return f'sr1:channel:{normalize(provider_id)}:{normalize(source_id)}'


def validate_metadata_url(value):
    if value is None or value == '':
        return None
    if not isinstance(value, str) or len(value) > 2_048:
        raise ValueError()
    parsed = urlsplit(value)
    if parsed.scheme.lower() not in {'http', 'https'} or not parsed.hostname or parsed.username or parsed.password:
        raise ValueError()
    return value


def validate_catalog_channel(item):
    if not isinstance(item, dict):
        raise ValueError()
    allowed_keys = {
        'contentId', 'providerId', 'sourceId', 'name', 'group', 'logoUrl',
        'guideChannelId', 'language', 'hasEnglishSubtitles', 'isAdult',
    }
    if set(item) - allowed_keys:
        raise ValueError()
    provider_id = item.get('providerId')
    source_id = item.get('sourceId')
    name = item.get('name')
    if not isinstance(provider_id, str) or not 0 < len(provider_id.strip()) <= 120:
        raise ValueError()
    if not isinstance(source_id, str) or not 0 < len(source_id.strip()) <= 240:
        raise ValueError()
    if not isinstance(name, str) or not 0 < len(name.strip()) <= 240:
        raise ValueError()
    group = item.get('group', 'Other')
    if not isinstance(group, str) or not 0 < len(group.strip()) <= 120:
        raise ValueError()
    guide_id = item.get('guideChannelId')
    if guide_id is not None and (not isinstance(guide_id, str) or len(guide_id) > 240):
        raise ValueError()
    language = item.get('language', 'UNKNOWN')
    if not isinstance(language, str) or not 0 < len(language.strip()) <= 32:
        raise ValueError()
    has_subtitles = item.get('hasEnglishSubtitles', False)
    is_adult = item.get('isAdult', False)
    if not isinstance(has_subtitles, bool) or not isinstance(is_adult, bool):
        raise ValueError()
    content_id = item.get('contentId') or stable_channel_id(provider_id, source_id)
    if not isinstance(content_id, str) or content_id != stable_channel_id(provider_id, source_id):
        raise ValueError()
    return {
        'contentId': content_id,
        'providerId': provider_id.strip(),
        'sourceId': source_id.strip(),
        'name': name.strip(),
        'group': group.strip(),
        'logoUrl': validate_metadata_url(item.get('logoUrl')),
        'guideChannelId': guide_id.strip() if isinstance(guide_id, str) and guide_id.strip() else None,
        'language': language.strip(),
        'hasEnglishSubtitles': has_subtitles,
        'isAdult': is_adult,
    }


def validate_catalog(item):
    if not isinstance(item, dict):
        raise ValueError()
    if item.get('apiVersion', COMPANION_API_VERSION) != COMPANION_API_VERSION:
        raise ValueError()
    source_revision = item.get('sourceRevision', '')
    fetched_at = item.get('fetchedAtMs', 0)
    channels = item.get('channels', [])
    if not isinstance(source_revision, str) or len(source_revision) > 240 or '://' in source_revision:
        raise ValueError()
    if isinstance(fetched_at, bool) or not isinstance(fetched_at, int) or fetched_at < 0:
        raise ValueError()
    if not isinstance(channels, list) or len(channels) > MAX_CATALOG_CHANNELS:
        raise ValueError()
    normalized = [validate_catalog_channel(channel) for channel in channels]
    if len({channel['contentId'] for channel in normalized}) != len(normalized):
        raise ValueError()
    return {
        'apiVersion': COMPANION_API_VERSION,
        'revision': 0,
        'sourceRevision': source_revision.strip(),
        'fetchedAtMs': fetched_at,
        'channels': normalized,
    }


def manifest_catalog(manifest):
    """Project a StreamForge manifest into the local metadata-only catalog.

    Manifest programs may contain authorized playback URLs. They are validated
    for shape but deliberately never copied into the companion state.
    """
    if not isinstance(manifest, dict):
        raise ValueError()
    if manifest.get('version') != '2026-01':
        raise ValueError()
    revision = manifest.get('revision')
    idempotency = manifest.get('idempotency_key')
    published_at = manifest.get('published_at')
    channels = manifest.get('channels')
    if (not isinstance(revision, str) or not 0 < len(revision.strip()) <= 240
            or '://' in revision or not isinstance(idempotency, str)
            or not 0 < len(idempotency.strip()) <= 240
            or not isinstance(published_at, str)
            or not isinstance(channels, list) or len(channels) > MAX_MANIFEST_CHANNELS):
        raise ValueError()
    projected = []
    for position, channel in enumerate(channels):
        if not isinstance(channel, dict):
            raise ValueError()
        channel_id = channel.get('channel_id')
        name = channel.get('name')
        if (not isinstance(channel_id, str) or not 0 < len(channel_id.strip()) <= 240
                or not isinstance(name, str) or not 0 < len(name.strip()) <= 240):
            raise ValueError()
        programs = channel.get('programs', [])
        if not isinstance(programs, list):
            raise ValueError()
        for program in programs:
            if not isinstance(program, dict):
                raise ValueError()
            if (not isinstance(program.get('program_id'), str)
                    or not isinstance(program.get('title'), str)
                    or not isinstance(program.get('starts_at'), str)
                    or not isinstance(program.get('ends_at'), str)):
                raise ValueError()
            try:
                starts_at = datetime.fromisoformat(program['starts_at'].replace('Z', '+00:00'))
                ends_at = datetime.fromisoformat(program['ends_at'].replace('Z', '+00:00'))
            except (TypeError, ValueError):
                raise ValueError()
            if starts_at.tzinfo is None or ends_at.tzinfo is None or not ends_at > starts_at:
                raise ValueError()
        projected.append({
            'providerId': 'streamforge',
            'sourceId': channel_id.strip(),
            'name': name.strip(),
            'group': 'StreamForge',
            'logoUrl': validate_metadata_url(channel.get('logo')),
            'guideChannelId': channel_id.strip(),
            'language': 'UNKNOWN',
            'hasEnglishSubtitles': False,
            'isAdult': False,
        })
    return {
        'apiVersion': COMPANION_API_VERSION,
        'sourceRevision': revision.strip(),
        'fetchedAtMs': int(time.time() * 1000),
        'channels': projected,
    }, {
        'revision': revision.strip(),
        'status': 'accepted',
        'message': 'manifest projected to metadata-only catalog',
        'idempotency_key': idempotency.strip(),
    }


def validate_catalog_history(items):
    if not isinstance(items, list) or len(items) > MAX_CATALOG_HISTORY:
        raise ValueError()
    normalized = []
    previous_revision = 0
    for item in items:
        if not isinstance(item, dict):
            raise ValueError()
        revision = item.get('revision')
        if isinstance(revision, bool) or not isinstance(revision, int) or revision < 1 or revision <= previous_revision:
            raise ValueError()
        catalog = validate_catalog(item)
        catalog['revision'] = revision
        normalized.append(catalog)
        previous_revision = revision
    return normalized


def validate_devices(items):
    if not isinstance(items, list) or len(items) > 32:
        raise ValueError()
    normalized = []
    for item in items:
        if not isinstance(item, dict):
            raise ValueError()
        device_id = item.get('deviceId')
        label = item.get('label')
        digest = item.get('credentialDigest')
        household_id = item.get('householdId', 'default-household')
        created_at = item.get('createdAtMs')
        revoked_at = item.get('revokedAtMs')
        if not isinstance(device_id, str) or not re.fullmatch(r'[A-Za-z0-9._-]{1,80}', device_id):
            raise ValueError()
        if not isinstance(label, str) or not 0 < len(label.strip()) <= 120:
            raise ValueError()
        if not isinstance(digest, str) or not re.fullmatch(r'[0-9a-f]{64}', digest):
            raise ValueError()
        if not isinstance(household_id, str) or not re.fullmatch(r'[A-Za-z0-9._-]{1,160}', household_id):
            raise ValueError()
        if isinstance(created_at, bool) or not isinstance(created_at, int) or created_at < 0:
            raise ValueError()
        if revoked_at is not None and (isinstance(revoked_at, bool) or not isinstance(revoked_at, int) or revoked_at < 0):
            raise ValueError()
        normalized.append({
            'deviceId': device_id,
            'label': label.strip(),
            'credentialDigest': digest,
            'householdId': household_id,
            'createdAtMs': created_at,
            'revokedAtMs': revoked_at,
        })
    if len({device['deviceId'] for device in normalized}) != len(normalized):
        raise ValueError()
    return normalized


def validate_backup_identifier(value):
    if not isinstance(value, str) or not re.fullmatch(r'[A-Za-z0-9._-]{1,160}', value):
        raise ValueError()
    return value


def validate_backup_envelope(envelope, scope):
    if not isinstance(scope, str) or not 0 < len(scope.strip()) <= 80:
        raise ValueError()
    scope = scope.strip()
    if '://' in scope or any(ord(character) < 32 for character in scope):
        raise ValueError()
    if not isinstance(envelope, str) or len(envelope.encode('utf-8')) > MAX_BACKUP_ENVELOPE_BYTES:
        raise ValueError()
    fields = envelope[:-1].split('\n') if envelope.endswith('\n') else envelope.split('\n')
    if len(fields) != 4 or fields[0] != 'sundayroom-backup-v1' or fields[1] != scope:
        raise ValueError()
    if len(fields[2]) != 24 or not re.fullmatch(r'[0-9a-fA-F]+', fields[2]):
        raise ValueError()
    if (
        len(fields[3]) < 32
        or len(fields[3]) % 2 != 0
        or len(fields[3]) > (512 * 1024 + 16) * 2
        or not re.fullmatch(r'[0-9a-fA-F]+', fields[3])
    ):
        raise ValueError()
    return envelope


def validate_backups(items):
    if not isinstance(items, list) or len(items) > MAX_BACKUP_RECORDS:
        raise ValueError()
    normalized = []
    seen = set()
    households = set()
    for item in items:
        if not isinstance(item, dict) or item.get('apiVersion') != COMPANION_API_VERSION:
            raise ValueError()
        artifact_id = validate_backup_identifier(item.get('artifactId'))
        household_id = validate_backup_identifier(item.get('householdId'))
        scope = item.get('scope')
        envelope = item.get('envelope')
        validate_backup_envelope(envelope, scope)
        created_at = item.get('createdAtMs')
        expires_at = item.get('expiresAtMs')
        if isinstance(created_at, bool) or not isinstance(created_at, int) or created_at < 0:
            raise ValueError()
        if expires_at is not None and (
            isinstance(expires_at, bool) or not isinstance(expires_at, int) or expires_at <= created_at
        ):
            raise ValueError()
        key = (household_id, artifact_id)
        if key in seen:
            raise ValueError()
        seen.add(key)
        households.add(household_id)
        if len(households) > MAX_BACKUP_HOUSEHOLDS:
            raise ValueError()
        normalized.append({
            'apiVersion': COMPANION_API_VERSION,
            'artifactId': artifact_id,
            'householdId': household_id,
            'scope': scope.strip(),
            'envelope': envelope,
            'createdAtMs': created_at,
            'expiresAtMs': expires_at,
        })
    return normalized


def public_backup(record):
    return {
        'apiVersion': record['apiVersion'],
        'artifactId': record['artifactId'],
        'householdId': record['householdId'],
        'scope': record['scope'],
        'createdAtMs': record['createdAtMs'],
        'expiresAtMs': record['expiresAtMs'],
    }


def validate_exports(items):
    if not isinstance(items, list) or len(items) > MAX_EXPORTS:
        raise ValueError()
    normalized = []
    seen = set()
    for item in items:
        if not isinstance(item, dict):
            raise ValueError()
        export_id = item.get('exportId')
        scope = item.get('scope')
        export_format = item.get('format')
        token_digest = item.get('tokenDigest')
        created_at = item.get('createdAtMs')
        expires_at = item.get('expiresAtMs')
        revoked_at = item.get('revokedAtMs')
        if not isinstance(export_id, str) or not re.fullmatch(r'[0-9a-f]{32}', export_id) or export_id in seen:
            raise ValueError()
        if scope not in EXPORT_SCOPES or export_format not in EXPORT_FORMATS or (scope, export_format) not in EXPORT_PAIRS:
            raise ValueError()
        if not isinstance(token_digest, str) or not re.fullmatch(r'[0-9a-f]{64}', token_digest):
            raise ValueError()
        if isinstance(created_at, bool) or not isinstance(created_at, int) or created_at < 0:
            raise ValueError()
        if isinstance(expires_at, bool) or not isinstance(expires_at, int) or expires_at <= created_at:
            raise ValueError()
        if expires_at - created_at > MAX_EXPORT_TTL_MS:
            raise ValueError()
        if revoked_at is not None and (isinstance(revoked_at, bool) or not isinstance(revoked_at, int) or revoked_at < created_at):
            raise ValueError()
        normalized.append({
            'exportId': export_id,
            'scope': scope,
            'format': export_format,
            'tokenDigest': token_digest,
            'createdAtMs': created_at,
            'expiresAtMs': expires_at,
            'revokedAtMs': revoked_at,
        })
        seen.add(export_id)
    return normalized


def validate_export_audit(items):
    if not isinstance(items, list) or len(items) > MAX_EXPORT_AUDIT:
        raise ValueError()
    normalized = []
    previous_event_id = 0
    for item in items:
        if not isinstance(item, dict):
            raise ValueError()
        event_id = item.get('eventId')
        export_id = item.get('exportId')
        action = item.get('action')
        at_ms = item.get('atMs')
        scope = item.get('scope')
        export_format = item.get('format')
        reason = item.get('reason')
        if isinstance(event_id, bool) or not isinstance(event_id, int) or event_id <= previous_event_id:
            raise ValueError()
        if not isinstance(export_id, str) or not re.fullmatch(r'[0-9a-f]{32}', export_id):
            raise ValueError()
        if action not in {'created', 'accessed', 'revoked', 'denied', 'expired', 'unavailable'}:
            raise ValueError()
        if isinstance(at_ms, bool) or not isinstance(at_ms, int) or at_ms < 0:
            raise ValueError()
        if scope not in EXPORT_SCOPES or export_format not in EXPORT_FORMATS or (scope, export_format) not in EXPORT_PAIRS:
            raise ValueError()
        if reason is not None and (not isinstance(reason, str) or not 0 < len(reason) <= 32):
            raise ValueError()
        normalized.append({
            'eventId': event_id,
            'exportId': export_id,
            'action': action,
            'atMs': at_ms,
            'scope': scope,
            'format': export_format,
            'reason': reason,
        })
        previous_event_id = event_id
    return normalized


def digest_device_token(token):
    return hashlib.sha256(token.encode('utf-8')).hexdigest()


def validate_export_url(value):
    parsed = urlsplit(unescape(value.strip()))
    if parsed.scheme.lower() not in {'http', 'https'} or not parsed.hostname or parsed.username or parsed.password:
        raise ValueError()
    for key in parse_qs(parsed.query, keep_blank_values=True):
        if key.lower() in EXPORT_URL_KEYS:
            raise ValueError()
    path_segments = [segment for segment in parsed.path.split('/') if segment]
    if len(path_segments) >= 4 and path_segments[0].lower() in {'live', 'movie', 'series'}:
        raise ValueError()
    return value


def validate_private_m3u(content):
    if not isinstance(content, str) or len(content.encode('utf-8')) > MAX_EXPORT_CONTENT_BYTES:
        raise ValueError()
    lines = content.splitlines()
    first_line = next((line.strip() for line in lines if line.strip()), '')
    if first_line.upper() != '#EXTM3U':
        raise ValueError()
    found_url = False
    for line in lines[1:]:
        stripped = line.strip()
        if not stripped or stripped.startswith('#'):
            continue
        validate_export_url(stripped)
        found_url = True
    if not found_url:
        raise ValueError()
    for value in re.findall(r'https?://[^\s"\'<>]+', content, re.IGNORECASE):
        validate_export_url(value)
    return content


def validate_private_xmltv(content):
    if not isinstance(content, str) or len(content.encode('utf-8')) > MAX_EXPORT_CONTENT_BYTES:
        raise ValueError()
    lowered = content.lower()
    if '<!doctype' in lowered or '<!entity' in lowered:
        raise ValueError()
    try:
        root = ElementTree.fromstring(content)
    except ElementTree.ParseError:
        raise ValueError()
    if root.tag != 'tv':
        raise ValueError()
    for value in re.findall(r'https?://[^\s"\'<>]+', content, re.IGNORECASE):
        validate_export_url(value)
    return content


def validate_private_export_content(scope, export_format, content):
    if (scope, export_format) not in EXPORT_PAIRS:
        raise ValueError()
    if (scope, export_format) == ('CATALOG_METADATA', 'JSON'):
        if content is not None:
            raise ValueError()
        return None
    if (scope, export_format) == ('PLAYLIST', 'M3U'):
        return validate_private_m3u(content)
    return validate_private_xmltv(content)


def public_export(record, now_ms=None, ephemeral_available=True):
    now_ms = int(time.time() * 1000) if now_ms is None else now_ms
    status = 'revoked' if record['revokedAtMs'] is not None else (
        'expired' if now_ms >= record['expiresAtMs'] else 'active'
    )
    if status == 'active' and record['scope'] != 'CATALOG_METADATA' and not ephemeral_available:
        status = 'unavailable'
    return {
        'exportId': record['exportId'],
        'scope': record['scope'],
        'format': record['format'],
        'createdAtMs': record['createdAtMs'],
        'expiresAtMs': record['expiresAtMs'],
        'revokedAtMs': record['revokedAtMs'],
        'status': status,
    }


class CompanionStore:
    def __init__(self, path=None):
        self.path = Path(path) if path else None
        self.lock = threading.Lock()
        self.ephemeral_exports = {}
        self.state = self._load()

    def snapshot(self):
        with self.lock:
            return self._public_snapshot()

    def catalog_snapshot(self):
        with self.lock:
            return json.loads(json.dumps(self.state['catalog']))

    def catalog_history_snapshot(self):
        with self.lock:
            return [
                {
                    'apiVersion': catalog['apiVersion'],
                    'revision': catalog['revision'],
                    'sourceRevision': catalog['sourceRevision'],
                    'fetchedAtMs': catalog['fetchedAtMs'],
                    'channelCount': len(catalog['channels']),
                }
                for catalog in reversed(self.state['catalogHistory'])
            ]

    def update_playback(self, playback):
        validated = validate_playback_state(playback)
        with self.lock:
            self.state['version'] += 1
            self.state['updatedAtMs'] = int(time.time() * 1000)
            self.state['playback'] = validated
            self._persist()
            return self._public_snapshot()

    def update_catalog(self, catalog, expected_revision=None):
        validated = validate_catalog(catalog)
        if expected_revision is not None and (
            isinstance(expected_revision, bool)
            or not isinstance(expected_revision, int)
            or expected_revision < 0
        ):
            raise ValueError()
        with self.lock:
            current_revision = self.state['catalog']['revision']
            if expected_revision is not None and expected_revision != current_revision:
                raise CatalogConflict(current_revision)
            return self._commit_catalog_locked(validated)

    def publish_manifest(self, manifest):
        catalog, acknowledgement = manifest_catalog(manifest)
        with self.lock:
            for saved in self.state['manifestAcks']:
                if saved['idempotency_key'] == acknowledgement['idempotency_key']:
                    return saved
            result = self._commit_catalog_locked(validate_catalog(catalog))
            del result
            self.state['manifestAcks'].append(acknowledgement)
            self.state['manifestAcks'] = self.state['manifestAcks'][-MAX_MANIFEST_ACKS:]
            self._persist()
            return acknowledgement

    def restore_catalog(self, revision, expected_revision=None):
        if isinstance(revision, bool) or not isinstance(revision, int) or revision < 1:
            raise ValueError()
        if expected_revision is not None and (
            isinstance(expected_revision, bool)
            or not isinstance(expected_revision, int)
            or expected_revision < 0
        ):
            raise ValueError()
        with self.lock:
            current_revision = self.state['catalog']['revision']
            if expected_revision is not None and expected_revision != current_revision:
                raise CatalogConflict(current_revision)
            target = next(
                (catalog for catalog in self.state['catalogHistory'] if catalog['revision'] == revision),
                None,
            )
            if target is None:
                raise CatalogVersionNotFound()
            return self._commit_catalog_locked(validate_catalog(target))

    def _commit_catalog_locked(self, validated):
        current = self.state['catalog']
        if current['revision'] > 0:
            self.state['catalogHistory'].append(json.loads(json.dumps(current)))
            self.state['catalogHistory'] = self.state['catalogHistory'][-MAX_CATALOG_HISTORY:]
        validated['revision'] = current['revision'] + 1
        self.state['version'] += 1
        self.state['updatedAtMs'] = int(time.time() * 1000)
        self.state['catalog'] = validated
        self._persist()
        return json.loads(json.dumps(validated))

    def list_devices(self):
        with self.lock:
            return self._public_devices()

    def _public_devices(self):
        return [
            {
                'deviceId': device['deviceId'],
                'label': device['label'],
                'householdId': device['householdId'],
                'createdAtMs': device['createdAtMs'],
                'revokedAtMs': device['revokedAtMs'],
            }
            for device in self.state['devices']
        ]

    def list_exports(self):
        with self.lock:
            return [
                public_export(item, ephemeral_available=item['exportId'] in self.ephemeral_exports)
                for item in self.state['exports']
            ]

    def export_audit_snapshot(self):
        with self.lock:
            return json.loads(json.dumps(self.state['exportAudit']))

    def _public_snapshot(self):
        snapshot = json.loads(json.dumps(self.state))
        snapshot.pop('catalogHistory', None)
        snapshot.pop('exports', None)
        snapshot.pop('exportAudit', None)
        snapshot.pop('backups', None)
        snapshot['devices'] = self._public_devices()
        return snapshot

    def pair_device(self, device_id, label, household_id='default-household'):
        if not isinstance(device_id, str) or not re.fullmatch(r'[A-Za-z0-9._-]{1,80}', device_id):
            raise ValueError()
        if not isinstance(label, str) or not 0 < len(label.strip()) <= 120:
            raise ValueError()
        household_id = validate_backup_identifier(household_id)
        token = secrets.token_urlsafe(32)
        now = int(time.time() * 1000)
        record = {
            'deviceId': device_id,
            'label': label.strip(),
            'householdId': household_id,
            'credentialDigest': digest_device_token(token),
            'createdAtMs': now,
            'revokedAtMs': None,
        }
        with self.lock:
            self.state['devices'] = [
                device for device in self.state['devices'] if device['deviceId'] != device_id
            ] + [record]
            self.state['version'] += 1
            self.state['updatedAtMs'] = now
            self._persist()
        return {
            'apiVersion': COMPANION_API_VERSION,
            'deviceId': device_id,
            'label': label.strip(),
            'householdId': household_id,
            'deviceToken': token,
            'createdAtMs': now,
        }

    def revoke_device(self, device_id):
        if not isinstance(device_id, str) or not device_id:
            raise ValueError()
        with self.lock:
            for device in self.state['devices']:
                if device['deviceId'] == device_id:
                    if device['revokedAtMs'] is None:
                        device['revokedAtMs'] = int(time.time() * 1000)
                        self.state['version'] += 1
                        self.state['updatedAtMs'] = device['revokedAtMs']
                        self._persist()
                    return {
                        'deviceId': device['deviceId'],
                        'label': device['label'],
                        'householdId': device['householdId'],
                        'createdAtMs': device['createdAtMs'],
                        'revokedAtMs': device['revokedAtMs'],
                    }
        return None

    def is_device_token_active(self, token):
        if not isinstance(token, str) or not token:
            return False
        digest = digest_device_token(token)
        with self.lock:
            return any(
                device['credentialDigest'] == digest and device['revokedAtMs'] is None
                for device in self.state['devices']
            )

    def is_device_token_active_for_household(self, token, household_id):
        if not isinstance(token, str) or not token:
            return False
        try:
            household_id = validate_backup_identifier(household_id)
        except ValueError:
            return False
        digest = digest_device_token(token)
        with self.lock:
            return any(
                device['credentialDigest'] == digest
                and device['householdId'] == household_id
                and device['revokedAtMs'] is None
                for device in self.state['devices']
            )

    def list_backups(self, household_id, now_ms=None):
        household_id = validate_backup_identifier(household_id)
        now_ms = int(time.time() * 1000) if now_ms is None else now_ms
        if isinstance(now_ms, bool) or not isinstance(now_ms, int) or now_ms < 0:
            raise ValueError()
        with self.lock:
            self.state['backups'] = [
                item for item in self.state['backups']
                if item['expiresAtMs'] is None or item['expiresAtMs'] > now_ms
            ]
            self._persist()
            return [
                public_backup(item)
                for item in sorted(
                    (item for item in self.state['backups'] if item['householdId'] == household_id),
                    key=lambda item: (-item['createdAtMs'], item['artifactId']),
                )
            ]

    def put_backup(self, artifact, now_ms=None):
        now_ms = int(time.time() * 1000) if now_ms is None else now_ms
        if isinstance(now_ms, bool) or not isinstance(now_ms, int) or now_ms < 0:
            raise ValueError()
        normalized = validate_backups([artifact])[0]
        if normalized['expiresAtMs'] is not None and normalized['expiresAtMs'] <= now_ms:
            raise ValueError()
        key = (normalized['householdId'], normalized['artifactId'])
        with self.lock:
            active_backups = [
                item for item in self.state['backups']
                if item['expiresAtMs'] is None or item['expiresAtMs'] > now_ms
            ]
            if len(active_backups) != len(self.state['backups']):
                self.state['backups'] = active_backups
                self._persist()
            if normalized['householdId'] not in {item['householdId'] for item in active_backups}:
                if len({item['householdId'] for item in active_backups}) >= MAX_BACKUP_HOUSEHOLDS:
                    raise ValueError()
            existing = next((item for item in self.state['backups'] if (item['householdId'], item['artifactId']) == key), None)
            if existing is not None:
                if existing != normalized:
                    raise BackupConflict(normalized['artifactId'])
                return public_backup(existing)
            self.state['backups'].append(normalized)
            household_items = sorted(
                (item for item in self.state['backups'] if item['householdId'] == normalized['householdId']),
                key=lambda item: (-item['createdAtMs'], item['artifactId']),
            )
            keep = {id(item) for item in household_items[:MAX_BACKUPS]}
            self.state['backups'] = [
                item for item in self.state['backups']
                if item['householdId'] != normalized['householdId'] or id(item) in keep
            ]
            self._persist()
            return public_backup(normalized)

    def get_backup(self, household_id, artifact_id, now_ms=None):
        household_id = validate_backup_identifier(household_id)
        artifact_id = validate_backup_identifier(artifact_id)
        now_ms = int(time.time() * 1000) if now_ms is None else now_ms
        if isinstance(now_ms, bool) or not isinstance(now_ms, int) or now_ms < 0:
            raise ValueError()
        with self.lock:
            item = next(
                (item for item in self.state['backups']
                 if item['householdId'] == household_id and item['artifactId'] == artifact_id),
                None,
            )
            if item is None:
                return None
            if item['expiresAtMs'] is not None and item['expiresAtMs'] <= now_ms:
                self.state['backups'].remove(item)
                self._persist()
                return None
            return json.loads(json.dumps(item))

    def delete_backup(self, household_id, artifact_id):
        household_id = validate_backup_identifier(household_id)
        artifact_id = validate_backup_identifier(artifact_id)
        with self.lock:
            for index, item in enumerate(self.state['backups']):
                if item['householdId'] == household_id and item['artifactId'] == artifact_id:
                    del self.state['backups'][index]
                    self._persist()
                    return True
            return False

    def _record_export_audit_locked(self, record, action, at_ms, reason=None):
        previous_id = self.state['exportAudit'][-1]['eventId'] if self.state['exportAudit'] else 0
        self.state['exportAudit'].append({
            'eventId': previous_id + 1,
            'exportId': record['exportId'],
            'action': action,
            'atMs': at_ms,
            'scope': record['scope'],
            'format': record['format'],
            'reason': reason,
        })
        self.state['exportAudit'] = self.state['exportAudit'][-MAX_EXPORT_AUDIT:]

    def create_export(self, scope, export_format, ttl_ms=None, content=None):
        if not isinstance(scope, str) or not isinstance(export_format, str):
            raise ValueError()
        scope = scope.strip().upper()
        export_format = export_format.strip().upper()
        normalized_content = validate_private_export_content(scope, export_format, content)
        if ttl_ms is None:
            ttl_ms = DEFAULT_EXPORT_TTL_MS
        if isinstance(ttl_ms, bool) or not isinstance(ttl_ms, int) or not MIN_EXPORT_TTL_MS <= ttl_ms <= MAX_EXPORT_TTL_MS:
            raise ValueError()
        now = int(time.time() * 1000)
        token = secrets.token_urlsafe(32)
        record = {
            'exportId': secrets.token_hex(16),
            'scope': scope.strip().upper(),
            'format': export_format.strip().upper(),
            'tokenDigest': digest_device_token(token),
            'createdAtMs': now,
            'expiresAtMs': now + ttl_ms,
            'revokedAtMs': None,
        }
        with self.lock:
            self.state['exports'] = [
                item for item in self.state['exports'] if item['expiresAtMs'] > now and item['revokedAtMs'] is None
            ]
            active_ids = {item['exportId'] for item in self.state['exports']}
            self.ephemeral_exports = {
                export_id: value
                for export_id, value in self.ephemeral_exports.items()
                if export_id in active_ids
            }
            if len(self.state['exports']) >= MAX_EXPORTS:
                raise ValueError()
            self.state['exports'].append(record)
            if normalized_content is not None:
                self.ephemeral_exports[record['exportId']] = normalized_content
            self._record_export_audit_locked(record, 'created', now)
            self.state['version'] += 1
            self.state['updatedAtMs'] = now
            self._persist()
        return {
            'apiVersion': COMPANION_API_VERSION,
            **public_export(record, now),
            'exportToken': token,
        }

    def revoke_export(self, export_id):
        if not isinstance(export_id, str) or not re.fullmatch(r'[0-9a-f]{32}', export_id):
            raise ValueError()
        with self.lock:
            record = next((item for item in self.state['exports'] if item['exportId'] == export_id), None)
            if record is None:
                return None
            if record['revokedAtMs'] is None:
                now = int(time.time() * 1000)
                record['revokedAtMs'] = now
                self.ephemeral_exports.pop(export_id, None)
                self._record_export_audit_locked(record, 'revoked', now)
                self.state['version'] += 1
                self.state['updatedAtMs'] = now
                self._persist()
            return public_export(record, ephemeral_available=record['exportId'] in self.ephemeral_exports)

    def read_export(self, export_id, token):
        if not isinstance(export_id, str) or not re.fullmatch(r'[0-9a-f]{32}', export_id):
            return 404, None, None, None
        with self.lock:
            record = next((item for item in self.state['exports'] if item['exportId'] == export_id), None)
            if record is None:
                return 404, None, None, None
            provided_digest = digest_device_token(token) if isinstance(token, str) else ''
            if not hmac.compare_digest(record['tokenDigest'], provided_digest):
                now = int(time.time() * 1000)
                self._record_export_audit_locked(record, 'denied', now, 'token')
                self._persist()
                return 401, None, None, None
            now = int(time.time() * 1000)
            if record['revokedAtMs'] is not None:
                self._record_export_audit_locked(record, 'denied', now, 'revoked')
                self._persist()
                return 410, None, None, None
            if now >= record['expiresAtMs']:
                self._record_export_audit_locked(record, 'expired', now, 'expired')
                self.ephemeral_exports.pop(export_id, None)
                self._persist()
                return 410, None, None, None
            if record['scope'] == 'CATALOG_METADATA':
                payload = json_bytes(self.state['catalog'])
                mime = 'application/json; charset=utf-8'
            else:
                content = self.ephemeral_exports.get(export_id)
                if content is None:
                    self._record_export_audit_locked(record, 'unavailable', now, 'restart')
                    self._persist()
                    return 410, None, None, None
                payload = content.encode('utf-8')
                mime = 'audio/x-mpegurl; charset=utf-8' if record['format'] == 'M3U' else 'application/xml; charset=utf-8'
            self._record_export_audit_locked(record, 'accessed', now)
            self._persist()
            return 200, payload, mime, public_export(record, now)

    def _load(self):
        if self.path is None or not self.path.exists():
            return default_state()
        try:
            item = json.loads(self.path.read_text(encoding='utf-8'))
            if not isinstance(item, dict):
                raise ValueError()
            version = item.get('version')
            updated_at = item.get('updatedAtMs')
            if isinstance(version, bool) or not isinstance(version, int) or version < 1:
                raise ValueError()
            if isinstance(updated_at, bool) or not isinstance(updated_at, int) or updated_at < 0:
                raise ValueError()
            raw_catalog = item.get('catalog', default_catalog())
            catalog = validate_catalog(raw_catalog)
            raw_revision = raw_catalog.get('revision', 0) if isinstance(raw_catalog, dict) else 0
            if isinstance(raw_revision, bool) or not isinstance(raw_revision, int) or raw_revision < 0:
                raise ValueError()
            catalog['revision'] = raw_revision
            catalog_history = validate_catalog_history(item.get('catalogHistory', []))
            exports = validate_exports(item.get('exports', []))
            export_audit = validate_export_audit(item.get('exportAudit', []))
            backups = validate_backups(item.get('backups', []))
            manifest_acks = item.get('manifestAcks', [])
            if (not isinstance(manifest_acks, list) or len(manifest_acks) > MAX_MANIFEST_ACKS
                    or any(not isinstance(ack, dict)
                           or not isinstance(ack.get('idempotency_key'), str)
                           or not isinstance(ack.get('revision'), str)
                           or ack.get('status') != 'accepted'
                           for ack in manifest_acks)):
                raise ValueError()
            return {
                'version': version,
                'updatedAtMs': updated_at,
                'playback': validate_playback_state(item.get('playback')),
                'catalog': catalog,
                'catalogHistory': catalog_history,
                'devices': validate_devices(item.get('devices', [])),
                'exports': exports,
                'exportAudit': export_audit,
                'manifestAcks': manifest_acks,
                'backups': backups,
            }
        except (OSError, ValueError, TypeError, json.JSONDecodeError):
            return default_state()

    def _persist(self):
        if self.path is None:
            return
        self.path.parent.mkdir(parents=True, exist_ok=True)
        temporary = self.path.with_name(f'.{self.path.name}.{secrets.token_hex(4)}.tmp')
        try:
            temporary.write_text(
                json.dumps(self.state, separators=(',', ':')),
                encoding='utf-8',
            )
            os.replace(temporary, self.path)
        finally:
            try:
                temporary.unlink()
            except FileNotFoundError:
                pass


def default_state_file():
    root = (
        os.environ.get('SUNDAYROOM_COMPANION_DIR')
        or os.environ.get('LOCALAPPDATA')
        or os.environ.get('XDG_STATE_HOME')
    )
    if root:
        return Path(root) / 'SundayRoom' / 'companion-state.json'
    return Path.home() / '.local' / 'state' / 'SundayRoom' / 'companion-state.json'


store = CompanionStore()
sync_store = SyncStore()


def state_snapshot():
    return store.snapshot()


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def respond(self, status, payload=b'', mime='application/json', headers=None):
        self.send_response(status)
        self.send_header('Content-Type', mime)
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Referrer-Policy', 'no-referrer')
        for key, value in (headers or {}).items():
            self.send_header(key, value)
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def route(self):
        url = urlsplit(self.path)
        query = parse_qs(url.query)
        if query.get('room') == [TOKEN]:
            return url.path, query, 'room'
        if store.is_device_token_active(self.headers.get('X-SundayRoom-Device')):
            return url.path, query, 'device'
        return '', {}, None

    def sync_authenticated(self):
        authorization = self.headers.get('Authorization', '')
        prefix = 'Bearer '
        if not authorization.startswith(prefix):
            return False
        token = authorization[len(prefix):].strip()
        return bool(token) and store.is_device_token_active(token)

    def backup_authenticated(self, household_id):
        authorization = self.headers.get('Authorization', '')
        prefix = 'Bearer '
        if not authorization.startswith(prefix):
            return False
        token = authorization[len(prefix):].strip()
        return bool(token) and store.is_device_token_active_for_household(token, household_id)

    def manifest_authenticated(self):
        authorization = self.headers.get('Authorization', '')
        return authorization == f'Bearer {TOKEN}'

    def sync_post(self, path):
        if not self.sync_authenticated():
            return self.respond(401)
        try:
            size = int(self.headers.get('Content-Length', '0'))
            if not 0 < size <= 2 * 1024 * 1024:
                return self.respond(413)
            item = json.loads(self.rfile.read(size))
            if not isinstance(item, dict) or item.get('apiVersion') != COMPANION_API_VERSION:
                raise SyncServiceError()
            profile_id = item.get('profileId')
            if path == '/api/v1/sync/pull':
                return self.respond(200, json_bytes(sync_store.pull(profile_id, item.get('cursor'))))
            return self.respond(
                200,
                json_bytes(sync_store.push(profile_id, item.get('changes'), item.get('resets'))),
            )
        except (SyncServiceError, TypeError, json.JSONDecodeError):
            return self.respond(400)

    def do_GET(self):
        raw_path = urlsplit(self.path).path
        if raw_path == '/healthz':
            return self.respond(200, json_bytes({
                'service': 'sunday-room-home-server',
                'version': SERVER_VERSION,
                'status': 'ok',
            }))
        if raw_path == '/api/roadmap':
            return self.respond(200, json_bytes(roadmap_snapshot()))
        if raw_path == '/api/capabilities':
            return self.respond(200, json_bytes(capabilities_snapshot()))
        if raw_path == '/studio':
            return self.respond(200, STUDIO_HTML, 'text/html; charset=utf-8')
        if raw_path == '/assets/sample.m3u':
            return self.respond(200, SAMPLE_M3U, 'audio/x-mpegurl; charset=utf-8')
        if raw_path == '/assets/sample.xmltv':
            return self.respond(200, SAMPLE_XMLTV, 'application/xml; charset=utf-8')
        if raw_path == '/api/v1/backups':
            household_id = parse_qs(urlsplit(self.path).query).get('householdId', [''])[0]
            if not self.backup_authenticated(household_id):
                return self.respond(401)
            try:
                return self.respond(200, json_bytes({
                    'apiVersion': COMPANION_API_VERSION,
                    'backups': store.list_backups(household_id),
                }))
            except ValueError:
                return self.respond(400)
        if raw_path.startswith('/api/v1/backups/'):
            household_id = parse_qs(urlsplit(self.path).query).get('householdId', [''])[0]
            artifact_id = raw_path.rsplit('/', 1)[-1]
            if not self.backup_authenticated(household_id):
                return self.respond(401)
            try:
                artifact = store.get_backup(household_id, artifact_id)
            except ValueError:
                return self.respond(400)
            if artifact is None:
                return self.respond(404, json_bytes({
                    'apiVersion': COMPANION_API_VERSION,
                    'status': 404,
                }))
            return self.respond(200, json_bytes({
                'apiVersion': COMPANION_API_VERSION,
                'backup': artifact,
            }))
        if raw_path.startswith('/api/exports/') and raw_path not in ('/api/exports/audit', '/api/exports/revoke'):
            export_id = raw_path.rsplit('/', 1)[-1]
            token = parse_qs(urlsplit(self.path).query).get('token', [''])[0]
            status, payload, mime, record = store.read_export(export_id, token)
            if status != 200:
                return self.respond(status)
            filename = {
                'JSON': 'sundayroom-catalog.json',
                'M3U': 'sundayroom-playlist.m3u',
                'XMLTV': 'sundayroom-guide.xmltv',
            }[record['format']]
            return self.respond(
                200,
                payload,
                mime,
                {'Content-Disposition': f'attachment; filename="{filename}"'},
            )
        path, query, scope = self.route()
        if path == '/':
            return self.respond(200, HTML, 'text/html; charset=utf-8')
        if path == '/api/state':
            return self.respond(200, json_bytes(state_snapshot()))
        if path == '/api/catalog':
            return self.respond(200, json_bytes(store.catalog_snapshot()))
        if path == '/api/catalog/history':
            if scope != 'room':
                return self.respond(404)
            return self.respond(200, json_bytes(store.catalog_history_snapshot()))
        if path == '/api/devices':
            if scope != 'room':
                return self.respond(404)
            return self.respond(200, json_bytes(store.list_devices()))
        if path == '/api/exports':
            if scope != 'room':
                return self.respond(404)
            return self.respond(200, json_bytes(store.list_exports()))
        if path == '/api/exports/audit':
            if scope != 'room':
                return self.respond(404)
            return self.respond(200, json_bytes(store.export_audit_snapshot()))
        if path != '/api':
            return self.respond(404)
        try:
            cursor = int(query.get('after', ['0'])[0])
        except ValueError:
            return self.respond(400)
        with lock:
            batch = [event for event in events if event['id'] > cursor]
        self.respond(200, json_bytes(batch))

    def do_POST(self):
        raw_path = urlsplit(self.path).path
        if raw_path in ('/api/v1/sync/pull', '/api/v1/sync/push'):
            return self.sync_post(raw_path)
        if raw_path == '/api/v1/backups':
            try:
                size = int(self.headers.get('Content-Length', '0'))
                if not 0 < size <= MAX_BACKUP_BODY_BYTES:
                    return self.respond(413)
                item = json.loads(self.rfile.read(size))
                if not isinstance(item, dict):
                    raise ValueError()
                household_id = item.get('householdId')
                if not self.backup_authenticated(household_id):
                    return self.respond(401)
                result = store.put_backup(item)
                return self.respond(200, json_bytes({
                    'apiVersion': COMPANION_API_VERSION,
                    'backup': result,
                }))
            except BackupConflict as error:
                return self.respond(409, json_bytes({
                    'apiVersion': COMPANION_API_VERSION,
                    'error': str(error),
                    'artifactId': error.artifact_id,
                }))
            except (ValueError, TypeError, json.JSONDecodeError):
                return self.respond(400)
        if raw_path == '/manifest':
            if not self.manifest_authenticated():
                return self.respond(401)
            try:
                size = int(self.headers.get('Content-Length', '0'))
                if not 0 < size <= MAX_CATALOG_BODY_BYTES:
                    return self.respond(413)
                item = json.loads(self.rfile.read(size))
                catalog, acknowledgement = manifest_catalog(item)
                store.publish_manifest(item)
                return self.respond(200, json_bytes(acknowledgement))
            except (ValueError, TypeError, json.JSONDecodeError):
                return self.respond(400)
        path, _, scope = self.route()
        if path not in (
            '/api', '/api/state', '/api/catalog', '/api/catalog/restore',
            '/api/devices/pair', '/api/devices/revoke', '/api/exports',
            '/api/exports/revoke',
        ):
            return self.respond(404)
        try:
            size = int(self.headers.get('Content-Length', '0'))
            max_size = MAX_CATALOG_BODY_BYTES if path == '/api/catalog' else (
                MAX_EXPORT_BODY_BYTES if path == '/api/exports' else 8192
            )
            if not 0 < size <= max_size:
                return self.respond(413)
            item = json.loads(self.rfile.read(size))
            if not isinstance(item, dict):
                raise ValueError()
            if path == '/api/state':
                return self.respond(200, json_bytes(store.update_playback(item.get('playback'))))
            if path == '/api/catalog':
                if scope != 'room':
                    return self.respond(404)
                expected_revision = item.pop('expectedRevision', None)
                return self.respond(200, json_bytes(store.update_catalog(item, expected_revision)))
            if path == '/api/catalog/restore':
                if scope != 'room':
                    return self.respond(404)
                expected_revision = item.get('expectedRevision')
                return self.respond(200, json_bytes(store.restore_catalog(item.get('revision'), expected_revision)))
            if path == '/api/devices/pair':
                if scope != 'room':
                    return self.respond(404)
                return self.respond(201, json_bytes(store.pair_device(
                    item.get('deviceId'), item.get('label'), item.get('householdId', 'default-household'),
                )))
            if path == '/api/devices/revoke':
                if scope != 'room':
                    return self.respond(404)
                revoked = store.revoke_device(item.get('deviceId'))
                return self.respond(200, json_bytes(revoked)) if revoked else self.respond(404)
            if path == '/api/exports':
                if scope != 'room':
                    return self.respond(404)
                return self.respond(201, json_bytes(store.create_export(
                    item.get('scope'), item.get('format'), item.get('ttlMs'), item.get('content'),
                )))
            if path == '/api/exports/revoke':
                if scope != 'room':
                    return self.respond(404)
                revoked = store.revoke_export(item.get('exportId'))
                return self.respond(200, json_bytes(revoked)) if revoked else self.respond(404)
            if item['league'] not in (0, 1):
                raise ValueError()
            for key, limit in [('msg', 650), ('client', 64), ('author', 40)]:
                if not isinstance(item[key], str) or not 0 < len(item[key]) <= limit:
                    raise ValueError()
            event = {key: item[key] for key in ('league', 'author', 'msg', 'client')}
            event['play'] = item.get('play') is True
        except CatalogConflict as error:
            return self.respond(409, json_bytes({
                'error': str(error),
                'currentRevision': error.current_revision,
            }))
        except CatalogVersionNotFound:
            return self.respond(404)
        except (ValueError, TypeError, KeyError, json.JSONDecodeError):
            return self.respond(400)
        with lock:
            event['id'] = events[-1]['id'] + 1 if events else 1
            events.append(event)
        self.respond(201, b'{}')

    def do_DELETE(self):
        raw_path = urlsplit(self.path).path
        if not raw_path.startswith('/api/v1/backups/'):
            return self.respond(404)
        household_id = parse_qs(urlsplit(self.path).query).get('householdId', [''])[0]
        artifact_id = raw_path.rsplit('/', 1)[-1]
        if not self.backup_authenticated(household_id):
            return self.respond(401)
        try:
            deleted = store.delete_backup(household_id, artifact_id)
        except ValueError:
            return self.respond(400)
        if not deleted:
            return self.respond(404, json_bytes({
                'apiVersion': COMPANION_API_VERSION,
                'status': 404,
            }))
        return self.respond(200, json_bytes({
            'apiVersion': COMPANION_API_VERSION,
            'deleted': True,
        }))


def local_host():
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
        try:
            sock.connect(('192.0.2.1', 9))
            return sock.getsockname()[0]
        except OSError:
            return socket.gethostbyname(socket.gethostname())


def main():
    parser = argparse.ArgumentParser(description='Run the private Sunday Room PC companion.')
    parser.add_argument('--host', default='', help='Bind address; default exposes the room on the local network.')
    parser.add_argument('--port', type=int, default=0, help='TCP port; default chooses an available port.')
    parser.add_argument(
        '--state-file',
        type=Path,
        default=None,
        help='Persistent metadata state path; default uses the platform state directory.',
    )
    parser.add_argument(
        '--public-host',
        default=os.environ.get('SUNDAYROOM_PUBLIC_HOST'),
        help='Host name or LAN address used in generated room links; defaults to local host detection.',
    )
    args = parser.parse_args()
    global store
    store = CompanionStore(args.state_file or default_state_file())
    global sync_store
    sync_store = SyncStore(sync_state_path(args.state_file or default_state_file()))
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    host = args.public_host or local_host()
    token_path = write_room_token()
    link_path = write_room_link(host, server.server_port)
    print(f'Open on your home network after appending the room token: http://{host}:{server.server_port}/', flush=True)
    print(f'Health check: http://{host}:{server.server_port}/healthz', flush=True)
    print(f'Playlist Studio: http://{host}:{server.server_port}/studio', flush=True)
    print(f'Room token handoff: {token_path or "unavailable"}', flush=True)
    print(f'Room link handoff: {link_path or "unavailable"}', flush=True)
    print(f'Metadata state: {store.path}', flush=True)
    print('In the game view, open Phone companion and scan the code. Ctrl+C ends the room.', flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.server_close()


if __name__ == '__main__':
    main()
