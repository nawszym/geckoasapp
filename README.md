# GeckoAsApp

Android app that turns any website into a standalone, native-feeling web app powered by **Mozilla GeckoView** (with **microG FIDO** instead of proprietary Google Play Services).

## Features
- **Web apps as independent tasks** — each app gets its own icon, Recents entry, and home screen shortcut.
- **Containers & isolated storage** — share cookies and logins across apps in the same container, isolate individual apps, or use private containers; clear site data per container.
- **Firefox add-ons (WebExtensions)** — install `.xpi` files or add-ons from `addons.mozilla.org`, open add-on settings in Settings, or trigger browser/page actions directly inside web apps.
- **Custom CSS & JavaScript** — per-app tweaks injected via a bundled WebExtension.
- **Smart external link routing** — keeps OAuth/login flows inside the session while opening external links in matching native apps or your browser.
- **App-first UI** — toolbars stay hidden by default; quick access to Find in page (`Ctrl+F`), User-Agent switching, Share/Copy link, and live app editing.
- **Backup & restore** — self-contained JSON export/import (containers, apps with icons, and add-on metadata).
- **Material 3 Expressive** — Light/Dark/System themes, Material You dynamic colors, and English/Polish localization.

## Requirements
- Android 12+ (`minSdk 31`), `arm64-v8a`
- JDK 17+ and Android SDK (configured in `local.properties`)

## Building & Testing
```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build and install Debug APK
./gradlew :app:installDebug

# Build minified Release APK (signed with debug key for local testing)
./gradlew :app:assembleRelease -PuseDebugSigning
```
For production signing, create `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.
