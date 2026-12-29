# SHS-FOSS

SHS-FOSS is an open-source Android browser from SHS Labs, forked from [FOSS Browser](https://codeberg.org/Gaukler_Faun/FOSS_Browser) v26. It uses Android System WebView to render pages and lets you adjust browsing settings for individual sites. It runs on Android 10 (API 29) or newer.

**Tabs currently share one browsing session.** Opening another tab does not separate logins, cookies or site storage. Do not rely on separate tabs to keep accounts isolated.

## Available today

- Open multiple tabs, restore them after a restart, and save bookmarks.
- Adjust site settings, including JavaScript, without changing the defaults for every site.
- Review browsing history and clear browsing data.
- Read articles in reader mode and control background media playback from a notification.

## Isolated sessions and privacy: design in progress

The goal is to let you sign in to the same site with different accounts in separate sessions. Each session would have its own cookies, site storage, caches, tabs, history and permissions. Clearing one session should leave the others intact.

The design also covers how to handle external links, downloads, backups and optional network routing without mixing session data. These controls are **planned, not shipped**. Storage separation alone would not hide an IP address or prevent fingerprinting.

**Proxy settings are storage only.** A session profile can store a requested SOCKS5 or HTTP proxy (type, host and port) in the app's `sessions.json`. New and existing profiles without a proxy stay unconfigured. There is no proxy editor or credential support. Saving a setting does not route WebView pages, background requests or downloads, block direct connections, or hide your IP address.

## Architecture

The Java app lives in `app/src/main`. `BrowserActivity` manages tabs and navigation, and `NinjaWebView` renders each page. WebView manages cookies and web storage, while the app uses shared preferences, SQLite databases and files for settings and browsing records.

Separating WebView data alone would still leave shared app records. The [isolation architecture](ARCHITECTURE-ISOLATION.md) describes how to select a session before WebView starts, separate app data, migrate existing data and test for leaks across sessions.

## Build a debug APK

Install Git, JDK 17 and the Android SDK with Platform 37, Build Tools and Platform Tools. Set `JAVA_HOME` to your JDK and `ANDROID_HOME` to the SDK directory. Accept the SDK licenses in Android Studio's SDK Manager. The first build needs internet access to download Gradle and dependencies.

On Linux or macOS:

```sh
git clone https://github.com/SHSLabs/SHS-FOSS.git
cd SHS-FOSS
sh gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To install it on a running emulator or an authorized USB debugging device, run this from the repository root:

```sh
sh gradlew :app:installDebug
```

The application ID remains `de.baumann.browser`. Android cannot install this fork alongside another app with that ID. If the signing keys differ, use a separate emulator to avoid uninstalling the existing app and losing its data.

## Credits and license

SHS-FOSS builds on the work of Gaukler_Faun and the [FOSS Browser contributors](https://codeberg.org/Gaukler_Faun/FOSS_Browser). The [upstream wiki](https://codeberg.org/Gaukler_Faun/FOSS_Browser/wiki) documents the original browser.

SHS-FOSS is distributed under the [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.html). See [LICENSE.md](LICENSE.md) for the project's licensing information.
