# Sunday Room cloud provider evaluation

This document records the Phase 2 cloud decision boundary. Playback, local
catalog browsing, provider credentials, and the PC companion must remain useful
when the hosted service is unavailable.

## Recommendation

Use a versioned `sundayroom.v1` contract with a replaceable transport. The
first hosted implementation should use Supabase for Auth, Postgres, Realtime,
and Storage, while keeping the local companion and a self-hosted Postgres/API
deployment as supported alternatives.

Supabase is the shortest path to a usable household account and device
inventory because it combines the required identity, relational, event, and
encrypted-object primitives. It must remain behind the existing Android data
interfaces: no Supabase SDK types should enter the playback, repository, sync,
or backup models.

## Capability matrix

| Contract capability | Supabase implementation | Self-hosted equivalent | Local fallback |
| --- | --- | --- | --- |
| Account and profile identity | Auth users plus household/profile tables | OIDC provider plus Postgres | Local profile ID |
| Device inventory and revocation | Postgres rows with RLS | Postgres rows with API authorization | Pairing registry |
| Pull/push sync | Versioned Postgres changes plus RPC/API | REST or GraphQL API plus Postgres | SQLite queue |
| Realtime hints | Realtime channel per household | WebSocket/SSE gateway | Polling on resume |
| Encrypted backup | Storage object containing ciphertext only | S3-compatible object store | Encrypted local store |
| Expiry and deletion | Scheduled cleanup plus explicit tombstones | Worker/cron plus explicit tombstones | Bounded local retention |

## Non-negotiable boundaries

- Provider passwords, bearer tokens, authorized playback URLs, and subtitle
  bytes never enter cloud payloads, backups, logs, or analytics.
- Every read and write is scoped to an authenticated household and device;
  revocation is checked before applying queued writes.
- Realtime is an invalidation hint, not the source of truth. A reconnect must
  pull from a cursor and converge deterministically.
- Backup uploads are already encrypted before transport. Storage metadata may
  expose only artifact ID, household scope, byte count, and expiry.
- Cloud outage, expired auth, and malformed remote data fall back to local
  state without blocking channel browsing or playback.

## Decision gates before hosted implementation

1. Confirm the Supabase project region, retention policy, and whether a
   self-hosted deployment must be supported at launch.
2. Define the household/profile/device row ownership and RLS policy in a
   migration fixture before adding a production client.
3. Exercise two offline edits, a deletion, a reset marker, device revocation,
   and an expired backup against a disposable environment.
4. Verify that a redacted sync/backup export contains no provider credential,
   stream URL, subtitle URL, or raw caption text.
5. Add the hosted transport behind the existing interfaces only after the
   fixture passes; the local companion remains the deterministic test oracle.

This evaluation advances the Phase 2 design gate but does not claim hosted
cloud completion. `CLD-01` and the remaining cloud items stay open until a
disposable provider project and self-hosted equivalent pass the contract tests.
