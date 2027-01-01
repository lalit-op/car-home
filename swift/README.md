# Swift Launcher Pro

Native Android 8+ launcher for a landscape stereo. This branch ships a functional core integration host pending Antigravity's production design. The old WebView activity is archived under prototype and excluded from the app.

## Build and install

Use JDK 17, Android SDK platform 35 and build tools 35.0.0. Set ANDROID_HOME. From swift run the following.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
bash verify.sh
./gradlew connectedDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run connected tests on a disposable API 26 emulator. The test runner uninstalls the package. Use the debug APK for installation. Keep the old launcher available and test while parked before choosing a new Home default. Changing debug signing keys may require uninstalling the earlier build, which deletes its local data. The release APK is unsigned locally. On trusted integration builds the workflow signs a copy when SWIFT_KEYSTORE_BASE64, SWIFT_STORE_PASSWORD, SWIFT_KEY_ALIAS and SWIFT_KEY_PASSWORD are configured as GitHub Secrets. Never commit them.

Tap the GPS status for precise location, the player title for notification access, the weather card for consent and a GPS or fixed location, and the car slot to pick a local document. Hold shortcuts to reassign them. Hold an app in All Apps to favorite it. OEM radio and Android Auto need launchable apps. Video gating covers the Videos control, the assigned activity and YouTube while speed is known positive. It cannot control other apps or identify all video content.

Weather uses the [Open-Meteo personal non-commercial API](https://open-meteo.com/en/terms) and [CAMS air quality](https://open-meteo.com/en/docs/air-quality-api) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). GPS coordinates are rounded to two decimals. Fixed coordinates are sent as entered. The last report stays in private local storage and is labeled with its fetch time. Disable weather to clear the cache. A destination goes only to the Google Maps package on navigation. Notification access is powerful. Swift uses it to discover media sessions and does not collect notifications. Reset clears preferences, artwork document access and cache. Revoke Android grants in system settings separately.

## Google Maps on Oreo

The native launcher stays behind a separate Maps task. [ActivityOptions.setLaunchBounds](https://developer.android.com/reference/android/app/ActivityOptions#setLaunchBounds(android.graphics.Rect)) requests the measured right panel. Oreo [ActivityStarter](https://android.googlesource.com/platform/frameworks/base/+/android-8.0.0_r1/services/core/java/com/android/server/am/ActivityStarter.java#2264) checks resizability. [ActivityStackSupervisor](https://android.googlesource.com/platform/frameworks/base/+/android-8.0.0_r1/services/core/java/com/android/server/am/ActivityStackSupervisor.java#2167) checks window support. Android, OEM policy, existing task state, minimum dimensions and title bars can change the outcome. The launcher cannot guarantee containment or inspect navigation data. Maps handles its own permissions, traffic, voice, ETA and routing.

While parked, inspect Settings → Google Maps compatibility. Verify Maps opens independently. Close its task from Recents. On a trusted ADB computer record the original values and check support.

```sh
adb shell pm list features | grep freeform
adb shell settings get global enable_freeform_support
adb shell settings get global force_resizable_activities
adb shell dumpsys activity activities
```

If permitted by the OEM, optionally enable these device-wide developer settings. They can affect other apps. No root is required on standard Android. Some stereos block ADB or omit multi-window entirely.

```sh
adb shell settings put global enable_freeform_support 1
adb shell settings put global force_resizable_activities 1
adb reboot
```

Relaunch Swift, select Google Maps and consent to the window attempt. Check the left player remains visible and interactive. Inspect task bounds with dumpsys and repeat with Maps already running and with Navigate home. A true setting alone is inconclusive. If ignored, return using system Home or Back. Use split screen from Recents if allowed for this launcher, then choose Adjacent, or choose External Maps. Neither guarantees a 70/30 split. Restore each original setting with settings put global KEY ORIGINAL_VALUE, or settings delete global KEY for a previous null, reboot and disable debugging.

## Reference review

These snapshots were accessible during implementation. API eligibility is based on the app module's declared minimum, without running the reference apps. The implementation was written independently. No source or assets were imported from them.

| Repository and revision | License reviewed | API 26 eligibility and observation |
| --- | --- | --- |
| [Kesh-2k/kesh-car-launcher](https://github.com/Kesh-2k/kesh-car-launcher/tree/53ac35d) | MIT | min 24, eligible. Home.java uses GPS updates and active session listeners. |
| [farmerbb/Taskbar](https://github.com/farmerbb/Taskbar/tree/e2a00b9) | Apache 2.0 and NOTICE | min 21, eligible. U.java and InvisibleActivityFreeform use workspace setup and version-specific hidden stack APIs. Swift uses public bounds and capability checks. |
| [Ermond16/Car-SplitScreen-Launcher](https://github.com/Ermond16/Car-SplitScreen-Launcher/tree/d9cbecf) | No repository license found, no reuse assumed | min 28, incompatible. WindowController combines bounds with reflection. |
| [mrtanmaypandey/car-home](https://github.com/mrtanmaypandey/car-home/tree/d6ee13d) | PolyForm Strict 1.0.0 with extra permission for official unchanged app | min 21, eligible. DriveService and Media handle GPS and session callbacks. |
| [1abdulaziz/car-launcher](https://github.com/1abdulaziz/car-launcher/tree/83882df) | No repository license found, no reuse assumed | main app min 31, incompatible. LiveWindow uses hidden windowing mode. The helper's lower minimum does not apply to the app. |
| [deviloufr-ai/Dashwheel](https://github.com/deviloufr-ai/Dashwheel/tree/778089b) | Custom restrictive Dashwheel license | app min 28, incompatible. CarMediaController connects active sessions to Compose state. |
