# Shield milestone handoff

The Shield alpha remains the active development checkpoint. The approved Cloud and Playlist Studio expansion is prepared behind portable contracts without changing the one-player Game Day flow. Read `docs/Architecture.md` for boundaries and `docs/Backlog.md` for the ordered cloud, Studio, and cross-platform gates.

## Build

From the `SundayRoom` folder:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Install on NVIDIA Shield

1. Enable Developer Options and USB or Network debugging on the Shield.
2. Connect the Shield by USB, or pair/connect with its IP address.
3. Confirm the device appears:

```powershell
adb devices
```

4. Install or replace the debug build:

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

## Xtream Codes login

Open **Settings** in Sunday Room and use **Xtream Codes login** with the provider base address, username, and password. The app calls the provider's standard `player_api.php` endpoint, loads live streams, and can remember the login encrypted with Android Keystore for automatic restore after relaunch. Use **Forget saved Xtream login** to remove it. XMLTV remains an optional separate import. You can also use **Load M3U from URL**; remote and local M3U playlists are streamed and parsed locally, then the bounded parsed catalog is cached on the Shield without logging the URL. Large provider lists are capped at 5,000 retained channels with RedZone feeds prioritized, while the Shield UI renders the first 100 channels. Playlist and XMLTV caches use the Shield's adopted external storage when available, with internal storage as a fallback. Star a channel to persist it as a favorite across relaunches. **Reload sample fixtures** and imported M3U sources become the active local source immediately and remain active after relaunch; logging in to Xtream switches back to the provider source.

Use an `https://` provider address when available. HTTP providers are supported for compatibility, but the credentials and stream URLs are transported without encryption by the provider connection.

On Game Day, use **Search channel or group** to narrow a large catalog, or open the group picker to browse one category at a time. In Settings, **Refresh provider channels** reloads the catalog while keeping the currently playing stream connected when its URL is still present; a failed refresh leaves the current catalog untouched.

For network debugging, use `adb pair <shield-ip>:<pairing-port>` when the Shield provides a pairing prompt, then `adb connect <shield-ip>:<adb-port>` before the install command.

## Physical Shield checklist

The automated remote journey uses stable Android resource IDs for the broadcast
surface and Live Guide action. This keeps the acceptance contract independent
of provider text, localization, and layout wording. The journey still requires
an authorized physical Shield and remains a local hardware gate; a passing
fixture or unit suite does not substitute for device validation.

- Launch into Game Day and confirm the scores are labeled sample data.
- Select the RedZone fixture, confirm video plays inside the Saquon Dis matchup card, press Select, then verify both fantasy teams appear beside the same broadcast.
- Press Back and confirm the card returns, playback does not retune, and focus returns to the broadcast card.
- Open Live Guide, move across cells without selecting, and confirm the current channel keeps playing; select another cell and confirm only then that the channel changes.
- In Live Guide, use **Match guide** on a channel whose `tvg-id` differs from XMLTV, choose the matching guide channel, and confirm the mapping survives relaunch.
- Import a real M3U and XMLTV file, select its RedZone feed, and verify missing guide data shows as unavailable rather than crashing.
- Import a large M3U file and confirm the Shield remains responsive while it reads, then verify a newer source selection is not overwritten by the late import result.
- Import a large XMLTV file and confirm the current channel keeps playing while it reads and parses; verify a newer guide import or sample reload wins if selections overlap.
- Star a channel, relaunch the app, and confirm it remains at the top with its star state intact.
- With an Xtream session active, select a non-default live channel, force-stop and relaunch Sunday Room, and confirm the same provider stream is selected by the matching provider account without exposing credentials in the saved state.
- Search for a channel by name, switch to a group filter, clear the filter, and confirm remote focus remains usable.
- In Settings, refresh provider channels during playback and confirm the current feed stays connected; retry with the provider offline and confirm the old catalog remains.
- With multiple RedZone entries available, stop or overload the active feed and confirm Sunday Room tries untried RedZone candidates before showing **Try another feed** or **Retry feed**.
- Open **Stream info** after a stall and verify it reports buffered time, stall checks, and failover feeds tried without exposing provider credentials.
- In the expanded player, use **Audio & captions → Video size** to try Fit, Fill, and Zoom; restart the app and confirm the chosen mode persists.
- In Settings, leave **Exclude adult categories from search and guide** enabled, refresh the provider, and confirm matching categories stay hidden; disable it only when intentionally reviewing the full catalog.
- In Settings, use **Load M3U from URL** with an authorized playlist URL and confirm the catalog loads without requiring a file transfer.
- Expand the broadcast, open **Audio & captions**, and confirm the provider's advertised tracks can be selected without restarting playback. Open **Stream info** to inspect state and buffer depth when diagnosing a stall.
- Choose an audio or caption language, restart the app, and confirm the selected default is shown in Settings and reapplied when tracks load.
- Open **Audio & captions** while a feed is playing, choose an advertised audio or embedded-caption track, and confirm the dialog reports **no retune**, playback stays on the same stream, and the choice survives relaunch. Dutch and Spanish captions remain embedded-track choices; Dutch-to-English and Spanish-to-English AI translation are not enabled by default.
- Before the device check, run `py prototype/OpenSubtitlesTester.py --fixture prototype/opensubtitles_fixture.json --language en --json`; this is offline and must pass without exposing a title, URL, or key. For live API acceptance, provide an authorized key only through `OPENSUBTITLES_API_KEY` or `--api-key-stdin`, then run `py prototype/OpenSubtitlesTester.py --live --title "<authorized VOD title>" --language en --json`; the output is limited to status and counts. On Shield, enable the OpenSubtitles permission in Settings, enter an API key for the current session, and use **Search OpenSubtitles** from **Audio & captions**. Choose a result and confirm the same player continues while the external captions overlay appears; browsing candidates must not retune, restart, or rebuffer the title. Exit and relaunch, then confirm the session key is gone and no provider key appears in logs or local state. Do not paste a real key into a bug report or test transcript.
- For an authorized VOD title with Spanish or Dutch captions loaded, enable both AI permissions in Settings, enter a Gemini key for the current session, and use **Translate loaded captions** from **Audio & captions**. Confirm English captions replace only the external overlay while the same player continues without a retune, restart, or rebuffer. Confirm the key is gone after relaunch and never appears in logs, backups, or local state. The session also enforces an in-memory request/character budget and resets it when the Gemini key is cleared. Review Google AI Studio quota and billing before using a real key; do not paste it into a bug report or test transcript.
- In Settings, paste the PC companion room link printed by `Start_Sunday_Room.py`, choose **Test PC companion**, and confirm the connection status. The app sends only channel/playback metadata asynchronously; a stopped or unreachable PC must not interrupt local playback.
- Open Movies, mark **Blue Hour** watched from its detail dialog, relaunch, and confirm **Watched on this device** remains visible; use Clear local state to reset it.
- After Xtream login, open Movies or Series, choose **Load provider movies & series**, open a provider title, and confirm the detail dialog identifies authorized provider media. Play a movie, press Back to the shelf, reopen it, and confirm local resume state is retained; for a series, load episodes, choose one, and confirm the same player screen opens.
- After loading a provider library, force-stop and relaunch Sunday Room with the saved Xtream session enabled; confirm the provider shelf restores from the Shield cache before using **Refresh provider library** for fresh metadata. The cache is account-scoped and excludes passwords and playback URLs.
- In Series, open a title's details and choose **Load TVmaze metadata**; confirm the shelf labels and details show the returned overview, release or genres when available, and explicit TVmaze attribution. Reopen details to confirm the cached result does not retune or interrupt the current live channel.
- In Series, choose **Refresh TVmaze for visible series**; confirm the capped opt-in refresh completes without retuning or restarting the current live channel, and reopening a title uses the locally cached result.
- In Movies, open a title's details and choose **Load TMDB metadata** after setting a runtime-only TMDB token in Settings; confirm overview, artwork, release, genres, and explicit TMDB attribution appear without retuning the current live channel. Choose **Refresh TMDB for visible movies** and confirm the capped refresh remains responsive; clear the session token and relaunch to confirm it was not persisted.
- In Settings, use **Clear saved provider library cache**; on a restored provider shelf, confirm the cache age disappears after relaunch and the shelf requires a fresh provider load without clearing the encrypted Xtream login.
- Start a provider library refresh, switch accounts or use **Forget saved Xtream login**, and confirm a late response from the previous account does not replace the active shelf.
- With saved Xtream restore enabled, launch the app and immediately choose **Reload sample fixtures** or import an M3U; confirm the later provider response cannot replace the newer local source.
- On a loaded provider shelf, enter a title in **Search movies** or **Search series**, choose **Apply search**, and confirm the rendered result count narrows; open **All categories** and verify a provider category filters the shelf without changing the current live channel.
- With a broad provider result, select **Show next** and confirm another 100-title page appears; use **Clear** to return to the first unfiltered page.
- Open Live Guide, focus a program cell, leave the guide, reopen it, and confirm the last focused cell is restored before selecting a new tune target.
- On Game Day, scroll to Watch Next and confirm fixture resume cards are visible; select one and verify it returns to the appropriate library or resumes authorized media without changing the live channel.
- In the expanded matchup sidebar, open **What do I need?** and confirm the result is explicitly labeled as sample math rather than live league scoring.
- In Settings, enter an authorized Sleeper league ID and optionally a roster ID, then choose **Connect Sleeper read-only**. Confirm the app stays responsive, the matchup card shows connected roster totals, and playback continues without a retune or player restart.
- Force-stop and relaunch with the Sleeper identifiers saved. Confirm Game Day and sample playback appear immediately, then the connected matchup replaces the sample card after the background restore; choose **Use sample fantasy fixtures** during a restore and confirm the late response cannot overwrite that newer choice.
- Confirm the connected Sleeper recap explains that its public API does not provide play-by-play events. Use **Use sample fantasy fixtures** to restore the labeled recap fixtures without changing the current channel.
- In the expanded matchup sidebar, open **Recap relevant plays** and confirm the large card lists only roster-linked sample plays, shows player impact labels, and remains available without a league connection.
- In the recap card, try **Live**, **Delayed**, and **Final**, then **All**, **My players**, and **Opponent**; confirm the visible play list changes locally, delayed mode hides the active sample play, and **Refresh recap** changes freshness text without retuning playback.
- In Settings, cycle **Buffer profile** through Balanced, Steady, and Low latency, relaunch, and confirm the chosen profile persists; compare Steady against Low latency with the same provider feed when diagnosing buffering.
- The automated suite covers delayed play-linked room messages, deterministic late-join personal-channel schedules, same-source recording conflicts, priority-aware tuner selection, and the current platform capability matrix. Settings exposes a read-only local DVR-plan preview for imported guide windows; network room transport and persistent DVR storage are not yet exposed in the Shield UI.
- During provider playback, force or wait for an unavailable feed, confirm **Retry playback** appears, and verify retry reuses the current Media3 player rather than creating a second connection. Leave a title playing for at least 15 seconds, relaunch, and confirm its local resume position is available.
- For a provider with intermittent segment errors, watch the status for recovery before failover; Media3 now retries load errors five times, then the existing watchdog/fallback UI remains available.
- In Settings, enable Doo Doo & Chuckles, restart the app, and confirm the purple-and-gold theme persists.
- On hardware, test a moving camera pan, a feed change, a failed-feed retry, and Back during playback.
- For local recovery evidence, keep the debug database on the Shield, force-stop the app, replace only the private database with an invalid test payload, launch and complete the seven-check remote journey, restore the original database on-device, and repeat the journey. Do not pull or log database contents; remove the temporary backup after restoration.

Yahoo and Sleeper are intentionally not required for this milestone; the matchup uses clearly labeled fixture scores.

### Selecting the installed build

Doctor, ShieldJourney and ShieldDiagnostics prefer the TV package when both builds are installed. Set SUNDAY_ROOM_TARGET to debug or tv to pin a build. Use --serial to select a device. UI checks stream a fresh hierarchy from the selected package through ADB. Timeline capture clears the previous device diagnostic before requesting another and validates the new capture before saving it on the PC.

### Current local build checkpoint (December 19, 2026)

The commissioner, Game Day ranking/score-gap, personal schedule, and DVR
preview changes passed both Android unit variants (282 tests each), all 17
local regression checks including real browser commissioner checks, and the
three assembled APK contract checks. Debug, TV, and mobile variants assemble
successfully with JDK 17, Android SDK 36, and Gradle 8.11.1. The isolated
build used the same source tree and a temporary dependency cache; no build
configuration changes are required in the repo.

Physical hardware is still required to accept these changes. Confirm
Commissioner board-only import, including a ledger-free default export,
without an app reinstall. Verify the updated What do I need? copy on sample
and connected data, the recommended authorized watch target, and the shared
one-tuner preview. Confirm no changes to player identity or provider
connection count. The personal schedule preview is a portable data slice,
not a playable 24/7 channel yet.

A newly generated isolated debug key cannot replace a differently signed
installed TV APK. Build with the original local signing configuration for
an in-place update; do not uninstall or clear app data to bypass a signature
mismatch. Board-only import does not require a matching signing key.

### Game Day visual refresh

The classic palette is now deep pine with the existing lime and lavender
team accents. The native Game Day layout uses a measured 16:9 broadcast
card, a compact scorecard with separate actual scores, sample-only
projections, a points-share bar (not win probability), compact player rows,
a full-roster dialog, and remote-focusable Watch Next tiles. Wide screens use
two columns; narrow screens stack the cards. Active navigation and expanded
sidebar tabs retain visible selection. The broadcast and guide resource IDs,
single player host, Select-to-expand and Back restoration paths are unchanged.

On the Shield, confirm the focused outline remains visible in every team
theme, the broadcast fits without clipping, the active tab is distinct from
remote focus, all action buttons and both rosters are reachable, and the
existing Shield journey remains green. Verify the sample labels and lack of
unavailable odds or projections in connected mode. Browser visual references
are illustrative only, not physical device screenshots.

Facelift checkpoint: both Android unit variants passed 284 tests, all 17
local regression checks passed, and debug, dedicated TV and mobile APK
assembly plus artifact contracts passed. Physical focus, rendering and
single-connection checks still require the connected Shield and its
existing signing configuration.

### Live Guide and library visual refresh

The guide keeps the existing single preview slot and tune-on-Select contract.
Wide layouts show a compact 16:9 preview beside the browse status; each
channel has its mapping control and a horizontally scrollable programme row.
The current programme is outlined, and rows initially expose the current or
next programme without hiding older entries. Movies and Series now use
three-column title shelves on TV and single-column cards on phones. Each
title is itself the focusable details action, retaining the card ID used for
return focus. Local watch progress is shown only when a duration is known;
sample labels remain explicitly sample. Artwork is typography-first until
a credential-safe artwork-loading policy is implemented. Provider and
metadata refresh remain explicit, and the update introduces no network
requests or playback changes.

Hardware acceptance: use left/right to browse long programme rows, down/up
to switch channels, then Select to tune; verify focus and preview on return
from Game Day. In both libraries, test search, category, pagination, title
details, playback and Back to the same title. Verify the watched label,
progress bar, and team-theme focus contrast, and repeat on a narrow phone.

### Parallel Shield beta installation

If a previously installed TV build uses a different signing key, Android
rejects an in-place update. Never uninstall it to bypass that safeguard.
Build a parallel app using `./gradlew.bat :app:assembleAndroidTvBeta`; its
package is `com.sundayroom.app.tv.beta`, labeled **Sunday Room Beta**. The
usual TV package remains `com.sundayroom.app.tv`. Both can be installed
without changing each other's private data. Beta starts with its own
preferences, provider connections and watch history. Use sample fixtures
first; stop playback in the other version before connecting to a provider
with a connection limit. To update either app in place, retain the same
signing key for subsequent builds; never commit private signing keys.

### Cinema and rebuffer recovery

The expanded broadcast has a compact header and **Cinema · full screen**.
Cinema uses the same Media3 player and moves only the persistent surface
into a full-screen slot. Select reveals Media3 playback controls, and Back
returns to the matchup screen. Audio/captions and stream diagnostics remain
available through Menu/Info on compatible remotes. No player preparation or
media-item change is performed solely to switch viewing mode. The fantasy
island and verified scoring-event notifications are separate future work.

Buffering now distinguishes initial connection from rebuffering. At 12s a
stall warning exposes the explicit retry action and lets Media3 continue
recovering. Automatic RedZone failover is deferred until at least 30s (36s
with Steady), while terminal errors retain the existing failover policy.
Retrying a stalled feed stops and prepares the same existing player/item;
VOD preserves its position, live returns to the default live position.
Successful recovery hides stale retry controls. No quality guarantee can
be made without comparing authorized feeds on hardware.

For the separate beta APK, select `SUNDAY_ROOM_TARGET=beta` when capturing
diagnostics or running the Shield Journey. Verify Cinema with the same live
channel, Select for controls, Back to matchup, then Guide and Back. Capture
the timeline before and after and confirm prepare/media-item counts do not
increase on view-only changes. Compare Balanced and Steady using the same
authorized feed, with only one app playing at a time.

The independent Cinema preview package `com.sundayroom.app.tv.preview`
is built with `./gradlew.bat :app:assembleAndroidTvPreview`. It is not an
in-place upgrade of either earlier TV package. It preserves those apps'
data and uses its own local preferences. To retain the development signing
identity across builds, set `SUNDAYROOM_PREVIEW_KEYSTORE` to a fixed,
private, Android debug keystore outside the Git repository; do not replace
or regenerate that keystore once the preview is installed. Verify the APK
certificate matches the previous preview before delivery. On Windows, a
retained local signing configuration is the long-term solution.
Use `SUNDAY_ROOM_TARGET=preview` for the physical diagnostics tools.

### Fantasy Island preview

The expanded broadcast now offers **Fantasy Island** beside **Cinema · full
screen**. Both use the exact same full-screen video slot. The island is a
local, translucent, selectable score overlay, defaulting to the top-right
corner. Select (or Menu/Info) opens controls for four corner positions,
Mini/Compact/Expanded size, both rosters, Live Guide, audio/captions/diagnostics,
and Cinema to hide the island. Bottom positions leave an 18% lower-screen
reserve for captions and controls. Position and size are remembered locally;
the display mode itself is not automatically restored on launch. Expanded
size shows sample projections only when labeled sample and one roster entry
per team on sufficiently tall screens. Connected and stale data retain
their source labels: no event streaming, shot synchronization, or live odds
are implied. Fantasy UI rebuilding reuses the existing player host.

On Shield, start a feed, enter Island, move through all four corners,
select all three sizes, open/close rosters and Guide, and switch to Cinema.
Confirm D-pad focus, caption readability, return behavior, and that View-only
changes never increase prepares or media-item changes. Confirm Island to
Cinema also leaves the surface-move counter unchanged; the persistent slot
does not move. Reopen the app and confirm the position and size are retained.
The automated suite validates settings persistence encoding and source-level
player isolation; actual focus and layout acceptance remains physical.

### Yahoo matchup snapshot checkpoint

User-reported physical acceptance: the in-place Fantasy Island preview
retained the saved provider login, moves/resizes and switches to Cinema
without interruption. Buffering still occurs but substantially less often.
A full sports-session timing comparison remains open.

Settings → Import Yahoo matchup snapshot accepts the bounded
`sundayroom.yahoo.matchup.v1` format; source, capture time, reported totals,
both rosters, pregame projections and supplied win estimates are visible.
Unknown player/game data stays unknown. The import stores only a validated
matchup in app-private non-backup storage. A newer snapshot updates existing
fantasy views without retuning the video; same-matchup older/duplicate
snapshots are rejected, and score differences (including corrections) are
reported as snapshot changes, never inferred touchdowns.
The debug-only ADB action imports `no_backup/yahoo-snapshot.pending` and
deletes it afterward. Settings also offers Sleeper and sample modes.
Actual league data is distributed privately, never committed or baked
into APKs. Automatic Yahoo refresh, approved OAuth, event streaming and
fantasy-aware tuning remain gated.

### Score-alert checkpoint

Physical Yahoo snapshot acceptance (user-reported): actual Week 15 matchup
appears in Game Day and Island, and remains selected after app restart.
The alert layer now displays observed score differences from a newer
same-matchup snapshot as a transient, non-interactive banner; a score
correction is also a difference. Favorable movement is green and unfavorable
movement red, with signed changes and margin text. The banner is dismissed
after 4.5 seconds or a viewing-mode change, and doesn't request focus or
interact with Media3. Default mode is Game Day, expanded broadcast and
Island; an explicit saved setting can include Cinema or disable alerts.
Preview builds support a labeled synthetic alert using the debug-only
`com.sundayroom.app.action.PREVIEW_SCORE_ALERT` action. This does not
modify the Yahoo export or its scores. On hardware, verify the animation,
auto-dismiss, remote focus, Cinema suppression/default and optional
Cinema display with the retained player and login. Native Yahoo refresh
and real play-event attribution remain pending external authorization.

### Mini Island

A third size, Mini, reduces the overlay to a 204dp-width target (as screen
space allows), a short source label and one horizontal row of scores with
three-character team labels. No projection, roster, margin, or menu hint
takes up screen space. Full team names, score, provenance and control
instructions remain available through accessibility. When abbreviations
collide or are empty, use YOU/OPP. The existing default Compact setting,
saved size keys, corner placement and caption reserve are unchanged.
Select Island → Size → Mini / Compact / Expanded. Test all sizes and
corners, source labels, focus, restart persistence, and no change in
prepare/media-item counts when choosing a size.

### Commissioner board navigation

The user reported that Mini Island looks good on the physical Shield. The
commissioner screen now has a board chooser alongside previous/next controls.
Offline board exports include the selected guillotine range and valid Week 3
and Week 4 starts. Tied low scores pause eliminations; a champion is labeled
as champion, never chopped. Shield transfer requires an explicit package when
multiple SundayRoom installations are present. Existing exported JSON files
must be regenerated to pick up the corrected labels and extra start options.

Yahoo auto-refresh preparation includes a tested single-flight scheduler with
session invalidation and backoff. It does not connect to Yahoo or change
playback; current imported Yahoo scores remain manually refreshed snapshots.

A Yahoo public-client authorization attempt model now validates a preview
callback with a single-use state and expiry. It is not yet connected to the
Shield UI, Android deep links, token exchange or live scores at that point.
The following preview checkpoint adds an experimental sign-in test.

The Yahoo token-exchange boundary has fixture-tested public-client code and
refresh requests; the preview sign-in test below uses it in memory. Fantasy
refresh has not been tested against Yahoo or on Shield.

The preview adds a Yahoo sign-in test under Settings, using the device browser,
preview-only custom-scheme callback and in-memory token exchange. It is not a
Yahoo fantasy data connection, does not refresh scores, and must be verified
with Yahoo and a Shield browser. The sign-in session is not stored and does not
survive process death. Existing playback and imported snapshots remain separate.

DT reported that the Yahoo Client ID field could not be selected on the
Shield. The preview now uses a focusable Enter Yahoo Client ID button and a
separate dialog that requests keyboard focus. The ID stays only in memory and
is cleared on sign-out or activity destruction. Physical D-pad focus and
keyboard behavior still require verification on that Shield.
