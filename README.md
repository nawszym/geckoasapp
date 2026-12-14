<div align="center">

<img src="docs/icon.png" alt="GeckoAsApp logo" width="128" />

# GeckoAsApp

**Turn any website into a standalone Android app · Mozilla GeckoView · Containers · Firefox Add-ons · Zero GMS**

Run websites as independent, native-feeling Android apps with isolated cookie containers, full Firefox WebExtensions support, live page zoom, per-app CSS/JS injection, smart external link routing, and Material 3 Expressive UI — built on **Mozilla GeckoView** with **microG FIDO** instead of proprietary Google Play Services.

[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![GeckoView](https://img.shields.io/badge/Mozilla-GeckoView%20162-FF7139?logo=firefox&logoColor=white)](https://mozilla.github.io/geckoview/)
[![Android](https://img.shields.io/badge/Android-12%2B%20(arm64--v8a)-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![GMS Free](https://img.shields.io/badge/Google%20Play%20Services-None%20(microG%20FIDO)-1F6F4A)](https://microg.org/)

</div>

---

## What GeckoAsApp is

Most Android web-app wrappers rely on the system Chrome WebView: no real add-ons, shared global cookies, and mobile-first quirks on tablets. **GeckoAsApp** uses **Mozilla GeckoView** as its rendering engine instead.

Every web app you create launches as its own document task in Android Recents with its own title, icon, and home screen shortcut. Toolbars stay hidden by default so sites actually feel like native apps, with a subtle button in the bottom-right corner whenever you need navigation, zoom, add-ons, or find-in-page.

No proprietary Google Play Services library ships in the APK — GeckoView's FIDO2 client dependency is replaced with Apache-2.0 **microG FIDO**.

## Highlights

| | |
|---|---|
| **Containers & isolation** | Group web apps into color-coded containers (`GeckoSession` `contextId`) to share logins across related sites, give an individual app completely isolated storage, or create private containers. Site data can be cleared per container or automatically on removal. |
| **Firefox add-ons (WebExtensions)** | Install signed `.xpi` files locally or paste any `addons.mozilla.org` listing URL (resolved automatically via the AMO v5 API). Configure add-on options directly from **Settings & data**, or trigger `browserAction` / `pageAction` popups and view live badges inside any web app. |
| **App-first UI & live page zoom** | Top and bottom toolbars start hidden so content fills the screen. Scale any web app from **50% to 200%** (in 5% steps or quick presets) live without reloading via a native WebExtension port, remembered per app with a global default for new apps. |
| **Smart external link routing** | Keeps OAuth/sign-in flows and same-service domains inside the app while routing external links to matching installed native apps (YouTube, Twitch, Reddit, Discord, Spotify, etc.) or your system browser. |
| **Per-app CSS & JavaScript** | Inject custom CSS and JavaScript into any web app via the bundled `GeckoAsApp Site Tweaks` WebExtension, editable live without leaving the app. |
| **Custom icons & shortcuts** | Automatically fetches and crops `apple-touch-icon`, `rel=icon`, `og:image`, or `favicon.ico` to 256 px PNGs, or lets you pick any image from your device. Pin apps to the home screen with automatic shortcut updates. |
| **Self-contained JSON backup** | Export every container, web app (with icons inlined as base64), and add-on record into a single JSON file. Restoring on a new device also surfaces one-tap reinstall cards for add-ons from AMO. |
| **Tablet-ready & localized** | Adaptive phone/tablet dashboard layout (`LazyVerticalStaggeredGrid`), container filtering, sorting (custom / recently used / A–Z), `ACTION_SEND` share target, Light/Dark/System themes with Material You dynamic colors, and full **English** and **Polish** localization. |

## Keyboard shortcuts

When using a physical keyboard inside a web app:

| Shortcut | Action |
| --- | --- |
| `Ctrl + R` / `F5` | Reload (`Shift` to bypass cache) |
| `Alt + ←` / `Ctrl + [` | Back |
| `Alt + →` / `Ctrl + ]` | Forward |
| `Ctrl + F` | Find in page |
| `Ctrl + +` / `Ctrl + -` / `Ctrl + 0` | Zoom in / Zoom out / Reset zoom to 100% |
| `F11` / `Ctrl + Shift + F` | Toggle top & bottom toolbars |
| `Esc` | Close find bar / close popup / exit fullscreen / stop loading |

## Architecture

| Path | Responsibility |
| --- | --- |
| `app/src/main/java/com/anyweb/gecko/data/db/` | Room database (`AnyWebDatabase` v3 with migrations), entities (`ContainerEntity`, `WebAppEntity`, `ExtensionEntity`), DAOs |
| `app/src/main/java/com/anyweb/gecko/data/prefs/` | `AppPreferences` backed by Jetpack DataStore (theme, Material You, default User-Agent, default zoom, dashboard sort) |
| `app/src/main/java/com/anyweb/gecko/data/backup/` | `BackupManager` — single-file JSON export/import with base64 icons and orphan cleanup |
| `app/src/main/java/com/anyweb/gecko/engine/` | `GeckoRuntimeManager`, `AddonManager` (AMO v5 resolver & install), `AddonActionController` (`ActionDelegate`/`TabDelegate`), `ExtensionManager` (bundled injector + live zoom port), `Downloader`, `ShortcutHelper` |
| `app/src/main/java/com/anyweb/gecko/webapp/` | `WebAppActivity`, `WebAppScreen`, `GeckoPrompts` (Material 3 dialogs & document pickers), `AddonsBottomSheet`, `FindInPageBar` |
| `app/src/main/java/com/anyweb/gecko/ui/` | `DashboardScreen` (adaptive grid, search, container filters, sorting), `WebAppEditorSheet`, `ManageScreen` (appearance, defaults, containers, backup, add-ons & embedded add-on options) |
| `app/src/main/java/com/anyweb/gecko/util/` | `ExternalLinkRouter`, `IconFetcher`, `UrlNormalizer` |
| `app/src/main/assets/extensions/injector/` | Bundled WebExtension for per-app CSS/JS injection and live CSS zoom |

## Requirements

- **Android 12+** (`minSdk 31`), `arm64-v8a`
- **JDK 17+** and **Android SDK** (set `sdk.dir` in `local.properties`)

## Building & Testing

```bash
# Run unit tests (JUnit 4 + Robolectric)
./gradlew :app:testDebugUnitTest

# Build and install Debug APK via ADB
./gradlew :app:installDebug

# Build R8-minified Release APK signed with the debug keystore (for local testing)
./gradlew :app:assembleRelease -PuseDebugSigning
```

For production release signing, create `keystore.properties` in the project root (gitignored):

```properties
storeFile=path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```
