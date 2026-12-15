# Codex handoff — first playable Shield build

## Paste into Codex

Read README.md and docs/Build-Plan.md, inspect prototype/SundayRoom.html, then implement the first native Android TV milestone for NVIDIA Shield in this repository. Use Kotlin and Media3. Start on Game Day, play a user-selected RedZone feed inside the matchup card, expand into the viewing screen, and return to the same place with the remote. Add one M3U source path and a basic XMLTV guide. Build a debug APK if the environment supports it. Return the build/install commands, test results, and physical Shield checks still pending.

## Baseline
The prototype and optional Python LAN server run today. Fantasy events, provider backup switching in the demo, guide schedules and artwork are simulated. Browser-supported direct channel URLs and local video files have real playback paths. Private providers, API tokens and live league accounts must be supplied at runtime. The standalone HTML is the product reference.

## Acceptance for this milestone
1. Cold launch into Game Day. Label sample league data clearly. Opening the guide and browsing cells must not retune the playing stream until Select.
2. Support a supplied playlist plus a repeatable sample or fixture. Match XMLTV channels by identifier, handle missing guide data, and allow a user to assign or change the RedZone feed. Show useful loading, retry and unavailable states.
3. Play the assigned stream in the matchup card. Expand without opening a second provider connection; preserve audio, channel and focus on return. In the expanded design, left is video, right is the matchup, Guide or Chat. Own team is lime, opponent lavender.
4. Use the remote end-to-end. Back returns to the selected guide cell or originating card. Persist a favorite across restart. Keep credentials out of source control, screenshots and logs.
5. Verify parser/mapping behavior and navigation. Build and test what the environment supports. Record the Gradle command, APK path and how to install on Shield. Separate automated, emulator and real-device observations; on hardware test a moving camera pan, feed change, recovery and Back.
6. Keep the sample matchup usable while Yahoo access is pending. Subsequent milestones include native fantasy integration, Apple TV and shared restart-series state, the nine-position movie island, watch parties, personal 24/7 channels, DVR and spoiler-free matchup replay. See the full roadmap for sequencing.

## Current native build additions

- The default launch theme remains the regular Sunday Room theme; Doo Doo & Chuckles is opt-in and persisted in Settings.
- Guide rows now derive NOW/NEXT labels from XMLTV start/stop offsets and continue showing the current player until a guide cell is selected.
- Movies and Series navigation exposes remote-selectable shelves and detail dialogs. Xtream login can load provider movies and series, build authorized direct playback URLs, open series episode pickers, and play through the same persistent Media3 player used by live playback.
- Provider-backed Movies and Series shelves now include remote-friendly title search and category filtering, with a bounded rendered result set for large catalogs.
- Large filtered shelves page through 100-title chunks with a remote-selectable **Show next** action instead of ending at the first rendered page.
- A credential-scoped provider metadata cache restores loaded Movies and Series shelves after relaunch without writing provider passwords or playback URLs; current-session credentials rebuild authorized movie URLs when the cache is opened.
- Adult-category exclusion defaults on, survives relaunch, and applies to channel search and guide rows.
- Guide matching can be overridden per playlist URL, persists across guide refreshes, and can be reset to automatic matching.
- Live Guide remembers the last focused program cell while rebuilding rows, so reopening the guide restores a useful remote position.
- Audio and caption language choices persist as Media3 defaults; local watch state persists for fixture and provider titles, including automatic resume position and a 90%/ended watched threshold.
- Media playback exposes an in-player retry action after a provider error and checkpoints local resume state during playback so an interrupted session can continue later.
- Media3 now retries load errors five times before the existing buffering watchdog and RedZone failover path takes over.
- Stream diagnostics include buffering duration, stall checks, failover attempts, and detected audio/video tracks.
- Xtream live selection persists by provider host, username, and stream ID rather than a credential-bearing playback URL, so a saved session can restore the last channel safely after relaunch.
- Provider Movies and Series cache entries include a freshness timestamp, show their age after restore, can be cleared without deleting the encrypted login, and ignore stale background responses after an account or refresh changes.
- Xtream login and refresh responses are generation-checked, so a newer sample fixture or M3U selection cannot be overwritten by an older automatic session restore.
- File-based M3U imports parse off the UI thread and use the same generation guard, keeping the Shield remote responsive during large playlist reads.
- XMLTV file reads and parsing also run off the UI thread, and a newer guide import or sample reset supersedes an older result without retuning playback.
- Game Day now reads the matchup from a typed fantasy data-source seam, keeps the fixture status explicit, exposes a sample-safe **What do I need?** calculation, and shows a Watch Next row from local resume state or provider metadata. Live Yahoo/Sleeper scoring is still a separate integration step.
- Settings now persists Balanced, Steady, or Low latency Media3 buffer profiles; the selected profile applies on the next launch while keeping the single-player transition intact.
- Pure watch-room and personal-channel foundations now model delayed play-linked messages and deterministic wall-clock schedules for late joiners; network room transport and playable DVR sources remain later integrations.
- Recording planning now detects same-source overlaps, chooses a priority-aware plan for a bounded tuner count, and supports end-time extension without shortening a scheduled capture.
- A platform capability matrix records the current Shield/Android TV foundation and intentionally leaves Apple TV, Android mobile, and web companion clients unimplemented until their targets are added.
- Portable Cloud and Playlist Studio foundations now define stable `sr1` content IDs, immutable provider snapshots, separate channel customizations, language/adult/deduplication rules, local-first repository seams, `sundayroom.v1` sync envelopes, encrypted-credential boundaries, tombstones, and explicit history-reset markers. These contracts are additive and do not make cloud connectivity a playback dependency. See `docs/Architecture.md` and `docs/Backlog.md`.
- Provider source contracts now model multiple M3U/Xtream inputs and deterministic snapshot merging without serializing provider passwords, playlist URLs, or playback URLs; the Shield still uses its existing one-player source path.
- The optional Windows companion now has a token-protected health/state API, and Shield Settings can test its room link and publish only channel name, play state, and position asynchronously. A PC outage never blocks local playback.
- The Shield now has a first SQLite local-state slice for non-sensitive watch progress with SharedPreferences migration and an external backup export. Provider credentials and authorized stream URLs remain outside that database.
- Fixture diagnostics live in `prototype/Doctor.py`: Playlist Doctor validates M3U/XMLTV fixtures, Stream Doctor wraps FFprobe without echoing URLs, and the Shield command performs a redacted launch smoke. Do not use these tools with unauthorized streams or place provider credentials in source control.
- The PC companion serves a local-only Playlist Studio at `/studio`. It imports M3U/XMLTV in the browser, preserves custom overlays during same-source refreshes, and exports local files. It is not yet authenticated cloud storage or a private hosted export service.
- `prototype/RemoteControlSimulator.py` provides a credential-safe five-cycle Game Day contract for card expansion, guide browsing, explicit guide tuning, one-provider-connection behavior, stable player identity, and Back/focus restoration. It is deterministic fixture coverage, not a replacement for physical Shield ADB testing.
- `prototype/PlaybackInspector.py` provides a redacted Media3-style fixture report for player identity, buffering, tracks, tune timing, load errors, failover attempts, and provider connection count. It detects restarts and layout retunes without printing provider URLs or credentials.
- `prototype/NetworkSimulator.py` provides five credential-safe network scenarios for delayed responses, loss/retry, disconnect preservation, HTTP refresh errors, slow responses, and stale-generation discard. It validates the one-player/one-connection boundary without using real provider streams.
- `prototype/CloudSyncTester.py` validates the local `sundayroom.v1` conflict, tombstone, history-reset, device-revocation, and credential-boundary fixtures without contacting a cloud backend. The Kotlin resolver now gives an equal revision/timestamp tombstone precedence before device-ID tie-breaking.
- `prototype/RegressionRunner.py` combines the local toolkit checks, optional Gradle unit tests, and optional redacted Shield smoke into one status-only report. GitHub Actions and full physical journey automation remain future release gates.
- Caption policy now supports embedded/provider captions first and explicit Dutch (`nl`) to English (`en`) AI translation as a later adapter. Keep local/open-source processing ahead of optional Gemini/OpenAI/OpenSubtitles AI, require consent and budget limits, and never block or restart playback. Development-tool sequencing is documented in `docs/Developer-Toolkit.md`.
- Xtream live-channel switches now preflight `active_cons` versus `max_connections`: same-stream selections do not retune, a full provider skips when no app-owned stream can be interrupted, and a full provider asks before interrupting the current app-owned stream while reusing the same Media3 player.
- `SourceFailoverPlanner` now provides the URL-free decision contract for source health, attempted/offline candidates, Xtream capacity, interruption prompts, and automatic recovery. The Android RedZone watchdog uses it before handing a fallback to the existing Media3 player; it never opens a second player or persists provider URLs.
