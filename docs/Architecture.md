# Sunday Room architecture

## Status

This is the architecture checkpoint for the Shield alpha and the approved Cloud and Playlist Studio expansion. The current release remains an Android TV/Kotlin/Media3 application. Cloud, web, Apple, and mobile clients are planned boundaries, not playback dependencies.

## Boundaries

```text
Platform UI and input
        |
Playback session (one Media3 player on Shield)
        |
Platform-independent domain models and rules
        |
Local-first repositories and encrypted credential adapters
        |
Optional sync transport and versioned cloud API
```

- **Viewing modes.** The Shield's expanded matchup view, Cinema and Fantasy Island reuse the existing persistent Media3 surface host. Cinema and Island target the same full-screen slot; Island position/size are non-secret per-device preferences, and changing them never prepares or replaces media. The overlay displays the available matchup snapshot with its sample/connected/stale label. Source-backed event notifications and timed spoiler protection remain separate acceptance gates.
- **Team themes.** Android and tvOS bundle the same palette file from `app/src/main/assets/room-themes.json`. The standalone HTML embeds an identical copy. The stable team ID is local to each client. Android reads the original Boolean theme preference and reuses its existing backup key. Applying a palette repaints the current controls without rebuilding the player hierarchy.
- **Playback.** A device owns its player, provider connection, buffering policy, and current stream. Cloud never relays television streams in the initial design.
- **PC companion.** The optional Windows home server can host the phone companion, Playlist Studio, and token-protected playback metadata on the LAN. Its bounded metadata store can persist across restarts, but it does not proxy live streams, receive provider credentials, or become a prerequisite for Shield playback. See `docs/Companion-Server.md` for the local deployment contract.
- **Provider data.** A refresh produces an immutable provider snapshot: source ID, channel metadata, guide ID, language hints, artwork, and source revision. Provider rows are replaceable.
- **Provider sources.** `ProviderSourceRecord` and `ProviderSourceCatalog` identify M3U and Xtream inputs without serializing passwords, playlist URLs, or playback URLs. Multiple snapshots can be merged through `ProviderSourceResolver` before the existing customization and rules engine runs; optional `ProviderSourceHealth` status makes a healthy duplicate win without silently discarding an offline fallback.
- **User data.** Favorites, names, groups, logos, guide overrides, hidden flags, rules, watch state, watchlists, progress, and history resets are separate records keyed by stable content IDs. A provider refresh must not erase them. `PlaylistRulesCodec` provides a deterministic, versioned, enum-only representation for rule sync without provider URLs or credentials.
- **Stable IDs.** New domain IDs use `sr1:<kind>:<provider>:<source>`. They are derived from provider/source identifiers and never from a credential-bearing playback URL.
- **Local-first.** Reads and playback work from the local store when offline. Sync is a background enhancement. `LocalStateDatabase` and `SqliteStringRepository` now persist non-sensitive watch state, favorites, guide mappings, playlist cache, guide cache, provider library cache snapshots, migrated non-secret UI/provider metadata, and the durable local sync queue with one-way migrations. Playlist, guide, migrated preference, and queue reads prefer SQLite, convert legacy SharedPreferences values safely, and use external files or legacy preferences only when the canonical value is missing or invalid. Once a valid SQLite value is read or written, the corresponding playlist, guide, provider-library, or legacy playlist mirror is retired; a failed local write retains the fallback. The backup codecs accept either exactly one validated watch-state record or an allowlisted metadata set, reject malformed rows and URLs, and never touch provider credentials. Provider cache snapshots and sync queue payloads contain catalog metadata and provider identifiers only; passwords, session tokens, and authorized playback URLs remain outside the cache.
- **Household state.** `HouseholdProfile`, `HouseholdDevice`, and `LocalHouseholdDirectory` provide the platform-independent local slice for profile switching and device inventory. `HouseholdDirectoryCodec` and `LocalHouseholdDirectoryStore` persist the directory through the existing local repository boundary using versioned, hex-encoded fields; `EncryptedBackupCodec` and `EncryptedHouseholdDirectoryStore` add authenticated AES-GCM storage through an injected `BackupKeyProvider`, while `AndroidBackupKeyProvider` keeps the Android key in Android Keystore. `HouseholdDirectoryRestorePreview` exposes only bounded IDs, and `HouseholdDirectoryRestoreSelection` merges explicitly selected profiles/devices while preserving unselected records and clearing invalid profile references. `DevicePairingRecord` and `InMemoryDevicePairingRegistry` model the portable one-time pairing boundary: only SHA-256 token digests are retained, grants can rotate or revoke, and token buffers are copied and zeroed at use. Profile selection is device-scoped, revoked devices cannot sync or silently re-pair, and removing a profile clears device selections without touching playback state. The directory intentionally has no account token, provider URL, or cloud dependency; server-backed auth, pairing, and encrypted backup transport remain later layers around these contracts.
- **Platforms.** Pure data, rules, repository interfaces, and sync contracts avoid Android UI and Media3 types. Each client can use its native player and focus/navigation model.
- **Android mobile checkpoint.** The `mobile` APK variant is an independent packaging and acceptance target that reuses portable contracts and the Media3 playback boundary. It does not claim phone/tablet UI parity until touch, Back, orientation, caption, PiP, and playback-continuity tests pass on hardware.
- **Catalog metadata.** `MetadataQuery`, `CatalogMetadata`, `CatalogMetadataProvider`, and `MetadataCache` keep enrichment independent from provider playback data. The optional TMDB and TVmaze adapters use bounded HTTPS requests, status-only failures, attribution, and bounded local caching; TMDB uses a runtime-only bearer token and TVmaze uses its public endpoint with one capped retry for transient failures. Metadata is never required for startup, browsing, tuning, or playback.

## Provider connection capacity

- Xtream account metadata is read from `user_info.active_cons` and `user_info.max_connections` without storing either credential-bearing URLs or passwords in the status model.
- Before a user-initiated Xtream channel switch, SundayRoom refreshes the account status. Selecting the already-playing stream does not open another connection.
- If the provider reports capacity is full and Sunday Room has no known current app-owned stream, the requested channel is skipped and the current playback is preserved. If the current app-owned stream is the only connection Sunday Room can safely interrupt, the Shield asks for confirmation before switching and reuses the same Media3 player.
- Automatic RedZone failover is allowed to recover the current player without a second confirmation. Unknown or unlimited provider limits remain permissive because M3U providers do not expose a standard connection-count API; playback errors remain the final authority.
- `SourceFailoverPlanner` makes this boundary explicit for every client: it evaluates URL-free source IDs in health order, ignores attempted or offline sources, tries safe alternatives before prompting, and returns only `KEEP_CURRENT`, `SWITCH_SOURCE`, `ASK_TO_INTERRUPT`, `SKIP_BUSY`, or `NO_FALLBACK`. The planner never opens a connection; the platform playback session applies the decision through its existing player.

## Sync and deletion semantics

The first contract is `sundayroom.v1`, implemented as pure Kotlin types in `data/SyncContracts.kt`.

- Changes carry a profile, entity type, entity ID, revision, timestamp, device ID, and optional payload.
- A higher revision wins; timestamp and device ID provide deterministic tie-breakers. Equal-version tombstones win over live data so a delete cannot be resurrected by a stale device.
- Deletes are tombstones until the server and every active local replica have acknowledged them.
- History resets are explicit markers with a scope and cutoff timestamp. Items at or before the cutoff are suppressed; later activity remains visible.
- `OfflineSyncQueue` is the platform-independent merge seam: it holds local entity changes and reset markers, converges remote pages with the same deterministic winner rules, advances an opaque cursor, and blocks new work after device revocation. `DurableOfflineSyncQueue` and `SqliteSyncQueueStorage` now persist that state locally. `RetryingSyncTransport` and `SyncQueueCoordinator` define bounded retry, pull-before-push ordering, server acknowledgements, and remote-page application without touching playback. `AuthenticatedSyncTransport` and `HttpSyncEndpoint` now define the credential-scoped `POST /api/v1/sync/pull` and `POST /api/v1/sync/push` boundary; `EphemeralSyncAccessTokenStore` provides in-memory install, rotation, expiry, per-request copies, and zeroing, while `CompanionDeviceSyncTransport` binds the same contract to a paired-device grant and exposes explicit revocation. An actual cloud service, token issuer, and server persistence remain later layers around this seam.
- A sync transport must be retryable and idempotent. It must not be called by the player before starting playback.
- Conflict results are shown as state, not silently merged into provider source data. The future Studio keeps an undo/version record for user rule changes.

## Security and storage

- Xtream and provider passwords remain in a platform secure store. The Android implementation uses Android Keystore; the portable interface accepts credentials only in memory and exposes no serialization method.
- Sync payloads contain provider references and customizations, not passwords, raw authorized stream URLs, or provider session tokens.
- `UserStateSyncSnapshot` and `UserStateSyncMapper` turn favorites, watchlists, bounded watch progress, channel customizations, and playlist rules into stable-ID `sundayroom.v1` deltas. Removed entries become tombstones; custom logo URLs are excluded and free-text fields are encoded before the safety gate, so this portable slice cannot move provider URLs or credentials into cloud state.
- `UserStateSyncPayloadCodec` and `UserStateSyncApplier` decode only the versioned user-state payloads, apply newer entities through `SyncConflictResolver`, retain tombstones to prevent stale resurrection, and suppress progress covered by a history reset. Malformed or profile-mismatched remote records are ignored without replacing valid local state; hosted transport and cursor ownership remain in the existing sync queue layer.
- The HTTP sync adapter accepts only an HTTP(S) base URL without embedded credentials, sends access tokens only in an in-memory Authorization header, uses bounded timeouts, disables redirects, and exposes status-only transport errors. `SyncPayloadSafety` bounds payloads and rejects URLs plus credential/provider-secret fields before persistence or transport. Request and response bodies are never logged.
- `EncryptedBackupArtifact` and `EncryptedBackupStore` define the cloud-backup boundary for encrypted metadata only. Listings expose bounded artifact metadata without ciphertext; downloads are household-scoped, expiry-checked, idempotent by artifact ID, and capped per household. `InMemoryEncryptedBackupStore` is the credential-free fixture implementation; it does not choose a hosted provider or relay playback.
- `AuthenticatedEncryptedBackupEndpoint` and `HttpEncryptedBackupEndpoint` define the next transport layer: `GET/POST/DELETE /api/v1/backups` uses a paired-device bearer token, returns metadata-only listings, uploads already-encrypted envelopes, and treats missing or expired artifacts as non-playback read misses. `CompanionClient.pairDevice` decodes the LAN pairing response into a runtime-only `CompanionDeviceGrant`; token copies are zeroed after use and response identity is checked before the grant is accepted. The same grant can authorize the current playback-metadata update through `X-SundayRoom-Device`, while `HouseholdDirectoryBackupCoordinator` authorizes list, upload, preview, restore, and delete through the grant with household identity checks. The PC companion implements the same LAN fixture with household-bound pairing, bounded per-household retention and household count, expiry pruning on reads and writes, idempotent retries, and revocation checks. This is still a fixture proof, not a hosted account or cloud-provider selection.
- `HouseholdDirectoryBackupCoordinator` composes that transport with the encrypted local directory store. Uploads validate the local encrypted envelope before sending; remote previews decrypt only in memory and expose bounded profile/device IDs; selective restore merges into the local directory and re-encrypts the result. A missing, expired, malformed, or revoked remote artifact returns a local read miss and cannot create a player or playback request.
- Cloud storage is for metadata, preferences, playlist source information, rules, backups, and device/profile state. Stream URLs are resolved locally from a secure provider session.
- Backups must be encrypted before upload and revocable per device. Device removal invalidates its sync token and queued uploads.
- The local companion returns a device token once during pairing and stores only a credential digest; revocation blocks catalog reads immediately. The current HTTP service is LAN-only and not an Internet-facing cloud deployment.
- Self-hosting is a transport/storage deployment option behind the same versioned API, not a second domain model.

## Captions and AI translation

Caption processing is a separate, optional track-selection service. It must never be required to start or maintain live playback.

- Prefer embedded Media3 caption tracks first, then a matching OpenSubtitles.com track, then an explicitly enabled translation processor.
- The OpenSubtitles search adapter is an optional, runtime-keyed lookup/cache seam. It requests only the selected English, Spanish, or Dutch language, filters machine-translated results unless explicitly allowed, keeps only bounded subtitle metadata, and never caches or logs the provider's temporary download URL. It does not download, attach, or replace a Media3 track yet.
- Subtitle files are validated and parsed in memory from bounded UTF-8 SRT/WebVTT bytes into timestamped cues. File IDs and cue metadata are retained only by the caller; temporary provider links are not part of the model and are never persisted.
- External cues are presented through a separate Media3 `SubtitleView` overlay driven by the existing player's position. Applying, clearing, or browsing external cues never calls `setMediaItem`, `prepare`, or opens a provider connection; changing the channel clears the old cue timeline.
- OpenSubtitles search and temporary-file download are consent-gated. Download links are accepted only in memory over HTTPS from the OpenSubtitles host family, responses are bounded and parsed immediately, and neither the signed link nor subtitle bytes enter local state, sync payloads, logs, or backups.
- Dutch (`nl`) to English (`en`) is supported by the portable policy contract. Spanish (`es`) to English (`en`) remains supported as the existing content-language path. Additional pairs are data-driven and require their own quality tests.
- The user must opt in to AI translation. Embedded or provider captions win over generated captions; generated text must carry timestamps, source language, target language, and translation provenance.
- Prefer local/open-source Whisper-compatible processing for downloaded or short local media when device capacity allows. A remote provider such as Gemini may be evaluated for bounded live translation, but it requires a user key, a budget/latency cap, and a disclosure that audio or captions leave the device.
- The local translation seam accepts bounded, timestamped cues and returns provenance-bearing cues without changing the player or retuning the stream. A Whisper-compatible runtime is injected later; no model is bundled or downloaded by the Shield milestone.
- Gemini, OpenAI, and OpenSubtitles AI are optional adapters, not hard-coded dependencies. The Gemini caption adapter is runtime-keyed, default-off, separately consented for remote processing, bounded to caption text, and never called by playback. Do not add a paid service or API key to the Shield milestone without approval.
- `LocalCaptionBenchmark` evaluates a local caption engine with bounded latency, non-blank output, and optional fixture-match rates. Its result stores only aggregate measurements, so a real Whisper-compatible model must pass this gate before a remote caption service is considered.
- `LocalCaptionRuntimeCapability` turns an aggregate benchmark into an explicit runtime gate: supported source languages and recorded-cue translation may be declared independently, while live captions remain unavailable until the measured latency and quality gate passes. `CapabilityGatedLocalCaptionTranslator` rejects unsupported or unverified live requests before invoking the model.
- Android maps captions to Media3 tracks. Future Apple clients use native AVFoundation/AVPlayerItem caption selection; voice commands use Apple App Intents/Siri integration rather than treating Siri as a general subtitle API.

Fantasy play events use a provider-neutral normalized event contract with stable event and player IDs plus explicit scoring rules. Matchup totals alone never create recap plays; an approved provider event adapter must supply the event feed before connected scoring is shown.

## External integration boundaries

The roadmap uses provider adapters behind versioned interfaces. TMDB and TVmaze are metadata sources; Trakt and SIMKL are optional watch-state authorities; Yahoo Fantasy and SportsDataIO are sports-data adapters; Supabase is a future sync/storage transport; Gemini/OpenAI are optional AI adapters. None may become a prerequisite for local playback, and all credentials remain outside source control and sync payloads. The TMDB and TVmaze slices are provider-neutral parser/client/cache seams only; no API token, paid subscription, or metadata request is enabled by default. `ExternalWatchItem`, `ExternalWatchReset`, and `ExternalWatchSyncMapper` now define the credential-free Trakt/SIMKL boundary: providers map only to an existing stable content ID, progress is bounded before entering `sundayroom.v1`, and reset suppression is scoped to the matching profile and provider. `TraktWatchHistoryParser` and `SimklWatchHistoryParser` accept bounded response snapshots, preserve only recognized IDs, and skip unresolved rows instead of guessing by title. `WatchAuthoritySelection` and `ExternalWatchAuthorityPolicy` keep local state authoritative by default and require an explicit per-profile Trakt/SIMKL choice before a newer remote record can apply; matching resets still win. OpenSubtitles search results may use a bounded local repository cache, but only sanitized file metadata is persisted; API keys, links, and caption bytes remain session-only. Network adapters remain deferred until cloud authority and user consent are defined.

## Current implementation conflicts and contained migrations

1. `PlaylistChannel` currently combines source metadata and a playback URL because the Shield parser/player needs a convenient runtime object. New cloud-facing models use `ProviderChannelRecord` plus `ChannelCustomization`; migrate the Android cache at the SQLite checkpoint rather than destabilizing current playback.
2. Some local state still lives in preference-backed stores. Keep the interfaces stable, then add a SQLite implementation with a one-way migration and rollback export.
3. Xtream parsing currently builds authorized URLs in memory for Media3. Keep that path for the Shield, but do not place those URLs in sync DTOs or cloud backups.
4. `PlatformCapabilityMatrix` marks Android TV/Google TV, Android mobile, Apple TV, Apple mobile, and web as separate client targets. Apple mobile is explicitly represented even though its capability set is currently empty. Do not turn it into a shared UI layer; share contracts and rules only.
5. Smart failover, multi-provider consolidation, cloud auth, web editing, and native client expansion remain later checkpoints. They must not be smuggled into the one-player Shield acceptance flow.

## Independent client boundaries

| Client | Native playback and UI | Shared with SundayRoom |
|---|---|---|
| Android TV / Google TV | Kotlin/Media3, D-pad focus, TV layouts, and the Shield one-player contract | Portable models, local repositories, sync contracts, and credential policy |
| Android mobile | Kotlin/Media3, touch/back navigation, phone/tablet layouts, and optional PiP | Portable models, local repositories, sync contracts, and credential policy |
| Apple TV | Swift/tvOS, AVFoundation, focus engine, and Siri/App Intents integration | Portable models, local repositories, sync contracts, and credential policy |

The first Apple TV client slice lives in `apple-tv/`. It uses one session-scoped AVPlayer for user-supplied HTTPS streams, fixture Game Day and guide data, and an in-memory channel list. Guide focus does not retune. Bounded HTTPS M3U import appends channels and XMLTV import matches programme IDs to `tvg-id` without changing playback. Provider, profile, and sync contracts are still pending.
| Apple mobile | Swift/iOS/iPadOS, AVFoundation, touch/accessibility, and optional Handoff/AirPlay | Portable models, local repositories, sync contracts, and credential policy |

The Apple mobile boundary is documented in `docs/Apple-Mobile.md`. It is intentionally an independent native target: Windows can validate shared contracts, but native compilation, signing, and device acceptance wait for macOS/Xcode access.

Each target owns its player lifecycle, focus model, caption/audio controls, and package/bundle identity. Cloud connectivity remains optional for playback on every target.

## Integration checkpoints

| Checkpoint | Gate | Result |
|---|---|---|
| A - current Shield alpha | Game Day, one player, guide no-retune, M3U/Xtream/XMLTV, local state, and stable contract tests pass | Continue native Kotlin/Media3 |
| B - local data foundation | SQLite schema, migration/export, provider snapshot/customization separation, offline restart, and tombstone tests pass | Begin cloud evaluation |
| C - Cloud foundation | Auth, household profiles, device pairing/revocation, encrypted backup, pull/push sync, offline reconciliation, and self-host transport tests pass | Begin Playlist Studio |
| D - Playlist Studio | Refresh re-applies rules, bulk edits are versioned/undoable, private exports are revocable, and source failover is observable | Add web administration |
| E - client expansion | Contract conformance and native playback tests pass on Android TV/Google TV, Android mobile, Apple TV, Apple mobile, and web companion | Add or broaden platform-specific clients |

## Couchside review

The installed `com.buddyhug.couchside` Shield build and its public project were reviewed for product lessons. Useful patterns to carry forward are source-first navigation, category shelves, an explicit source selector, clear pairing/connection status, and local-first operation. SundayRoom will borrow those interaction principles only; it will not copy code, branding, assets, or license-dependent implementation. Couchside remains a separate product and is not a SundayRoom runtime dependency.

### Local sync durability

The companion stages each batch under its existing lock, writes and flushes a temporary file, then atomically replaces the saved state before advancing the in-memory cursor. Failed writes yield HTTP 503. Retrying the same accepted batch does not append events. Android restores the previous queue and cursor on write failure, except that revocation continues to block writes for the session. History reset markers affect only their matching watch entities. Favorites survive an all-history reset, and an older progress marker cannot override a newer global reset.

Personal-channel schedule contract: share the same ordered positive-duration
item list, millisecond epoch, and shuffle flag. Cycle index is floor division
of the time offset by total duration; the position uses floor modulus. Shuffle
uses the Fisher–Yates permutation from Java's specified Random algorithm seeded
with the cycle index (including negative cycles); Apple/web implementations must
match a shared fixture before playback parity. Guide preview includes the full
interval of the current item, is limited to 500 entries, and does not resolve
a playback URL or write a history record.

Yahoo manual import uses the credential-free, bounded
`YahooMatchupSnapshot` adapter implementing `FantasyDataSource`.
An explicit imported status prevents snapshot totals from appearing live.
Only supplied projections/odds are displayed; no play records or channel
mappings are synthesized. Atomic private non-backup persistence is separate
from playlist/session state, and a successful import updates fantasy views
without moving the player. Automatic refresh and event attribution remain
separate external approval gates.

`FantasyScoreChange` compares displayed-precision matchup totals without
deriving a player or play attribution. The transient presentation layer
uses an independent persisted `FantasyScoreAlertMode`, defaults to
fantasy viewing modes only, and never instructs Media3. A debug-only,
explicitly labeled synthetic notice exercises presentation without
writing fantasy data or triggering provider activity.

Mini Island is a presentation-only third size in the existing persisted
`FantasyIslandSettings` model. Short team/source labels retain distinct
data provenance and full accessible names. The new key does not change
existing saved Compact or Expanded keys, player slots, or data sources.

Commissioner boards remain offline, manually imported snapshots. The TV
chooser selects an existing page; calculations stay in the commissioner
builder. Multiple app installations require an explicit transfer target.

The provider-agnostic `FantasyRefreshCoordinator` is a scheduling foundation,
not a connected Yahoo adapter. It limits requests to one at a time, rejects
callbacks from replaced/stopped sessions, backs off bounded transient errors,
and stops on authorization failure. A future transport must integrate it with
foreground lifecycle, secure authentication, immutable responses and the
existing source gate before enabling automatic updates.

`YahooAuthorizationAttempt` defines the isolated public-client PKCE request
and single-use callback validation for the registered preview redirect.
Verifier and state remain in memory. The class does not register a deep link,
launch a browser, exchange tokens, or persist authorization; those steps and
provider validation remain open and must not log callback URLs or secrets.

Yahoo's isolated public-client token exchange uses a fixed HTTPS endpoint,
bounded response bodies and disabled redirect following. It reports sanitized
outcomes and redacts token objects from string representations. The preview sign-in test wires it to an in-memory callback; it is not connected
to token storage or automatic refresh. The caller must keep a replacement refresh token only in memory, as required by
AGENTS.md; no automatic retry after an ambiguous exchange is performed.

The Android TV preview provides an experimental external-browser Yahoo sign-in
flow using an in-memory attempt and tokens. Its preview-only deep link matches
the registered custom scheme; state validation precedes token exchange, and
callbacks are not logged or retained in the activity intent. Sign-out, activity
destruction and process death clear the session; no provider token is saved.
It does not fetch Yahoo fantasy data. Real provider compatibility, browser
availability, deep-link handling, and platform security remain to be tested.

Yahoo preview Client ID entry is mediated by a focusable TV button and a
dialog, with the entered public ID held in memory only. This does not alter
provider authentication or player lifecycle.
