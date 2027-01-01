# Swift Launcher Pro acceptance criteria

This is the integration checklist for Codex and Google Antigravity. Ownership and controller contracts are in [AGENTS.md](AGENTS.md). A criterion needs observed evidence before sign-off.

## Platform

* On an aftermarket Wi-Fi Suzuki Swift stereo running Android 8.0, install a signed APK smaller than 2,000,000 bytes. Select it as HOME and restore the previous launcher through Android settings. Exercise cold start and low-memory recreation.
* Use native Java, XML and Canvas, immersive landscape, event-driven updates and scoped permissions. No WebView dashboard, ads, subscriptions, mandatory root, paid API keys, Flutter or React Native.
* Verify 800×480, 1024×600, 1280×720 and 1920×1080. Antigravity reviews touch targets, clipping, artwork clarity and smoothness against the supplied dark navy and neon-blue design. Omit the upper branding/status bar. No static screenshot background.

## Dashboard

* Left shows active MediaSession album art, title, artist, elapsed progress, seek, previous, play/pause, next and supported shuffle/repeat. Verify player changes, permission denial, session loss and playback while Maps is focused.
* Provide Videos, Music, Radio, Bluetooth, Android Auto and All Apps. Verify component reassignment, missing apps and hardware, actual icons, alphabetical search and favorite persistence. Restrict video shortcuts during reliable detected movement.
* Center shows clock and date plus a stationary high-resolution silver/white Swift image fully clear of the gauge markings. Use 0–200 km/h with no needle, pivot or knob. At 0 the entire arc is blue. At 50 and 80 red covers 25% and 40% respectively. Red retreats when decelerating. Smooth only the rendering. Test real LocationManager speed, poor accuracy, stale readings, provider disabled and GPS recovery. No fabricated telemetry.
* Right provides Google Maps, navigate home, editable home address and weather with location, condition icon, temperature, US AQI category/value and timestamp. Verify offline cache, partial data, clear/reset, attribution and personal-use eligibility.
* Bottom provides Drive Safe, music stream volume and mute, phone, assistant and settings. Verify physical volume keys and OEM restrictions.

## Priority navigation

Show a dedicated 30% column with time, date, album art, track, artist, progress, transports and Home. Request the actual Google Maps task in the right 70%. Verify touch, search, recenter, zoom, location, traffic, guidance, voice and available ETA/distance in Maps. Check both fresh launch and task reuse. No fake maps, scraping, other providers or paid SDK. Never claim actual containment from successful intent dispatch. Warn about firmware overrides first. When unsupported show diagnostics, optional ADB setup, native split where available and explicitly labeled external launch. Test Home and Back with the actual task focused.

## Configuration and delivery

* Settings cover default home, image picker, theme, accent, day/night, GPS diagnostics, smoothing, player choice, notification access, home destination, weather location, windowing support and setup, reset, version and licenses.
* Codex maintains Gradle, GitHub Actions, debug and release builds, tests, lint, minimum SDK, signature and size checks, and APK artifacts. Production signing is optional and secrets stay outside Git. Antigravity performs visual acceptance and review.
* Deliver source, installable debug or signed release, exact bytes, commit and PR, test results, real screenshots and limitations. Test on the parked target before declaring Maps or OEM functionality verified.
