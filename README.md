<div align="center">

<img src="docs/icon.png" alt="GeckoAsApp icon" width="112" />

# GeckoAsApp

**A URL goes in. An app comes out.**

[Download the APK · v0.1.0](https://github.com/nawszym/geckoasapp/releases/tag/v0.1.0) &nbsp;·&nbsp; [Releases](https://github.com/nawszym/geckoasapp/releases) &nbsp;·&nbsp; [Build it](#build-it)

</div>

---

GeckoAsApp turns a website into its own Android app: its own recents card, its own launcher icon, its own storage, and a full-screen window with no address bar in the way.

The engine is **Mozilla GeckoView** — the same Gecko that ships in Firefox for Android. That one decision changes everything that follows. Sites get a real browser engine instead of a Chrome WebView, extensions are genuine Firefox `.xpi` add-ons, and cookies can be partitioned the way browsers actually partition them. No Google Play Services is bundled; the single FIDO dependency GeckoView asks for is swapped for microG's Apache-2.0 implementation.

<table>
  <tr>
    <td align="center"><img src="screenshots/03-dashboard-empty.png" width="225" alt="GeckoAsApp dashboard on first run" /><br /><sub>First run. An empty shelf.</sub></td>
    <td align="center"><img src="screenshots/02-new-web-app.png" width="225" alt="New web app editor sheet" /><br /><sub>Everything about an app is set in one sheet.</sub></td>
    <td align="center"><img src="screenshots/01-addons-amo.png" width="225" alt="Installing an add-on from addons.mozilla.org" /><br /><sub>Paste a Mozilla Add-ons link. That is the install.</sub></td>
  </tr>
</table>

## The short version

| | |
| --- | --- |
| **Engine** | GeckoView 162 (`geckoview-arm64-v8a`) |
| **Interface** | Kotlin 2.4.20, Jetpack Compose (BOM 2026.12.00), Material 3 Expressive, Material You dynamic color |
| **Runs on** | Android 12+ (API 31), `arm64-v8a` |
| **Storage** | Room (schema v3) + DataStore; single-file JSON backups |
| **Google inside** | None. `play-services-fido` is excluded and replaced by `org.microg.gms:play-services-fido` |
| **Toolchain** | AGP 9.5.3, Gradle 9.8.2, JDK 17, compile/target SDK 37 |

## What's inside

### `01` Containers that actually separate

Every web app belongs to a container, and each container maps to a Gecko `contextId`. Apps in the same container share logins and cookies; apps in different containers cannot see each other. Toggle **Isolated storage** on an app to give it a private jar of its own, or tick **Private** on a container so site data is never kept after closing. Containers have names and colors, can be cleared without touching the apps inside them, and the last one cannot be deleted by accident.

### `02` Firefox add-ons, installed the lazy way

Install a signed `.xpi` from local storage, or paste any `addons.mozilla.org` listing URL and let the AMO v5 resolver pull the right file. Installed add-ons expose their options right inside **Settings & data**; `browserAction` and `pageAction` popups open in a bottom sheet, and badges stay live. A bundled extension (**Site Tweaks**) is what powers per-app CSS/JS injection and live zoom, through a native port rather than page reloads.

### `03` Per-app CSS, JavaScript, and zoom

Each app has its own CSS and JS injected on every page load — theme fixes, element removals, small usability tweaks. Zoom is per-app from **50% to 200%** in 5% steps, applies instantly without reloading, and new apps inherit a global default from settings. The user agent is selectable per app too: Desktop, Mobile, or Custom.

### `04` Links that know where they belong

Same-service domains and OAuth/sign-in popups stay inside the app so logins do not break. Everything else can be handed to a matching native app (YouTube, Twitch, Reddit, Discord, Spotify, and whichever else claims the link) or to the system browser. External-link routing is a per-app switch with a default for new apps.

### `05` Backups, shortcuts, and recovery

**Back up** exports containers, web apps, icons (base64), and add-on records into one JSON file; **Restore** brings them back and offers one-tap AMO install cards for add-ons that are missing. Icons are fetched and cropped automatically from `apple-touch-icon`, `rel=icon`, `og:image`, or `favicon.ico` — or picked by hand — then pinned as home screen shortcuts with their own titles. If a tab dies or the process is killed, the app comes back to where you were instead of a blank page.

### `06` The rest of the furniture

Downloads with a proper save flow, fullscreen video, file pickers, camera/mic/geolocation prompts, find-in-page, light/dark/system themes, adaptive tablet dashboard with search and container filters, sorting (default, recently used, A–Z), `ACTION_SEND` share target, and English/Polish localization. Toolbars start hidden — a small button in the bottom-right corner brings them back when you need navigation, zoom, add-ons, or find.

## Keyboard shortcuts

Plug in a physical keyboard and the web app behaves like a desktop browser.

| Keys | Action |
| --- | --- |
| `Ctrl+R` / `F5` | Reload (`Shift` bypasses cache) |
| `Alt+←` / `Ctrl+[` | Back |
| `Alt+→` / `Ctrl+]` | Forward |
| `Ctrl+F` | Find in page |
| `Ctrl+=` / `Ctrl+-` / `Ctrl+0` | Zoom in / out / reset to 100% |
| `F11` / `Ctrl+Shift+F` | Toggle top and bottom toolbars |
| `Esc` | Close find bar / popup / exit fullscreen / stop loading |

## Install

Grab [`app-release.apk`](https://github.com/nawszym/geckoasapp/releases/tag/v0.1.0) from the **v0.1.0** release and sideload it. It is signed, R8-minified, resource-shrunk, and built for `arm64-v8a` only. Android 12 or newer is required. Moving from a debug build to this release build changes the signing key, so Android will replace the app and clear its local data — export a backup first if you have apps worth keeping.

## Build it

You need JDK 17 and the Android SDK; point `local.properties` at the SDK (`sdk.dir=...`).

```bash
# Unit tests (JUnit 4 + Robolectric)
./gradlew :app:testDebugUnitTest

# Debug build, installed over ADB
./gradlew :app:installDebug

# Release build, signed with the debug key for local testing
./gradlew :app:assembleRelease -PuseDebugSigning
```

For a real release build, drop a gitignored `keystore.properties` in the project root:

```properties
storeFile=anyweb-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

`./gradlew :app:assembleRelease` then signs with that key. Neither the keystore nor the properties file belongs in version control — both are already ignored.

## Where things live

```text
app/src/main/java/com/anyweb/gecko/
├── data/
│   ├── db/           Room v3: containers, web apps, extensions, DAOs, migrations
│   ├── prefs/        DataStore: theme, dynamic color, default UA, default zoom, sort
│   └── backup/       JSON export/import, base64 icons, orphan cleanup
├── engine/
│   ├── GeckoRuntimeManager.kt
│   ├── AddonManager.kt           AMO v5 resolver, .xpi install, options
│   ├── AddonActionController.kt  browserAction / pageAction popups, badges
│   ├── ExtensionManager.kt       bundled Site Tweaks: CSS/JS injection, zoom port
│   ├── Downloader.kt
│   └── ShortcutHelper.kt
├── webapp/           WebAppActivity, WebAppScreen, prompts, add-on sheet, find bar
├── ui/               Dashboard, editor sheet, Settings & data, theme
└── util/             ExternalLinkRouter, IconFetcher, UrlNormalizer
app/src/main/assets/extensions/injector/   bundled WebExtension
app/src/test/                              unit + Robolectric tests
```

## Known edges

- **arm64-v8a only.** The bundled GeckoView artifact is arm64; x86 emulators are out.
- **About 98 MB installed APK.** Most of it is `libxul.so`. Native libraries use legacy packaging so vendor firmware handles extraction predictably.
- **No account sync.** Backups are local JSON files containing app definitions, containers, icons, and add-on records — not cookies.
- **AMO links need network.** Local `.xpi` installs work offline; listing URLs are resolved online.
- **v0.1.0 is the first tagged build.** Signed release APK is attached to the tag; keystore and credentials stay local.

<div align="center">
<sub>GeckoAsApp · <code>com.anyweb.gecko</code> · GeckoView is MPL-2.0 · microG FIDO is Apache-2.0</sub>
</div>
