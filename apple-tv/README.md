# Sunday Room for Apple TV

This is the first independent tvOS client slice. It opens on a clearly labeled sample Game Day matchup and guide. The three sample guide rows have no streams. Select a row and assign an authorized HTTPS stream, add a named channel, or import an HTTPS M3U playlist. Channel names and stream addresses remain in memory for the current app session.

M3U import accepts up to 1 MB of UTF-8 text and 200 HTTPS channels per import. It does not follow redirects. An import appends channels without changing the selected or playing channel. XMLTV import accepts up to 5 MB and 10,000 programmes, matches programme channel IDs to `tvg-id`, and updates NOW/NEXT labels without changing playback. The app does not retain either source URL after a successful import.

Remote focus and guide browsing leave the playing stream alone. Selecting a channel with an assigned stream tunes it explicitly. An unassigned channel leaves the previous stream playing and prompts for a URL. The same AVPlayer stays in use when expanding video and returning to the Game Day card; the expanded view keeps both labeled sample fantasy teams in a sidebar and Exit returns focus to the selected guide row. Audio & captions selects native AVPlayer legible tracks on the current item without retuning. Stop releases its current item.

The native tvOS target is described in `project.yml` for XcodeGen. On a Mac with full Xcode, the tvOS platform, and XcodeGen installed, run:

```bash
cd apple-tv
xcodegen generate
xcodebuild -project SundayRoomTV.xcodeproj -scheme SundayRoomTV -sdk appletvsimulator -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

The `SundayRoomTVTests` target covers HTTPS address validation, bounded M3U and XMLTV parsing, guide matching, and selection without unintended retuning. CI builds and runs these tests in an Apple TV simulator. Device playback and remote-focus behavior still require manual checks with an explicitly authorized stream.

See [TestFlight.md](TestFlight.md) for the App Store Connect, signing, archive, upload, and physical Apple TV testing flow.

The repeatable preflight is `./apple-tv/testflight-preflight.sh`. Run it on the Mac before opening Organizer; use `--archive` only after the Apple Developer signing team is configured.

The repository Apple TV workflow defaults to the GitHub-hosted `macos-15` runner so simulator builds do not wait indefinitely for a private Mac. To use an authorized self-hosted runner instead, set the repository Actions variable `SUNDAYROOM_APPLE_RUNNER` to that runner's unique label (for example, `tvos`). It verifies Xcode and the tvOS SDK before generating the project and running simulator tests.

Open `SundayRoomTV.xcodeproj` in Xcode and choose an Apple TV simulator to run it. For a physical Apple TV, pair the device in Xcode, select an Apple development team, and build the same scheme to the device. Do not add provider credentials or signed playback URLs to the project. This slice has no provider account integration, sync, or real fantasy scores yet.
