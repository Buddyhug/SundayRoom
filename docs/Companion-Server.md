# SundayRoom companion server

The companion server is an optional local service for the PC or a future NAS. It supports the phone companion, Playlist Studio, and small metadata snapshots without becoming a playback dependency.

## What it does

- Serves the web prototype and local Playlist Studio.
- Exposes a redacted `/api/roadmap` counter so the Studio can show accepted versus locally delivered progress.
- Exposes token-protected playback metadata for the Shield and phone companion.
- Exposes a versioned provider catalog snapshot with stable channel IDs and no playback URLs.
- Supports local device pairing and revocation; device credentials are returned once and persisted only as hashes.
- Supports private, scoped catalog, M3U, and XMLTV exports with a bearer token returned once, expiration, revocation, and a bounded audit trail.
- Provides a local `sundayroom.v1` sync proof for paired devices, with cursor-based pull, idempotent push acknowledgements, conflict resolution, tombstones, and history resets.
- Persists only bounded metadata such as channel label, playing state, position, version, and update time.
- Keeps provider credentials, playlist URLs, session tokens, and authorized playback URLs out of metadata and sync state files; private M3U/XMLTV payloads are validated and held in memory only.
- Does not proxy, transcode, or relay live television streams.

## Run on Windows

From the repository root:

```powershell
py prototype/Run_Companion.py
```

The process prints non-secret service URLs and the room-token and room-link handoff paths. Paste the contents of `sundayroom-room-link.txt` into the Shield or browser; the token is not printed in console output. The default state path is the Windows local application-data directory. To place the metadata on an external drive:

For a local development handoff, `prototype/Run_Companion.py` writes the current room token and ready-to-paste room URLs to the Windows temp directory as `sundayroom-room-token.txt` and `sundayroom-room-link.txt`; neither is added to the metadata state file.

```powershell
py prototype/Start_Sunday_Room.py --state-file E:\SundayRoom\companion-state.json
```

The directory is created when the first metadata update is saved. Use a drive that remains mounted and available; this file is a convenience cache, not a backup or cloud database.

To validate the PC-side LAN handoff without exposing the room token, run:

```powershell
py prototype/CompanionLanAcceptance.py --room-link-file "$env:TEMP\sundayroom-room-link.txt" --json
```

The report checks health, roadmap counters, room scope, metadata-only catalog access, paired Shield read/write, and revocation. It prints only the companion host and redacted check results; it does not relay streams or replace the physical Shield journey.

## Run with Docker Desktop

The repository includes a small non-root container for the same metadata-first companion. It does not include provider credentials, relay streams, or an Android build. Private M3U/XMLTV export bytes remain memory-only inside the running container and disappear when it restarts. Set the Windows PC's private-LAN address so generated room links point from the Shield to the PC rather than to the container's internal address:

```powershell
$env:SUNDAYROOM_PUBLIC_HOST = "192.168.1.25"
docker compose up --build -d
docker compose ps
Invoke-WebRequest http://localhost:3000/healthz
docker compose exec sundayroom-companion cat /tmp/sundayroom-room-link.txt
```

Use the link from the last command in the Shield or browser. Keep the service on the trusted home LAN; do not publish port `3000` to the Internet or add provider credentials to the companion. Metadata persists in the named `sundayroom_companion_data` volume, while the one-time room-token handoff remains in the container's temporary filesystem. Stop it with `docker compose down`; keep the volume unless you intentionally want to remove local metadata with `docker compose down --volumes`.

## Connection model

- `/healthz` is a non-secret liveness check.
- `/api/roadmap` returns only backlog IDs, counters, phase labels, and acceptance status; it does not read or expose provider data.
- `/studio` serves the local Playlist Studio. Imported playback URLs remain in the browser; the optional Publish action sends only sanitized catalog metadata to `/api/catalog`.
- `/api/state?room=<room-token>` reads the metadata snapshot.
- `POST /api/state?room=<room-token>` updates playback metadata after strict validation. The paired Shield can send the same update with its one-time device grant in `X-SundayRoom-Device`; the Android client keeps that grant only in memory and clears it when the activity ends.
- `/api/catalog?room=<room-token>` reads the current catalog snapshot. Active paired devices may read it with the `X-SundayRoom-Device` header.
- A paired Sunday Room Shield can use **Preview companion catalog** in Settings to read this snapshot as bounded metadata. It shows the revision and rows locally, caches the sanitized snapshot on the Shield, and can show that last local snapshot during a companion outage. The cache namespace is a stable SHA-256 digest of the room endpoint and token, so switching rooms cannot surface another room's offline metadata and the token is not written into the cache key; playback URLs are rejected and never enter the player.
- `POST /api/catalog?room=<room-token>` replaces the catalog and increments its local revision. Include `expectedRevision` to reject a stale publish with HTTP `409` instead of overwriting a newer catalog.
- `POST /manifest` accepts a StreamForge `2026-01` manifest with `Authorization: Bearer <room-token>`, projects its channel metadata into the catalog, and returns an acknowledgement. Program playback URLs are never persisted.
- `/api/catalog/history?room=<room-token>` returns bounded revision summaries without channel URLs or credential material; paired device tokens cannot read this admin-only endpoint.
- `POST /api/catalog/restore?room=<room-token>` restores a previous catalog revision as a new revision. Include `expectedRevision`; stale restores receive HTTP `409`.
- `POST /api/devices/pair?room=<room-token>` creates or rotates a device token.
- `GET /api/devices?room=<room-token>` lists devices without token material.
- `POST /api/devices/revoke?room=<room-token>` revokes a device immediately.
- `POST /api/exports?room=<room-token>` creates a scoped `CATALOG_METADATA` / `JSON`, `PLAYLIST` / `M3U`, or `GUIDE` / `XMLTV` export with a 1-hour-to-7-day lifetime; the bearer token is returned once. M3U/XMLTV content is validated and never written to the state file.
- `GET /api/exports?room=<room-token>` lists export status without token material.
- `GET /api/exports/audit?room=<room-token>` returns bounded create/access/revoke/deny/expire/unavailable events without token material.
- `POST /api/exports/revoke?room=<room-token>` revokes an export immediately.
- `GET /api/exports/<export-id>?token=<export-token>` downloads the scoped JSON, M3U, or XMLTV payload. Invalid, revoked, expired, and restarted ephemeral exports are rejected; tokens and provider credentials are never persisted or logged.
- `POST /api/v1/sync/pull` accepts a profile and cursor with `Authorization: Bearer <paired-device-token>`.
- `POST /api/v1/sync/push` accepts validated `sundayroom.v1` changes and reset markers with the same paired-device authorization.
- When `--state-file` is supplied, sync metadata is stored beside it as a separate `*-sync.json` file; neither file contains provider credentials or authorized playback URLs.
- The room token is generated for each server process and stored only in the temporary handoff file; it is never printed in console output or persisted in companion metadata.

The Shield continues to resolve and play provider streams locally through its single Media3 player. A companion outage must not stop playback or guide browsing.

## Security boundary

Pairing is intended for a trusted home LAN. The current local service uses HTTP and a room token, so it is not an Internet-facing deployment. Device tokens are hashed in the local state file and can be revoked without changing the room token. The sync proof uses the paired device token as a development-only device boundary; it is not account authentication, TLS, refresh-token rotation, or a hosted cloud service.

## Next server checkpoint

The local companion now retains up to 20 sanitized catalog revisions and supports room-token restore with optimistic concurrency. Playlist Studio covers the local catalog-refresh and device-revocation flows; its device list never returns one-time tokens. The private-export slice now supports scoped catalog JSON plus validated M3U/XMLTV payloads: all exports accept 1-hour-to-7-day lifetimes, return a bearer token once, store only its hash, support room-token revocation, and retain bounded create/access/revoke/deny/expire/unavailable audit events. M3U/XMLTV bytes are memory-only and are unavailable after a companion restart; this local alpha is not a hosted account or Internet-facing export service.

The browser-local M3U export rejects URLs with URL userinfo or common authentication query keys and reports skipped rows. This is a safety filter, not private-export revocation; downloaded files remain outside the companion's control.
