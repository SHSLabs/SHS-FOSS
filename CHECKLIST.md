# SHS-FOSS mission checklist

**Incomplete at `82f3ceec`** (architecture baseline `2ad183dc`). **Host suite BROKEN:** the new bookmark tests do not compile. **APK BROKEN:** the offline debug build failed before producing a verified APK.

**UNVERIFIED-ON-DEVICE** — no verified install, launch, account isolation or leak tests. **Proxy routing PARTIAL:** named sessions request a WebView override or clear it at startup. A callback does not prove where traffic went. The WebView client now checks tracker rules, but the browser still does not call the PIN, Tor or fingerprinting helpers. Do not rely on these sessions to separate accounts or hide network identity.

[Architecture and acceptance gates](ARCHITECTURE-ISOLATION.md) · [Mission report](MISSION-REPORT.md) and [security and isolation report](SECURITY-ISOLATION-REPORT.md) (both cover `d7668b64`, not this revision).

`WORKS` means evidence for the stated scope only. `PARTIAL` means part of the demand exists but work remains. `BROKEN` means an observed failure. `MISSING` means the required capability is absent. `UNVERIFIED` means the outcome is not established. All Android runtime behavior remains **UNVERIFIED-ON-DEVICE**, even where host tests pass.

**86 demands:** 14 `WORKS`, 37 `PARTIAL`, 2 `BROKEN`, 22 `MISSING`, 11 `UNVERIFIED`.

## Test evidence at `82f3ceec`

- **Full host suite:** `javac` reported eight unresolved calls to `SessionProfile.bookmarkDatabase(Path)` in the two new `SessionIsolationTest` methods. JUnit did not run any of the 25 tests.
- **Comparison run only:** all 23 tests from `5aba537a` passed against the same production sources (12 isolation, 4 privacy, 4 proxy settings, 3 routing). Only `SessionIsolationTest.java` changed between the two commits. This direct JVM run used test keys and a fake proxy controller. It did not test bookmark isolation.
- **Android build:** offline `assembleDebug` failed with “Could not dispatch a message to the daemon.” This is a separate failure from the host test compilation errors.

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
| Commit and push verified slices only to approved repository | PARTIAL | The approved branch contains `82f3ceec`. The host suite and Android build are broken. Device checks remain open. No release. |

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
| Separate bookmarks | MISSING | `RecordHelper` still opens shared `Ninja4.db`. `82f3ceec` adds tests only, not per-session bookmark storage. |
| Separate history | MISSING | RecordHelper uses shared app database. |
| Separate HTTP cache, previews and icons | PARTIAL | A suffix may separate provider cache. App previews, favicon storage and cache cleanup still need independent scoping and tests. |
| Separate LocalStorage | UNVERIFIED | Suffix requested at startup; no same-origin LocalStorage marker test on device. |
| Separate IndexedDB | UNVERIFIED | Suffix requested at startup; no same-origin IndexedDB marker test on device. |
| Separate service workers and Cache Storage | UNVERIFIED | No device evidence for worker lifetime, Cache Storage or requests after a switch. |
| Separate site permissions and grants | MISSING | Site policies are not workspace grants. |
| Separate downloads and metadata | MISSING | NinjaDownloadListener delegates to system DownloadManager. |
| Separate preferences | PARTIAL | Session profiles hold proxy and privacy choices. General browser and site preferences are not partitioned. |
| Separate proxy configuration | WORKS | Configuration only: `SessionProxyTest` covers HTTP/SOCKS5 validation and persistence by ID. No editor. `ProxyRouter` uses the endpoint, not the stored credentials. |
| Separate privacy configuration | WORKS | Configuration only: `SessionPrivacyTest` covers per-ID flags, inheritance and malformed settings. The WebView client reads the tracker policy for the startup profile. Fingerprinting and WebRTC controls remain unenforced. |
| Switch safely; restore tabs and state | PARTIAL | Host tests cover selection, stale writes and tab restoration. `BrowserApplication` requires a cold restart; no complete UI handoff or proof the outgoing process stopped. |
| Clear one workspace without touching others | PARTIAL | `DeleteUtils` skips pending restarts and limits hard-coded legacy cleanup. No complete scoped clear or comparison of other sessions on device. |
| Delete one workspace without touching others | PARTIAL | `5a007f98` fixes the retained tab snapshot in host tests. Deleting inactive A removes its snapshot files and preserves B’s encrypted snapshot byte-for-byte. WebView and shared app data removal remain unverified. |

## Session manager and security

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lightweight manager preserving existing UI | PARTIAL | Settings, strings and manifest entries exist at `00fbac7f`, but `Fragment_settings` references `SessionManagerActivity` and the tracked tree has no implementation. |
| Create empty workspace | PARTIAL | `createFirstSession` and `SessionStore.create` allocate new IDs and directory names. No verified empty browser or manager flow. |
| Rename workspace | WORKS | Registry only: rename preserves ID, directory and settings in host tests. No verified UI. |
| Delete from manager | MISSING | `deleteInactive` handles archive records, keys and snapshots; no confirmed manager UI flow or full workspace wipe. |
| Duplicate configuration only | PARTIAL | `SessionStore.duplicateConfiguration` (`5aba537a`) creates a new inactive ID and directory name, copying only tracker, fingerprinting and WebRTC flags. Three host tests cover independent copies, no proxy, credentials or tabs, and rejection of invalid input. No manager UI or device verification. |
| Switch from manager | MISSING | No tracked manager activity to invoke the restart-based switch from settings. |
| Lock and unlock workspace | PARTIAL | `SessionLock` (`2454a883`) keeps per-ID salted PIN hashes and lock state in memory. It can verify, lock and unlock, but enrollment is lost when the process exits. No UI or browser access checks; locking does not revoke access. |
| Per-session settings, privacy, proxy and Tor UI | MISSING | Stored options and a read-only status screen are not settings editors. |
| Encrypt app-controlled sensitive data at rest | PARTIAL | `3a0d3eb4` adds AES-256-GCM for the registry, active selection, profiles, tab snapshots and optional proxy credentials. This does not cover shared databases or WebView storage. |
| Android Keystore and secure credentials | PARTIAL | `SessionCipher.AndroidKeys` uses separate registry and per-profile aliases. Proxy secrets are bound to the profile and endpoint. No unlock requirement; real key lifecycle and invalidation unverified. |
| Never share cookies or tokens across sessions | UNVERIFIED | Provider isolation, downloads, exports, callbacks and background work have not been verified together. |
| Protect databases and sidecars | MISSING | No per-session bookmark database or cleanup of its `-journal`, `-wal` and `-shm` files. The new deletion test cannot compile. Icons also need scoping. |
| Scope imports and exports; exclude private state from backup | PARTIAL | `sessions.enc` and `tabs-<id>.enc` use no-backup storage. Legacy import cleans up plaintext session files after publication. App backup remains enabled and exports are not session-scoped. |
| Secure deletion | PARTIAL | Inactive deletion drops the profile and proxy secret, requests key revocation and removes plaintext, encrypted and temporary tab files. A pending deletion is retried on read. No device proof of key removal or complete erasure. |
| Avoid secret logging | UNVERIFIED | Audit logs, errors and diagnostics for sensitive values. |
| Recover after crashes without mixing state | PARTIAL | First enrollment and selection commit together. The archive uses atomic replacement and retries pending migration cleanup or deletion. No end-to-end process-kill or backup restore tests. |

## Privacy and network

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Block third-party trackers, scripts and domains | PARTIAL | `NinjaWebViewClient.shouldInterceptRequest` (`54a41328`) returns an empty response for third-party HTTP(S) subresources matching `TrackerBlocker` rules when session or site blocking is enabled. The tracker check skips main frames and unknown page hosts. Redirects, workers and blocking on device remain unverified. |
| Configurable fingerprinting defenses | PARTIAL | `FingerprintGuard` (`72168f97`) maps privacy rules to requested canvas, WebGL and audio noise. No WebView script applies the noise; no measured effect. |
| Limit WebRTC IP leaks where possible | PARTIAL | `FingerprintGuard` requests a peer-connection block and would deny page JavaScript if the block was not installed at document start. The browser neither installs that block nor calls the policy. No ICE or IP leak tests. |
| DNS leak protection on supported routes | MISSING | Verify resolution path independently; document VPN requirements. |
| SOCKS5 proxy | PARTIAL | `ProxyRouter.buildConfig` constructs a `socks5://` rule for WebView. No live SOCKS5 connection, DNS path or egress verification. |
| HTTP proxy | PARTIAL | A fake `ProxyController` received the expected `http://` rule in a host test. No real WebView traffic or proxy authentication verified. |
| HTTPS proxy | MISSING | Verify transport to proxy, not just HTTPS destinations. |
| Optional Tor | PARTIAL | `TorMode` (`f502f629`) checks for the expected Orbot route and a SOCKS5 greeting at `127.0.0.1:9050`. No browser caller or Tor control. A SOCKS reply does not establish Tor use. |
| Apply proxy per workspace | PARTIAL | At cold start `BrowserApplication` sets or clears the bound profile’s WebView override. `BrowserActivity` waits for a decision before starting the browser (`6f763db1`). Legacy startup bypasses this gate. Restores, popups and workers need device tests. |
| Avoid direct fallback on proxy or Tor failure | PARTIAL | `ProxyRouter` (`a69f0869`, `6f763db1`) adds no direct fallback. For a configured proxy, an unsupported provider or an exception during setup blocks browser startup. A missing callback leaves startup pending. The gate does not check reachability, Tor status or traffic after startup. |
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
| Automated history, bookmark and app data isolation | BROKEN | The two tests at `82f3ceec` target bookmark paths across switches, renames and duplication, and inactive database and sidecar deletion. Neither compiles. Earlier host tests cover metadata, settings and tabs, not Android databases or history. |
| Automated switching and restoration | PARTIAL | `SessionIsolationTest` reopens files, switches selections and verifies URLs and index. No real Android process restart or UI test. |
| Automated clear and deletion isolation | PARTIAL | The 23-test comparison run covers inactive deletion, all four tab snapshot paths, survivor preservation, active deletion refusal and name reuse. Bookmark cleanup and full device clear/delete remain unverified. |
| Automated proxy routing and IP leak checks | PARTIAL | Three `ProxyRouterTest` host tests cover HTTP set/clear callback ordering, unsupported providers and a provider exception when clearing. No network traffic, DNS, Tor, WebRTC, worker or native leak checks. |
| Automated crash recovery and data integrity | PARTIAL | Host tests reject invalid state and stale writes, and exercise retry on reopen after simulated key deletion failure or a blocked file. No real process-kill tests. |
| Complete implementation without placeholder security | MISSING | Shared storage, incomplete UI and deletion, unenforced policies and unverified traffic and session boundaries prevent an isolation guarantee. |
| Architecture documentation | WORKS | ARCHITECTURE-ISOLATION.md tracks baseline, decision and gates. |
| Security and isolation report | WORKS | The [security report](SECURITY-ISOLATION-REPORT.md) covers `d7668b64`. It predates archive encryption (`3a0d3eb4`), the snapshot deletion fix (`5a007f98`) and the WebView routing changes. |
| Test results with OS and provider versions | PARTIAL | See [test evidence](#test-evidence-at-82f3ceec). Only the pre-bookmark suite passed. No Android instrumentation, device OS or WebView provider/version recorded. |
| Document known WebView limitations | WORKS | Architecture documents process, provider, routing and encryption constraints. |
| Performance and memory analysis | MISSING | No device measurements yet. |
| Update build configuration as needed | PARTIAL | Test dependencies added; the wrapper is not executable in Git. Invoking via `bash` did not produce a verified build. |
| Compile debug APK and resolve errors before advancing | BROKEN | **APK BROKEN** — offline `assembleDebug` at `82f3ceec` failed during Gradle daemon communication. No verified debug APK, install or launch. |
| Final MISSION-REPORT.md with checklist evidence | PARTIAL | The [mission report](MISSION-REPORT.md) covers `d7668b64`. Its deletion, routing and test results are historical. Final acceptance and sign-off remain open. |
| Clean committed tree and MISSION-DONE marker | MISSING | Do not mark the mission complete or release an APK while build, security and device gates are open. |
