# Apple mobile client boundary

SundayRoom treats iPhone and iPad as an independent native client. The first native SwiftUI/AVPlayer target is in `apple-mobile/`; Windows validates its credential-safe source contract while the Mac workflow performs the authoritative Xcode build.

## Contract

- Use Swift and AVFoundation/AVPlayer for native playback; do not share a UI layer with Android or Apple TV.
- Reuse platform-independent content IDs, playlist rules, profile semantics, local-first repositories, sync envelopes, and credential policy.
- Keep live playback local to the device. Cloud services may synchronize metadata and preferences, but never relay provider streams.
- Use native touch, Dynamic Type, VoiceOver, captions, audio-track selection, background policy, and optional Handoff/AirPlay capabilities.
- Keep the same provider/session boundary: browsing, guide selection, and metadata refresh must not restart the active player unless the user explicitly selects a new channel.
- The current local slice includes a fixture Game Day, one AVPlayer owner, no-retune guide selection, HTTPS M3U/XMLTV imports, expanded matchup playback, native AVPlayer caption-track selection, and the shared team-theme catalog with Classic as the default. Imported URLs and stream addresses remain session-only.

## Acceptance checklist

The Apple mobile target remains open until all of the following are verified on an iPhone and iPad with Xcode on macOS:

- [ ] Native Swift project build is pending the hosted Xcode simulator workflow; the current run is queued on the self-hosted Mac runner.
- [ ] Game Day opens from local fixtures without cloud access and plays an authorized HTTPS test stream.
- [ ] Guide browsing does not retune; selecting a different channel changes playback exactly once.
- [ ] Back/navigation returns to the matchup surface without an avoidable player restart or provider reconnect.
- [ ] Touch, Dynamic Type, VoiceOver, portrait/landscape, captions, audio selection, and interruption recovery pass on both form factors.
- [ ] Profile isolation, watch progress, reset semantics, and offline recovery conform to the shared fixtures.
- [ ] Signing, privacy declarations, entitlement review, and TestFlight preflight pass without credentials in source control or logs.

## Required external gate

Native device acceptance still requires a Mac with Xcode, Apple signing access, an iPhone and iPad, and authorized test streams. The repository does not claim a signed Apple mobile binary or physical-device acceptance until those checks pass.
