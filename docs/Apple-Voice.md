# Apple voice-control boundary

SundayRoom voice control is an optional native Apple client capability, not a subtitle or playback service. Apple App Intents and Siri Shortcuts may control local app state while playback remains owned by the native AVPlayer session.

The current source slice defines Open Game Day, Pause Sunday Room, and Show Sunday Room Guide intents for both tvOS and iOS/iPadOS. Each intent uses an immediate foreground mode and posts only a bounded local command notification; it does not accept a channel, profile, URL, credential, token, or stream identifier.

## Safe command boundary

- Expose only bounded commands such as open Game Day, resume playback, pause, show the guide, and select a known local channel.
- Resolve channel and profile identifiers from local state; never place provider URLs, credentials, tokens, or raw stream addresses in intent parameters or spoken responses.
- Guide browsing and voice queries must not retune the current channel. Only an explicit select/tune intent may request a new item.
- A command failure must leave the current player and provider connection untouched.
- Siri is not a caption translation backend. Caption selection uses native AVFoundation tracks and explicit user controls.

## Acceptance gate

Native App Intent compilation, privacy review, Siri authorization, and physical Apple TV/iPhone/iPad testing require macOS/Xcode and Apple signing access. Windows regression validates the redacted source contract only.
