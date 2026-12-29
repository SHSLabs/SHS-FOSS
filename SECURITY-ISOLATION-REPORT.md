# SHS-FOSS security and isolation report

**Assessment at `d7668b64`: not ready for account or network isolation.** The host tests establish separation of selected metadata and tab snapshots, not browser identities. **APK BROKEN** (reported Gradle memory pressure); Android behavior is **UNVERIFIED-ON-DEVICE**. **Proxy routing MISSING**: assume traffic can go direct, even with an endpoint saved.

The isolation requirement is that one session cannot read, overwrite or delete another session’s state, including after a switch, crash or restore. Tabs within a session are not separate identities. This review covers tracked source, host JUnit tests and a local file-retention check. It does not establish protection against a compromised device, browser process or WebView provider.

## What the implementation separates

| Boundary | Evidence | Limit |
| --- | --- | --- |
| Profile identity | [SessionStore](app/src/main/java/de/baumann/browser/session/SessionStore.java) assigns UUIDs and `session_<id>` directory names, validates duplicate identities and replaces `sessions.json` atomically. Rename preserves identity. | All profiles share one app and registry. File replacement is not encryption, access control or a transaction across files. |
| Selection and tabs | [SessionManager](app/src/main/java/de/baumann/browser/session/SessionManager.java) stages first enrollment, stores `active-session` and `tabs-<id>.json` in no-backup storage and checks ID and directory on tab writes. Host tests reject stale writes, unreadable targets and ambiguous selections. | Snapshots contain URLs and selected index, not a full WebView state. Reopening files is not process death or a completed handoff. |
| Provider startup | [BrowserApplication](app/src/main/java/de/baumann/browser/BrowserApplication.java) requests the selected suffix in `attachBaseContext` on API 28+. Selection errors abort startup; the code does not retry a rejected binding on the shared directory. No selection and an empty registry allow the unsuffixed legacy store. | The suffix is fixed for the process. A selection change requires cold restart. No proof of provider ordering, legacy data recovery, worker shutdown or cookie, login and site storage separation on Android. |
| Privacy policy | `PrivacySettings` stores tracker, fingerprinting and WebRTC restrictions. Host tests cover inheritance and combining restrictions with site rules. | No tracked browser caller applies `boundPrivacySettings()` to page behavior. A stored rule does not demonstrate blocking or prevent IP disclosure. |

## Open findings

### Inactive deletion retains browsing data — BROKEN

A separate host check created A and B with distinct URLs, switched to B, saved both snapshots and called `deleteInactive(A)`. The registry then contained only B. **A’s tab file still existed with its original contents.** B’s file was also unchanged. The passing name-reuse test checks that a new identity does not reopen A; it does not assert file removal.

`deleteInactive` removes a registry record. It does not purge tab snapshots or verify removal of provider data. `DeleteUtils` avoids some legacy path operations for named sessions, but this does not establish scoped clearing. Do not promise erasure. Require closed-store cleanup, retry after interruption and checks for both retained files and changes to other profiles.

### App data and access controls remain shared or incomplete

- The WebView suffix does not partition the app’s `RecordHelper` database (`Ninja4.db`), history, bookmarks, icons, general preferences, exports or system-managed downloads. Site permissions, autofill and credential providers need separate review.
- The registry in app files and the URL snapshots have no session-specific encryption. No-backup location does not mean encrypted. The main manifest enables backup; do not assume the registry is excluded or will restore consistently with selection files. No verified session lock, Keystore-bound access or key revocation is present.
- `Fragment_settings` and the main manifest reference `SessionManagerActivity`, but its implementation is absent from the tracked sources. Browser restart guards are not an end-to-end switch. Verify external intents, restored activities, popups, queued writes and background callbacks before trusting a change of identity.

### Saved proxy settings do not control egress — MISSING

`ProxySettings` supports a requested HTTP or SOCKS5 host and port, not credentials or an applied route. There is no per-session WebView proxy override, Tor integration, protected native request path or fail-closed navigation gate. The system download manager and native list updates must be assessed separately. DNS, WebRTC and public IP behavior have not been measured.

[PrivacyDashboardActivity](app/src/main/java/de/baumann/browser/activity/PrivacyDashboardActivity.java) reports saved type without displaying the endpoint. It labels the setting unapplied, route and Tor unknown, and tracker counts unavailable. This is a status display, not network observation. No dashboard launch or in-app navigation was verified.

## Evidence required before relying on isolation

1. Build and install a clean debug APK. Record Android version, device and WebView package/version. Verify first enrollment, legacy startup and failure handling before first navigation.
2. Use two test accounts at the same controlled origin. Set distinct cookies, tokens, LocalStorage, IndexedDB, worker, Cache Storage and HTTP cache markers. Switch A → B → A, restart and mutate in both directions. Check app databases, grants, downloads and exports separately.
3. Interrupt selection and cleanup, retry, clear and delete A. Check actual files and provider state, not just the manager list. Require B’s original markers to survive and A’s deleted data not to reappear after restore.
4. After routing exists, observe controlled endpoints for first load, restores, popups, workers, native jobs, DNS and WebRTC. With a failed or unsupported protected route, require no direct traffic. A configuration callback alone is insufficient.

See the [mission report](MISSION-REPORT.md) for test results, the [checklist](CHECKLIST.md) for individual statuses and the [architecture](ARCHITECTURE-ISOLATION.md) for the intended design.
