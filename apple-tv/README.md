# Sunday Room for Apple TV

This is the first independent tvOS client slice. It opens on a clearly labeled sample Game Day matchup and guide. The three sample guide rows have no streams. Select a row and assign an authorized HTTPS stream, or add a named channel to the session playlist. Channel names and stream addresses remain in memory for the current app session.

Remote focus and guide browsing leave the playing stream alone. Selecting a channel with an assigned stream tunes it explicitly. An unassigned channel leaves the previous stream playing and prompts for a URL. The same AVPlayer stays in use when expanding video and returning to the Game Day card. Stop releases its current item.

The native tvOS target is described in `project.yml` for XcodeGen. On a Mac with full Xcode, the tvOS platform, and XcodeGen installed, run:

```bash
cd apple-tv
xcodegen generate
xcodebuild -project SundayRoomTV.xcodeproj -scheme SundayRoomTV -sdk appletvsimulator -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

The `SundayRoomTVTests` target covers HTTPS address validation and guide selection without unintended retuning. CI builds and runs these tests in an Apple TV simulator. Device playback and remote-focus behavior still require manual checks with an explicitly authorized stream.

Open `SundayRoomTV.xcodeproj` in Xcode and choose an Apple TV simulator to run it. For a physical Apple TV, pair the device in Xcode, select an Apple development team, and build the same scheme to the device. Do not add provider credentials or signed playback URLs to the project. This slice has no M3U/XMLTV import, provider account integration, sync, or real fantasy scores yet.
