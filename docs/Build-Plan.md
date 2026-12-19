# Sunday Room build plan

## Product and first release

Sunday Room opens on a fantasy matchup. Game Day, Live Guide, Movies, and Series share one remote-friendly navigation bar. Start on NVIDIA Shield, then bring the same profile and watch state to Apple TV. Use the existing Windows PC as the optional home server for the companion and, later, recordings. Phase numbers indicate order of delivery. Each backlog item below stays in scope for planning; platform, licensing, and hardware checks precede any release commitment.

## Approved Cloud and Playlist Studio expansion

The Cloud and Playlist Studio requirements are an additive part of this roadmap, not a replacement for the Shield milestone. Phase 1 immediately establishes platform-independent stable IDs, provider/customization separation, local-first repository seams, versioned sync contracts, secure credential boundaries, and deterministic conflict/reset semantics. The current Android TV player remains local and does not depend on cloud availability.

- **Sunday Room Cloud.** Plan universal accounts, household profiles, device pairing/revocation, encrypted metadata backups, real-time synchronization, selective history resets, and an optional self-hosted deployment behind the same API contract. Cloud stores metadata and playlist state first; it does not relay television streams.
- **Watch-state authorities.** The portable Trakt/SIMKL seam maps provider records to existing stable content IDs and the local sync model without storing credentials or provider URLs. The Shield stores only the user's local authority choice; selecting Trakt or SIMKL does not connect or upload data. Do not enable network adapters until cloud authority, OAuth consent, and reset behavior are defined.
- **Playlist Studio.** After stable Shield playback, build the responsive web editor for M3U/Xtream sources, consolidation, filtering, deduplication, custom overlays, EPG mapping, refresh-safe rules, source failover, private exports, and undo/version history.
- **Cross-platform rule.** Share pure models, rules, repositories, and API contracts. Keep playback, focus, and surface design native on Shield/Android TV, mobile, Apple TV, and web.

### Independent native application targets

Each client is a separately buildable application with its own lifecycle, navigation, playback surface, store/package identity, and platform acceptance tests. The targets share only the platform-independent contracts, local-first repositories, synchronization rules, and credential boundaries; no client is a web wrapper for another client.

| Client | Native boundary | Earliest delivery | Acceptance gate |
|---|---|---|---|
| Android TV / Google TV | Kotlin, Media3, D-pad focus, TV-safe layouts, and the Shield playback contract | Phase 1 after the Shield alpha | Game Day, guide no-retune, single player/provider connection, remote Back/Select, and TV device matrix pass |
| Android mobile | Kotlin, Media3, touch/back navigation, phone layouts, and optional PiP/background controls | Phase 4/5 after shared contracts stabilize | Local playback, caption/audio continuity, profile isolation, sync/offline recovery, and phone capability checks pass |
| Apple TV | Swift/tvOS, AVFoundation, Siri/App Intents boundary, and focus-engine navigation | Phase 2 after Shield playback gates | Independent tvOS playback, Restart Series at 0:00, captions/audio, profile sync, and Apple TV capability checks pass |

The `apple-tv/` directory now contains a native Game Day fixture, sample guide, bounded HTTPS M3U/XMLTV import, session channel list, and single-player HTTPS playback slice. It does not complete the Apple TV phase or change the Shield release gate. Physical device validation requires full Xcode and the tvOS platform on a Mac.
| Apple mobile | Swift, iOS/iPadOS, AVFoundation, touch/accessibility, and optional Handoff/AirPlay | Phase 4/5 after Apple TV and cloud contracts | Local playback, caption/audio continuity, profile isolation, sync/offline recovery, and iPhone/iPad capability checks pass |
- **Design references.** See `docs/Architecture.md` for boundaries and migration conflicts, and `docs/Backlog.md` for the ordered backlog and acceptance gates.

## Provider connection safety

Xtream live-channel switches preflight `active_cons` against `max_connections`. Same-stream selections do not retune; a full provider skips a switch when no current app-owned stream can be safely interrupted; and a full provider asks before interrupting the app-owned stream while reusing the single Media3 player. Unknown M3U limits remain permissive.

## Developer tools and external integrations

The Shield build remains the immediate development track. Google Android CLI, the bundled ADB Platform Tools, and FFmpeg/FFprobe improve local validation without changing the app runtime. Docker Desktop with WSL 2 now provides an isolated, metadata-only companion/cloud-fixture environment; it is optional and never a playback dependency. GitHub Actions follows once the redacted regression flow is deterministic; GitHub, Context7, Playwright, Figma, Supabase, Sentry, and Apple/Xcode MCP connections are optional tool integrations that require the relevant repository, organization, platform, or account authorization.

Build the internal toolkit in this order: Playlist Doctor and Stream Doctor, Remote Control Simulator and Playback Inspector, Network Simulator, Cloud Sync Tester, Automated Regression Tester, then the bounded playback timeline recorder. The Android timeline recorder is now implemented around the existing Media3 player; the attached playback-quality proposal remains the measurement guide before changing buffering defaults. Keep each tool fixture-driven and credential-safe.

External integrations stay adapter-based and sequenced after the relevant gates: TMDB/TVmaze metadata after the local catalog foundation; OpenSubtitles after caption track selection; optional local Whisper-compatible processing before Gemini or OpenAI; Yahoo Fantasy after access approval; SportsDataIO only after license approval; Trakt/SIMKL and Supabase after offline SQLite/conflict semantics; and Apple App Intents/Siri plus AVFoundation after Shield playback is stable. Gemini may be evaluated for Dutch-to-English live caption translation because its API has a free tier and usage-based pricing, but it is not assumed to be the cheapest option for every workload and never becomes a default or playback dependency.

The acceptance rule for captions is: embedded captions first, external captions second, AI translation only with explicit opt-in, bounded latency/cost, visible provenance, no raw stream relay, and no disruption to the single Media3 player. The Apple client will use native AVFoundation caption tracks and App Intents/Siri controls; Siri itself is not a general subtitle API.

**Current demo.** The HTML contains sample Yahoo/Sleeper matchups, Watch Next, both sides’ scoring impact, a backup-feed switch, score and reaction delays, and an island with nine positions and three alert modes. The home-network edition adds phone pairing and chat. The new Movies, Series, and Live Guide sections are navigable mockups. Broadcasts, programs, and fantasy events are fixtures. A library card opens details, a series opens its episode selector, and the guide opens a simulated channel. “Archer 24/7” illustrates where a custom channel belongs before the builder ships.

## Screen design

| Screen | Design direction | First useful interaction |
|---|---|---|
| Movies | Chillio-inspired editorial layout with one backdrop, legible title and synopsis, and poster shelves. Follow with Continue Watching, My Lists and Recently Added. Keep one title for multiple providers. | Select a poster for metadata, available versions and a resume/start choice. Back restores the focused poster and scroll position. |
| Series | A separate show library with season selection and episode details. Surface the next unwatched episode, remaining runtime, and Restart Series. | Open Archer, select a season and episode. Explicitly resetting a series clears all episode offsets and watched marks for that profile across devices. |
| Live Guide | AnyTV-inspired channel-by-time grid with a persistent channel column, now marker, category rail and focused-program panel. Guide opens over playback on TV. | Navigate across time or between channels without tuning. Select a current program to tune, a past program for available catch-up, or a future program for a reminder. Back returns to the same guide cell. |
| Game Day | Fantasy team and opponent lead the page. Put both rosters and their game states beside video. Use text and team colors so a score change is identifiable at couch distance. | From RedZone, jump to a relevant game, see which side gained on the play, and return with one action. |
| Movie island and phone | Movable island inside Sunday Room playback. Keep bottom captions readable; keep reactions and typing on the phone when desired. | Remember alert mode and position, permit immediate hiding, and delay spoilers separately for each viewer. |

Use original Sunday Room artwork, components and typography. Validate focus contrast, text scaling, screen-reader labels, remote Back behavior, subtitle clearance and phone layouts. Performance matters more than animating every poster. Load a window of the guide, cache artwork and index the catalog locally.

## Game Day 2.0 Shield alpha acceptance

The first Game Day 2.0 slice stays native Kotlin with the existing Media3 player and the regular Sunday Room theme by default. The screen uses a 16:9-oriented broadcast dashboard: RedZone on the left, both fantasy rosters and the score margin on the right, followed by fantasy-aware Watch Next and local media progress.

- **Theme switching.** Choose a team during playback. Verify the screen keeps its focus position and the current channel stays tuned. Reopen the app to verify persistence. Repeat with Classic and the league theme.
- **Broadcast continuity.** Select a RedZone channel from the playlist, press Select on the broadcast card, and confirm the same player and provider session remain active in Expanded. Back returns to the card and restores focus without a second tune request.
- **Route stack.** Expanded → Guide → Back returns to Expanded; Expanded → Back returns to Game Day. Guide browsing changes the current channel only after Select, and returning from Guide does not clear the current feed.
- **Fantasy context.** Both teams appear in the sidebar. Sample scores are visibly labeled. Ties read “Tied at …” rather than implying a lead. Watch Next considers all active players and opponent threats, deduplicates games, and never pretends a feed is authorized when the playlist has no matching channel.
- **Remote layout.** Expanded has Matchup, Guide, and Party sections. Matchup is the default focus target; Guide explains no-retune browsing; Party keeps optional companion controls out of the critical playback path.
- **Surface continuity hardening.** One persistent `PlayerView` remains attached to a content-level host. Game Day, Expanded, Guide, and library playback now move only that host's bounds; they do not re-parent the view, call `prepare()`, replace the media item, or create another player.

The fixture five-cycle Shield journey is now green for Expanded → Guide → Back → Expanded → Back → Game Day, including no-retune browsing, focus restoration, and a present Media3 surface. On December 14, 2026, the installed debug APK passed five isolated physical Shield runs after the local-recovery change: 35/35 checks passed, including guide no-retune browsing, explicit guide selection, expanded/card focus restoration, and the persistent Media3 surface. The command must be given an outer timeout of at least five minutes because the hardware journey intentionally waits for each UI transition. The local sync foundation now also has a tested authenticated HTTP envelope boundary, while cloud authentication and server persistence remain gated. The redacted ADB timeline capture and paired `Balanced` versus `Steady` Shield comparison both pass; `Balanced` remains the default while broader authorized-stream samples are deferred.

## Delivery order and release checks

The current native Shield build has the first live milestone plus the initial guide, safety, reliability, provider-backed movie and series playback, provider catalog search/category filtering with credential-scoped metadata caching, manual guide-matching, local watch-state, SQLite-backed favorites, playlist and guide caches, migrated non-secret settings/provider metadata, validated local watch-state backup restore, safe allowlisted local metadata backup restore that excludes URLs and leaves the player untouched, a durable SQLite-backed offline sync queue, bounded retry and pull-before-push acknowledgement contracts, a tested authenticated HTTP sync envelope boundary, an optional PC-companion fixture service for paired-device sync, a bounded encrypted-backup artifact/store fixture boundary, an authenticated HTTP encrypted-backup endpoint with household-scoped LAN fixture support, and a selective household-directory backup coordinator with restore previews. Watch Next, a typed sample fantasy data-source seam, player-linked sample recap with spoiler modes and roster filters, a background-loaded read-only Sleeper matchup adapter with relaunch restore, configurable Media3 buffer profiles, language-default slices, deterministic watch-room and personal-channel scheduling, a testable recording planner, the first portable Cloud/Playlist Studio contracts, and the first SQLite-backed local repositories remain in the build. Local recovery now has a tested canonical-source policy: after a valid SQLite read or write, playlist, guide, provider-library, and legacy playlist mirrors are retired; failed writes keep the external/legacy fallback. Physical ARC-04 evidence now covers an on-device invalid-database launch, recovery journey, exact database restore, and clean post-restore journey without pulling or logging database contents. The remaining Phase 1 gaps are richer metadata/artwork, broader source coverage, and approved live fantasy event feeds. Provider library cache entries include a visible age, can be cleared independently of the encrypted Xtream login, and ignore stale responses after an account or refresh changes. Xtream session responses, large M3U imports, and XMLTV imports now yield safely to newer selections without blocking the remote UI. The PC companion also serves a local-only Playlist Studio alpha with refresh-safe overlays and bounded undo/version restore. Yahoo OAuth, a real cloud token issuer, hosted server sync, network room transport, persistent DVR storage, and non-Android clients remain later integrations.

| Phase | Deliver first | Release check |
|---|---|---|
| 1 · One real Sunday on Shield | One authorized M3U or Xtream source, XMLTV, favorites, manual channel matching, primary and alternative feeds, sports and movie playback, captions and audio selection, basic poster/detail screens, local watch state, adult-category exclusions that survive refresh. Apply for Yahoo access early. Use the existing fixtures until a league can be connected. | On a physical Shield, play a full live sports session including pans, tune from the guide and return, switch a failed feed, restart the app and retain favorites and resume position. An excluded channel must also disappear from search. |
| 2 · Fantasy and Apple TV | Read-only Yahoo after access approval plus the current Sleeper matchup baseline, real league scoring and roster attribution, approved event-to-channel mapping, Watch Next, “What do I need?”, score island, the independent Apple TV/tvOS app, profile sync and Restart Series. | Replay the same drive in PPR and standard leagues and reconcile both totals to the provider. Label stale data and stat corrections. Reset Archer on Apple TV, launch on Shield and start at episode one at 0:00. |
| 3 · Friends and personal channels | Expand LAN chat to invited remote rooms, independent reaction delays and play-linked replies. Add 24/7 builder, guide integration and history isolation. Start league TV with scorecards and tune-in links. | Two friends on different connections see reactions after their own play. A late joiner tunes into the correct point in a shared 24/7 schedule. Casual channel viewing leaves personal progress intact when enabled. |
| 4 · Recording and richer sports | DVR, source priority and automatic failover, multiview, team recording, sports center, multi-league stakes, playoff scenarios, spoiler-free Replay My Matchup and conditional cut-ins. | Test long games, missing footage, delayed streams, provider connection limits and conflicting recordings. Explain uncertainty when a tiebreaker or projected outcome remains open. |
| 5 · Library depth and wider devices | Additional inputs and trackers, downloads, discovery, advanced playback, web administration, accessibility, the independent Android mobile and Apple mobile apps, and wider Android TV/Google TV coverage. | Publish a per-device capability table. Test low-memory catalogs, interrupted downloads, paired-device recovery, profile isolation, and each native client’s local-first playback. Prioritize items by observed use. |

## Feature inventory for delivery

Numbers refer to the earliest target phase; later detail can ship independently. C = Chillio, D = IPTV Deck, A = AnyTV, SR = original Sunday Room concept. The references identify inspiration, not a guarantee of identical behavior across platforms.

| Area | Initial slice | Retained for later |
|---|---|---|
| IPTV inputs and refresh · C/D/A | 1: remote M3U/M3U8, Xtream, XMLTV, manual refresh, safe credential storage. | 2–5: local file import, multiple merged playlists or quick switch, per-profile/account content types, scheduled/Wi-Fi-only refresh, alternate hosts, per-source User-Agent/time zone, Stalker/Ministra MAC portals and archives. |
| Personal media and curated feeds · C/D/A | 1: source-independent catalog IDs. | 3–5: Plex, Jellyfin, Emby, Plex antenna tuner and guide, SMB, DLNA/UPnP, WebDAV(S), FTP/SFTP, Real-Debrid, Put.io, TorBox, ChillLink-style curated feeds, editor and manifest merging, separate discovery and stream sources. |
| Live guide · C/D/A | 1: grid, channel logos, groups, favorites, now/next, time indicator, focused detail, channel switching and in-player return. | 2–4: multi-day range, current-program progress, grid/list/preview layouts, artwork and hero previews, channel-number tuning, manual and automatic XMLTV matching, offsets, multiple guide feeds and guide fallback, event-channel name parsing, start-over/catch-up by day, reminders with snooze and cross-device delivery. |
| Channel and catalog cleanup · C/D/A | 1: English/Spanish preferences, subtitle-aware foreign titles, separate unknown-language review, adult-category exclusion, favorites. | 2–5: rename, reorder, bulk hide/pin/lock, hide newly added groups, device-specific downloads, fixed numbering, groups/folders and pinned shelves, title-cleanup rules, duplicate and quality-variant grouping, sort/filter by quality, date, name, genre, rating or provider order, alphabet jump, source-aware search. |
| Player and reliability · C/D/A | 1: tune and resume, primary/backup feed, audio/caption choice, track startup time, freezes and failed tunes. | 2–5: platform-native playback plus fallback engines, external Infuse/VLC, buffer tuning, HLS/TS switching, host priority, automatic same-game failover, quality selection, stream/codec info, aspect/zoom/deinterlace, audio offset and boost, speed, gestures/skip, scrubbing thumbnails, repeat, autoplay, sleep timer, low-latency options, background audio, lock-screen controls, mini player, device PiP, AirPlay and Chromecast with remote track choice. |
| Audio, subtitles and accessibility · C/D/A | 1: embedded tracks, language defaults and caption readability. | 2–5: SRT/VTT, OpenSubtitles search/cache, remembered choices per version and device, offset, size, color, position and background; generated/live translated captions with opt-in processor/key; device-supported surround/HDR capability reporting, large text, remote, voice and touch controls. |
| Sports guide and multiview · D/A/C | 1–2: map fixtures to confirmed channels, designate backups, fantasy-linked guide. | 3–4: follow clubs, national teams, players, competitions and conferences; fixtures, results, standings, head-to-head, lineups, stats, timelines, live previews, score banners, spoiler hiding, team start alerts, reminders/snooze, event quality and match center. Saved multiview layouts, tiled or stacked windows, audio selection, send layout from phone and wake compatible devices. Benchmark 2/4/9 tile options per device and subscription. |
| Movies and series · C/D/A | 1: separate shelves, backdrop, title/season/episode details, resume and play from beginning. | 2–5: TMDB matching, posters/stills, trailers, cast/crew bios and filmographies across sources, external ratings and poster overlays, metadata and artwork editing, match corrections, versions with remembered choice, missing episodes and air dates, watchlist, follow-show calendar, skip intro/recap from chapters or learned skips, custom watched threshold and anti-clutter viewing duration. |
| Discovery and personalization · C/D/A | 1: search and favorites. | 3–5: search across titles, episodes and people; ranked partial results and source selection; description-based AI search, title Q&A, recommendations from available content, dynamic mood/genre shelves, trending and themed collections, local preference filters; customizable home rows, tabs, icons, logos, time format, launch screen or last channel, seasonal themes, ambient glow, Apple TV Top Shelf. |
| 24/7 and private viewing · A/C/D/SR | 3: Save as channel from a list, episode order or shuffle without repeats, stable wall-clock schedule, guide row with now/next, late join, keep out of Continue Watching. | 3–5: mixed library lists, versions, pinned and shareable collections, weekend or seasonal schedules; private sessions excluding watch/search history; personal Archer channel and Doo Doo & Chuckles TV. |
| Household and history · C/D/A | 1: local history, adult exclusions. 2: separate profiles and cross-device Restart Series. | 2–5: PIN-locked app/profiles/categories, kids profiles excluding adult entries in search/playback, guest/Simple TV showing approved groups only, per-profile sources/settings, iPhone approval or biometrics, family invites with separate libraries. Synced progress, favorites, history, renames, order, versions, tracks; private mode, selective sync, conflict-safe resets and offline reconciliation. |
| Integrations and storage · C/D/A | 2: shared profile and watch-state service. | 3–5: Trakt watch history, progress, lists and ratings; SIMKL, MDBList, TMDB, WeTrakr; scrobble thresholds, per-profile linking, authority choice for ratings and lists, iCloud/Handoff where applicable; backup/export/restore, recovery PIN, sync status and history. |
| Offline, timeshift and recording · C/D/A | 4: pause/rewind/go live; DVR now, by guide or by time, repeated programs, team recording and end-time extension. | 4–5: catch-up archive export where supported; DVR playback while recording, shared Docker/NAS recorder and conflict handling, offline title/episode/version downloads, bulk season and Season Pass, queued priorities and resume, Wi-Fi/battery controls, storage usage/protection and Files export, phone download Live Activities. |
| Second screen, platforms and administration · C/D/A | 1: Shield/Android TV. 2: independent Apple TV. 3: phone companion. | 3–5: independent Android mobile and Apple mobile apps, phone remote, swipe/number entry, remote key mapping, wake/send-to-TV, QR/code pairing, email/passkeys, credential encryption, manage/revoke devices, optional local erase, web settings and channel editor, file backup/import, browser connector if required. Evaluate SharePlay, Siri/Shortcuts, Spotlight, home widgets, iPhone Dynamic Island, optional Android launcher integration. Evaluate iPad, Android mobile, Fire/Google TV, desktop, Vision Pro and LG/Samsung by demand, hardware and store access. |
| Product access · C/D/A | 1: personal-use prototype. | 5: evaluate ad-free app, cross-store entitlement, family access, trial/free tiers and device slots only if distributed. No subscriptions required for prototype testing. Localize the UI independently of content-language filters. |

## Sunday Room features to carry forward

| Feature | First usable form | Dependency |
|---|---|---|
| Watch Next, matchup sidebar, play impact and feed recovery | Both rosters, on-screen label when verified, fantasy-relevant suggestion, previous-channel return, manual backup and net points per play. | Channel mapping, scoring rules and timestamped events. Reserve “on screen” on whip-around for a confirmed segment; an active NFL game alone is insufficient. |
| What do I need? | Explain exact receptions/yards/TD combinations that take the lead, with ties and remaining opponents explicit. | League-specific rounding, bonuses and remaining-player state. |
| Recap relevant plays | Large remote-friendly card of roster-linked plays, spoiler modes, roster filters, refresh status, and labeled fantasy impact. | Approved Yahoo/Sleeper or other authorized league event feed, player/entity mapping, scoring rules, and timestamps. |
| My stake in this game | One player’s positive or negative effect across leagues, with a pinned priority league. | Independent account grants and roster/entity mapping. |
| Who should I root for? | Third-party matchups affecting playoff qualification, including assumptions and unsettled tiebreakers. | Complete standings, schedule and league playoff rules. |
| Movie island | Four-corner live broadcast overlay and three sizes implemented locally (Mini / Compact / Expanded); nine positions, source-backed silent alerts, spoiler delay, and movie integration remain future gates. | In-app playback overlay and per-device preferences. |
| Watch party and Same play, same moment | Invited rooms, phone chat, play-linked reactions and manual snap calibration; preserve scores and chat while switching feeds. | Room membership, delayed delivery, timestamps and re-sync after pauses. Each viewer supplies their own playback source. |
| Hold this game | Protect the Giants broadcast and offer another game's buffered cut-in at a break. | Additional permitted stream or seekable archive, plus reliable timing. |
| Replay My Matchup | Spoiler-free queue of meaningful plays, net scoring and reactions after the play; show a scorecard when footage is unavailable. | Authorized DVR/catch-up, seekable timestamps and feed-delay calibration. |
| League TV | Preview and trending matchups, live scorecards, games to watch and a Monday recap. | Start with data and deep links; add eligible video when rights and timing allow. |
| League services | Sleeper public read-only matchup totals are the first live baseline; add Yahoo only when approved, then investigate ESPN or another league by demand. | Provider approval/terms and secure sign-in; keep credentials outside HTML. Sleeper play-by-play is not assumed from matchup totals. |

## Design and product references

- Chillio browsing, inputs and player: https://chillio.app/ and https://chillio.app/how-it-works
- Chillio curation and sections: https://chillio.app/help/articles/create-manage-custom-folders and https://chillio.app/help/articles/setup-chilllink-account
- AnyTV guide, library, sync, widgets and capabilities: https://anytvapp.com/features/ and https://anytvapp.com/whats-new/
- AnyTV platform release notes: https://apps.apple.com/us/app/id6450650101
- IPTV Deck manual, platforms and sports: https://iptv-deck.com/docs/ and https://iptv-deck.com/docs/watching/sports/
- IPTV Deck integrations, DVR and updates: https://iptv-deck.com/docs/services/integrations/ and https://iptv-deck.com/docs/releases/
- Fantasy access: https://sports.yahoo.com/developer/access/ and https://docs.sleeper.com/

### Local verification before further rollout

Exercise the installed TV package and its actual activity with the Shield tools. Verify a shared scoring play, a later final correction, filtered guide export, offline queue retries and favorites surviving a history clear. Keep external play events, OpenSubtitles, local translation quality, Yahoo OAuth and commercial data approval separate from fixture results. The offline caption experiment is documented in Developer-Toolkit.md.

### Personal channel schedule foundation

The portable scheduler now resolves a 24/7 channel to the current episode
and offset from a shared UTC epoch, including late joiners and deterministic
cycle-by-cycle shuffle. A bounded guide preview returns full programme windows
(including the currently running episode) without opening streams or updating
watch history. The first native channel editor, authorized item playback,
guide insertion, history-isolation setting, and cross-platform fixture parity
remain work for phase 3.

Phase 1 bridge: manually import a private Yahoo matchup snapshot to test
actual league totals and rosters on Shield without requiring native OAuth.
Preserve playback on import; validate no fabricated play-by-play or channel
mapping, and reject older snapshots for the same matchup. Native automatic
refresh and play events remain Phase 2 acceptance gates.

The Shield user confirmed real Yahoo snapshot display and restart
persistence. Next fantasy presentation slice: transient observed-total
changes, persisted alert preferences, and Cinema opt-in. Test independent
of the authorized play-event feed; actual play streaming still requires
the existing external acceptance gates.

Commissioner usability: navigate snapshot pages directly on Shield and
export configurable guillotine results with Week 3 and Week 4 alternatives.
The commissioner must regenerate and import a board to update its data.

Yahoo automatic refresh starts with a provider-neutral, single-flight refresh
coordinator with cancellation generations and bounded retry backoff. The
component is intentionally not wired to the UI or a live provider; native
registration and real authorized test data remain required.

Yahoo sign-in uses a public-client PKCE attempt model with a preview-specific
redirect. The experimental Android callback is implemented in preview;
complete real Yahoo verification before connecting refresh or accepting API-05.

The Yahoo public-client token exchange is a standalone transport/parser slice;
its response handling and failure cases are fixture tested. A session-only
preview sign-in is implemented; live integration requires validation. Project
rules prohibit token persistence. A local test is not Yahoo acceptance.

Preview-only Yahoo sign-in opens an external browser and validates a single-use
callback before a public-client exchange. It does not persist tokens or connect
the fantasy feed. Real-account acceptance and authorized API mapping remain
open before implementing automatic Yahoo refresh.

Yahoo preview hardware testing must include entering the Client ID using the
Shield remote, completing a browser handoff and observing callback status.
