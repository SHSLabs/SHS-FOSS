# SHS-FOSS release notes — draft (unreleased)

**UNVERIFIED-ON-DEVICE.** This is an experimental Android 10+ build, not a release candidate. No Android install, launch, account-isolation test or traffic capture has been verified. Use disposable test accounts only. Do not rely on this build for anonymity or to keep accounts separate.

## Before trying named sessions

Creating the first named session makes the original tabs and website data inaccessible from the browser. They remain on the device. Use a separate test install: the application ID is still `de.baumann.browser`, so the fork cannot be installed alongside another browser with that ID.

## What's in the build

- **Settings → Session Manager:** Create and switch named sessions, rename the current session, copy its privacy choices, set a startup PIN and delete inactive sessions. The browser requests a session-specific WebView directory and keeps separate tab snapshots and database paths for bookmarks, history and favicons. Tabs in the same session share site data.
- **Settings → Privacy Dashboard:** Review the requested route, WebView setup status, Orbot status and tracker counts for the current process. Open the session controls for tracker blocking, fingerprinting reduction and WebRTC restrictions. The dashboard does not measure IP addresses or detect leaks.
- **WebView proxy routing:** Choose HTTP, HTTPS or SOCKS5 for a named session, remove the override or request Orbot. Reopen the browser after switching sessions or saving policy changes. Startup waits for the WebView route decision. An unsupported configured override or setup error blocks startup; a missing callback leaves it pending. Proxy authentication is not integrated.

## Known limits

- A WebView callback confirms setup, not the path traffic took. A local SOCKS5 reply does not prove Tor use. DNS, WebRTC, service workers and requests outside WebView may expose network identity.
- General browser and site preferences remain shared. The app encrypts the session registry and tab snapshots, not the bookmark, history or favicon databases or WebView storage. Deleting a session does not erase WebView data or exported files.
- Named sessions restrict site permissions, disable whole-app and database backups, and skip native blocklist updates. Private downloads accept only data URLs up to 4 MiB; network and blob downloads are blocked in the named-session download handler.

## Verification and release blockers

On 2026-12-30, `:app:testDebugUnitTest` passed **41 host tests** at `ec1975e0`, with no failures, errors or skips. The offline run used workspace dependencies. An earlier debug APK built successfully. The Android probe compiled with dependency overrides but did not run.

Before release, verify a clean build and release signing (the release variant currently uses debug signing). Record Android and WebView versions, run the two-session login, storage, restart, clear and deletion checks, and measure actual proxy, Tor, DNS and WebRTC traffic, including failure cases. See the [verification report](MISSION-REPORT.md) and [open checklist](CHECKLIST.md).
