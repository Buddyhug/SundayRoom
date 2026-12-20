# SundayRoom self-hosted cloud reference

`prototype/SundayRoomCloud.py` is an optional, local-first reference service for
the `sundayroom.v1` metadata contract. It is useful for fixture development and
household-network experiments; it is not a hosted production service and it
never relays live streams.

## Run without Docker

From the repository root:

```powershell
py prototype/SundayRoomCloud.py --host 127.0.0.1 --port 3010 --db work/cloud/sundayroom.sqlite3
```

For a trusted household LAN, bind to the machine's LAN address only after the
network is firewalled. The service prints redacted startup status and does not
log request bodies, passwords, provider URLs, or bearer tokens.

## Run with Docker Compose

```powershell
docker compose -f docker-compose.cloud.yml up -d
docker compose -f docker-compose.cloud.yml logs --no-log-prefix sundayroom-cloud
```

The source tree is read-only in the container and SQLite data is kept in the
named `sundayroom_cloud_data` volume. Add TLS at a reverse proxy before using a
non-loopback bind. Do not expose this reference service directly to the public
internet.

## Contract boundaries

- Accounts, households, device-bound pairing/revocation, bearer-session
  rotation/logout, profile lifecycle, sync cursors, deterministic conflict
  resolution, tombstones, reset markers, account deletion, and encrypted backup
  envelopes are supported for fixture data.
- Backup uploads must already be AES-256-GCM ciphertext. The service stores the
  envelope and exposes ciphertext only on an authenticated download; listings
  expose metadata only.
- Provider credentials, provider URLs, stream URLs, tokens, and plaintext backup
  contents are rejected or never accepted by the service.
- Playback stays local to the Shield and must continue when this service is down.
- Android can use `CloudClient` and `CloudSessionSyncTransport` with the existing
  offline queue; the token is runtime-only and can be cleared on logout, revoke,
  or account deletion.
- The Shield Settings screen now offers optional runtime-only sign-in, a
  household-scoped metadata check, and explicit logout/session clearing. It
  never saves the endpoint, password, bearer token, or playback data, and cloud
  failure leaves local playback available.
- Sign-in attempts household-scoped runtime device pairing using the existing
  local device ID. A paired device receives only an in-memory device session;
  if pairing is unavailable, the account session remains usable without making
  playback fail. A locally revoked device is prevented from running profile
  sync before any sync request is sent.
- `Refresh household devices` reads the typed household/device view and
  reconciles a server-side revoke into the encrypted local directory. The
  current device's sync action is disabled after that revoke, while local
  playback and guide browsing remain available.
- The Shield Settings screen also offers an explicit `Sync this profile` action.
  It bridges the existing SQLite offline queue to the authenticated sync
  endpoint for local stable favorite IDs and watch progress, keeps pending
  changes when the service is unavailable, applies only winning records, and
  never retunes or rebuilds the Media3 player. Legacy URL favorites remain
  local-only and are migrated to stable IDs before sync. Revoked profiles are
  skipped without contacting the service.
- The cloud reference exposes household-scoped catalog metadata at
  `/api/v1/catalog` with optimistic revision checks, bounded history, and restore.
  It stores stable channel IDs and custom metadata only; source refresh and
  playback URL resolution remain local to Playlist Studio and the client.
- It also exposes optional Playlist Studio state at `/api/v1/studio/state` with
  optimistic revision checks, bounded history, and restore. Studio state contains
  smart-playlist rules, channel overlays, safe logo metadata, and source-health
  preferences only; provider snapshots, guide bytes, credentials, and playback
  URLs remain local.
- `prototype/PlaylistStudio.html` has an optional Cloud mode for runtime-only
  login, metadata and Studio-state load/publish, history, and restore. The room-token companion
  mode remains the default and works without cloud connectivity.
- Browser Cloud requests use non-credentialed, local-origin-only CORS
  preflight (`localhost`, loopback, or private LAN origins). Bearer tokens are
  sent explicitly by the app; the service does not enable browser cookies or
  credentialed CORS. Public-origin deployment still requires a hardened reverse
  proxy and an explicit security review.

Production gates remain open: TLS and hardened deployment, refresh-token
recovery, rate limiting, audit/retention controls, household-member deletion
semantics, hosted transport, platform clients, and security review. The service
is not a Supabase replacement or a claim that cloud acceptance is complete.
