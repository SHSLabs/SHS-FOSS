# SHS-FOSS

SHS-FOSS is an open-source Android browser from SHS Labs, forked from [FOSS Browser](https://codeberg.org/Gaukler_Faun/FOSS_Browser) v26. It uses Android System WebView to render pages and lets you adjust browsing settings for individual sites. It runs on Android 10 (API 29) or newer.

> **UNVERIFIED-ON-DEVICE — experimental build.** Installation, launch, account isolation and network routing have not been verified on Android. Use a disposable test install. Do not rely on these controls to separate real accounts or hide your IP address. See the [draft release notes](RELEASE-NOTES.md) and [test evidence](MISSION-REPORT.md#verification).

## Browser features

- Open multiple tabs, restore them after a restart, and save bookmarks.
- Adjust site settings, including JavaScript, without changing the defaults for every site.
- Review browsing history and clear browsing data.
- Read articles in reader mode and control background media playback from a notification.

## Named sessions

**Settings → Session Manager** lets you create and switch sessions, rename the current session, copy its privacy settings, set a startup PIN or delete an inactive session. Copying settings does not copy tabs, proxy settings or credentials. Tabs within a session share website data; opening a new tab does not create a session.

**Before creating your first session:** the original tabs and website data stay on the device but become inaccessible from the browser. Creating the first session, switching sessions or saving privacy or proxy changes closes the browser. Reopen it to apply the change.

At startup the app requests a distinct WebView data directory for the selected session. It stores tab snapshots, bookmarks, history and favicons by session ID. General browser and site preferences are still shared. Deleting a session leaves WebView website data and exported files behind. Separation of cookies, logins, caches and other site storage remains unverified.

## Privacy Dashboard and proxy routing

**Settings → Privacy Dashboard** shows the startup route decision, proxy and Orbot status, requested privacy settings and tracker blocks counted during this browser process. It links to controls for tracker blocking, fingerprinting reduction and WebRTC restrictions. The dashboard flags possible exposure; it does not check your public IP, detect leaks or verify that protections work.

In **Session Manager**, set or remove an HTTP, HTTPS or SOCKS5 proxy for the current session, or select Orbot in its privacy settings. Proxy authentication is not integrated. At the next named-session startup the browser waits for WebView to apply or clear the override. For a configured proxy, unsupported providers or setup errors block startup rather than requesting a direct fallback. If the callback never arrives, startup stays pending.

A successful callback does not prove traffic used the proxy. The Orbot check only tests for a local SOCKS5 reply, not a Tor connection. This is not a device-wide VPN. DNS, WebRTC, background requests and traffic outside WebView remain unverified.

## Architecture

The Java app lives in `app/src/main`. `BrowserApplication` selects the startup session, `BrowserActivity` manages tabs and navigation, and `NinjaWebView` renders pages. See the [isolation architecture](ARCHITECTURE-ISOLATION.md) for the design and the [checklist](CHECKLIST.md) for implementation gaps and outstanding device tests.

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
