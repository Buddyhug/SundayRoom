# SundayRoom companion server

The companion server is an optional local service for the PC or a future NAS. It supports the phone companion, Playlist Studio, and small metadata snapshots without becoming a playback dependency.

## What it does

- Serves the web prototype and local Playlist Studio.
- Exposes token-protected playback metadata for the Shield and phone companion.
- Exposes a versioned provider catalog snapshot with stable channel IDs and no playback URLs.
- Supports local device pairing and revocation; device credentials are returned once and persisted only as hashes.
- Provides a local `sundayroom.v1` sync proof for paired devices, with cursor-based pull, idempotent push acknowledgements, conflict resolution, tombstones, and history resets.
- Persists only bounded metadata such as channel label, playing state, position, version, and update time.
- Keeps provider credentials, playlist URLs, session tokens, and authorized playback URLs out of both metadata and sync state files.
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

## Connection model

- `/healthz` is a non-secret liveness check.
- `/studio` serves the local Playlist Studio. Imported playback URLs remain in the browser; the optional Publish action sends only sanitized catalog metadata to `/api/catalog`.
- `/api/state?room=<room-token>` reads the metadata snapshot.
- `POST /api/state?room=<room-token>` updates playback metadata after strict validation.
- `/api/catalog?room=<room-token>` reads the current catalog snapshot. Active paired devices may read it with the `X-SundayRoom-Device` header.
- `POST /api/catalog?room=<room-token>` replaces the catalog and increments its local revision. Include `expectedRevision` to reject a stale publish with HTTP `409` instead of overwriting a newer catalog.
- `/api/catalog/history?room=<room-token>` returns bounded revision summaries without channel URLs or credential material; paired device tokens cannot read this admin-only endpoint.
- `POST /api/catalog/restore?room=<room-token>` restores a previous catalog revision as a new revision. Include `expectedRevision`; stale restores receive HTTP `409`.
- `POST /api/devices/pair?room=<room-token>` creates or rotates a device token.
- `GET /api/devices?room=<room-token>` lists devices without token material.
- `POST /api/devices/revoke?room=<room-token>` revokes a device immediately.
- `POST /api/v1/sync/pull` accepts a profile and cursor with `Authorization: Bearer <paired-device-token>`.
- `POST /api/v1/sync/push` accepts validated `sundayroom.v1` changes and reset markers with the same paired-device authorization.
- When `--state-file` is supplied, sync metadata is stored beside it as a separate `*-sync.json` file; neither file contains provider credentials or authorized playback URLs.
- The room token is generated for each server process and stored only in the temporary handoff file; it is never printed in console output or persisted in companion metadata.

The Shield continues to resolve and play provider streams locally through its single Media3 player. A companion outage must not stop playback or guide browsing.

## Security boundary

Pairing is intended for a trusted home LAN. The current local service uses HTTP and a room token, so it is not an Internet-facing deployment. Device tokens are hashed in the local state file and can be revoked without changing the room token. The sync proof uses the paired device token as a development-only device boundary; it is not account authentication, TLS, refresh-token rotation, or a hosted cloud service.

## Next server checkpoint

The local companion now retains up to 20 sanitized catalog revisions and supports room-token restore with optimistic concurrency. Playlist Studio covers the local catalog-refresh and device-revocation flows; its device list never returns one-time tokens. The sync proof is intentionally local and metadata-only; add private exports only after explicit scope, expiration, revocation, audit, and provider-URL handling are designed. Cloud accounts, encrypted backups, and hosted/private exports remain later milestones.

The browser-local M3U export rejects URLs with URL userinfo or common authentication query keys and reports skipped rows. This is a safety filter, not private-export revocation; downloaded files remain outside the companion's control.
