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
