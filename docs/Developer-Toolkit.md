# SundayRoom developer toolkit

The Apple TV source in `apple-tv/` uses XcodeGen to create a tvOS Xcode project. It needs full Xcode, the tvOS platform, and XcodeGen on the Mac. `prototype/AppleTvContract.py` checks the native bundle identity, one-AVPlayer boundary, expanded/back surface, guide no-retune seam, and M3U/XMLTV source presence without credentials. GitHub's macOS workflow compiles the target and runs its URL, M3U, XMLTV, and guide-state tests in an Apple TV simulator. Physical remote-focus and playback checks still need a paired Apple TV and an authorized stream.

This toolkit improves diagnostics and regression coverage without becoming part of the playback runtime. It must use fixtures or explicitly authorized streams, redact credentials and playback URLs, and never relay television streams through a diagnostic service.

## Offline team themes

Keep the JSON catalog and the `roomThemes` script in the standalone prototype identical. Run `python3 -m unittest discover -s prototype -p test_room_themes.py` for division coverage, color contrast, asset consistency, and player continuity checks. Run `RoomThemeTest` in the Android suite and `RoomThemeTests` in the Apple TV simulator. On a TV, verify that Cancel keeps the previous colors, Apply preserves the channel and caption position, and a restart restores the selected team.

## Immediate tools

| Tool | Status | Use and boundary |
|---|---|---|
| Google Android CLI | Installed, `1.1.17205650` | Official Windows CLI for SDK, device, UI, and journey operations. `android init --no-metrics` completed and installed the Android CLI skill resources. The optional Codex plugin commands still depend on the current Codex CLI/plugin support and were not assumed installed. |
| ADB | Working from the bundled SDK | The project already has Platform Tools and uses the connected Shield. Keep the bundled path or add it to the developer PATH; do not add a second SDK until needed. |
| FFmpeg/FFprobe | Installed, `9.1` | Gyan Windows build used for stream and media diagnostics only. It is a third-party binary distribution, not an Android runtime dependency. |
| Docker Desktop | Working, `29.10.1` | WSL 2-backed, non-root container for the metadata-only PC companion and future local cloud fixtures. It does not relay television streams or hold provider credentials. |
| GitHub Actions | Windows hosted workflow plus a WSL2 Linux fallback | The primary workflow remains `.github/workflows/regression.yml` on a hosted Windows runner. `.github/workflows/regression-linux.yml` is a credential-safe fallback for the labeled private WSL runner; it does not replace the Windows release gate or run fork pull requests. No provider credentials belong in workflow logs. |
| GitHub MCP, Context7 MCP | Not configured in this Codex environment | Connect only when the user or organization authorizes the relevant app/MCP. Prefer official documentation and pin versions in automation. |
| Playwright MCP | Not configured as a dedicated MCP | Browser automation can use the available browser tooling when needed. Keep end-to-end web tests separate from the Shield APK. |
| Figma MCP | Not configured | Useful only when a maintained design file is supplied; do not add it as a build dependency. |

The Android CLI's official Codex plugin can be evaluated with `codex plugin marketplace add android/android-cli-plugin` and `codex plugin add android-cli@android-cli-plugin` when the local Codex CLI supports those commands. Installation is intentionally separate from the app repository.

## Future tools and authorization gates

- **Supabase MCP:** evaluate at the Cloud checkpoint after SQLite, migrations, and offline conflict tests. Requires a project, least-privilege keys, and an explicit decision between hosted and self-hosted deployment.
- **Sentry MCP:** add after playback diagnostics have stable redaction and event schemas. Requires an organization/project authorization and a DSN; never attach stream URLs or credentials to events.
- **Apple/Xcode MCP:** evaluate only on macOS with Xcode and Apple signing access for the independent Apple TV and Apple mobile targets. The Windows Shield build does not require it.
- **Gemini API:** optional remote subtitle/search provider after local/open-source processing is measured. Requires a user-supplied key, per-profile opt-in, a budget cap, and a clear data-processing disclosure. Do not put the key in the APK.
- **OpenAI API and OpenSubtitles AI translation:** optional alternatives, not defaults. They require separate keys/credits and explicit approval before paid use.

## Toolkit sequence

### Stream Doctor

Use FFprobe/FFmpeg to inspect authorized HLS, MPEG-TS, codecs, bitrate, segment timing, audio/caption tracks, stalls, and failover candidates. Redact query strings and provider host credentials in every report.

Run `py prototype/Doctor.py stream --fixture path/to/fixture.ts --json` for a local fixture. For an authorized live test, pipe the URL instead of putting it in shell history: `Get-Content secret-url.txt | py prototype/Doctor.py stream --url-stdin --json`. Reports contain only the target host and media diagnostics.

### Playlist Doctor

Validate M3U, Xtream, and XMLTV files for parse errors, stable identifiers, duplicate channels, language/category flags, adult filtering, EPG mappings, missing logos, and refresh-safe customization overlays.

Run `py prototype/Doctor.py playlist app/src/main/assets/sample.m3u --xmltv app/src/main/assets/sample.xmltv --json` for the included fixtures. Provider URLs are never printed.

### Playlist Studio local alpha

Start `py prototype/Start_Sunday_Room.py` and open its printed `/studio` URL. The browser editor keeps provider rows separate from custom names, groups, guide IDs, hidden flags, and favorites; refreshes with the same source label reapply those overlays. Selected local files can use the default-off 15-minute, 30-minute, or hourly session scheduler; hosted source refresh, cloud accounts, shared household state, and private hosted exports remain later gates.

Run `node prototype/PlaylistStudioBrowserTest.mjs` for the dependency-free browser regression. It starts a loopback-only companion, loads the bundled M3U/XMLTV fixtures in headless Chrome, verifies the XMLTV export state, refresh-safe name overlays, bulk group undo/redo, local file scheduler state, and that playback URLs are not visible in the rendered Studio page. The report is redacted and the companion state is temporary.

The same companion can run in Docker Desktop with `docker compose up --build -d`. Set `SUNDAYROOM_PUBLIC_HOST` to the Windows PC's private-LAN address so generated links work from the Shield. The container runs as a non-root user, persists only sanitized metadata in a named volume, keeps the one-time room-token handoff in temporary storage, and never relays live streams.

### Remote Control Simulator

Implemented as a credential-safe fixture state machine in `prototype/RemoteControlSimulator.py`. Run `py prototype/RemoteControlSimulator.py --repeat 5 --json` to verify matchup-card expansion, guide no-retune browsing, one explicit guide tune, one provider connection, stable Media3 identity, and restored broadcast-card focus. The fixture contract is intentionally separate from live ADB/UI automation; attach the future Android CLI journey only after the deterministic contract is green.

### Network Simulator

Implemented as a credential-safe deterministic scenario runner in `prototype/NetworkSimulator.py`. Run `py prototype/NetworkSimulator.py --fixture prototype/network_simulator_fixture.json --json` to exercise delayed guide responses, loss and retry, disconnect preservation, HTTP refresh errors, slow responses, and stale generation handling. It must never require real provider credentials or provider URLs. The scenarios validate the same one-player/one-connection boundary used by the Shield app; a future local HTTP fixture server can feed these events through the Android CLI journey.

### Playback Inspector

Implemented as a redacted fixture inspector in `prototype/PlaybackInspector.py`. Run `py prototype/PlaybackInspector.py --fixture prototype/playback_inspector_fixture.json --json` to report Media3-style player identity, buffer durations, load errors, track selection, tune timing, failover attempts, and connection count. It flags player restarts, multiple provider connections, layout retunes, and invalid timings without printing URLs or credentials. A future ADB journey can feed the same schema from the Shield's existing Stream info surface.

### Playback timeline recorder

Implemented in the Android app as a bounded `PlaybackTimelineRecorder`. It keeps recent monotonic state, ready, first-frame, recovery, stall, error, and failover events for the single Media3 player, stamps the active buffer-profile key, sanitizes fields at capture time, and exports a versioned tab-delimited report from the expanded Game Day sidebar. The export contains relative timing and playback diagnostics only; it never includes channel URLs, query strings, credentials, or session tokens.

`prototype/PlaybackTimelineInspector.py` summarizes an exported timeline without accepting provider data. Run `py prototype/PlaybackTimelineInspector.py --timeline path/to/sunday-room-playback-timeline.txt --json` to compare first-ready time, first-frame time, stalls, recoveries, errors, failovers, and buffer reserve by attempt. The fixture is included in the local regression suite.

The debug APK also exposes a credential-safe ADB capture path. With the authorized Shield connected and a stream already playing, run `py prototype/ShieldDiagnostics.py --adb path/to/adb.exe --serial SERIAL --output work/baseline.txt --json`. The command asks the app to save its redacted timeline in app-private storage, pulls it through `run-as`, validates it with the timeline inspector, and prints only bounded playback metrics. Use the Party tab's `Save diagnostics for ADB` button when a manual capture is preferred. The capture action never returns playlist URLs, provider credentials, or session tokens.

`prototype/PlaybackQualityComparator.py` compares a redacted `Balanced` export with one candidate using explicit startup, stall, error, failover, and player-identity gates. A passing report says only `candidate_eligible_for_manual_shield_review`; it never changes the Android default. A failing report says `keep_balanced`.

The December 14, 2026 Shield comparison passed with `Balanced` versus `Steady` on the same saved live session: no added stalls, errors, failovers, prepares, media-item changes, or surface moves, with first-ready improving by 370 ms and first-frame regressing by 247 ms. Keep `Balanced` as the default until a broader authorized-stream sample supports a later decision.

### Cloud Sync Tester

Implemented as local-only contract testers in `prototype/CloudSyncTester.py` and `prototype/CloudBackupTester.py`. Run `py prototype/CloudSyncTester.py --fixture prototype/cloud_sync_tester_fixture.json --json` for offline conflicts, equal-version tombstones, history resets, device revocation, and credential-boundary checks against `sundayroom.v1`; run `py prototype/CloudBackupTester.py --json` for idempotent encrypted-envelope upload, metadata-only listing, household isolation, bounded retention, expiry, and plaintext rejection. `py prototype/CloudProviderEvaluation.py --json` verifies the Supabase versus self-hosted decision boundary, local fallback, encrypted backup, and no-relay/no-credential language in the architecture gate. Neither tester prints ciphertext or contacts a cloud. The Android `HttpSyncEndpoint` and `HttpEncryptedBackupEndpoint` add separately tested transport boundaries, and no Supabase or hosted cloud service is selected or contacted.

### Automated Regression Tester

The first local runner is implemented as `prototype/RegressionRunner.py`. Run `py prototype/RegressionRunner.py --skip-android --json` for the deterministic tools, add `--adb path/to/adb.exe` for the redacted Shield smoke and five-cycle physical journey, and omit `--skip-android` for Android unit tests. When `JAVA_HOME` is unset, the runner uses the bundled JDK under `work/android-toolchain/jdk` when present. It reports exit status only, never raw command output or provider data. The repository workflow at `.github/workflows/regression.yml` runs the fixture suite and Android build on GitHub-hosted Windows runners; physical ADB coverage remains a local release gate because hosted runners cannot reach the Shield.

The Windows PC's Device Guard policy blocks the official self-hosted Windows runner binary, so it must not be bypassed or disabled. WSL2 has a separate native Linux toolchain and the opt-in `.github/workflows/regression-linux.yml` fallback uses only the `sundayroom-wsl` runner label. The fallback writes an ignored Linux `local.properties`, runs the same fixture checks plus both standard and Android TV unit/build targets, and uploads both debug APKs. Keep the WSL runner restricted to this private repository and trusted branches; fork pull requests are intentionally skipped.

The current Shield smoke seam is `py prototype/Doctor.py shield --adb path/to/adb.exe --serial SERIAL --json`; it checks device readiness, package visibility, and Game Day launch without dumping logcat or provider data. Pass `--serial` whenever USB and network ADB expose the same Shield at the same time.

Set `SUNDAY_ROOM_TARGET=preview` for the separate Shield Preview package. The physical remote journey is `py prototype/ShieldJourney.py --adb path/to/adb.exe --serial SERIAL --cycles 5 --json`. For the Fantasy Island acceptance, compare redacted timelines before and after corner/size and Cinema transitions: prepare and media-item counters must remain unchanged, including the surface-move counter between Island and Cinema. It launches the installed APK, expands the focused matchup player, opens the guide, browses without selecting, selects one different guide cell, presses Back, and verifies card focus and the Media3 surface return. Reports contain only pass/fail checks and redaction metadata. On the reference Shield run, all 35 cycle checks passed; allow an outer command timeout of at least five minutes because five hardware cycles take several minutes. This gate validates the UI/player continuity contract, not provider stream quality; use the separate playback timeline export with an authorized feed for buffering experiments.

`py prototype/AndroidTvContract.py --json` checks the source-level Android TV target without credentials. After assembly, pass `--apk app/build/outputs/apk/androidTv/app-androidTv.apk` to inspect the actual artifact with `aapt2`; it verifies the `.tv` package identity, version suffix, required Leanback feature, optional touchscreen feature, Leanback launcher, and banner. The check is included in both Android workflows and does not replace physical D-pad, playback, or device-matrix acceptance.

## Recommended gates

1. Build Stream Doctor and Playlist Doctor before optimizing buffering or multi-provider refresh.
2. Build Remote Control Simulator and Playback Inspector before adding more TV surfaces.
3. Build Network Simulator before declaring provider recovery reliable.
4. Build Cloud Sync Tester and Cloud Backup Tester before Supabase or another cloud transport.
5. Add Automated Regression Tester to GitHub Actions after local and physical Shield flows are deterministic.

### Offline caption experiment · API-04

Run the optional PC utility with a trusted local whisper.cpp executable, a multilingual model and an authorized 16 kHz mono PCM16 WAV of up to 30 minutes. Consent is per run. Use es or nl for the source. Translation targets English. Omit --output for metrics only. An optional short UTF-8 English reference enables word error rate. Neither transcripts nor paths appear in the JSON report. The tool never downloads weights, contacts a translation API, or updates the player.

```sh
python prototype/LocalCaptions.py --consent --cli ./whisper-cli --model ./ggml-base.bin --audio ./clip.wav --language es --reference ./expected.txt --output ./review.en.srt
```

Review the SRT before choosing it in playback options. An existing output is never overwritten. A successful command means a structurally valid file was produced. Translation accuracy still requires review. See External-Integration-Acceptance.md for the initial CPU results.

Personal-channel schedule unit fixtures cover cycle boundaries, late joins,
deterministic shuffle, invalid/overflowing durations, and bounded guide
previews. They use metadata-only episodes and require no provider or network.

For debug/preview Yahoo snapshot testing, push a bounded JSON export into
the app-private `no_backup/yahoo-snapshot.pending` file via run-as stdin,
then start MainActivity with
`com.sundayroom.app.action.IMPORT_YAHOO_SNAPSHOT`. The file is consumed
once, then deleted. Use the Settings document picker for regular builds.
Use synthetic snapshots in tests; never print or commit real league exports.
The action is ignored in non-debuggable builds.

To check the transient alert on a running debug preview without changing
league data or tuning, open Game Day/Island then invoke MainActivity with
the action `com.sundayroom.app.action.PREVIEW_SCORE_ALERT`. It shows a
clearly labeled synthetic score-change banner for 4.5 seconds. It respects
the saved alert mode; Cinema is quiet unless opted in. Confirm focus and
prepare/media-item counts do not change. The action is ignored by
non-debuggable packages.

Mini Island hardware check: from Island controls choose Size → Mini.
Confirm three-character team labels, both scores, a readable provenance
label, corner move, restart persistence, and a direct size chooser.
Confirm the existing media item keeps playing; inspect the playback
timeline before/after if focus or timing regresses.

For the debuggable preview, the commissioner transfer helper supports
`--package com.sundayroom.app.tv.preview`; it requires explicit selection
when several SundayRoom packages are installed. Validate board chooser focus
and playback continuity on physical Shield. Regenerate older exports to
replace their previously incorrect champion labels.

Yahoo refresh tests use a simulated monotonic clock and fake outcomes only.
Do not put Yahoo consumer secrets or tokens into source, APKs or diagnostics.
Verify public-client PKCE and the Fantasy read permission against the actual
registered app before implementing a provider login.

Yahoo authorization tests use synthetic identifiers and callback values. The
registered preview callback is documented in the source contract. The user’s
Client ID and App ID must not be embedded into source or APK resources; token
exchange and local secure storage remain future work.

YahooTokenExchange is tested using synthetic responses and a fake transport;
never log HTTP forms, callback URLs, bodies or token fields. Its fixed token
endpoint refuses redirects, and 64 KiB is the maximum response body. No
client ID or secret is committed. Tests are not evidence of live Yahoo access.

The experimental Yahoo sign-in UI is available only in the preview build.
Enter the public Client ID locally; never log the browser URL, callback, code,
verifier, responses or tokens. The process-only session is discarded at
activity destruction or explicit sign-out. A missing browser or a process death
requires starting over. Test on an actual Shield before claiming compatibility.

On the Yahoo preview use Enter Yahoo Client ID to open the remote-friendly
entry dialog, then save and select Test Yahoo sign-in. Verify the dialog,
keyboard visibility, cancellation and focus on hardware; no client identifier
or token is included in app resources or diagnostic output.
