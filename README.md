# Sunday Room

Fantasy-first television for NVIDIA Shield, followed by Apple TV. Game Day pairs your live broadcast with your fantasy matchup. Movies and Series use editorial shelves. Live Guide uses a channel-by-time grid.

## Team themes

Open **Settings → Team themes** on Shield and Android TV. On Apple TV, use **Game Day → Team themes**. In the standalone browser prototype, use **Themes** in the header or **Settings → Team themes**. Choose a division, select a team, and confirm **Apply theme**. The browser preview shows a football still with sample scores. Use Left and Right to switch groups, Up and Down to move between teams, and Enter to focus Apply. Escape discards the preview.

All 32 teams are available offline alongside SundayRoom Classic and Doo Doo & Chuckles. Classic remains the default. The current device remembers the choice. Changing colors leaves the video and captions alone.

## Try it on Windows

The dedicated Android mobile alpha build and physical-device acceptance steps are documented in `docs/Android-Mobile.md`.
The independent Apple mobile boundary and macOS/Xcode acceptance steps are documented in `docs/Apple-Mobile.md`.

The companion metadata state persists across restarts and can be placed on an external drive with `--state-file E:\SundayRoom\companion-state.json`. It stores only bounded playback metadata; it does not store provider credentials or relay streams. See `docs/Companion-Server.md` for the local deployment contract.
Open prototype/SundayRoom.html in your browser. On Game Day select **Play RedZone** inside the matchup card and supply a browser-compatible channel URL from your subscription. The sample game image and fantasy scores are fixtures. For full viewing controls, choose **Watch live**.

For two-device chat and a local companion service on home Wi-Fi, run `py prototype/Start_Sunday_Room.py` from this folder. Open the printed room URL, choose Phone companion on Game Day and scan the code. The PC service exposes a redacted client capability manifest at `/api/capabilities`, a token-protected metadata snapshot at `/api/state`, and `/healthz`; it never relays streams or stores provider credentials. To connect the native Shield, paste the printed room link into Settings → Optional PC companion and choose **Test PC companion**. Source addresses are entered at runtime.

Validate the PC companion with `py -m unittest discover -s prototype -p "test_*.py"`. For a repeatable build gate, `npm run roadmap:checkpoint` prints the current accepted/local-delivery counter, while `npm run verify` prints that checkpoint and runs the full redacted regression suite, browser flow, and Android unit tests. Pass `-- --skip-android` to `npm run verify` when the Android toolchain is unavailable.

Print the current roadmap counter with `py prototype/RoadmapCheckpoint.py` or use `--json` for automation. It reports the active phase, accepted backlog count, locally delivered slices, partial item IDs, next acceptance group, open item IDs, and remaining milestones without reading provider credentials. A `[~]` backlog marker means the local/fixture slice is delivered while an external, hosted, hardware, provider, or production gate remains open.

The same PC service serves the local Playlist Studio at the printed `/studio` URL. It imports M3U/XMLTV in the browser, keeps overlays local to that tab, and exports locally; it is not cloud storage and does not upload provider data. The Studio header also shows the redacted roadmap counters from the companion.

Run credential-safe diagnostics with `py prototype/Doctor.py playlist app/src/main/assets/sample.m3u --xmltv app/src/main/assets/sample.xmltv --json` or `py prototype/Doctor.py shield --adb path/to/adb.exe --serial SERIAL --json`. Stream Doctor accepts local fixtures or a URL through stdin and never prints the stream URL.

## Develop

When the PC companion prints a room-scoped `/studio?room=...` link, Playlist Studio can import an M3U file or try a browser-local M3U URL, then explicitly load or publish sanitized catalog metadata. Some providers block browser URL requests with CORS; in that case download the M3U file and choose it instead. Playback URLs remain local to the browser and are never sent to the companion.

Cloud planning is documented in `docs/Cloud-Evaluation.md`; no cloud account or paid service is required for local playback.
Open this directory in Codex and give it the task in CODEX-HANDOFF.md. The initial Git commit contains the runnable web prototype. The native Android TV application is the first implementation milestone. The roadmap is in docs/Build-Plan.md.

The Android build also produces a dedicated `androidTv` variant (`assembleAndroidTv`) with a TV-only application ID and required Leanback feature declaration. It shares the tested Media3 and data contracts with the Shield build; physical Android TV/Google TV D-pad, playback, and device acceptance remain separate gates.

The approved Cloud and Playlist Studio foundation is documented in docs/Architecture.md, with ordered work and acceptance gates in docs/Backlog.md. Cloud remains optional for ordinary local playback.

Developer tools, installation status, diagnostic boundaries, and integration gates are documented in docs/Developer-Toolkit.md.

Run the local release gate with `py prototype/RegressionRunner.py --adb path/to/adb.exe --json`. With a connected Shield, this includes the five-cycle remote journey; GitHub Actions runs the redacted fixture suite and Android build from `.github/workflows/regression.yml`.
