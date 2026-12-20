# SundayRoom Cloud evaluation

## Decision status

Cloud remains a Phase 2 enhancement. The Shield must browse, tune, guide, save local state, and recover from a companion or cloud outage without waiting for an account or sync request.

The first evaluation compares a managed Supabase deployment with a self-hosted PostgreSQL-compatible deployment behind the same `sundayroom.v1` contracts. This document is an architecture gate, not a service commitment or a paid-subscription approval.

## Candidate comparison

| Candidate | Strengths | Risks and required controls | Best checkpoint |
|---|---|---|---|
| Managed Supabase | PostgreSQL, Auth, Realtime, and Storage can be evaluated without building every transport service first. | Hosted availability, data residency, quotas, pricing, vendor changes, and account recovery require an explicit review. Realtime must remain a sync enhancement, never a playback dependency. | Fixture-only cloud proof of concept after Shield playback is stable. |
| Self-hosted Supabase-compatible stack | Keeps metadata and auth deployment under household or NAS control and can follow the same API shape. | Upgrades, TLS, backups, monitoring, abuse controls, and recovery become the household operator's responsibility. | Repeat the same fixture tests before offering self-hosting. |
| Small SundayRoom API over PostgreSQL | Narrow attack surface and complete control over sync semantics, exports, and device revocation. | More application code to own; realtime, auth, storage, and admin tooling need deliberate implementation. | Consider only if the shared contract outgrows the evaluated transport options. |

Do not choose a backend based on stream relay features. SundayRoom resolves authorized playback locally from a secure provider session; the cloud stores metadata, rules, profile state, and encrypted backups only.

## Contract boundary

The transport must implement the pure Kotlin `sundayroom.v1` shape in `app/src/main/java/com/sundayroom/app/data/SyncContracts.kt` and its fixture equivalents:

- Sync entities carry profile, entity type, stable entity ID, revision, timestamp, device ID, payload, or a deletion tombstone.
- A higher revision wins; timestamp and device ID provide deterministic tie-breakers. Equal-version tombstones win over live data.
- History resets are explicit markers with a scope and cutoff; they suppress old history without resurrecting it during a later pull.
- Pull and push are retryable and idempotent. A revoked device cannot flush queued writes after revocation.
- Provider passwords, session tokens, credential-bearing playlist URLs, and authorized playback URLs never enter sync payloads, backups, logs, exports, or diagnostics.

## Checkpoint sequence

1. **Contract-only gate.** Keep `prototype/CloudSyncTester.py` and Kotlin sync tests green with no network service.
2. **Fixture cloud proof.** The Android client now has a tested HTTP envelope boundary in `HttpSyncEndpoint`, a runtime-only `CloudClient`/`CloudSession` boundary for account and household lifecycle, and `CloudSessionSyncTransport` for the existing offline queue. The optional PC companion can exercise the same envelope locally with paired-device bearer authorization. `prototype/SundayRoomCloud.py` adds an optional self-hosted SQLite reference with account/household sessions, device-bound pairing and revocation, session rotation/logout, profile lifecycle, deterministic pull/push, account deletion, and encrypted-backup envelopes. Use fake profiles and channels only to test authentication, device pairing, pull/push cursors, duplicate retries, conflict convergence, tombstones, reset markers, and revocation. This does not select Supabase or expose a hosted endpoint.
3. **Encrypted backup proof.** `EncryptedBackupArtifact`, `InMemoryEncryptedBackupStore`, `HttpEncryptedBackupEndpoint`, and `HouseholdDirectoryBackupCoordinator` now prove the local/fixture boundary: encrypted metadata is bounded, household-scoped, expiry-checked, idempotent, and retention-limited while listings exclude ciphertext. The PC companion accepts only an already-encrypted envelope through a paired-device bearer token, supports metadata-only listing, download, delete, and device revocation, and the coordinator supports preview plus selective local restore without touching playback. The self-hosted reference also exposes household-scoped catalog metadata with optimistic revision checks, bounded history, and restore for Playlist Studio. The remaining proof must add hosted auth/token issuance, restore UI, deletion/account semantics, and verify playback from local data while the service is unavailable.
4. **Household metadata pilot.** Add real account/profile metadata only after explicit approval, retention and deletion behavior, rate limits, audit events, and recovery procedures are documented.
5. **Provider integrations.** Evaluate Trakt, SIMKL, TMDB, TVmaze, Yahoo, and AI adapters independently. No adapter may block local playback or silently become the source of truth for a different entity type.

## Security and operations gate

- Use TLS, short-lived access tokens, refresh-token rotation, device revocation, and profile-scoped authorization.
- Keep provider credentials in the Shield secure store or the user's local browser/session boundary; never copy them into cloud metadata.
- Encrypt backups before upload and make restore previewable, selective, and revocable.
- Bound catalog size, payload size, request rate, and retained history. Redact URLs and tokens in crash and playback diagnostics.
- Define export, deletion, account closure, and household-member removal semantics before storing personal history.
- Verify current vendor pricing, quotas, regional availability, licensing, and self-hosted upgrade requirements at implementation time. Paid plans require separate approval.

## Acceptance criteria

- A cloud outage does not block guide browsing, channel tuning, playback, or local history.
- Two devices making offline edits converge deterministically after reconnect, including deletes and history resets.
- Revoked devices cannot apply queued changes, and token rotation invalidates the previous credential.
- Restore never reintroduces provider passwords or authorized stream URLs.
- A hosted implementation and a self-hosted implementation pass the same contract and redaction fixtures.
- The first real provider account is not connected until the fixture proof, security review, and cost approval are complete.
