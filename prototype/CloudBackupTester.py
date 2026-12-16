"""Run redacted encrypted-backup fixture checks without contacting a cloud."""
import argparse
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from Start_Sunday_Room import (
    COMPANION_API_VERSION,
    MAX_BACKUP_HOUSEHOLDS,
    CompanionStore,
)


def _artifact(artifact_id, household_id, created_at_ms, expires_at_ms=None, fill='a'):
    return {
        'apiVersion': COMPANION_API_VERSION,
        'artifactId': artifact_id,
        'householdId': household_id,
        'scope': 'household-directory',
        'envelope': 'sundayroom-backup-v1\nhousehold-directory\n000000000000000000000000\n' + fill * 32,
        'createdAtMs': created_at_ms,
        'expiresAtMs': expires_at_ms,
    }


def _check(name, ok):
    return {'name': name, 'ok': bool(ok)}


def run_suite():
    store = CompanionStore()
    checks = []
    artifact = _artifact('backup-1', 'household-1', 10)
    store.put_backup(artifact, now_ms=10)
    store.put_backup(artifact, now_ms=11)
    checks.append(_check('idempotent_upload_and_metadata_listing', [
        item['artifactId'] for item in store.list_backups('household-1', now_ms=11)
    ] == ['backup-1']))
    checks.append(_check('household_isolation', store.list_backups('household-2', now_ms=11) == []))
    checks.append(_check(
        'download_keeps_envelope_opaque',
        store.get_backup('household-1', 'backup-1', now_ms=11)['envelope'].startswith('sundayroom-backup-v1\n'),
    ))

    retained_store = CompanionStore()
    for timestamp in range(1, 22):
        retained_store.put_backup(
            _artifact(f'backup-{timestamp}', 'household-retention', timestamp),
            now_ms=timestamp,
        )
    checks.append(_check(
        'bounded_retention',
        len(retained_store.list_backups('household-retention', now_ms=21)) == 20
        and retained_store.get_backup('household-retention', 'backup-1', now_ms=21) is None,
    ))

    with TemporaryDirectory() as directory:
        persisted = CompanionStore(Path(directory) / 'companion-state.json')
        for household_id in ('household-a', 'household-b'):
            for timestamp in range(1, 21):
                persisted.put_backup(
                    _artifact(f'{household_id}-{timestamp}', household_id, timestamp),
                    now_ms=timestamp,
                )
        restarted = CompanionStore(Path(directory) / 'companion-state.json')
        checks.append(_check(
            'per_household_retention_survives_restart',
            len(restarted.list_backups('household-a', now_ms=20)) == 20
            and len(restarted.list_backups('household-b', now_ms=20)) == 20,
        ))

    expiry_store = CompanionStore()
    expiry_store.put_backup(
        _artifact('backup-expiring', 'household-expiry', 1, expires_at_ms=5),
        now_ms=1,
    )
    checks.append(_check('expiry_removes_artifact', expiry_store.list_backups('household-expiry', now_ms=5) == []))

    household_limit_store = CompanionStore()
    for index in range(MAX_BACKUP_HOUSEHOLDS):
        household_limit_store.put_backup(
            _artifact(f'backup-{index}', f'household-limit-{index}', index + 1),
            now_ms=index + 1,
        )
    try:
        household_limit_store.put_backup(
            _artifact('backup-over-limit', 'household-limit-over', MAX_BACKUP_HOUSEHOLDS + 1),
            now_ms=MAX_BACKUP_HOUSEHOLDS + 1,
        )
    except (TypeError, ValueError):
        household_limit_rejected = True
    else:
        household_limit_rejected = False
    checks.append(_check('bounded_household_count', household_limit_rejected))

    try:
        store.put_backup({**artifact, 'artifactId': 'plaintext', 'envelope': 'plaintext'}, now_ms=11)
    except (TypeError, ValueError):
        rejected = True
    else:
        rejected = False
    checks.append(_check('plaintext_rejected', rejected))

    return {
        'api_version': COMPANION_API_VERSION,
        'ok': all(check['ok'] for check in checks),
        'check_count': len(checks),
        'passed': sum(check['ok'] for check in checks),
        'failed': sum(not check['ok'] for check in checks),
        'checks': checks,
        'redacted': True,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--json', action='store_true', help='Print compact machine-readable output.')
    parser.parse_args()
    report = run_suite()
    print(json.dumps(report, separators=(',', ':'), sort_keys=True))
    return 0 if report['ok'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
