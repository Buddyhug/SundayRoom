# Android mobile alpha

The dedicated mobile debug artifact is `app/build/outputs/apk/mobile/app-mobile.apk` with package `com.sundayroom.app.mobile`. It shares the portable local-first models and the Media3 playback boundary with Shield/Android TV, but it is a separate installable target.

## Build

From the repository root on Windows:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
.\gradlew.bat :app:testDebugUnitTest :app:testAndroidTvUnitTest :app:assembleDebug :app:assembleMobile :app:assembleAndroidTv --offline --console=plain --max-workers=1 '-Pkotlin.compiler.execution.strategy=in-process'
```

The mobile APK is at `app\build\outputs\apk\mobile\app-mobile.apk`. Install it with:

```powershell
$adb = "$env:USERPROFILE\platform-tools\adb.exe"
& $adb devices -l
& $adb install -r app\build\outputs\apk\mobile\app-mobile.apk
```

The mobile package is `com.sundayroom.app.mobile`. On Windows, use the full
`$adb` path above when Platform-Tools is not on `PATH`. For a running emulator,
target it explicitly with `& $adb -s emulator-5554 ...`; do not accidentally
install the mobile package on the physical Shield.

The TV artifact is `app\build\outputs\apk\androidTv\app-androidTv.apk` with
package `com.sundayroom.app.tv`. Install the dedicated TV target with:

```powershell
& $adb -s <shield-serial> install -r app\build\outputs\apk\androidTv\app-androidTv.apk
& $adb -s <shield-serial> shell monkey -p com.sundayroom.app.tv 1
```

The default Shield debug artifact remains `app\build\outputs\apk\debug\app-debug.apk`
with package `com.sundayroom.app`.

## Acceptance

Use an authorized test stream or the bundled fixtures only. Do not paste provider credentials into logs or issue trackers.

- Launch the mobile package and confirm the Game Day screen loads without cloud access.
- Select a channel and verify playback starts through the single Media3 player.
- Open and close the guide without selecting a program; confirm playback does not retune.
- Select another channel once; confirm the existing player changes source without a second provider connection.
- Exercise touch navigation and system Back from Game Day, guide, settings, and playback; Android 13+ uses the same screen-stack callback as legacy Back, so returning from playback never creates a second player or provider connection.
- Rotate or resize the device if supported; confirm the current stream and caption state remain available.
- From a playing movie or series screen, background the app and confirm Android PiP keeps the existing Media3 player, captions, and current position; return to the app and confirm the normal navigation bar returns without a second prepare or provider connection.

The mobile target remains partial until these checks pass on a physical phone or tablet. The mobile-only manifest permits rotation, resizing, and PiP while the Shield/TV variants remain landscape; Game Day and Expanded stack their broadcast and matchup content, and the mobile navigation row scrolls horizontally so every destination remains reachable on narrow screens. Android 13+ system Back is routed through the same screen stack and unregistered during teardown. PiP is entered only for active mobile media playback using the existing player. The current CI contract proves package identity, launcher presence, optional TV compatibility, mobile layout/navigation/Back/rotation/resize/PiP configuration, and APK inspectability. It does not claim touch or device acceptance.
