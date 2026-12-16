# Sunday Room for Apple TV

This is the first independent tvOS client slice. It opens on a clearly labeled sample Game Day matchup and plays a user-supplied HTTPS stream through one AVPlayer. The stream address exists only in memory for the current app session. Browsing the matchup does not start or retune playback. Leaving the player releases the current item.

The native tvOS target is described in `project.yml` for XcodeGen. On a Mac with full Xcode, the tvOS platform, and XcodeGen installed, run:

```bash
cd apple-tv
xcodegen generate
xcodebuild -project SundayRoomTV.xcodeproj -scheme SundayRoomTV -sdk appletvsimulator -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

The `SundayRoomTVTests` target covers HTTPS address validation. Run it in an Apple TV simulator from Xcode's Test action. Device and simulator playback still require manual checks with an explicitly authorized stream.

Open `SundayRoomTV.xcodeproj` in Xcode and choose an Apple TV simulator to run it. For a physical Apple TV, pair the device in Xcode, select an Apple development team, and build the same scheme to the device. Do not add provider credentials or signed playback URLs to the project. This slice has no provider account integration, sync, guide, or real fantasy scores yet.
