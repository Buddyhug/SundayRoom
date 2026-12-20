# TestFlight for Sunday Room TV

TestFlight distribution requires full Xcode on the Mac, an Apple Developer Program membership, an App Store Connect app record, and signing access for the `com.sundayroom.tv` bundle identifier. Keep the team ID, certificates, provisioning profiles, API keys, and private keys out of this repository.

## One-time App Store Connect setup

1. In Certificates, Identifiers & Profiles, register the App ID `com.sundayroom.tv` for tvOS.
2. In App Store Connect, create a tvOS app using the same bundle ID.
3. Add the app icon, age rating, privacy answers, and required product metadata.
4. Add internal testers under TestFlight. External testers require beta review.

## Upload from Xcode

On the Mac:

```bash
cd path/to/SundayRoom/apple-tv
xcodegen generate
open SundayRoomTV.xcodeproj
```

For a repeatable credential-safe preflight, run this from the repository root on the Mac:

```bash
chmod +x apple-tv/testflight-preflight.sh
./apple-tv/testflight-preflight.sh
```

The script checks Xcode and the tvOS SDK, regenerates the project, builds the simulator test bundle, runs tests on an available Apple TV simulator, and never prints provider credentials or API key values. If no simulator runtime is installed, install one or explicitly use `--allow-no-simulator`. After signing is configured, `--archive` creates a Release archive. `--export` additionally requires `SUNDAYROOM_EXPORT_OPTIONS_PLIST` and exports an existing/new archive; upload remains an explicit Xcode Organizer step.

In Xcode, select the `SundayRoomTV` target and set the Apple development team under Signing & Capabilities. Set a marketing version and a new build number. Choose **Any tvOS Device (arm64)**, then use Product → Archive. In Organizer choose **Distribute App**, select **App Store Connect**, and upload the archive.

After Apple processes the build, add it to an internal or external TestFlight group. On the physical Apple TV, install the TestFlight app, sign in with the tester Apple ID, and accept the invitation or public link.

## Manual acceptance checks

- The app opens on the fixture Game Day screen and labels sample scores clearly.
- Select an assigned channel, choose Expand, verify the playing video remains visible beside both labeled sample fantasy teams, then press Menu/Back and confirm the card and selected guide row return without retuning.
- D-pad focus moves through guide rows without changing the current player.
- Selecting an assigned channel changes the same AVPlayer once.
- Back returns from expanded playback to the Game Day card and retains the selected row.
- M3U and XMLTV source URLs are not retained after import and provider credentials are never entered into the app.
- The build is tested on a physical Apple TV before inviting external testers.

The current client has no real fantasy account integration, cloud sync, or provider credential store. TestFlight can distribute this fixture and authorized-stream slice while those features remain in development.
