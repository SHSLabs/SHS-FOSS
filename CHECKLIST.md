# SHS-FOSS mission checklist

**Release readiness: blocked by launch failure.** The previous debug APK was reported installed but **BROKEN** on launch: the app closed immediately. The local rebuild below is **UNVERIFIED-ON-DEVICE**. No crash trace, Android version or WebView version is available to establish the specific cause. The [draft release notes](RELEASE-NOTES.md) and mission report describe earlier builds.

**Retest required:** install the rebuilt APK over the affected installation without clearing storage. Check cold launch, first tab, search, PIN and proxy gates, session restore and dashboard. Also check fresh installation and Android 10. If startup still fails, collect the AndroidRuntime exception and cause chain or the BrowserApplication/BrowserActivity startup error, with private data redacted. Do not rely on sessions to separate accounts or hide network identity.

[Architecture and acceptance gates](ARCHITECTURE-ISOLATION.md) · [Performance plan](PERFORMANCE.md) · [Mission report](MISSION-REPORT.md) · [Historical security report](SECURITY-ISOLATION-REPORT.md) (`d7668b64`).

`WORKS` means evidence for the stated scope only. `PARTIAL` means work remains. `BROKEN` means an observed failure. `MISSING` means the capability is absent. `UNVERIFIED` means the outcome is not established. Status counts below cover the original demands, not the separate launch blocker. Runtime behavior of the rebuild remains **UNVERIFIED-ON-DEVICE**.

**86 demands:** 16 `WORKS`, 57 `PARTIAL`, 0 `BROKEN`, 2 `MISSING`, 11 `UNVERIFIED`.

## Test evidence

- **2026-12-30 local rebuild:** sourced `~/workspace/tools/android-env.sh` and ran `bash workspace/bookmark-compile-fix/serial-check.sh :app:testDebugUnitTest :app:assembleDebug --no-build-cache --no-problems-report` (offline, one worker, 384 MiB Gradle heap, 128 MiB test heap). Six XML reports: **45 passed**, 0 failed, 0 errors, 0 skipped (26 isolation, 5 privacy, 5 proxy settings, 5 router, 2 website DNS, 2 search).
- **Artifact:** `app/build/outputs/apk/debug/app-debug.apk`, SHA-256 `5083d5578ed5f149e9128219ec0d3b87045d03744a070060716822c5c71c16f9`. `apksigner verify --verbose` verified v2. The packaged manifest declares BrowserApplication, BrowserActivity as launcher, Session Manager and Privacy Dashboard.
- **Startup findings:** registry/Keystore failures could escape `attachBaseContext` before the activity appeared, as could a rejected WebView suffix. Content-capture calls required API 30 despite minSdk 29. The initial bookmark check could dereference a missing tab, but that exception was already caught. These are code findings, not a confirmed trace from the affected installation.
- **Fallback:** failed identity or directory binding now opens a recovery screen, not shared storage. Proxy setup failures block navigation. With a verified binding and route, an unreadable tab snapshot allows a blank launcher tab without replacing the snapshot. Host tests cover rejection of a mismatched binding, damaged snapshot handling and a missing proxy API, not Android UI behavior.
- **Search:** settings and runtime default to DuckDuckGo (No AI) (`https://noai.duckduckgo.com/?q=`); saved provider choices and custom searches remain available. Checked the preference mapping and packaged endpoint, not live searches.
- **Runtime:** `adb devices` listed no targets. No local install, launch, instrumentation, WebView or network test was possible. The [Android probe](MISSION-REPORT.md#android-probe) was not run.

## Baseline and delivery order

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Inspect code, dependencies, navigation, WebView, storage, cookies and settings | WORKS | Source audit in ARCHITECTURE-ISOLATION.md, Current boundaries; app/build.gradle. |
| Evaluate profile APIs vs process/data-directory isolation and document limits before coding | WORKS | Architecture decision at `2ad183dc`: one immutable directory per browser process; provider limitations documented. |
| Identify security risks, blockers and incremental design | WORKS | Architecture: transition order, routing gaps, data controls and acceptance gates. |
| Rename app to SHS-FOSS, preserve application ID | WORKS | Branding checkpoint `2ad183dc`; app/build.gradle retains de.baumann.browser. |
| Full README, build instructions, limitations, upstream attribution and licence | WORKS | [README](README.md) covers Session Manager, Privacy Dashboard, WebView routing and unverified outcomes. |
| Confirm approved upload to SHSLabs/SHS-FOSS | WORKS | Historical evidence: `git ls-remote` confirmed `main` at `82f3ceec`. This does not establish the current remote revision. |
| Maintain per-demand checklist with evidence | WORKS | This file; update in each implementation checkpoint. |
| Commit and push verified slices only to approved repository | PARTIAL | App and tests committed at `7ecf3db3`, evidence at `ec1975e0`. Publication of this revision is unconfirmed; device checks remain open. |

## Session boundaries — highest priority

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Resource-limited number of independent workspaces without fixed slots | PARTIAL | `SessionStore` uses a dynamic registry and UUIDs, not fixed slots. Resource limits and independent workspaces are untested. |
| Bind real WebView data directory before initialization; never fall back to shared storage | UNVERIFIED | `BrowserApplication.attachBaseContext` calls `WebView.setDataDirectorySuffix` for a selected profile and does not retry on failure. Verify provider initialization order on device. |
| Preserve legacy data exclusively in original workspace | PARTIAL | The archive imports legacy session metadata and tab files, not the original unsuffixed WebView data. Access to that data after enrollment and recovery remain unverified. |
| Prevent cross-session reads and writes on all normal entry points | PARTIAL | Selected tab writes and some lifecycle paths are guarded. Verify exported entries, popups, services, restores and callbacks across restarts. |
| Independent tabs and selected tab | PARTIAL | `SessionManager.State` persists URL lists and selected index by ID. Host round trips pass; `BrowserActivity` save/restore is unverified on Android. |
| Separate cookies | UNVERIFIED | Named profiles request distinct WebView directories. A cookie probe exists but has not run on Android; downloads also remain unverified. |
| Independent same-site logins and tokens | UNVERIFIED | The local fixture defines two accounts and a logout check. No WebView result for login, logout or token separation. |
| Separate saved passwords | PARTIAL | Named `NinjaWebView` requests no password/form saving; HTTP auth fields disable state saving. These deprecated WebSettings calls do not establish provider behavior. No per-session password vault. |
| Separate autofill | PARTIAL | Named WebViews and HTTP auth dialogs request exclusion from autofill and content capture. External providers, keyboards and other input surfaces unverified. |
| Separate bookmarks | PARTIAL | `RecordHelper` uses `BrowserApplication.recordDatabase()` for the immutable bound ID under no-backup storage. Legacy keeps Ninja4.db. Need SQLite A/B, export and restore checks. |
| Separate history | PARTIAL | History and standard records use the same bound database as bookmarks. Verify writes, clearing and UI on device. |
| Separate HTTP cache, previews and icons | PARTIAL | Named profiles use `favicons-<id>.db` under no-backup storage; legacy keeps `favicon.db`. Host tests cover path separation and retirement, not live icons, previews or WebView cache. |
| Separate LocalStorage | UNVERIFIED | Suffix requested at startup; no same-origin LocalStorage marker test on device. |
| Separate IndexedDB | UNVERIFIED | Suffix requested at startup; no same-origin IndexedDB marker test on device. |
| Separate service workers and Cache Storage | UNVERIFIED | No device evidence for worker lifetime, Cache Storage or requests after a switch. |
| Separate site permissions and grants | PARTIAL | Named sessions deny `NinjaWebChromeClient` permission and location requests, disable geolocation and skip the local-network permission retry. No per-origin grant store or device validation. |
| Separate downloads and metadata | PARTIAL | `SessionDownloads` encrypts data and filenames per ID (4 MiB payload limit). Named `NinjaDownloadListener` accepts small data URLs only; network and blob downloads blocked. Host tests cover access, substitution and retirement. Explicit exports leave the boundary; Android paths unverified. |
| Separate preferences | PARTIAL | Session profiles hold proxy and privacy choices. General browser and site preferences are not partitioned. |
| Separate proxy configuration | WORKS | Configuration only: host tests cover HTTP, HTTPS and SOCKS5 persistence by ID. The active-session editor supports endpoint replacement and removal. `ProxyRouter` does not use stored credentials. |
| Separate privacy configuration | WORKS | Configuration only: `SessionPrivacyTest` covers per-ID flags, inheritance and malformed settings. The WebView client reads the tracker policy for the startup profile. `NinjaWebView` requests fingerprinting and WebRTC controls. Their effect is unverified. |
| Switch safely; restore tabs and state | PARTIAL | Host tests cover selection, stale writes and tab restoration. `BrowserApplication` requires a cold restart; no complete UI handoff or proof the outgoing process stopped. |
| Clear one workspace without touching others | PARTIAL | `DeleteUtils` skips locked or restart-pending sessions. For a full named-session clear on supported providers, it clears bound records, favicons, HTTP auth and geolocation grants and requests WebView browsing data deletion. No device evidence of completion or preservation of other profiles. |
| Delete one workspace without touching others | PARTIAL | `5a007f98` fixes the retained tab snapshot in host tests. Deleting inactive A removes its snapshot files and preserves B’s encrypted snapshot byte-for-byte. WebView and shared app data removal remain unverified. |

## Session manager and security

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lightweight manager preserving existing UI | PARTIAL | `Fragment_settings` opens `SessionManagerActivity`, added at `5d4b9613`. Layout, navigation and lifecycle behavior have not been exercised on device. |
| Create empty workspace | PARTIAL | `createFirstSession` and `SessionStore.create` allocate new IDs and directory names. No verified empty browser or manager flow. |
| Rename workspace | WORKS | Registry only: rename preserves ID, directory and settings in host tests. No verified UI. |
| Delete from manager | PARTIAL | `SessionManagerActivity.confirmDelete` requests confirmation and the inactive target’s PIN if set. Host tests reject wrong PIN and active deletion. WebView data and exported files remain; UI unverified. |
| Duplicate configuration only | PARTIAL | `SessionStore.duplicateConfiguration` (`5aba537a`) creates a new inactive ID and directory name, copying only tracker, fingerprinting and WebRTC flags. Three host tests cover independent copies, no proxy, credentials or tabs, and rejection of invalid input. The manager now offers duplication for the current profile. No device verification. |
| Switch from manager | PARTIAL | The manager calls `switchSession` and closes the process. Verify cold restart, tab restoration and stale callbacks on device. |
| Lock and unlock workspace | PARTIAL | The encrypted registry stores per-ID PIN verifiers. The manager supports enrollment and lock-and-close. `BrowserActivity` prompts at startup, not on resume. Device enforcement across entry points is unverified. |
| Per-session settings, privacy, proxy and Tor UI | PARTIAL | Manager offers privacy flags, Orbot, HTTP, HTTPS and SOCKS5 endpoints and removal for next startup. Replacing an endpoint drops saved credentials. No authentication editor or device verification. |
| Encrypt app-controlled sensitive data at rest | PARTIAL | `3a0d3eb4` adds AES-256-GCM for the registry, active selection, profiles, tab snapshots and optional proxy credentials. This does not cover the bookmark/history and favicon databases or WebView storage. |
| Android Keystore and secure credentials | PARTIAL | `SessionCipher.AndroidKeys` uses separate registry and per-profile aliases. Proxy secrets are bound to the profile and endpoint. No unlock requirement; real key lifecycle and invalidation unverified. |
| Never share cookies or tokens across sessions | UNVERIFIED | Provider isolation, downloads, exports, callbacks and background work have not been verified together. |
| Protect databases and sidecars | PARTIAL | `RecordHelper` and `FaviconHelper` select per-ID databases for named sessions. Host tests verify retirement of both files and their `-journal`, `-wal` and `-shm` sidecars without deleting the active files. No database encryption or live SQLite verification. |
| Scope imports and exports; exclude private state from backup | PARTIAL | `sessions.enc` and `tabs-<id>.enc` use no-backup storage. Legacy import cleans up plaintext session files after publication. `BackupUtils` restricts whole-app and database backup/restore to legacy mode. Android backup and other exports still need verification. |
| Secure deletion | PARTIAL | Inactive deletion drops the profile and proxy secret, requests key revocation and removes plaintext, encrypted and temporary tab files. A pending deletion is retried on read. No device proof of key removal or complete erasure. |
| Avoid secret logging | UNVERIFIED | Audit logs, errors and diagnostics for sensitive values. |
| Recover after crashes without mixing state | PARTIAL | First enrollment and selection commit together. The archive uses atomic replacement and retries pending migration cleanup or deletion. No end-to-end process-kill or backup restore tests. |

## Privacy and network

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Block third-party trackers, scripts and domains | PARTIAL | `NinjaWebViewClient.shouldInterceptRequest` (`54a41328`) returns an empty response for third-party HTTP(S) subresources matching `TrackerBlocker` rules when session or site blocking is enabled. The tracker check skips main frames and unknown page hosts. Redirects, workers and blocking on device remain unverified. |
| Configurable fingerprinting defenses | PARTIAL | `FingerprintGuard` (`72168f97`) maps privacy rules to requested canvas, WebGL and audio noise. `TrackingUtils` attempts to register a document-start script. No measured effect. |
| Limit WebRTC IP leaks where possible | PARTIAL | `NinjaWebView` gates page JavaScript on registration of a document-start script when WebRTC restriction is requested. Registration does not prove the block works. No ICE or IP leak tests. |
| DNS leak protection on supported routes | PARTIAL | `WebsiteDns` suppresses the website-info dialog’s native lookup in named sessions and during restart. This covers one lookup only. WebView, proxy and Tor DNS paths remain unverified. |
| SOCKS5 proxy | PARTIAL | `ProxyRouter.buildConfig` constructs a `socks5://` rule for WebView. No live SOCKS5 connection, DNS path or egress verification. |
| HTTP proxy | PARTIAL | A fake `ProxyController` received the expected `http://` rule in a host test. No real WebView traffic or proxy authentication verified. |
| HTTPS proxy | PARTIAL | `ProxyRouterTest` checks one `https://` proxy rule with IPv6, callback gating and unsupported provider refusal. Verify provider support, TLS to the proxy, certificate handling and egress on device. |
| Optional Tor | PARTIAL | `TorMode` (`f502f629`) checks for the expected Orbot route and a SOCKS5 greeting at `127.0.0.1:9050`. The manager offers Orbot and `BrowserApplication` calls `TorMode.checkStartup`. A SOCKS reply does not establish Tor use. |
| Apply proxy per workspace | PARTIAL | At cold start `BrowserApplication` sets or clears the bound profile’s WebView override. `BrowserActivity` waits for a decision before starting the browser (`6f763db1`). Legacy startup bypasses this gate. Restores, popups and workers need device tests. |
| Avoid direct fallback on proxy or Tor failure | PARTIAL | `ProxyRouter` (`a69f0869`, `6f763db1`) adds no direct fallback. For a configured proxy, an unsupported provider or an exception during setup blocks browser startup. A missing callback leaves startup pending. Only the Orbot endpoint gets a startup SOCKS probe. Other proxy reachability, Tor egress and traffic after startup are unverified. |
| Route or suspend native network work | PARTIAL | `AdBlock` and `BannerBlock` gate native list fetches on legacy mode without a pending restart. Named downloads avoid DownloadManager. Cached lists may be stale. In-flight legacy work, external handoffs and device traffic unverified. |
| No unnecessary telemetry | UNVERIFIED | Audit outbound traffic; no automatic public IP probes. |
| Clear identity status without false anonymity claims | PARTIAL | The startup screen distinguishes pending from blocked. Neither a successful override callback nor a saved setting identifies the actual exit IP. |
| Dashboard: current route and proxy/Tor status | PARTIAL | Settings opens `PrivacyDashboardActivity`. It reads the bound proxy and observes `sessionRoute()`; an Orbot SOCKS reply is distinguished from verified Tor use. No live egress check or device run. |
| Dashboard: tracker statistics | PARTIAL | On resume the dashboard reads `trackerStats()` for process totals and per-rule counts, not visited sites. Host tests cover snapshots across tabs and reset in a fresh instance. UI unverified. |
| Dashboard: privacy settings | PARTIAL | Shows bound tracker, fingerprint and WebRTC choices and links into the manager’s editor for named sessions. No device interaction test. |
| Dashboard: potential IP leaks | PARTIAL | Displays untested DNS, WebRTC and non-WebView exposure alongside route and policy status. No IP lookup, leak detection or measurements. |

## Performance, tests and deliverables

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lazy-load sessions, avoid idle processes and inactive WebViews | PARTIAL | One startup profile is selected per process, but archive reads decrypt all profile records. No measurements of idle WebViews, workers or processes. |
| Optimize RAM and storage on low-end devices | UNVERIFIED | Measure cold start, switch p50/p95, PSS and disk for 1/10/100 workspaces. |
| Preserve tabs, bookmarks, downloads, adblock, settings, navigation and UI | UNVERIFIED | Run regressions including gestures, reader, media and backup. |
| Avoid unnecessary dependencies and rewrites | WORKS | Dependency diff from `2ad183dc` adds only test-scoped JUnit and Android JSON to `app/build.gradle`; no new runtime library. |
| Automated cookie and login A/B isolation | PARTIAL | `app/src/androidTest/` includes a same-origin fixture for visible cookies, HttpOnly login and logout across cold starts. Not run. [Probe build and scope](MISSION-REPORT.md#android-probe). |
| Automated LocalStorage and IndexedDB isolation | PARTIAL | `probe.html` writes distinct markers, changes A and checks both profiles after switches. No device result. |
| Automated worker and cache isolation | PARTIAL | The probe checks service worker identity, Cache Storage markers and HTTP cache hits separately. The runner now includes post-clear checks. No device result. |
| Automated history, bookmark and app data isolation | PARTIAL | Host tests cover bookmark and favicon paths, inactive database and sidecar removal and private downloads. The Android probe includes bookmark and history markers but has not run. |
| Automated switching and restoration | PARTIAL | `SessionIsolationTest` reopens files, switches selections and verifies URLs and index. No real Android process restart or UI test. |
| Automated clear and deletion isolation | PARTIAL | Host tests cover target PIN, inactive deletion, snapshots, downloads, database files, survivor preservation, active refusal and name reuse. Full device clear/delete remains unverified. |
| Automated proxy routing and IP leak checks | PARTIAL | Four `ProxyRouterTest` host tests cover HTTP and HTTPS rules, callback ordering, unsupported providers and setup errors. The Android HTTP proxy check for navigation and a script has not run. No DNS, Tor, WebRTC, worker or native traffic measurements. |
| Automated crash recovery and data integrity | PARTIAL | Host tests reject invalid state and stale writes, and exercise retry on reopen after simulated key deletion failure or a blocked file. No real process-kill tests. |
| Complete implementation without placeholder security | MISSING | Shared storage, incomplete UI and deletion, unenforced policies and unverified traffic and session boundaries prevent an isolation guarantee. |
| Architecture documentation | WORKS | ARCHITECTURE-ISOLATION.md tracks baseline, decision and gates. |
| Security and isolation report | WORKS | The [security report](SECURITY-ISOLATION-REPORT.md) covers `d7668b64`. It predates archive encryption (`3a0d3eb4`), the snapshot deletion fix (`5a007f98`) and the WebView routing changes. |
| Test results with OS and provider versions | PARTIAL | See [test evidence](#test-evidence). No Android instrumentation, device OS or WebView provider/version available. |
| Document known WebView limitations | WORKS | Architecture documents process, provider, routing and encryption constraints. |
| Performance and memory analysis | PARTIAL | [Host probe](MISSION-REPORT.md#host-scaling) measures archive sizes and key lookups at 1/10/100 sessions. [Device plan](PERFORMANCE.md) remains unrun; no Android PSS or timing results. |
| Update build configuration as needed | WORKS | SDK 37 and Build Tools 37.0.0 compiled locally. Wrapper invoked via `bash gradlew`; offline test dependencies supplied locally as documented below the build results in the mission report. |
| Compile debug APK and resolve errors before advancing | WORKS | `:app:assembleDebug` succeeded locally. APK v2 signature verified. Earlier launch reported broken; rebuild awaits device retest. |
| Final MISSION-REPORT.md with checklist evidence | PARTIAL | [Report](MISSION-REPORT.md) covers the tested revision. Final device and security acceptance remain open. |
| Clean committed tree and MISSION-DONE marker | MISSING | No completion marker. Security and device checks remain open; the release build still uses debug signing. |
