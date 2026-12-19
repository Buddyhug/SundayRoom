# Sunday Room backlog

The backlog keeps the original Shield roadmap and adds Cloud and Playlist Studio as sequenced work. `Now` items prepare the current milestone without changing its playback contract.

Device acceptance includes team theme selection by remote, switching while tuned, and restoring the saved choice at launch. These checks belong to the existing playback and local preference work.

## Now - Phase 1 foundation

Status legend: `[x]` is an accepted roadmap item. `[~]` is a substantial local or fixture slice that is delivered, but its external, hosted, hardware, provider, or production acceptance gate remains open. `[ ]` has not reached a deliverable slice yet.

- [x] `ARC-01` Add versioned stable IDs for channels and media that do not contain playback URLs or credentials.
- [x] `ARC-02` Model provider snapshots separately from channel customizations and expose a pure playlist rules engine.
- [x] `ARC-03` Define local-first repository, sync transport, secure credential, tombstone, and history-reset interfaces.
- [x] `ARC-04` Add SQLite-backed local repositories behind the new interfaces; migrate existing preference/cache data with an export fallback.
- [x] `ARC-05` Add credential-safe provider source records for multiple M3U/Xtream inputs while preserving the current single-player Shield path.
- [x] `ARC-06` Add conformance fixtures for M3U, Xtream, XMLTV, stable IDs, source refresh, custom overlays, and offline restart.
- [x] `ARC-07` Add a restart-persistent, metadata-only local companion store with an explicit external-drive path and no stream relay.
- [x] `ARC-08` Add versioned local catalog snapshots plus hashed, revocable companion device pairing.
- [x] `PLAY-07` Preflight Xtream connection capacity, skip busy switches, and confirm before interrupting the app-owned stream.
- [x] `SUB-01` Define caption language and opt-in translation contracts, including Dutch (`nl`) and Spanish (`es`) to English (`en`).
- [x] `SUB-02` Add Shield caption preferences and Media3 track selection without interrupting the current player.
- [x] `FAN-01` Add a player-linked sample play recap card below **What do I need?** in the expanded matchup sidebar.
- [x] `FAN-02` Add recap spoiler modes, roster filters, refresh/freshness status, a normalized event adapter, and a sample fallback seam.
- [x] `FAN-03` Add a background-loaded, read-only Sleeper matchup adapter with saved league/roster selection, live roster totals, and automatic sample fallback.
- [x] `FAN-05` Restore the saved Sleeper matchup after relaunch without delaying the initial Game Day screen or replacing a newer manual sample/reconnect choice.
- [~] `FAN-04` Add an approved play-event adapter and per-player scoring attribution; do not infer live plays from matchup totals.

### Phase 1 acceptance criteria

- A provider refresh replaces provider rows without deleting custom names, groups, logos, guide mappings, favorites, or hidden flags.
- The same provider/source identifier resolves to the same stable ID on Shield, web, and future Apple/mobile clients.
- Playback starts with local data and a secure local provider session when cloud connectivity is unavailable.
- No sync payload, backup, log, or screenshot contains a provider password or credential-bearing stream URL.
- The existing Game Day acceptance flow still uses one Media3 player and never waits on cloud connectivity.
- A full Xtream account skips a new channel when no current app-owned connection can be safely interrupted; when the app owns the current connection, switching requires an explicit remote confirmation and reuses the same player.
- Embedded captions remain preferred; Dutch-to-English and Spanish-to-English AI translation requires explicit opt-in and must not delay tuning, retune the stream, or restart the player.
- Caption translation reports timestamps and provenance, bounds latency/cost, and never logs raw audio, provider credentials, or authorized stream URLs.
- Shield audio and embedded-caption choices reuse the current Media3 player, persist normalized language tags locally, and never retune or restart the current stream. AI translation remains a separate explicit opt-in adapter.
- The recap card shows only plays linked to players on the current matchup rosters, labels sample impact math, and remains available without cloud or league connectivity.
- Recap mode and roster filters change only the local card, delayed mode hides active sample plays, refresh never touches the Media3 player, and a failed future provider can fall back to labeled sample data.
- Sleeper connection loads only on user action and off the UI thread, stores only non-secret league/roster identifiers, never stores credentials, and leaves playback untouched on success or failure.
- Saved Sleeper identifiers retry in the background after relaunch; the app renders sample fixtures immediately, keeps playback available during the request, and discards a late restore if the user chooses sample data or starts a newer connection.
- Sleeper matchup totals are labeled connected data; its public read-only API does not supply play-by-play events, so the recap card must not invent events or player points.

### Phase 1 and 2 external integrations

- [x] `API-01` Add TMDB metadata with local caching, attribution, rate limiting, and a provider-independent catalog adapter.
- [x] `API-02` Add TVmaze metadata with caching, attribution, and retry handling for its public rate limits.
- [~] `API-03` Add OpenSubtitles modern REST lookup/cache for embedded-track fallback; keep the runtime-only API key out of persistent storage, backups, and logs.
- [~] `API-04` Evaluate local/open-source Whisper-compatible captioning before remote AI; add optional Gemini and OpenAI adapters only behind user consent and budget controls.
- [ ] `API-05` Add read-only Yahoo Fantasy only after access approval; map its events through the normalized adapter and retain labeled sample scores and player-linked recap fixtures as the default fallback. Yahoo OAuth remains outside the Shield default path.
- [ ] `API-06` Evaluate SportsDataIO only after license/cost approval; do not use trial/scrambled feeds as a live-data acceptance test.

## Next - Phase 2 Cloud foundation

- [~] `CLD-01` Evaluate Supabase/PostgreSQL, Auth, Realtime, and Storage against the versioned contract; document the self-hosted equivalent.
- [~] `CLD-02` Add universal account, household profiles, profile switching, and device inventory.
- [~] `CLD-03` Add device pairing, revocation, token rotation, encrypted backup, restore preview, and selective restore.
- [~] `CLD-04` Add offline pull/push queues, cursors, deterministic conflict resolution, tombstone retention, and reset markers.
- [~] `CLD-05` Sync favorites, watchlists, watch progress, history, channel customizations, and playlist rules; keep provider secrets local.
- [~] `CLD-06` Evaluate Supabase Auth/PostgreSQL/Realtime/Storage and a self-hosted equivalent behind the `sundayroom.v1` interfaces.
- [~] `CLD-07` Add Trakt and SIMKL adapters for watch history, progress, and explicit reset semantics after cloud authority is defined.

### Phase 2 acceptance criteria

- Two devices make an offline edit, reconnect, converge deterministically, and retain a deletion/reset without resurrection.
- Removing a device revokes its access and prevents later queued writes.
- A cloud outage does not block channel browsing, playback, guide use, or local history.
- Backup restore is encrypted, profile-scoped, previewable, and does not restore provider passwords.

## Later - Phase 3 Playlist Studio

- [~] `STU-01` Build a responsive web portal for M3U and Xtream source management.
- [~] `STU-02` Consolidate multiple sources with stable IDs, deduplication, filtering, sorting, and provider/source health.
- [~] `STU-03` Add English, Spanish, detectable English-subtitled foreign content, and adult-content rules.
- [~] `STU-04` Add custom groups, names, logos, EPG mappings, pinned/hide rules, and bulk editing.
- [~] `STU-05` Refresh source snapshots and reapply customizations without losing user changes.
- [~] `STU-06` Add smart playlists, observable source failover, and rule/version history with undo and restore.
- [x] `STU-07` Add private, revocable M3U/XMLTV exports with expiration, scope, and download audit for the local companion alpha.

### Phase 3 acceptance criteria

- Refreshing a source changes only provider-owned fields unless a user explicitly changes a customization.
- A bulk edit creates one reversible versioned operation and can be undone after a refresh.
- Export URLs are private, revocable, time-bounded, and contain no provider credentials.
- A failover decision is visible and does not silently change a user’s custom mapping.

## Later - Phase 4 and 5 clients and advanced features

- [~] `CLI-01` Add an independent Android TV/Google TV client target with native Kotlin/Media3 playback, D-pad focus, and TV contract conformance tests; keep the Shield as the reference device.
- [~] `CLI-02` Add the desktop web companion for browsing, administration, and remote control; do not relay live streams through the cloud. The PC companion now has a token-protected local metadata snapshot and health endpoint as the first seam.
- [~] `CLI-03` Add Apple App Intents/Siri controls and native AVFoundation caption selection after the Apple client checkpoint; Siri is not a subtitle translation backend.
- [~] `CLI-04` Add an independent Android mobile client for phones and tablets with native Kotlin/Media3 playback, touch navigation, and mobile capability tests.
- [~] `CLI-05` Add an independent Apple mobile client for iPhone and iPad with native Swift/AVFoundation playback, accessibility, and mobile capability tests.
- [~] `CLI-06` Add an independent Apple TV/tvOS client with native Swift/AVFoundation playback, focus-engine navigation, and tvOS capability tests.

`CLI-01` now has a dedicated `androidTv` APK variant with a TV-only application ID, required Leanback feature declaration, shared Media3 playback, target-specific unit/build checks, and a redacted assembled-artifact contract check for the package, launcher, banner, and TV feature declarations. It remains open until a physical Android TV/Google TV device passes D-pad focus, playback, and TV conformance acceptance.
`CLI-06` has a first native Game Day, fixture guide, HTTPS M3U/XMLTV import, playback slice, and a redacted source contract check in `apple-tv/`. It remains open until physical Apple TV focus and playback checks, contract conformance, profile, and signing work pass.
`CLI-04` now has a dedicated `mobile` APK variant with its own application ID suffix, shared local-first contracts, Media3 runtime, and redacted assembled-artifact checks. It remains open until a phone/tablet acceptance pass confirms touch navigation, system Back, orientation/layout behavior, captions, optional PiP, and playback continuity on a physical Android mobile device.
`CLI-05` now has an explicit native iOS/iPadOS contract and acceptance boundary in `docs/Apple-Mobile.md`; implementation remains open until macOS/Xcode, signing, and physical-device access are available.
`CLI-03` now has a credential-safe App Intents/Siri boundary in `docs/Apple-Voice.md`; native intent definitions, signing, privacy review, and device acceptance remain open.
`CLD-06` is covered by the credential-free managed-versus-self-hosted evaluation in `docs/CloudProviderEvaluation.md`; hosted project setup, disposable-environment tests, and approval remain open.
- [~] `ADV-01` Add advanced sports mapping, smart playlists, health monitoring, and authorized DVR storage after reliability gates pass.
- [ ] `ADV-02` Evaluate Fire TV and macOS only after the shared contracts and platform capability matrix are stable.

## Release gates

1. Playback reliability and one-provider-connection behavior remain green on physical Shield hardware.
2. Local-first tests pass before any cloud implementation is enabled by default.
3. Security review covers credentials, exports, device revocation, backups, and logs.
4. Each new client passes the same data-contract and deletion/reset fixtures before feature parity is discussed; Android TV/Google TV, Android mobile, Apple TV, and Apple mobile remain separate native acceptance targets.

## Developer toolkit backlog

- [x] `DEV-01` Stream Doctor using FFmpeg/FFprobe with redacted diagnostics.
- [x] `DEV-02` Playlist Doctor for M3U, Xtream, XMLTV, stable IDs, and customization overlays.
- [x] `DEV-03` Remote Control Simulator for deterministic Shield focus and Back/Select flows.
- [x] `DEV-04` Network Simulator for fixture delay, loss, disconnect, and stale-response cases.
- [x] `DEV-05` Playback Inspector for Media3 player identity, buffering, tracks, and failover.
- [x] `DEV-06` Cloud Sync Tester for offline conflicts, tombstones, resets, and revocation.
- [x] `DEV-07` Automated Regression Tester wired to Gradle, fixtures, ADB/Android CLI, and GitHub Actions; physical Shield journey remains a local hardware gate.
- [x] `DEV-08` Add a bounded, redacted playback timeline recorder for first-ready time, buffering, errors, selected tracks, buffer reserve, failover, and player identity; export sanitized diagnostics without provider URLs or credentials.
- [x] `DEV-09` Add a Device-Guard-safe Linux CI fallback for Windows runner availability without weakening the Windows security policy or changing the Shield playback runtime.
- [x] `PLAY-08` Run paired Shield buffering experiments against the unchanged `Balanced` profile and one candidate profile using the same authorized feed, device, and network; require a rollback decision before changing the default.

The first `ARC-04` slice is now live: SQLite stores non-sensitive local watch state, favorites, guide mappings, playlist cache, guide cache, provider library cache snapshots, and migrated non-secret UI/provider metadata with one-way migrations; playlist, guide, and preference reads prefer SQLite and migrate existing external/SharedPreferences copies. A pure recovery contract now proves restart selection prefers valid SQLite, uses external/legacy data only when SQLite is absent or invalid, and retires a mirror only after canonical data is available; failed local reads and writes now fall back without crashing startup or losing the legacy value. Watch state also has a validated external backup export/import flow. The import is limited to one watch-state record, rejects malformed rows and URLs, and leaves playback untouched. Provider cache snapshots contain no passwords, session tokens, or authorized playback URLs. The Shield now also exposes a safe local metadata backup for watch state and display preferences; it intentionally excludes playlists, provider caches, room links, and any URL-bearing record, and restores without rebuilding the player. ARC-04 is complete: a physical debug-Shield test backed up the private database on-device, replaced it with an invalid SQLite payload, confirmed the app launched and passed the seven-check journey, restored the original database, and passed the journey again; no database contents were pulled or logged. Encrypted Xtream credentials remain in the secure credential store. `DEV-01` and `DEV-02` are implemented by `prototype/Doctor.py`; the Shield command is the first `DEV-07` smoke seam, not the complete release runner.

`CLD-01` now has a documented managed-Supabase versus self-hosted evaluation gate in `docs/Cloud-Evaluation.md`, guarded by the credential-free `prototype/CloudProviderEvaluation.py` contract check. It does not add a cloud dependency, credentials, paid service, or playback relay.

`FAN-04` now has an explicit event-level attribution boundary in `app/src/main/java/com/sundayroom/app/data/Fantasy.kt`: each event and rostered player pair contributes once. Later valid corrections replace previous points, and an active replay cannot overwrite a final attribution. Matchup totals cannot fabricate plays. The Shield recap displays the resulting attribution summary. The item remains open until an approved live play-event adapter is connected and validated. The local Fantasy Island now displays the existing matchup snapshot in a movable, three-size overlay sharing Cinema's full-screen video slot; this does not complete live event acceptance.

`CLD-04` now has a durable local slice in `app/src/main/java/com/sundayroom/app/data/SyncQueue.kt` and `app/src/main/java/com/sundayroom/app/data/LocalStateDatabase.kt`, plus a retryable pull-before-push coordinator in `app/src/main/java/com/sundayroom/app/data/SyncCoordinator.kt`: offline entity/reset queuing, deterministic remote convergence, cursor advancement, tombstone/reset suppression, restart restoration, acknowledgement handling, and revoked-device write blocking are covered by the Kotlin sync tests. `HttpSyncEndpoint` now exercises the versioned authenticated pull/push envelope with bounded timeouts, status classification, and the `SyncPayloadSafety` URL/secret rejection gate before persistence or transport. `CompanionDeviceSyncTransport` binds the paired LAN grant to that endpoint through zeroed per-request copies and explicit revocation, and the optional PC companion provides a local paired-device fixture service in `prototype/SyncService.py`. The backlog item remains open for a real token issuer, server-side production persistence, encrypted backup, and cloud/self-host deployment tests.

`CLD-05` now has a portable local-first state slice in `app/src/main/java/com/sundayroom/app/data/UserStateSync.kt`: stable content IDs identify favorites, watchlists, watch progress, channel customizations, and playlist rules; removed records become tombstones; progress is bounded; and custom logo URLs plus free-text credential-like values cannot enter a sync payload. `UserStateSyncPayloadCodec` and `UserStateSyncApplier` complete the local round trip with versioned decoding, deterministic conflict winners, reset suppression, and malformed-record rejection. The mapper and applier are transport-independent and leave provider credentials and playback URLs local. Hosted synchronization, cursor ownership, and applying remote deltas through each platform’s local store remain open.

`CLD-02` now has a platform-independent local slice in `app/src/main/java/com/sundayroom/app/data/Household.kt`: household profiles and device inventory are validated and deterministically ordered, `HouseholdDirectoryCodec` persists them through the existing local repository boundary, profile switching is scoped to an active device, revoked devices cannot sync or silently reactivate, and profile removal clears device selections. Universal authentication, cloud persistence, device pairing, and encrypted backup remain open.

The Shield Settings surface now exposes that local `CLD-02` slice: the active profile can be switched per device, profiles can be added or removed with the one-profile safety rule, and the device inventory shows platform, assigned profile, active/revoked status, and explicit revoke confirmation. The directory is now stored through `EncryptedHouseholdDirectoryStore` with an Android Keystore-backed AES-GCM key; a one-time migration overwrites the prior local plaintext record when the key is available. This remains local-only; hosted household membership and cross-device pairing are still acceptance gates.

`CLD-03` now has a platform-independent encrypted local slice in `app/src/main/java/com/sundayroom/app/data/EncryptedBackup.kt`: bounded AES-GCM envelopes authenticate a backup scope, reject tampering and unsafe scopes, and can wrap the household directory without exposing profile fields to the local repository. `AndroidBackupKeyProvider` places the Android key in Android Keystore without serializing it. `HouseholdDirectoryRestorePreview` and `HouseholdDirectoryRestoreSelection` provide a bounded preview and explicit profile/device restore merge without restoring provider secrets. `EphemeralSyncAccessTokenStore` adds in-memory access-token rotation, expiry, request-copy zeroing, and explicit clear semantics. `DevicePairingRecord` and `InMemoryDevicePairingRegistry` add a portable digest-only pairing, rotation, expiry, and revocation seam. `CompanionClient.pairDevice` now feeds `HouseholdDirectoryBackupCoordinator` grant overloads for household-scoped backup operations; each bearer copy is zeroed after the request and cross-household grants are rejected. Cloud upload, refresh-token issuer/rotation, and hosted restore flows remain open.

The Shield Settings surface now offers encrypted household export/import through `HouseholdBackupFileCodec`: exports contain ciphertext plus safe artifact metadata, imports are bounded and previewed, and restore is selective by profile/device before the encrypted local store is updated. This is a local backup flow, not hosted cloud restore or account recovery.

The encrypted-backup proof boundary now has `EncryptedBackupArtifact` and `EncryptedBackupStore` in `app/src/main/java/com/sundayroom/app/data/CloudBackup.kt`. The in-memory fixture store lists only safe metadata, scopes downloads to a household, rejects expired or malformed envelopes, makes retries idempotent, enforces bounded per-household retention, and never stores plaintext or playback data. `HttpEncryptedBackupEndpoint` and the paired PC companion now exercise the same envelope over authenticated LAN HTTP, including household-bound pairing, metadata-only listing, delete, expiry, idempotent duplicate upload, bounded household count, and revocation denial. `CompanionClient.pairDevice` now provides the Android-side runtime-only pairing grant, with zeroed token copies and response identity checks; it is not persisted or sent through playback. The companion prunes expired records on upload as well as read, so stale records cannot consume the household limit. `HouseholdDirectoryBackupCoordinator` validates local encrypted state before upload, verifies returned artifact identity, provides bounded remote restore previews, and selectively restores profiles/devices into the local encrypted store without invoking playback. This advances the local/fixture portion of `CLD-03`; hosted upload, token issuance, restore UX, and a real cloud restore remain gated.

`DEV-07` now has a local redacted runner in `prototype/RegressionRunner.py` that combines the prototype suite, Remote Control Simulator, Playback Inspector, Network Simulator, Cloud Sync Tester, optional Gradle unit tests, Shield smoke, and the five-cycle `prototype/ShieldJourney.py` physical remote flow. `.github/workflows/regression.yml` runs the credential-safe fixture suite, local regression runner, Android unit tests, and debug APK build on GitHub-hosted Windows runners; `.github/workflows/regression-linux.yml` provides a separate WSL2 fallback for this private repository. The first WSL fallback run passed the fixture suite, Android unit tests, APK assembly, and artifact upload; physical ADB acceptance remains local because hosted runners cannot reach the Shield.

`DEV-03` now has a deterministic five-cycle contract in `prototype/RemoteControlSimulator.py`, paired with the redacted physical `prototype/ShieldJourney.py` flow. Together they prove guide browsing does not retune, an explicit guide selection is attempted once, the provider connection boundary remains intact, the persistent Media3 surface host is preserved, and Back restores the Game Day broadcast-card focus.

The physical Shield gate is green as of December 14, 2026: the installed debug APK completed five isolated one-cycle `ShieldJourney.py` runs with all 35 checks passing. Reproduction requires a connected authorized Shield, the installed APK, an explicit ADB serial when multiple devices are listed, and an outer command timeout of at least five minutes. This evidence does not claim provider bitrate or buffering quality.

`DEV-05` now has a redacted fixture contract in `prototype/PlaybackInspector.py`. It detects player identity changes, multiple provider connections, layout retunes, invalid timings, buffering, load errors, tracks, and failover attempts without accepting provider URLs into its report.

`DEV-08` now records a bounded, redacted Android playback timeline around the existing Media3 player. The expanded Game Day sidebar exports a versioned report through the user-selected Android document provider, including Shield Downloads or an attached drive, and can save the same report for the debug-only ADB capture helper. Reports include relative event timing, first-ready and first-frame events, rebuffer recovery, buffer reserve, selected tracks, errors, failover events, and lifecycle counters for player prepares, media-item changes, and surface moves; `prototype/PlaybackTimelineInspector.py` summarizes exports without provider data. No provider URL or credential is accepted into the export.

`ADV-01` now has a deterministic local playback-health summary in `app/src/main/java/com/sundayroom/app/data/PlaybackHealth.kt`. It classifies a redacted playback timeline as healthy, degraded, unhealthy, or not started using startup latency, stalls, recoveries, errors, and failovers; the Shield Stream info dialog shows the result without adding network work or exposing provider data. The existing recording planner now also previews the next 24 hours of imported guide windows, one-tuner conflicts, and priority selection from Settings without creating files or touching playback. Advanced sports mapping, smart-playlist authoring, persistent DVR storage, and provider authorization remain open.

`PLAY-08` completed on December 14, 2026 with paired redacted captures from the same saved live session, Shield, and network. `Balanced` recorded first-ready at 5,246 ms and first-frame at 3,725 ms; `Steady` recorded first-ready at 4,876 ms and first-frame at 3,972 ms. The comparator passed all gates: stable `media3-player-1`, zero added stalls/errors/failovers/prepares/media-item changes/surface moves, and startup deltas within limits. The rollback decision is to keep `Balanced` as the default; `Steady` remains an eligible candidate for a later, broader authorized-stream review.

`DEV-04` now has five deterministic scenarios in `prototype/NetworkSimulator.py`: delayed guide response, loss/retry, disconnect preservation, stale refresh discard, and HTTP refresh failure. The runner verifies that network faults do not create a second provider connection, change the player identity, retune during browse, or replace the last good catalog on failure.

`DEV-06` now has a local-only `sundayroom.v1` tester in `prototype/CloudSyncTester.py`. It covers deterministic offline conflict winners, equal revision/timestamp tombstones, history reset suppression, revoked-device queue blocking, and sync payload credential boundaries. It does not claim a cloud backend is implemented.

`STU-01` now has a local-only alpha in `prototype/PlaylistStudio.html`, served by the PC companion at `/studio`. It accepts local M3U/XMLTV files and can try an M3U/XMLTV URL in the browser without sending the URL to the companion; providers that deny CORS fall back to file import. It also accepts Xtream live-stream JSON as metadata-only input: the importer uses stable stream IDs and ignores any `stream_url` field, so credentials and authorized playback URLs never enter Studio state. Importing a source replaces only that source while retaining other providers and their overlays, so the local alpha now exercises basic multi-source consolidation and refresh semantics. Selected local M3U and XMLTV files can be refreshed again during the same browser session; they stay in memory only, M3U refresh reuses the source merge path, and XMLTV refresh reapplies the guide without touching playback. An optional 15-minute, 30-minute, or hourly scheduler refreshes selected local files only while the tab remains open and never persists provider URLs or credentials. The dependency-free `prototype/PlaylistStudioBrowserTest.mjs` now covers the local browser path with bundled fixtures, overlay refresh, XMLTV state, bulk undo/redo, and rendered URL redaction; `prototype/RegressionRunner.py` runs it when Node is available and reports a safe skip otherwise. It is intentionally not marked complete until hosted/private export persistence, authentication, and hosted refresh scheduling are implemented. The alpha now covers the local portions of `STU-02`, `STU-03`, `STU-04`, and `STU-05`, plus bounded overlay version history with undo/redo/restore from `STU-06`; these are not cloud or private-export completion claims. `STU-03` content rules now keep language, explicit English-caption detection, and conservative adult flags in the local catalog snapshot, expose English-caption and unknown-language review filters, preserve those flags through history and metadata refresh, and publish only sanitized booleans; broad provider-specific language detection and hosted rules remain open. Source-health overrides are now browser-local and credential-free: automatic readiness checks safe parsed URLs, manual healthy/degraded/offline states are versioned, and deduplicated rows prefer the healthiest source with the visible source cards showing the effective fallback order; no source health or playback URL is uploaded to the companion.

The portable resolver now accepts optional `ProviderSourceHealth` status and prefers a healthy duplicate over degraded, offline, or unknown sources while preserving the deduplicated channel identity and fallback metadata. Runtime playback still owns the actual connection decision; this contract does not open a second Media3 player or infer stream health from credentials. Playlist Studio now displays each source's effective failover rank and action (`Preferred failover`, fallback-only, or `Skipped on failover`) without exporting a playback URL.

The portable `SourceFailoverPlanner` now makes the runtime decision explicit without carrying playback URLs: it orders eligible sources by health, ignores attempted/offline candidates, skips full Xtream accounts when no current app-owned connection is available, and returns an interruption prompt only when that is the sole remaining option. Automatic recovery can switch an app-owned full connection for RedZone failover; the platform playback session still reuses the existing Media3 player and remains responsible for the actual provider transition.

The companion metadata store is restart-persistent and can be placed on an external drive with `--state-file`; it still does not store provider credentials or relay streams. It now exposes a versioned sanitized catalog and hashed device pairing/revocation endpoints. Playlist Studio can explicitly load or publish that metadata while keeping playback URLs in the browser, and stale catalog publishes receive a conflict instead of overwriting newer metadata. The companion retains up to 20 sanitized catalog revisions and supports room-token restore as a new revision. The local Studio alpha now supports deterministic local sorting, source and favorites-only filters, selecting visible rows, applying one reversible group/guide/visibility/favorite operation across them, storing custom logo overlays separately from provider snapshots, saving filter-only smart playlists in browser storage, browsing catalog history, restoring a prior catalog revision, and pairing or revoking devices without returning stored tokens from device listings; selections, sort order, smart-playlist rules, and device tokens never touch playback metadata. The private-export checkpoint is now implemented for catalog JSON plus validated M3U/XMLTV payloads: exports use explicit scope and matching format, accept only 1-hour-to-7-day lifetimes, return a bearer token once, store only its hash, keep playlist/guide bytes in memory, support room-token revocation, reject unsafe URLs/markup, and retain bounded create/access/revoke/deny/expire/unavailable audit events. Restarted ephemeral exports are intentionally unavailable; hosted authentication, TLS, and cloud export persistence remain later work.

`CLD-07` now has a credential-free portable boundary in `app/src/main/java/com/sundayroom/app/data/ExternalWatchSync.kt` and bounded fixture parsers in `ExternalWatchParsers.kt`: Trakt and SIMKL records must reference an existing stable content ID, bound progress and provider IDs before they enter the local sync model, and map explicit provider/profile resets into the existing tombstone/reset semantics. Unresolved rows are skipped and counted rather than matched by title. `WatchAuthoritySelection` defaults each profile to local authority; `WatchAuthoritySelectionStore` persists that choice in the local repository without credentials or provider URLs; `ExternalWatchAuthorityPolicy` rejects remote changes until the user explicitly selects Trakt or SIMKL, then applies only newer records while honoring resets. This is intentionally not a network integration or completion claim; OAuth, provider-specific transport, and hosted sync remain gated on cloud authority and user consent.

`FAN-04` now has a provider-neutral normalized play-event and scoring adapter with stable event/player attribution. It remains open until an approved live event source supplies player-linked events; matchup totals continue to produce no inferred plays.

Repeated stable event IDs now collapse to the latest provider version before scoring, so live-to-final updates do not double-count a play or its player attribution.

`API-01` is implemented through the provider-neutral metadata contracts in `app/src/main/java/com/sundayroom/app/data/CatalogMetadata.kt`: TMDB search uses runtime-only bearer credentials, HTTPS-only bounded responses, rate limiting, status-only transport failures, attribution, and bounded local/repository caching. The Shield flow is opt-in from Movies details or the movie shelf, supports a capped refresh of up to 20 visible titles, applies safe overview/artwork/release/genre fields, and never changes the Media3 player or stores the token. Parser, expiry, LRU eviction, token-redaction, and UI-facing integration boundaries are covered; startup enrichment and uncapped catalog-wide refresh remain intentionally open.

`API-02` is implemented through the matching TVmaze series adapter in `app/src/main/java/com/sundayroom/app/data/TvmazeMetadata.kt`: public HTTPS search, bounded response parsing, HTML-free summaries, attribution, cache compatibility, and one capped retry for transient HTTP failures. Parser, no-op movie behavior, retry, and non-retryable status tests are covered. The Android flow remains opt-in and is not coupled to playback; automatic startup enrichment and uncapped catalog-wide refresh remain optional future enhancements.

The API-02 runtime slice is now opt-in from Series details and the Series shelf: **Load TVmaze metadata** performs a single-title lookup off the UI thread, while **Refresh TVmaze for visible series** performs a capped batch lookup for up to 20 visible titles. Results use the bounded catalog-metadata cache in the local SQLite repository, apply safe overview/artwork labels to the shelf, and show release, genres, and TVmaze attribution without changing the Media3 player. Automatic startup enrichment and uncapped catalog-wide refresh remain intentionally open.

`API-03` now has an optional OpenSubtitles search/cache foundation in `app/src/main/java/com/sundayroom/app/data/OpenSubtitles.kt`: runtime-only `Api-Key` handling, sorted language/title queries for English, Spanish, and Dutch, bounded candidates, machine-translation filtering, attribution, one capped retry for transient failures, safe status-only errors, and a bounded SQLite-backed metadata cache. `RepositorySubtitleCache` persists only sanitized candidate metadata and timestamps; it never stores the API key, download links, caption bytes, or provider URLs. The API key is entered only on the Shield Settings screen, remains memory-only, and is cleared when the app exits or the user clears the session. The remaining provider gate is a real authorized-key playback test; provider account management and automatic candidate selection remain open.

`prototype/OpenSubtitlesTester.py` now provides a credential-safe acceptance gate: the default fixture mode validates language filtering, machine-translation rejection, file IDs, response bounds, and URL/key redaction; optional `--live` mode performs one bounded read-only search using an environment variable or stdin key and emits only status/counts. The regression runner executes fixture mode on every build. Live acceptance still requires an authorized key and an actual VOD playback check on Shield.

OpenSubtitles candidates are now ranked locally by trust, translation flags, and subtitle format, with a one-click recommended match. Ranking never sends additional provider data and remains separate from the single Media3 player path.

`API-04` now has a local-first translation seam in `app/src/main/java/com/sundayroom/app/data/SubtitleTranslation.kt`: bounded live/recorded cue batches, explicit consent and Dutch/Spanish-to-English policy checks, timestamp preservation, provenance, safe model-failure handling, and `LocalFirstCaptionTranslationCoordinator`, which never invokes a remote engine unless both consent flags are enabled. `LocalCaptionBenchmark` records only aggregate latency and fixture-quality measurements for a local engine, while `LocalCaptionRuntimeCapability` and `CapabilityGatedLocalCaptionTranslator` keep recorded translation available independently and block unverified live use until an on-device benchmark passes. The optional Gemini adapter in `app/src/main/java/com/sundayroom/app/data/GeminiCaptionTranslation.kt` uses the current Interactions REST shape with a cost-sensitive default model, runtime-only header authentication, bounded structured output, a separate remote-processing consent, and no player retune; the Shield can translate loaded SRT/WebVTT/OpenSubtitles cues in the existing overlay. API-04 remains open until a Whisper-compatible runtime is measured on-device and an authorized Gemini Shield test confirms quality, quota behavior, and live latency.

The Gemini runtime now uses `SessionCaptionBudget` to cap remote caption requests and translated characters in memory; clearing the Gemini session key also resets that budget. A rejected budget never calls the transport, and no usage, key, or caption text is persisted. API-04 remains open for measured on-device Whisper-compatible performance and an authorized Shield quality/quota/latency test.

The API-03 boundary now also has bounded in-memory SRT/WebVTT validation in `app/src/main/java/com/sundayroom/app/data/SubtitleFiles.kt`. It rejects malformed UTF-8, invalid timing, oversized files, markup-only cues, and missing headers without retaining temporary download links. The OpenSubtitles download adapter posts only the selected file ID, validates the short-lived HTTPS link, and passes the bytes through the existing in-memory parser.

The first no-retune attachment slice is now present: `CaptionCueTimeline` and the persistent `SubtitleView` overlay update only the current surface from the existing player position. Playback options now let the user select a bounded local SRT/WebVTT file or search OpenSubtitles while a VOD title is playing. Search, candidate selection, download, parsing, and overlay attachment happen off the UI thread and in memory without retuning, restarting, or persisting the file. The current Media3 player and provider connection remain untouched.

The provider boundary now includes `SubtitleConsent`, a consent-aware search wrapper, and an ephemeral bounded HTTPS file service in `app/src/main/java/com/sundayroom/app/data/SubtitleDownload.kt`. Settings persists only default-off permission flags; provider API keys are runtime-only session values. Returned bytes parse into the existing cue timeline without persisting temporary links or subtitle content. Unit coverage proves consent blocks network calls and the download request contains a file ID rather than the API key.

## Cost and approval gate

Prefer free/open-source libraries and local processing. Hosted services, paid API tiers, commercial sports data, AI translation credits, and production cloud plans require explicit approval, usage caps, and a documented data-handling decision before implementation.

Local follow-up for CLD-04 and CLD-05 covers failed writes, retries after restart, deletion visibility, and independent history and favorite scopes. Hosted acceptance is still open. Playlist Studio now scopes guide exports to filtered channel mappings. API-04 has a measured desktop baseline with the decision to keep automatic translation disabled. See External-Integration-Acceptance.md.

Phase 3 personal-channel planning now supports cyclic deterministic shuffle
and bounded time-window guide previews, including late-join offsets. This
is a portable scheduling slice only; native editing, actual playback and
history isolation remain pending.

ADV-01 DVR preview now treats all imported categories as a single shared tuner
pool until verified source inventory is available. The conflict summary counts
overlaps without allocating all pairs; the one-tuner selection is bounded by
time-indexed lookups. This is still a read-only guide preview, not recording
authorization or an estimate of actual provider capacity.

API-05 partial checkpoint: authenticated Yahoo data exported privately by
the user can now be imported as a bounded matchup snapshot. Current
reported totals, both rosters, pregame projection and supplied win estimate
are available in Game Day and the expanded Island. Native OAuth, automatic
refresh and approved play events remain open; this is not live integration.

FAN-04 partial checkpoint: the manually imported Yahoo source now produces
a temporary score-change banner in eligible modes from a newer same-matchup
snapshot. Native automatic refresh and approved event-level attribution
remain unaccepted; a score difference is not interpreted as a touchdown.

Commissioner checkpoint: direct Shield board selection, corrected guillotine
champion labels, and Week 3/4 export variants are implemented locally.
Refresh and publication remain manual; tied eliminations pause for review.

Yahoo refresh foundation: scheduling and stale-response isolation are tested
in `FantasyRefreshCoordinator`. No network request or automatic refresh is
wired yet. Yahoo app registration, Fantasy read permission, secure sign-in,
provider response mapping and physical acceptance remain open.

Yahoo authorization checkpoint: the registered Shield preview redirect and a
single-use, time-limited public-client authorization attempt are modeled and
tested. This earlier checkpoint was followed by the experimental preview
flow below; automatic refresh remains incomplete.

Yahoo token exchange supports authorization-code and refresh requests with
bounded responses. Provider API mapping, actual Yahoo compatibility and
automatic refresh remain open; project rules prohibit token persistence.

Yahoo sign-in is now an experimental session-only Shield preview flow. It
has not been tested with Yahoo or on a physical Shield; it does not fetch
matchups or automatically refresh. Current project instructions prohibit token
persistence, so sign-in must be repeated after process death.

The reported Yahoo Client ID selection issue has a preview dialog fix;
physical Shield keyboard/focus acceptance remains pending.
