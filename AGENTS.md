# Swift Launcher Pro collaboration

Base all work on `swift-launcher-pro` and open separate PRs against it. Keep `main` and `swift-launcher` intact. Read [PROJECT_REQUIREMENTS.md](PROJECT_REQUIREMENTS.md) before changing contracts.

## Ownership

* Codex works on `codex-core` and owns `swift/app/src/main/java/org/swiftlauncher/core/`, the manifest, build scripts, checks, workflow, core tests and these integration notes.
* Google Antigravity works on `antigravity-ui` and owns production Java views and activities in `org.swiftlauncher.ui`, XML layouts, drawables, themes, car assets, Canvas gauge, player, drawer, settings, visual tests and design review.
* `org.swiftlauncher.host` and `res/layout/core_host.xml` form a replaceable, executable integration fixture for the core PR. Antigravity can build production screens independently. Coordinate the manifest switch with Codex, port the device smoke test to the production entry point and remove the fixture together. Never merge two HOME activities. The unchanged WebView prototype is archived outside the module.
* Share interface changes in the PR before modifying another owner's paths. Keep the app native, dependency-free at runtime and API 26 safe. No secrets, keystores, APKs, generated build directories or reference screenshots as UI assets.

## Shared Java contracts

Use the Activity main thread except where marked. Construct controllers once per host. Keep Android View references out of core.

| Interface | Consumer responsibilities |
| --- | --- |
| Gps.Listener | Call start(false) for km/h while visible with precise permission. Stop when hidden. onSpeed supplies integer speed, unit flag and status. A negative speed means unknown. Draw a dash and never invent zero. Pass onFix to Weather.fix. Pass speed to Apps.motion. |
| Maps | Check installed, advertised, enabled and isInMultiWindowMode. Render navigation first, measure the right 70% in screen pixels and pass its Rect with Mode.WINDOW. Ask before every attempt. An empty destination opens Maps. Otherwise pass the raw address. A true return only confirms dispatch. Offer explicitly labeled EXTERNAL or ADJACENT in an existing split. |
| Sessions.Listener | Start with the flattened preferred music component. Stop in onStop so visible multi-window playback survives pause. changed provides nullable MediaMetadata, PlaybackState and access status. Bind description artwork, title and artist. Interpolate position only while playing. Use command with framework action constants and seek time in ms. Only show custom actions the session exposes. |
| Audio | Bind the music stream to 0..max. change(-1) toggles mute. Refresh on focus and hardware volume changes. Respect fixed volume. |
| Apps | Call installed on a worker and render Entry.info icons and names. Favorites sort first. Pass flattened component IDs to launch and Preferences. Use shortcut for the five assignable slots and check false results. |
| Access | Request precise and coarse together only on user action. Recheck grants on resume, offer appSettings and mediaSettings. Never read notification content. |
| Preferences | Private SharedPreferences. Key.HOME holds an address, CAR a persisted document URI, ACCENT a hex color, LOCATION a lat,lon pair or empty for GPS. Other keys are flattened components. Option controls opt-in weather, night and smoothing. Release the URI and clear Weather on reset. |
| Weather.Listener | Start only after consent, with a validated fixed pair or empty for GPS. update supplies nullable Report and cache flag. Show location, fetch time, Celsius, condition, US AQI and source. Negative AQI is unknown. Stop on hide and close on destroy. |

## Merge checks

From swift run `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`, `bash verify.sh` and `./gradlew connectedDebugAndroidTest` on a disposable API 26 emulator. Check launcher role recovery, consent denial and revocation, offline use and native Maps window behavior on the stereo while parked. Record actual results and screenshots separately from unverified capabilities.
