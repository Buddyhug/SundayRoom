# Sunday Room for iPhone and iPad

This is the independent native iOS/iPadOS client slice. It opens on a labeled fixture Game Day matchup, keeps a single `AVPlayer` through the card and expanded player, and lets users browse the guide without retuning. Selecting an assigned channel is the only guide action that changes playback.

The target accepts HTTPS M3U and XMLTV URLs in memory, rejects embedded credentials and insecure URLs, bounds imports, and applies guide metadata without changing the playing item. Native AVPlayer legible tracks can be selected from the Audio & captions sheet without a retune. Scores are labeled sample fixtures until an approved fantasy provider is connected.

On a Mac with Xcode and XcodeGen, or through the GitHub-hosted `macos-15` workflow (override it with the repository Actions variable `SUNDAYROOM_APPLE_RUNNER` when an authorized self-hosted Mac is preferred):

```bash
cd apple-mobile
xcodegen generate
xcodebuild -project SundayRoomMobile.xcodeproj -scheme SundayRoomMobile -destination 'generic/platform=iOS Simulator' -configuration Debug CODE_SIGNING_ALLOWED=NO build-for-testing
```

Physical iPhone/iPad playback, signing, privacy review, interruption recovery, and TestFlight remain acceptance gates. Do not add provider credentials or signed playback URLs to this project.
