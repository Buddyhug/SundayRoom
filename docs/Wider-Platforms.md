# Wider platform evaluation

This is the `ADV-02` compatibility checkpoint. It records implementation decisions for Fire TV and macOS after the shared contracts and capability matrix stabilized. It does not claim a Fire TV or macOS build, store submission, or physical-device acceptance.

## Fire TV

Use the existing Android TV/Media3 client as the starting point rather than creating a second playback stack. Fire OS is Android-based and supports Android apps, but the target must be tested against Amazon hardware and must not assume Google-only services.

- Reuse the `androidTv` variant, Media3 player ownership, guide no-retune contract, and local-first repositories.
- Detect Fire TV with the `amazon.hardware.fire_tv` feature when device-specific behavior is required; keep a safe Android TV fallback.
- Keep the Leanback surface limited to APIs supported by Fire TV and retain the D-pad focus contract.
- Validate sideloaded APK install, launcher visibility, remote focus, authorized HLS playback, guide browsing, Select retune, Back restoration, captions, and companion/cloud outage behavior with ADB.
- Treat Amazon Appstore packaging, device targeting, content policy, and any Amazon-specific services as distribution gates, not playback dependencies.

## macOS

Use an independent native SwiftUI/macOS client that shares portable models, rules, sync contracts, and credential policy with the existing targets. Do not turn the Apple clients into a cross-platform shared UI layer.

- Use AVFoundation `AVPlayer` with macOS AVKit `AVPlayerView` and retain one player owner through Game Day, guide, and expanded playback transitions.
- Reuse the no-retune guide contract, local M3U/XMLTV imports, caption selection boundary, household/profile semantics, and bounded Siri/App Intent boundary where supported.
- Keep provider credentials and authorized playback URLs in the runtime-local provider session; never place them in cloud payloads, diagnostics, or shared model records.
- Create a dedicated macOS target only when a Mac with Xcode is available for native compilation, simulator checks, signing, and playback validation.

## Acceptance gate

`ADV-02` remains partial until Fire TV ADB acceptance and a native macOS Xcode build pass. Neither platform is advertised as currently supported by the runtime capability matrix. The next implementation checkpoint is the macOS target scaffold after the Apple runner is available; Fire TV validation can reuse the Android TV APK.

Official references:

- [Amazon Fire OS overview](https://developer.amazon.com/docs/fire-tv/fire-os-overview)
- [Fire TV differences from Android TV](https://developer.amazon.com/docs/fire-tv/differences-from-android-tv-development)
- [Apple AVPlayer documentation](https://developer.apple.com/documentation/avfoundation/avplayer)
