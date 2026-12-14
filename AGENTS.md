# SundayRoom agent instructions

- Keep the NVIDIA Shield and Android TV milestone first. Do not change the single Media3 player, remote-focus behavior, or provider connection lifecycle without focused tests.
- Keep portable models, rules, repository interfaces, and sync contracts free of Android UI and Media3 types so Apple and web clients remain possible.
- Cloud connectivity must never be required for ordinary local playback, guide browsing, or caption playback.
- Never persist or log provider passwords, access tokens, raw authorized stream URLs, or unredacted provider requests. Use fixtures and explicitly authorized test streams.
- Treat FFmpeg, FFprobe, ADB, and UI automation as development diagnostics only; redact URLs and credentials from reports.
- Prefer embedded captions, local/open-source processing, and provider APIs before optional paid AI services. AI caption translation is opt-in and must not block playback.
- Keep API keys, OAuth tokens, DSNs, and service-role credentials outside source control and outside APK resources.
- Validate focused changes with `./gradlew.bat :app:testDebugUnitTest`; build the Shield artifact with `./gradlew.bat :app:assembleDebug`.
- Keep `docs/Architecture.md`, `docs/Backlog.md`, `docs/Build-Plan.md`, and `docs/Developer-Toolkit.md` synchronized when sequencing architecture or integrations.
