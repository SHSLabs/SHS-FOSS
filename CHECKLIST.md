# SHS-FOSS mission checklist

**Incomplete: working tree based on `5d4b9613`** (architecture baseline `2ad183dc`). **Host suite UNVERIFIED** on this revision. **APK BROKEN at last completed attempt**, current build unverified. No release or isolation sign-off.

**UNVERIFIED-ON-DEVICE** — no verified install, launch, account isolation or leak tests. Startup PIN, Orbot probe, WebView policy and per-profile records now have browser callers. A route callback, loopback reply or script registration is not verification of traffic or protection. Do not rely on these sessions to separate accounts or hide network identity.

[Architecture and acceptance gates](ARCHITECTURE-ISOLATION.md) · [Performance analysis](PERFORMANCE.md) · [Mission report](MISSION-REPORT.md) and [security and isolation report](SECURITY-ISOLATION-REPORT.md) (both historical, covering `d7668b64`).

`WORKS` means evidence for the stated scope only. `PARTIAL` means work remains. `BROKEN` means an observed failure. `MISSING` means the capability is absent. `UNVERIFIED` means the outcome is not established. All Android runtime behavior remains **UNVERIFIED-ON-DEVICE**, even where earlier host tests passed.

**86 demands:** 14 `WORKS`, 43 `PARTIAL`, 1 `BROKEN`, 17 `MISSING`, 11 `UNVERIFIED`.

## Test evidence

- **Current tree:** 29 `@Test` methods (18 isolation, 4 privacy, 4 proxy settings, 3 router). The low-memory host script, standalone `javac` and `bash gradlew --offline --no-daemon --max-workers=1 --no-parallel --no-watch-fs :app:testDebugUnitTest` required execution approval and did not run. No current compile result or pass count. The four newest cases cover PIN persistence and duplication, privacy/Orbot editing, route and script decisions, and interrupted or damaged snapshots.
- **Historical only:** local `workspace/bookmark-compile-fix/after.log` reports JUnit 4.13.2 `OK (25 tests)` after the bookmark compile fix, before the four additions in `5d4b9613`. It does not establish current Android compilation or isolation.
- **Debug build:** the earlier daemon dispatch failure was followed by a run that reached dependency resolution but failed looking for Build Tools 36.0.0 (`workspace/bookmark-compile-fix/gradle-opts.log:74`). The local SDK has only 37.0.0. `app/build.gradle` now selects that version, unverified. Skipped `:app:assembleDebug` this time due to low memory (`free -m` reported 217 MiB available with swap already in use). No APK, install or device run verified.

## Baseline and delivery order

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Inspect code, dependencies, navigation, WebView, storage, cookies and settings | WORKS | Source audit in ARCHITECTURE-ISOLATION.md, Current boundaries; app/build.gradle. |
| Evaluate profile APIs vs process/data-directory isolation and document limits before coding | WORKS | Architecture decision at `2ad183dc`: one immutable directory per browser process; provider limitations documented. |
| Identify security risks, blockers and incremental design | WORKS | Architecture: transition order, routing gaps, data controls and acceptance gates. |
| Rename app to SHS-FOSS, preserve application ID | WORKS | Branding checkpoint `2ad183dc`; app/build.gradle retains de.baumann.browser. |
| Full README, build instructions, limitations, upstream attribution and licence | WORKS | README.md at `2ad183dc` distinguishes current from planned features. |
| Confirm approved upload to SHSLabs/SHS-FOSS | WORKS | Before this checklist update, `git ls-remote` confirmed that `SHSLabs/SHS-FOSS` `main` matched local `82f3ceec`. |
| Maintain per-demand checklist with evidence | WORKS | This file; update in each implementation checkpoint. |
| Commit and push verified slices only to approved repository | PARTIAL | Last recorded remote check: `82f3ceec`. Current tests, build and device checks are open. No push or release this pass. |

## Session boundaries — highest priority

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Resource-limited number of independent workspaces without fixed slots | PARTIAL | `SessionStore` uses a dynamic registry and UUIDs, not fixed slots. Resource limits and independent workspaces are untested. |
| Bind real WebView data directory before initialization; never fall back to shared storage | UNVERIFIED | `BrowserApplication.attachBaseContext` calls `WebView.setDataDirectorySuffix` for a selected profile and does not retry on failure. Verify provider initialization order on device. |
| Preserve legacy data exclusively in original workspace | PARTIAL | The archive imports legacy session metadata and tab files, not the original unsuffixed WebView data. Access to that data after enrollment and recovery remain unverified. |
| Prevent cross-session reads and writes on all normal entry points | PARTIAL | Selected tab writes and some lifecycle paths are guarded. Verify exported entries, popups, services, restores and callbacks across restarts. |
| Independent tabs and selected tab | PARTIAL | `SessionManager.State` persists URL lists and selected index by ID. Host round trips pass; `BrowserActivity` save/restore is unverified on Android. |
| Separate cookies | UNVERIFIED | Named profiles request distinct WebView directories. No provider cookie read/write or download test. |
| Independent same-site logins and tokens | UNVERIFIED | No two-account login, logout or token separation evidence for a real WebView. |
| Separate saved passwords | MISSING | No workspace-scoped credential boundary. |
| Separate autofill | MISSING | External providers not isolated; disable until safe. |
| Separate bookmarks | PARTIAL | `RecordHelper` uses `BrowserApplication.recordDatabase()` for the immutable bound ID under no-backup storage. Legacy keeps Ninja4.db. Need SQLite A/B, export and restore checks. |
| Separate history | PARTIAL | History and standard records use the same bound database as bookmarks. Verify writes, clearing and UI on device. |
| Separate HTTP cache, previews and icons | PARTIAL | A suffix may separate provider cache. App previews, favicon storage and cache cleanup still need independent scoping and tests. |
| Separate LocalStorage | UNVERIFIED | Suffix requested at startup; no same-origin LocalStorage marker test on device. |
| Separate IndexedDB | UNVERIFIED | Suffix requested at startup; no same-origin IndexedDB marker test on device. |
| Separate service workers and Cache Storage | UNVERIFIED | No device evidence for worker lifetime, Cache Storage or requests after a switch. |
| Separate site permissions and grants | MISSING | Site policies are not workspace grants. |
| Separate downloads and metadata | MISSING | NinjaDownloadListener delegates to system DownloadManager. |
| Separate preferences | PARTIAL | Session profiles hold proxy and privacy choices. General browser and site preferences are not partitioned. |
| Separate proxy configuration | WORKS | Configuration only: `SessionProxyTest` covers HTTP/SOCKS5 validation and persistence by ID. No editor. `ProxyRouter` uses the endpoint, not the stored credentials. |
| Separate privacy configuration | WORKS | Configuration only: `SessionPrivacyTest` covers per-ID flags, inheritance and malformed settings. The WebView client reads the tracker policy for the startup profile. `NinjaWebView` requests fingerprinting and WebRTC controls. Their effect is unverified. |
| Switch safely; restore tabs and state | PARTIAL | Host tests cover selection, stale writes and tab restoration. `BrowserApplication` requires a cold restart; no complete UI handoff or proof the outgoing process stopped. |
| Clear one workspace without touching others | PARTIAL | `DeleteUtils` skips pending restarts and limits hard-coded legacy cleanup. No complete scoped clear or comparison of other sessions on device. |
| Delete one workspace without touching others | PARTIAL | `5a007f98` fixes the retained tab snapshot in host tests. Deleting inactive A removes its snapshot files and preserves B’s encrypted snapshot byte-for-byte. WebView and shared app data removal remain unverified. |

## Session manager and security

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lightweight manager preserving existing UI | PARTIAL | `Fragment_settings` opens `SessionManagerActivity`, added at `5d4b9613`. Layout, navigation and lifecycle behavior have not been exercised on device. |
| Create empty workspace | PARTIAL | `createFirstSession` and `SessionStore.create` allocate new IDs and directory names. No verified empty browser or manager flow. |
| Rename workspace | WORKS | Registry only: rename preserves ID, directory and settings in host tests. No verified UI. |
| Delete from manager | MISSING | `deleteInactive` handles archive records, keys and snapshots; no confirmed manager UI flow or full workspace wipe. |
| Duplicate configuration only | PARTIAL | `SessionStore.duplicateConfiguration` (`5aba537a`) creates a new inactive ID and directory name, copying only tracker, fingerprinting and WebRTC flags. Three host tests cover independent copies, no proxy, credentials or tabs, and rejection of invalid input. The manager now offers duplication for the current profile. No device verification. |
| Switch from manager | PARTIAL | The manager calls `switchSession` and closes the process. Verify cold restart, tab restoration and stale callbacks on device. |
| Lock and unlock workspace | PARTIAL | The encrypted registry stores per-ID PIN verifiers. The manager supports enrollment and lock-and-close. `BrowserActivity` prompts at startup, not on resume. Device enforcement across entry points is unverified. |
| Per-session settings, privacy, proxy and Tor UI | PARTIAL | The manager edits privacy flags and Orbot for the current session. No custom proxy or credentials editor, and no device verification. |
| Encrypt app-controlled sensitive data at rest | PARTIAL | `3a0d3eb4` adds AES-256-GCM for the registry, active selection, profiles, tab snapshots and optional proxy credentials. This does not cover shared databases or WebView storage. |
| Android Keystore and secure credentials | PARTIAL | `SessionCipher.AndroidKeys` uses separate registry and per-profile aliases. Proxy secrets are bound to the profile and endpoint. No unlock requirement; real key lifecycle and invalidation unverified. |
| Never share cookies or tokens across sessions | UNVERIFIED | Provider isolation, downloads, exports, callbacks and background work have not been verified together. |
| Protect databases and sidecars | PARTIAL | `RecordHelper` selects a per-ID database for named sessions. `SessionArchive` removes the database and its `-journal`, `-wal` and `-shm` files on retirement. No database encryption, icon isolation or live SQLite verification. |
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
| DNS leak protection on supported routes | MISSING | Verify resolution path independently; document VPN requirements. |
| SOCKS5 proxy | PARTIAL | `ProxyRouter.buildConfig` constructs a `socks5://` rule for WebView. No live SOCKS5 connection, DNS path or egress verification. |
| HTTP proxy | PARTIAL | A fake `ProxyController` received the expected `http://` rule in a host test. No real WebView traffic or proxy authentication verified. |
| HTTPS proxy | MISSING | Verify transport to proxy, not just HTTPS destinations. |
| Optional Tor | PARTIAL | `TorMode` (`f502f629`) checks for the expected Orbot route and a SOCKS5 greeting at `127.0.0.1:9050`. The manager offers Orbot and `BrowserApplication` calls `TorMode.checkStartup`. A SOCKS reply does not establish Tor use. |
| Apply proxy per workspace | PARTIAL | At cold start `BrowserApplication` sets or clears the bound profile’s WebView override. `BrowserActivity` waits for a decision before starting the browser (`6f763db1`). Legacy startup bypasses this gate. Restores, popups and workers need device tests. |
| Avoid direct fallback on proxy or Tor failure | PARTIAL | `ProxyRouter` (`a69f0869`, `6f763db1`) adds no direct fallback. For a configured proxy, an unsupported provider or an exception during setup blocks browser startup. A missing callback leaves startup pending. Only the Orbot endpoint gets a startup SOCKS probe. Other proxy reachability, Tor egress and traffic after startup are unverified. |
| Route or suspend native network work | MISSING | List updates use URLConnection; protected downloads must not use system manager. |
| No unnecessary telemetry | UNVERIFIED | Audit outbound traffic; no automatic public IP probes. |
| Clear identity status without false anonymity claims | PARTIAL | The startup screen distinguishes pending from blocked. Neither a successful override callback nor a saved setting identifies the actual exit IP. |
| Dashboard: current route and proxy/Tor status | PARTIAL | `PrivacyDashboardActivity` reads saved settings, not `sessionRoute()`. Its HTTP/SOCKS5 strings still say the browser does not apply the setting, despite the startup override. Actual route and Tor use remain unknown. |
| Dashboard: tracker statistics | MISSING | Tabs share in-memory totals and per-domain counts in the browser process. `BrowserApplication.trackerStats()` exposes them, but the dashboard does not read them. |
| Dashboard: privacy settings | MISSING | No interactive session privacy controls on the dashboard. |
| Dashboard: potential IP leaks | MISSING | No IP leak measurement or leak panel; unknown route is not a leak test. |

## Performance, tests and deliverables

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lazy-load sessions, avoid idle processes and inactive WebViews | PARTIAL | One startup profile is selected per process, but archive reads decrypt all profile records. No measurements of idle WebViews, workers or processes. |
| Optimize RAM and storage on low-end devices | UNVERIFIED | Measure cold start, switch p50/p95, PSS and disk for 1/10/100 workspaces. |
| Preserve tabs, bookmarks, downloads, adblock, settings, navigation and UI | UNVERIFIED | Run regressions including gestures, reader, media and backup. |
| Avoid unnecessary dependencies and rewrites | WORKS | Dependency diff from `2ad183dc` adds only test-scoped JUnit and Android JSON to `app/build.gradle`; no new runtime library. |
| Automated cookie and login A/B isolation | MISSING | Same controlled origin, distinct accounts, verify both directions. |
| Automated LocalStorage and IndexedDB isolation | MISSING | Write/read/mutate distinct markers; compare after restart. |
| Automated worker and cache isolation | MISSING | Inspect Cache Storage and HTTP cache independently. |
| Automated history, bookmark and app data isolation | PARTIAL | The historical 25-test host run includes bookmark path selection and retirement of inactive database and sidecar files. These are file checks, not Android SQLite, history or UI tests. Current suite unverified. |
| Automated switching and restoration | PARTIAL | `SessionIsolationTest` reopens files, switches selections and verifies URLs and index. No real Android process restart or UI test. |
| Automated clear and deletion isolation | PARTIAL | Historical host tests cover inactive deletion, tab snapshots, bookmark files and sidecars, survivor preservation, active deletion refusal and name reuse. Full device clear/delete remains unverified. |
| Automated proxy routing and IP leak checks | PARTIAL | Three `ProxyRouterTest` host tests cover HTTP set/clear callback ordering, unsupported providers and a provider exception when clearing. No network traffic, DNS, Tor, WebRTC, worker or native leak checks. |
| Automated crash recovery and data integrity | PARTIAL | Host tests reject invalid state and stale writes, and exercise retry on reopen after simulated key deletion failure or a blocked file. No real process-kill tests. |
| Complete implementation without placeholder security | MISSING | Shared storage, incomplete UI and deletion, unenforced policies and unverified traffic and session boundaries prevent an isolation guarantee. |
| Architecture documentation | WORKS | ARCHITECTURE-ISOLATION.md tracks baseline, decision and gates. |
| Security and isolation report | WORKS | The [security report](SECURITY-ISOLATION-REPORT.md) covers `d7668b64`. It predates archive encryption (`3a0d3eb4`), the snapshot deletion fix (`5a007f98`) and the WebView routing changes. |
| Test results with OS and provider versions | PARTIAL | See [test evidence](#test-evidence). The last recorded pass predates `5d4b9613`. No Android instrumentation, device OS or WebView provider/version recorded. |
| Document known WebView limitations | WORKS | Architecture documents process, provider, routing and encryption constraints. |
| Performance and memory analysis | MISSING | No device measurements yet. |
| Update build configuration as needed | PARTIAL | Build Tools 37.0.0 selected to match the available SDK. Invoke the non-executable wrapper with `bash gradlew`. Verification pending. |
| Compile debug APK and resolve errors before advancing | BROKEN | Last recorded combined build stopped before assembly on missing Build Tools 36.0.0. Current configuration unverified. No verified debug APK, install or launch. |
| Final MISSION-REPORT.md with checklist evidence | PARTIAL | The [mission report](MISSION-REPORT.md) covers `d7668b64`. Its deletion, routing and test results are historical. Final acceptance and sign-off remain open. |
| Clean committed tree and MISSION-DONE marker | MISSING | Do not mark the mission complete or release an APK while build, security and device gates are open. |
