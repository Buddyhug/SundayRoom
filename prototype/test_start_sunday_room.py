import json
import tempfile
import threading
import time
import unittest
from http.client import HTTPConnection
from urllib.parse import urlencode

import Start_Sunday_Room as app


class SundayRoomServerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.state_dir = tempfile.TemporaryDirectory()
        state_path = app.Path(cls.state_dir.name) / 'companion-state.json'
        cls.previous_store = app.store
        cls.previous_sync_store = app.sync_store
        app.store = app.CompanionStore(state_path)
        app.sync_store = app.SyncStore(app.sync_state_path(state_path))
        cls.server = app.ThreadingHTTPServer(('127.0.0.1', 0), app.Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=2)
        app.store = cls.previous_store
        app.sync_store = cls.previous_sync_store
        cls.state_dir.cleanup()

    def request(self, method, path, payload=None, headers=None):
        connection = HTTPConnection('127.0.0.1', self.server.server_port, timeout=2)
        body = None if payload is None else json.dumps(payload).encode('utf-8')
        request_headers = dict(headers or {})
        if body is not None:
            request_headers['Content-Type'] = 'application/json'
        connection.request(method, path, body=body, headers=request_headers)
        response = connection.getresponse()
        data = response.read()
        connection.close()
        return response.status, json.loads(data) if data else None

    def request_bytes(self, method, path, payload=None, headers=None):
        connection = HTTPConnection('127.0.0.1', self.server.server_port, timeout=2)
        body = None if payload is None else json.dumps(payload).encode('utf-8')
        request_headers = dict(headers or {})
        if body is not None:
            request_headers['Content-Type'] = 'application/json'
        connection.request(method, path, body=body, headers=request_headers)
        response = connection.getresponse()
        data = response.read()
        response_headers = dict(response.getheaders())
        connection.close()
        return response.status, response_headers, data

    def room_path(self, path):
        return f'{path}?{urlencode({"room": app.TOKEN})}'

    def test_health_does_not_expose_room_token(self):
        status, body = self.request('GET', '/healthz')
        self.assertEqual(200, status)
        self.assertEqual('ok', body['status'])
        self.assertNotIn(app.TOKEN, json.dumps(body))

    def test_roadmap_endpoint_exposes_redacted_progress(self):
        status, body = self.request('GET', '/api/roadmap')
        self.assertEqual(200, status)
        self.assertEqual('sundayroom.roadmap.v1', body['apiVersion'])
        self.assertEqual(28, body['completed_items'])
        self.assertEqual(54, body['delivered_items'])
        self.assertIn('CLD-07', body['partial_items'])
        self.assertNotIn(app.TOKEN, json.dumps(body))

    def test_capabilities_endpoint_exposes_redacted_client_foundation(self):
        status, body = self.request('GET', '/api/capabilities')
        self.assertEqual(200, status)
        self.assertEqual('sundayroom.capabilities.v1', body['apiVersion'])
        platforms = {platform['id']: platform for platform in body['platforms']}
        self.assertEqual('reference', platforms['NVIDIA_SHIELD']['delivery'])
        self.assertIn('live_playback', platforms['ANDROID_MOBILE']['capabilities'])
        self.assertIn('xmltv_guide', platforms['APPLE_TV']['capabilities'])
        self.assertIn('voice_controls', platforms['APPLE_TV']['capabilities'])
        self.assertIn('voice_controls', platforms['APPLE_MOBILE']['capabilities'])
        self.assertNotIn('voice_controls', platforms['ANDROID_MOBILE']['capabilities'])
        self.assertEqual('metadata_only', platforms['WEB_COMPANION']['delivery'])
        self.assertNotIn('password', json.dumps(body).lower())
        self.assertNotIn('://', json.dumps(body))
        self.assertNotIn(app.TOKEN, json.dumps(body))

    def test_room_link_handoff_is_file_based(self):
        with tempfile.TemporaryDirectory() as directory:
            previous_temp = app.os.environ.get('TEMP')
            app.os.environ['TEMP'] = directory
            try:
                token_path = app.write_room_token()
                link_path = app.write_room_link('192.0.2.10', 64948)
                self.assertEqual(app.TOKEN, token_path.read_text(encoding='utf-8'))
                link = link_path.read_text(encoding='utf-8')
                self.assertIn('http://192.0.2.10:64948/?room=', link)
                self.assertIn('http://192.0.2.10:64948/studio?room=', link)
                self.assertNotEqual(link.split('room=', 1)[1].splitlines()[0], '')
            finally:
                if previous_temp is None:
                    app.os.environ.pop('TEMP', None)
                else:
                    app.os.environ['TEMP'] = previous_temp

    def test_metadata_endpoints_require_room_or_device_scope(self):
        for method, path, payload in [
            ('GET', '/api/state', None),
            ('POST', '/api/state', {'playback': {'channel': 'Blocked'}}),
            ('GET', '/api/catalog', None),
            ('GET', '/api/catalog/history', None),
        ]:
            status, _ = self.request(method, path, payload)
            self.assertEqual(404, status)

    def test_playlist_studio_is_public_and_does_not_expose_room_token(self):
        connection = HTTPConnection('127.0.0.1', self.server.server_port, timeout=2)
        connection.request('GET', '/studio')
        response = connection.getresponse()
        body = response.read().decode('utf-8')
        connection.close()
        self.assertEqual(200, response.status)
        self.assertIn('Playlist Studio', body)
        self.assertNotIn(app.TOKEN, body)

    def test_studio_sample_fixtures_are_public_and_static(self):
        for path, marker in [('/assets/sample.m3u', '#EXTM3U'), ('/assets/sample.xmltv', '<tv')]:
            connection = HTTPConnection('127.0.0.1', self.server.server_port, timeout=2)
            connection.request('GET', path)
            response = connection.getresponse()
            body = response.read().decode('utf-8')
            connection.close()
            self.assertEqual(200, response.status)
            self.assertIn(marker, body)
            self.assertNotIn(app.TOKEN, body)

    def test_state_round_trip_contains_metadata_only(self):
        status, body = self.request(
            'POST',
            self.room_path('/api/state'),
            {'playback': {'channel': 'Sample RedZone', 'isPlaying': True, 'positionMs': 1234}},
        )
        self.assertEqual(200, status)
        self.assertEqual('Sample RedZone', body['playback']['channel'])
        self.assertTrue(body['playback']['isPlaying'])

        status, snapshot = self.request('GET', self.room_path('/api/state'))
        self.assertEqual(200, status)
        self.assertEqual(body, snapshot)
        snapshot_text = json.dumps(snapshot).lower()
        self.assertNotIn('https://', snapshot_text)
        self.assertNotIn('playbackurl', snapshot_text)

    def test_state_rejects_credentials_and_stream_urls(self):
        status, _ = self.request(
            'POST',
            self.room_path('/api/state'),
            {'playback': {'channel': 'Bad', 'isPlaying': True, 'positionMs': 0, 'url': 'https://example.test'}},
        )
        self.assertEqual(400, status)

    def test_streamforge_manifest_projects_metadata_and_returns_ack(self):
        before_status, before_catalog = self.request('GET', self.room_path('/api/catalog'))
        self.assertEqual(200, before_status)
        manifest = {
            'version': '2026-01',
            'revision': 'rev-streamforge-1',
            'published_at': '2026-12-15T18:00:00Z',
            'idempotency_key': 'publish-streamforge-1',
            'channels': [{
                'channel_id': 'sports-redzone',
                'name': 'Sunday RedZone',
                'logo': 'https://example.test/logo.png',
                'programs': [{
                    'program_id': 'game-1',
                    'title': 'Live Game',
                    'starts_at': '2026-12-15T18:00:00Z',
                    'ends_at': '2026-12-15T22:00:00Z',
                    'playback_url': 'https://provider.invalid/secret.m3u8?token=redacted',
                }],
            }],
        }
        status, acknowledgement = self.request(
            'POST', '/manifest', manifest,
            {'Authorization': f'Bearer {app.TOKEN}'},
        )
        self.assertEqual(200, status)
        self.assertEqual('accepted', acknowledgement['status'])
        self.assertEqual('rev-streamforge-1', acknowledgement['revision'])
        status, retry_acknowledgement = self.request(
            'POST', '/manifest', manifest,
            {'Authorization': f'Bearer {app.TOKEN}'},
        )
        self.assertEqual(200, status)
        self.assertEqual(acknowledgement, retry_acknowledgement)

        status, catalog = self.request('GET', self.room_path('/api/catalog'))
        self.assertEqual(200, status)
        self.assertEqual('rev-streamforge-1', catalog['sourceRevision'])
        self.assertEqual(before_catalog['revision'] + 1, catalog['revision'])
        self.assertEqual('Sunday RedZone', catalog['channels'][0]['name'])
        catalog_text = json.dumps(catalog).lower()
        self.assertNotIn('playback_url', catalog_text)
        self.assertNotIn('provider.invalid', catalog_text)

    def test_streamforge_manifest_requires_room_bearer(self):
        status, _ = self.request('POST', '/manifest', {
            'version': '2026-01',
            'revision': 'rev-1',
            'published_at': '2026-12-15T18:00:00Z',
            'idempotency_key': 'publish-1',
            'channels': [],
        })
        self.assertEqual(401, status)

    def test_streamforge_manifest_idempotency_survives_restart(self):
        manifest = {
            'version': '2026-01',
            'revision': 'rev-persisted',
            'published_at': '2026-12-15T18:00:00Z',
            'idempotency_key': 'publish-persisted',
            'channels': [],
        }
        with tempfile.TemporaryDirectory() as directory:
            path = app.Path(directory) / 'companion-state.json'
            first = app.CompanionStore(path)
            first_ack = first.publish_manifest(manifest)
            first_revision = first.catalog_snapshot()['revision']
            restarted = app.CompanionStore(path)
            second_ack = restarted.publish_manifest(manifest)
            self.assertEqual(first_ack, second_ack)
            self.assertEqual(first_revision, restarted.catalog_snapshot()['revision'])

    def test_streamforge_manifest_rejects_invalid_program_time_range(self):
        manifest = {
            'version': '2026-01',
            'revision': 'rev-invalid-time',
            'published_at': '2026-12-15T18:00:00Z',
            'idempotency_key': 'publish-invalid-time',
            'channels': [{
                'channel_id': 'sports',
                'name': 'Sports',
                'programs': [{
                    'program_id': 'bad',
                    'title': 'Bad range',
                    'starts_at': '2026-12-15T20:00:00Z',
                    'ends_at': '2026-12-15T19:00:00Z',
                }],
            }],
        }
        status, _ = self.request(
            'POST', '/manifest', manifest,
            {'Authorization': f'Bearer {app.TOKEN}'},
        )
        self.assertEqual(400, status)

    def test_companion_store_persists_metadata_across_restart(self):
        with tempfile.TemporaryDirectory() as directory:
            path = app.Path(directory) / 'companion-state.json'
            first = app.CompanionStore(path)
            saved = first.update_playback({
                'channel': 'Sample RedZone',
                'isPlaying': True,
                'positionMs': 9876,
            })

            second = app.CompanionStore(path)
            self.assertEqual(saved, second.snapshot())
            self.assertNotIn('url', path.read_text(encoding='utf-8').lower())

    def test_companion_store_recovers_from_invalid_state_file(self):
        with tempfile.TemporaryDirectory() as directory:
            path = app.Path(directory) / 'companion-state.json'
            path.write_text('{"playback":{"url":"https://example.test"}}', encoding='utf-8')

            store = app.CompanionStore(path)

            expected = app.default_state()
            expected.pop('catalogHistory')
            expected.pop('exports')
            expected.pop('exportAudit')
            expected.pop('backups')
            self.assertEqual(expected, store.snapshot())

    def test_catalog_snapshot_is_versioned_and_never_accepts_playback_urls(self):
        catalog = {
            'apiVersion': 'sundayroom.v1',
            'sourceRevision': 'fixture-redzone-1',
            'fetchedAtMs': 100,
            'channels': [{
                'providerId': 'fixture',
                'sourceId': 'redzone',
                'name': 'Sample RedZone',
                'group': 'Sports',
                'guideChannelId': 'fixture.redzone',
                'language': 'ENGLISH',
                'hasEnglishSubtitles': True,
                'isAdult': False,
            }],
        }
        status, saved = self.request('POST', self.room_path('/api/catalog'), catalog)
        self.assertEqual(200, status)
        self.assertEqual(1, saved['revision'])
        self.assertEqual('sr1:channel:fixture:redzone', saved['channels'][0]['contentId'])

        status, restored = self.request('GET', self.room_path('/api/catalog'))
        self.assertEqual(200, status)
        self.assertEqual(saved, restored)
        restored_text = json.dumps(restored).lower()
        self.assertNotIn('https://', restored_text)
        self.assertNotIn('playbackurl', restored_text)

        stale_catalog = dict(catalog)
        stale_catalog['expectedRevision'] = 0
        status, conflict = self.request('POST', self.room_path('/api/catalog'), stale_catalog)
        self.assertEqual(409, status)
        self.assertEqual('catalog_conflict', conflict['error'])
        self.assertEqual(1, conflict['currentRevision'])

        status, history = self.request('GET', self.room_path('/api/catalog/history'))
        self.assertEqual(200, status)
        self.assertEqual([], history)

        second_catalog = json.loads(json.dumps(catalog))
        second_catalog.pop('expectedRevision', None)
        second_catalog['sourceRevision'] = 'fixture-redzone-2'
        second_catalog['fetchedAtMs'] = 200
        status, second_saved = self.request(
            'POST',
            self.room_path('/api/catalog'),
            {**second_catalog, 'expectedRevision': 1},
        )
        self.assertEqual(200, status)
        self.assertEqual(2, second_saved['revision'])

        status, history = self.request('GET', self.room_path('/api/catalog/history'))
        self.assertEqual(200, status)
        self.assertEqual([1], [entry['revision'] for entry in history])
        self.assertEqual(1, history[0]['channelCount'])
        self.assertNotIn('https://', json.dumps(history).lower())

        status, restored_catalog = self.request(
            'POST',
            self.room_path('/api/catalog/restore'),
            {'revision': 1, 'expectedRevision': 2},
        )
        self.assertEqual(200, status)
        self.assertEqual(3, restored_catalog['revision'])
        self.assertEqual('fixture-redzone-1', restored_catalog['sourceRevision'])

        status, conflict = self.request(
            'POST',
            self.room_path('/api/catalog/restore'),
            {'revision': 2, 'expectedRevision': 2},
        )
        self.assertEqual(409, status)
        self.assertEqual(3, conflict['currentRevision'])

        catalog['channels'][0]['playbackUrl'] = 'https://example.test/live'
        status, _ = self.request('POST', self.room_path('/api/catalog'), catalog)
        self.assertEqual(400, status)

    def test_device_pairing_allows_catalog_reads_until_revoked(self):
        status, paired = self.request(
            'POST',
            self.room_path('/api/devices/pair'),
            {'deviceId': 'shield-living-room', 'label': 'Living room Shield'},
        )
        self.assertEqual(201, status)
        self.assertTrue(paired['deviceToken'])
        self.assertNotIn('credentialDigest', json.dumps(paired))

        status, devices = self.request('GET', self.room_path('/api/devices'))
        self.assertEqual(200, status)
        self.assertEqual('shield-living-room', devices[-1]['deviceId'])
        self.assertNotIn('credentialDigest', json.dumps(devices))
        self.assertNotIn('deviceToken', json.dumps(devices))

        device_headers = {'X-SundayRoom-Device': paired['deviceToken']}
        status, _ = self.request('GET', '/api/catalog', headers=device_headers)
        self.assertEqual(200, status)
        status, _ = self.request('GET', '/api/catalog/history', headers=device_headers)
        self.assertEqual(404, status)

        status, revoked = self.request(
            'POST',
            self.room_path('/api/devices/revoke'),
            {'deviceId': 'shield-living-room'},
        )
        self.assertEqual(200, status)
        self.assertIsNotNone(revoked['revokedAtMs'])

        status, _ = self.request('GET', '/api/catalog', headers=device_headers)
        self.assertEqual(404, status)

    def test_private_metadata_exports_are_scoped_expiring_revocable_and_audited(self):
        status, created = self.request(
            'POST',
            self.room_path('/api/exports'),
            {'scope': 'CATALOG_METADATA', 'format': 'JSON', 'ttlMs': app.MIN_EXPORT_TTL_MS},
        )
        self.assertEqual(201, status)
        self.assertTrue(created['exportToken'])
        self.assertEqual('active', created['status'])
        self.assertNotIn('tokenDigest', json.dumps(created))

        status, exports = self.request('GET', self.room_path('/api/exports'))
        self.assertEqual(200, status)
        self.assertEqual(created['exportId'], exports[-1]['exportId'])
        self.assertNotIn(created['exportToken'], json.dumps(exports))
        self.assertNotIn('tokenDigest', json.dumps(exports))

        export_path = f"/api/exports/{created['exportId']}?token={created['exportToken']}"
        status, payload = self.request('GET', export_path)
        self.assertEqual(200, status)
        self.assertEqual('sundayroom.v1', payload['apiVersion'])
        self.assertNotIn('https://', json.dumps(payload).lower())

        status, _ = self.request('GET', f"/api/exports/{created['exportId']}?token=wrong")
        self.assertEqual(401, status)
        status, audit = self.request('GET', self.room_path('/api/exports/audit'))
        self.assertEqual(200, status)
        self.assertEqual('created', audit[-3]['action'])
        self.assertEqual('accessed', audit[-2]['action'])
        self.assertEqual('denied', audit[-1]['action'])
        self.assertNotIn(created['exportToken'], json.dumps(audit))

        with app.store.lock:
            record = next(item for item in app.store.state['exports'] if item['exportId'] == created['exportId'])
            record['expiresAtMs'] = int(time.time() * 1000) - 1
            app.store._persist()
        status, _ = self.request('GET', export_path)
        self.assertEqual(410, status)
        status, audit = self.request('GET', self.room_path('/api/exports/audit'))
        self.assertEqual('expired', audit[-1]['action'])

        status, revoked = self.request(
            'POST',
            self.room_path('/api/exports/revoke'),
            {'exportId': created['exportId']},
        )
        self.assertEqual(200, status)
        self.assertEqual('revoked', revoked['status'])
        status, _ = self.request('GET', export_path)
        self.assertEqual(410, status)

    def test_private_export_rejects_unknown_scope_format_and_short_lifetime(self):
        for payload in [
            {'scope': 'PLAYLIST_URLS', 'format': 'JSON'},
            {'scope': 'CATALOG_METADATA', 'format': 'M3U'},
            {'scope': 'CATALOG_METADATA', 'format': 'JSON', 'ttlMs': app.MIN_EXPORT_TTL_MS - 1},
        ]:
            status, _ = self.request('POST', self.room_path('/api/exports'), payload)
            self.assertEqual(400, status)

    def test_private_playlist_and_guide_exports_are_ephemeral_and_safe(self):
        playlist = '#EXTM3U\n#EXTINF:-1,Fixture Channel\nhttps://stream.example/live/fixture.m3u8\n'
        status, created = self.request(
            'POST',
            self.room_path('/api/exports'),
            {'scope': 'PLAYLIST', 'format': 'M3U', 'ttlMs': app.MIN_EXPORT_TTL_MS, 'content': playlist},
        )
        self.assertEqual(201, status)
        self.assertEqual('M3U', created['format'])
        status, headers, body = self.request_bytes(
            'GET', f"/api/exports/{created['exportId']}?token={created['exportToken']}",
        )
        self.assertEqual(200, status)
        self.assertEqual('audio/x-mpegurl; charset=utf-8', headers['Content-Type'])
        self.assertEqual(playlist.encode('utf-8'), body)

        guide = '<tv><channel id="fixture"><display-name>Fixture</display-name></channel></tv>'
        status, guide_export = self.request(
            'POST',
            self.room_path('/api/exports'),
            {'scope': 'GUIDE', 'format': 'XMLTV', 'ttlMs': app.MIN_EXPORT_TTL_MS, 'content': guide},
        )
        self.assertEqual(201, status)
        status, headers, body = self.request_bytes(
            'GET', f"/api/exports/{guide_export['exportId']}?token={guide_export['exportToken']}",
        )
        self.assertEqual(200, status)
        self.assertEqual('application/xml; charset=utf-8', headers['Content-Type'])
        self.assertEqual(guide.encode('utf-8'), body)

        status, _ = self.request(
            'POST',
            self.room_path('/api/exports'),
            {'scope': 'PLAYLIST', 'format': 'M3U', 'content': '#EXTM3U\nhttps://stream.example/live/a/b/c.m3u8\n'},
        )
        self.assertEqual(400, status)

        with tempfile.TemporaryDirectory() as directory:
            path = app.Path(directory) / 'companion-state.json'
            local = app.CompanionStore(path)
            local_export = local.create_export('PLAYLIST', 'M3U', app.MIN_EXPORT_TTL_MS, playlist)
            restarted = app.CompanionStore(path)
            self.assertEqual('unavailable', restarted.list_exports()[-1]['status'])
            status, _, _, _ = restarted.read_export(local_export['exportId'], local_export['exportToken'])
            self.assertEqual(410, status)
            self.assertEqual('unavailable', restarted.export_audit_snapshot()[-1]['action'])

    def test_encrypted_backups_are_household_scoped_idempotent_and_revocable(self):
        household_id = 'backup-household'
        status, paired = self.request(
            'POST',
            self.room_path('/api/devices/pair'),
            {
                'deviceId': 'backup-device',
                'label': 'Backup fixture',
                'householdId': household_id,
            },
        )
        self.assertEqual(201, status)
        headers = {'Authorization': f"Bearer {paired['deviceToken']}"}
        artifact = {
            'apiVersion': app.COMPANION_API_VERSION,
            'artifactId': 'backup-1',
            'householdId': household_id,
            'scope': 'household-directory',
            'envelope': 'sundayroom-backup-v1\nhousehold-directory\n000000000000000000000000\n' + 'a' * 32,
            'createdAtMs': 0,
            'expiresAtMs': int(time.time() * 1000) + 60_000,
        }

        status, saved = self.request('POST', '/api/v1/backups', artifact, headers=headers)
        self.assertEqual(200, status)
        self.assertEqual('backup-1', saved['backup']['artifactId'])
        self.assertNotIn('envelope', json.dumps(saved))

        status, listed = self.request(
            'GET', f'/api/v1/backups?householdId={household_id}', headers=headers,
        )
        self.assertEqual(200, status)
        self.assertEqual(['backup-1'], [item['artifactId'] for item in listed['backups']])
        self.assertNotIn('envelope', json.dumps(listed))

        status, downloaded = self.request(
            'GET', f'/api/v1/backups/backup-1?householdId={household_id}', headers=headers,
        )
        self.assertEqual(200, status)
        self.assertEqual(artifact['envelope'], downloaded['backup']['envelope'])

        status, duplicate = self.request('POST', '/api/v1/backups', artifact, headers=headers)
        self.assertEqual(200, status)
        self.assertEqual('backup-1', duplicate['backup']['artifactId'])

        conflict = dict(artifact)
        conflict['envelope'] = conflict['envelope'][:-32] + 'b' * 32
        status, _ = self.request('POST', '/api/v1/backups', conflict, headers=headers)
        self.assertEqual(409, status)

        status, _ = self.request(
            'GET', '/api/v1/backups?householdId=other-household', headers=headers,
        )
        self.assertEqual(401, status)

        status, revoked = self.request(
            'POST', self.room_path('/api/devices/revoke'), {'deviceId': 'backup-device'},
        )
        self.assertEqual(200, status)
        self.assertIsNotNone(revoked['revokedAtMs'])
        status, _ = self.request(
            'GET', f'/api/v1/backups/backup-1?householdId={household_id}', headers=headers,
        )
        self.assertEqual(401, status)

    def test_encrypted_backup_endpoint_rejects_plaintext_and_expired_artifacts(self):
        household_id = 'backup-validation-household'
        status, paired = self.request(
            'POST',
            self.room_path('/api/devices/pair'),
            {'deviceId': 'backup-validation', 'label': 'Backup validation', 'householdId': household_id},
        )
        self.assertEqual(201, status)
        headers = {'Authorization': f"Bearer {paired['deviceToken']}"}
        base = {
            'apiVersion': app.COMPANION_API_VERSION,
            'artifactId': 'backup-invalid',
            'householdId': household_id,
            'scope': 'household-directory',
            'createdAtMs': 0,
            'expiresAtMs': int(time.time() * 1000) - 1,
        }
        status, _ = self.request(
            'POST', '/api/v1/backups', {**base, 'envelope': 'plaintext'}, headers=headers,
        )
        self.assertEqual(400, status)
        status, _ = self.request(
            'POST',
            '/api/v1/backups',
            {
                **base,
                'envelope': 'sundayroom-backup-v1\nhousehold-directory\n000000000000000000000000\n' + 'a' * 32,
            },
            headers=headers,
        )
        self.assertEqual(400, status)

    def test_sync_requires_paired_bearer_token(self):
        status, _ = self.request(
            'POST',
            '/api/v1/sync/pull',
            {'apiVersion': app.COMPANION_API_VERSION, 'profileId': 'sync-auth', 'cursor': None},
        )
        self.assertEqual(401, status)

    def test_sync_round_trip_conflict_and_revocation(self):
        status, paired = self.request(
            'POST',
            self.room_path('/api/devices/pair'),
            {'deviceId': 'sync-shield', 'label': 'Sync Shield'},
        )
        self.assertEqual(201, status)
        headers = {'Authorization': f"Bearer {paired['deviceToken']}"}
        profile_id = 'sync-living-room'
        initial = {
            'apiVersion': app.COMPANION_API_VERSION,
            'profileId': profile_id,
            'cursor': None,
        }
        status, page = self.request('POST', '/api/v1/sync/pull', initial, headers=headers)
        self.assertEqual(200, status)
        self.assertEqual('0', page['cursor'])
        self.assertEqual([], page['changes'])

        live_change = {
            'apiVersion': app.COMPANION_API_VERSION,
            'entityType': 'FAVORITE',
            'entityId': 'redzone',
            'profileId': profile_id,
            'version': {'revision': 1, 'changedAtMs': 100, 'deviceId': 'sync-shield'},
            'payload': '{"contentId":"sr1:channel:fixture:redzone","favorite":true}',
            'deletedAtMs': None,
        }
        status, pushed = self.request(
            'POST',
            '/api/v1/sync/push',
            {'apiVersion': app.COMPANION_API_VERSION, 'profileId': profile_id, 'changes': [live_change], 'resets': []},
            headers=headers,
        )
        self.assertEqual(200, status)
        self.assertEqual('redzone', pushed['acknowledgedChanges'][0]['entityId'])
        self.assertEqual('1', pushed['serverPage']['cursor'])

        tombstone = json.loads(json.dumps(live_change))
        tombstone['version'] = {'revision': 2, 'changedAtMs': 200, 'deviceId': 'sync-shield'}
        tombstone['payload'] = None
        tombstone['deletedAtMs'] = 200
        status, pushed = self.request(
            'POST',
            '/api/v1/sync/push',
            {'apiVersion': app.COMPANION_API_VERSION, 'profileId': profile_id, 'changes': [tombstone], 'resets': []},
            headers=headers,
        )
        self.assertEqual(200, status)
        self.assertEqual(200, pushed['acknowledgedChanges'][0]['deletedAtMs'])

        status, page = self.request(
            'POST',
            '/api/v1/sync/pull',
            {'apiVersion': app.COMPANION_API_VERSION, 'profileId': profile_id, 'cursor': '0'},
            headers=headers,
        )
        self.assertEqual(200, status)
        self.assertEqual(2, len(page['changes']))
        self.assertTrue(page['changes'][-1]['payload'] is None)
        self.assertNotIn('https://', json.dumps(page).lower())

        status, _ = self.request(
            'POST',
            self.room_path('/api/devices/revoke'),
            {'deviceId': 'sync-shield'},
        )
        self.assertEqual(200, status)
        status, _ = self.request('POST', '/api/v1/sync/pull', initial, headers=headers)
        self.assertEqual(401, status)

    def test_sync_rejects_provider_payloads(self):
        status, paired = self.request(
            'POST',
            self.room_path('/api/devices/pair'),
            {'deviceId': 'sync-safety', 'label': 'Sync Safety'},
        )
        self.assertEqual(201, status)
        change = {
            'apiVersion': app.COMPANION_API_VERSION,
            'entityType': 'PROVIDER_SOURCE',
            'entityId': 'provider-1',
            'profileId': 'sync-safety-profile',
            'version': {'revision': 1, 'changedAtMs': 100, 'deviceId': 'sync-safety'},
            'payload': '{"playbackUrl":"https://example.test/live"}',
            'deletedAtMs': None,
        }
        status, _ = self.request(
            'POST',
            '/api/v1/sync/push',
            {
                'apiVersion': app.COMPANION_API_VERSION,
                'profileId': 'sync-safety-profile',
                'changes': [change],
                'resets': [],
            },
            headers={'Authorization': f"Bearer {paired['deviceToken']}"},
        )
        self.assertEqual(400, status)


if __name__ == '__main__':
    unittest.main()
