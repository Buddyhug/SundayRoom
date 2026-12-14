import json
import tempfile
import unittest
from pathlib import Path

from SyncService import SyncServiceError, SyncStore


class SyncServiceTests(unittest.TestCase):
    def change(self, revision=1, changed_at=100, device_id='shield', payload='{"favorite":true}', deleted_at=None):
        return {
            'apiVersion': 'sundayroom.v1',
            'entityType': 'FAVORITE',
            'entityId': 'redzone',
            'profileId': 'profile-1',
            'version': {'revision': revision, 'changedAtMs': changed_at, 'deviceId': device_id},
            'payload': payload,
            'deletedAtMs': deleted_at,
        }

    def test_equal_version_tombstone_wins(self):
        store = SyncStore()
        store.push('profile-1', [self.change()], [])
        result = store.push(
            'profile-1',
            [self.change(payload=None, deleted_at=100, device_id='phone')],
            [],
        )

        self.assertEqual(100, result['acknowledgedChanges'][0]['deletedAtMs'])
        self.assertIsNone(result['acknowledgedChanges'][0]['payload'])

    def test_reset_and_entity_survive_restart(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'sync-state.json'
            first = SyncStore(path)
            first.push(
                'profile-1',
                [self.change()],
                [{
                    'profileId': 'profile-1',
                    'scope': 'WATCH_HISTORY',
                    'resetAtMs': 200,
                    'issuedAtMs': 201,
                    'deviceId': 'shield',
                }],
            )

            second = SyncStore(path)
            page = second.pull('profile-1')

            self.assertEqual('2', page['cursor'])
            self.assertEqual(1, len(page['changes']))
            self.assertEqual('WATCH_HISTORY', page['resets'][0]['scope'])
            self.assertNotIn('https://', path.read_text(encoding='utf-8').lower())

    def test_provider_payload_is_rejected_before_persistence(self):
        store = SyncStore()
        with self.assertRaises(SyncServiceError):
            store.push(
                'profile-1',
                [self.change(payload=json.dumps({'url': 'https://example.test/live'}))],
                [],
            )

    def test_malformed_persisted_event_log_is_discarded(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'sync-state.json'
            path.write_text(
                json.dumps({
                    'profiles': {
                        'profile-1': {
                            'cursor': 2,
                            'entities': {},
                            'resets': {},
                            'events': [],
                        },
                    },
                }),
                encoding='utf-8',
            )

            store = SyncStore(path)

            self.assertEqual('0', store.pull('profile-1')['cursor'])


if __name__ == '__main__':
    unittest.main()
