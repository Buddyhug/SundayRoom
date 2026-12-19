"""Provide a local-only sundayroom.v1 sync service for the PC companion."""
import json
import os
import re
import threading
import tempfile
from pathlib import Path


API_VERSION = 'sundayroom.v1'
MAX_PROFILE_ID = 80
MAX_ENTITY_ID = 240
MAX_DEVICE_ID = 80
MAX_PAYLOAD_BYTES = 64 * 1024
MAX_PUSH_ITEMS = 1_000

ENTITY_TYPES = {
    'PROFILE', 'DEVICE', 'PROVIDER_SOURCE', 'CHANNEL_CUSTOMIZATION',
    'PLAYLIST_RULES', 'FAVORITE', 'WATCH_STATE', 'WATCH_HISTORY',
    'WATCHLIST', 'HISTORY_RESET',
}
RESET_SCOPES = {'WATCH_PROGRESS', 'WATCH_HISTORY', 'ALL_PROFILE_HISTORY'}
SENSITIVE_KEYS = {
    'url', 'uri', 'password', 'token', 'access_token', 'username',
    'stream', 'streamurl', 'playbackurl', 'playlisturl',
}


class SyncServiceError(ValueError):
    pass


def sync_state_path(metadata_path):
    if metadata_path is None:
        return None
    path = Path(metadata_path)
    return path.with_name(f'{path.stem}-sync{path.suffix}')


def _copy(value):
    return json.loads(json.dumps(value))


def _required_text(value, limit, pattern=None):
    if not isinstance(value, str) or not 0 < len(value.strip()) <= limit:
        raise SyncServiceError()
    value = value.strip()
    if pattern and not re.fullmatch(pattern, value):
        raise SyncServiceError()
    return value


def _non_negative_int(value):
    if isinstance(value, bool) or not isinstance(value, int) or value < 0:
        raise SyncServiceError()
    return value


def _sensitive_key(key):
    normalized = re.sub(r'[-_\s]', '', key.casefold())
    return normalized in {'url', 'uri', 'token', 'apikey', 'authorization', 'bearer',
                          'secret', 'accesstoken', 'refreshtoken', 'password',
                          'username', 'stream', 'streamurl', 'playlisturl', 'playbackurl'}


def _contains_sensitive(value):
    if isinstance(value, dict):
        return any(
            _sensitive_key(str(key)) or _contains_sensitive(child)
            for key, child in value.items()
        )
    if isinstance(value, list):
        return any(_contains_sensitive(child) for child in value)
    if isinstance(value, str):
        return '://' in value or value.strip().casefold().startswith('bearer ')
    return False


def _safe_payload(value):
    if not isinstance(value, str) or len(value.encode('utf-8')) > MAX_PAYLOAD_BYTES:
        raise SyncServiceError()
    lowered = value.lower()
    if '://' in lowered or any(
        re.search(rf'(?<![a-z0-9]){re.escape(key)}(?![a-z0-9])', lowered)
        for key in SENSITIVE_KEYS
    ):
        raise SyncServiceError()
    try:
        decoded = json.loads(value)
    except json.JSONDecodeError:
        decoded = None
    if decoded is not None and _contains_sensitive(decoded):
        raise SyncServiceError()
    return value


def _normalize_entity(entity, profile_id):
    if not isinstance(entity, dict) or entity.get('apiVersion') != API_VERSION:
        raise SyncServiceError()
    entity_type = _required_text(entity.get('entityType'), 64)
    if entity_type not in ENTITY_TYPES:
        raise SyncServiceError()
    entity_id = _required_text(entity.get('entityId'), MAX_ENTITY_ID)
    if '://' in entity_id or entity_id.casefold().startswith('bearer '):
        raise SyncServiceError()
    entity_profile = _required_text(entity.get('profileId'), MAX_PROFILE_ID, r'[A-Za-z0-9._-]+')
    if entity_profile != profile_id:
        raise SyncServiceError()
    version = entity.get('version')
    if not isinstance(version, dict):
        raise SyncServiceError()
    revision = _non_negative_int(version.get('revision'))
    changed_at = _non_negative_int(version.get('changedAtMs'))
    device_id = _required_text(version.get('deviceId'), MAX_DEVICE_ID, r'[A-Za-z0-9._-]+')
    payload = entity.get('payload')
    deleted_at = entity.get('deletedAtMs')
    if deleted_at is not None:
        deleted_at = _non_negative_int(deleted_at)
    if payload is None:
        if deleted_at is None:
            raise SyncServiceError()
    else:
        payload = _safe_payload(payload)
    return {
        'apiVersion': API_VERSION,
        'entityType': entity_type,
        'entityId': entity_id,
        'profileId': entity_profile,
        'version': {
            'revision': revision,
            'changedAtMs': changed_at,
            'deviceId': device_id,
        },
        'payload': payload,
        'deletedAtMs': deleted_at,
    }


def _normalize_reset(reset, profile_id):
    if not isinstance(reset, dict):
        raise SyncServiceError()
    reset_profile = _required_text(reset.get('profileId'), MAX_PROFILE_ID, r'[A-Za-z0-9._-]+')
    scope = _required_text(reset.get('scope'), 64)
    if reset_profile != profile_id or scope not in RESET_SCOPES:
        raise SyncServiceError()
    return {
        'profileId': reset_profile,
        'scope': scope,
        'resetAtMs': _non_negative_int(reset.get('resetAtMs')),
        'issuedAtMs': _non_negative_int(reset.get('issuedAtMs')),
        'deviceId': _required_text(reset.get('deviceId'), MAX_DEVICE_ID, r'[A-Za-z0-9._-]+'),
    }


def _entity_version(entity):
    version = entity['version']
    return version['revision'], version['changedAtMs'], version['deviceId']


def merge_entity(local, remote):
    if local is None:
        return remote
    if remote is None:
        return local
    local_deleted = local['deletedAtMs'] is not None
    remote_deleted = remote['deletedAtMs'] is not None
    if (
        local['version']['revision'] == remote['version']['revision']
        and local['version']['changedAtMs'] == remote['version']['changedAtMs']
        and local_deleted != remote_deleted
    ):
        return local if local_deleted else remote
    if _entity_version(local) > _entity_version(remote):
        return local
    if _entity_version(remote) > _entity_version(local):
        return remote
    if local_deleted != remote_deleted:
        return local if local_deleted else remote
    return local if local['version']['deviceId'] >= remote['version']['deviceId'] else remote


def _merge_reset(local, remote):
    if local is None:
        return remote
    if remote is None:
        return local
    local_version = local['resetAtMs'], local['issuedAtMs'], local['deviceId']
    remote_version = remote['resetAtMs'], remote['issuedAtMs'], remote['deviceId']
    return remote if remote_version > local_version else local


class SyncStore:
    def __init__(self, path=None):
        self.path = Path(path) if path else None
        self.lock = threading.Lock()
        self.state = self._load()

    def pull(self, profile_id, cursor=None):
        profile_id = _required_text(profile_id, MAX_PROFILE_ID, r'[A-Za-z0-9._-]+')
        start = self._cursor(cursor)
        with self.lock:
            profile = self._profile_locked(profile_id)
            if start > profile['cursor']:
                raise SyncServiceError()
            return self._page_locked(profile, start)

    def push(self, profile_id, changes, resets):
        profile_id = _required_text(profile_id, MAX_PROFILE_ID, r'[A-Za-z0-9._-]+')
        if not isinstance(changes, list) or len(changes) > MAX_PUSH_ITEMS:
            raise SyncServiceError()
        if not isinstance(resets, list) or len(resets) > MAX_PUSH_ITEMS:
            raise SyncServiceError()
        normalized_changes = [_normalize_entity(change, profile_id) for change in changes]
        normalized_resets = [_normalize_reset(reset, profile_id) for reset in resets]
        with self.lock:
            # Values are immutable once normalized. Stage the new containers
            # separately so a failed disk write cannot advance any live cursor.
            old = self.state['profiles'].get(profile_id)
            profile = {
                'cursor': old['cursor'] if old else 0,
                'entities': dict(old['entities']) if old else {},
                'resets': dict(old['resets']) if old else {},
                'events': list(old['events']) if old else [],
            }
            acknowledgements = []
            reset_acknowledgements = []
            for change in normalized_changes:
                key = f"{change['entityType']}:{change['entityId']}"
                current = profile['entities'].get(key)
                winner = merge_entity(current, change)
                if current != winner:
                    profile['entities'][key] = _copy(winner)
                    self._append_event_locked(profile, 'change', winner)
                acknowledgements.append(_copy(profile['entities'][key]))
            for reset in normalized_resets:
                current = profile['resets'].get(reset['scope'])
                winner = _merge_reset(current, reset)
                if current != winner:
                    profile['resets'][reset['scope']] = _copy(winner)
                    self._append_event_locked(profile, 'reset', winner)
                reset_acknowledgements.append(_copy(profile['resets'][reset['scope']]))
            if profile['cursor'] != (old['cursor'] if old else 0):
                candidate = {'profiles': {**self.state['profiles'], profile_id: profile}}
                self._persist(candidate)
                self.state = candidate
            return {
                'apiVersion': API_VERSION,
                'acknowledgedChanges': acknowledgements,
                'acknowledgedResets': reset_acknowledgements,
                'serverPage': self._page_locked(profile),
            }

    def _page_locked(self, profile, start=0):
        changes = []
        resets = []
        for event in profile['events']:
            if event['sequence'] <= start:
                continue
            if event['kind'] == 'change':
                changes.append(_copy(event['value']))
            else:
                resets.append(_copy(event['value']))
        return {
            'apiVersion': API_VERSION,
            'cursor': str(profile['cursor']),
            'changes': changes,
            'resets': resets,
        }

    def _append_event_locked(self, profile, kind, value):
        profile['cursor'] += 1
        profile['events'].append({
            'sequence': profile['cursor'],
            'kind': kind,
            'value': _copy(value),
        })

    def _cursor(self, cursor):
        if cursor in (None, ''):
            return 0
        if isinstance(cursor, bool) or not isinstance(cursor, (int, str)) or not re.fullmatch(r"[0-9]{1,20}", str(cursor)):
            raise SyncServiceError()
        try:
            value = int(cursor)
        except (TypeError, ValueError):
            raise SyncServiceError()
        if value < 0:
            raise SyncServiceError()
        return value

    def _profile_locked(self, profile_id):
        profiles = self.state['profiles']
        if profile_id not in profiles:
            profiles[profile_id] = {
                'cursor': 0,
                'entities': {},
                'resets': {},
                'events': [],
            }
        return profiles[profile_id]

    def _load(self):
        if self.path is None or not self.path.exists():
            return {'profiles': {}}
        try:
            value = json.loads(self.path.read_text(encoding='utf-8'))
            if not isinstance(value, dict) or not isinstance(value.get('profiles'), dict):
                raise ValueError()
            for profile_id, profile in value['profiles'].items():
                normalized_id = _required_text(profile_id, MAX_PROFILE_ID, r'[A-Za-z0-9._-]+')
                if normalized_id != profile_id or not isinstance(profile, dict):
                    raise ValueError()
                if _non_negative_int(profile.get('cursor')) != profile.get('cursor'):
                    raise ValueError()
                if not isinstance(profile.get('entities'), dict) or not isinstance(profile.get('resets'), dict):
                    raise ValueError()
                if not isinstance(profile.get('events'), list):
                    raise ValueError()
                for entity in profile['entities'].values():
                    _normalize_entity(entity, profile_id)
                for reset in profile['resets'].values():
                    _normalize_reset(reset, profile_id)
                previous_sequence = 0
                for event in profile['events']:
                    if not isinstance(event, dict):
                        raise ValueError()
                    sequence = _non_negative_int(event.get('sequence'))
                    if sequence <= previous_sequence or sequence > profile['cursor']:
                        raise ValueError()
                    kind = event.get('kind')
                    if kind == 'change':
                        _normalize_entity(event.get('value'), profile_id)
                    elif kind == 'reset':
                        _normalize_reset(event.get('value'), profile_id)
                    else:
                        raise ValueError()
                    previous_sequence = sequence
                if previous_sequence != profile['cursor']:
                    raise ValueError()
            return value
        except (OSError, ValueError, TypeError, json.JSONDecodeError):
            return {'profiles': {}}

    def _persist(self, candidate):
        if self.path is None:
            return
        self.path.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8', dir=self.path.parent,
                                         prefix='.sync-', delete=False) as output:
            temporary = Path(output.name)
            try:
                json.dump(candidate, output, separators=(',', ':'))
                output.flush()
                os.fsync(output.fileno())
                output.close()
                os.replace(temporary, self.path)
            finally:
                output.close()
                temporary.unlink(missing_ok=True)
