# Apple mobile client boundary

SundayRoom treats iPhone and iPad as an independent native client. This document defines the implementation boundary without claiming that an iOS build has been produced on Windows.

## Contract

- Use Swift and AVFoundation/AVPlayer for native playback; do not share a UI layer with Android or Apple TV.
- Reuse platform-independent content IDs, playlist rules, profile semantics, local-first repositories, sync envelopes, and credential policy.
- Keep live playback local to the device. Cloud services may synchronize metadata and preferences, but never relay provider streams.
- Use native touch, Dynamic Type, VoiceOver, captions, audio-track selection, background policy, and optional Handoff/AirPlay capabilities.
- Keep the same provider/session boundary: browsing, guide selection, and metadata refresh must not restart the active player unless the user explicitly selects a new channel.

## Acceptance checklist

The Apple mobile target remains open until all of the following are verified on an iPhone and iPad with Xcode on macOS:

- [ ] Native Swift project builds for supported iOS and iPadOS deployment targets.
- [ ] Game Day opens from local fixtures without cloud access and plays an authorized HTTPS test stream.
- [ ] Guide browsing does not retune; selecting a different channel changes playback exactly once.
- [ ] Back/navigation returns to the matchup surface without an avoidable player restart or provider reconnect.
- [ ] Touch, Dynamic Type, VoiceOver, portrait/landscape, captions, audio selection, and interruption recovery pass on both form factors.
- [ ] Profile isolation, watch progress, reset semantics, and offline recovery conform to the shared fixtures.
- [ ] Signing, privacy declarations, entitlement review, and TestFlight preflight pass without credentials in source control or logs.

## Required external gate

Native implementation and device acceptance require a Mac with Xcode, the iOS/iPadOS SDKs, Apple signing access, and authorized test streams. Until that environment is available, Windows validation is limited to the shared contract and documentation checks; no Apple mobile binary is claimed.
