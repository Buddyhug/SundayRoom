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
adb install -r app\build\outputs\apk\mobile\app-mobile.apk
```

## Acceptance

Use an authorized test stream or the bundled fixtures only. Do not paste provider credentials into logs or issue trackers.

- Launch the mobile package and confirm the Game Day screen loads without cloud access.
- Select a channel and verify playback starts through the single Media3 player.
- Open and close the guide without selecting a program; confirm playback does not retune.
- Select another channel once; confirm the existing player changes source without a second provider connection.
- Exercise touch navigation and system Back from Game Day, guide, settings, and playback.
- Rotate or resize the device if supported; confirm the current stream and caption state remain available.
- If PiP is enabled in a future build, verify entering and leaving PiP does not create another player.

The mobile target remains partial until these checks pass on a physical phone or tablet. The current CI contract proves package identity, launcher presence, optional TV compatibility, and APK inspectability; it does not claim touch or device acceptance.
