# SHS-FOSS mission checklist

Source: FOSS Browser Advanced Isolation & Multi-Session mission and approved SHS-FOSS update. Baseline: `2ad183dc`. The browser still has **one shared browsing context**. Do not use tabs to isolate accounts.

`WORKS` = evidence for the specific scope stated. `BROKEN` = observed failure. `MISSING` = not implemented. `UNVERIFIED` = not established. All runtime behavior without device evidence is **UNVERIFIED-ON-DEVICE**, including anything covered by host tests or a successful build. Paths below are relative to `app/src/main` unless otherwise indicated. See [architecture and risks](ARCHITECTURE-ISOLATION.md) for the audit and acceptance gates.

**86 demands:** 9 `WORKS`, 1 `BROKEN`, 64 `MISSING`, 12 `UNVERIFIED`.

## Baseline and delivery order

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Inspect code, dependencies, navigation, WebView, storage, cookies and settings | WORKS | Source audit in ARCHITECTURE-ISOLATION.md, Current boundaries; app/build.gradle. |
| Evaluate profile APIs vs process/data-directory isolation and document limits before coding | WORKS | Architecture decision at `2ad183dc`: one immutable directory per browser process; provider limitations documented. |
| Identify security risks, blockers and incremental design | WORKS | Architecture: transition order, routing gaps, data controls and acceptance gates. |
| Rename app to SHS-FOSS, preserve application ID | WORKS | Branding checkpoint `2ad183dc`; app/build.gradle retains de.baumann.browser. |
| Full README, build instructions, limitations, upstream attribution and licence | WORKS | README.md at `2ad183dc` distinguishes current from planned features. |
| Confirm approved upload to SHSLabs/SHS-FOSS | UNVERIFIED | Upload reported complete; compare main and local HEAD at each push. |
| Maintain per-demand checklist with evidence | WORKS | This file; update in each implementation checkpoint. |
| Commit and push verified slices only to approved repository | UNVERIFIED | Record checkpoint hashes and remote comparison during delivery. No release authorization. |

## Session boundaries — highest priority

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Resource-limited number of independent workspaces without fixed slots | MISSING | No workspace registry or lifetime management. |
| Bind real WebView data directory before initialization; never fall back to shared storage | MISSING | BrowserActivity and popup paths create unscoped NinjaWebViews. |
| Preserve legacy data exclusively in original workspace | MISSING | Need explicit enrollment and provenance for unsuffixed store. |
| Prevent cross-session reads and writes on all normal entry points | MISSING | Gate exported activities, intents, restores, popups, services and callbacks. |
| Independent tabs and selected tab | MISSING | BrowserActivity.saveTabs uses shared preferences. |
| Separate cookies | MISSING | NinjaWebView and NinjaDownloadListener use CookieManager.getInstance(). |
| Independent same-site logins and tokens | MISSING | Shared WebView store; no two-account proof. |
| Separate saved passwords | MISSING | No workspace-scoped credential boundary. |
| Separate autofill | MISSING | External providers not isolated; disable until safe. |
| Separate bookmarks | MISSING | RecordHelper opens shared Ninja4.db. |
| Separate history | MISSING | RecordHelper uses shared app database. |
| Separate HTTP cache, previews and icons | MISSING | BrowserActivity cache and FaviconHelper not scoped. |
| Separate LocalStorage | MISSING | No independent WebView directory binding. |
| Separate IndexedDB | MISSING | No independent WebView directory binding. |
| Separate service workers and Cache Storage | MISSING | No independent WebView directory binding or worker gate. |
| Separate site permissions and grants | MISSING | Site policies are not workspace grants. |
| Separate downloads and metadata | MISSING | NinjaDownloadListener delegates to system DownloadManager. |
| Separate preferences | MISSING | Default and named preferences shared across tabs. |
| Separate proxy configuration | WORKS | Storage only: `SessionProfile` and `SessionStore` persist an optional SOCKS5 or HTTP endpoint by session ID in `sessions.json`. [Host tests](app/src/test/java/de/baumann/browser/session/SessionProxyTest.java) cover legacy profiles, validation, rename, reopen, clear and delete. No credentials, UI or routing. |
| Separate privacy configuration | MISSING | Site rules do not isolate workspace policy. |
| Switch safely; restore tabs and state | MISSING | Need durable handoff, outgoing process death and stale callback rejection. |
| Clear one workspace without touching others | MISSING | DeleteUtils uses global managers and hard-coded app_webview/Default. |
| Delete one workspace without touching others | MISSING | Need tombstone, scoped cleanup and retry after interruption. |

## Session manager and security

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lightweight manager preserving existing UI | MISSING | Do not expose switching before all storage paths are gated. |
| Create empty workspace | MISSING | Need opaque random identity independent of display label. |
| Rename workspace | MISSING | Change display label only, never paths. |
| Delete from manager | MISSING | Require confirmation and scoped deletion. |
| Duplicate configuration only | MISSING | Allowlist non-sensitive settings; no secrets, browsing data or URLs. |
| Switch from manager | MISSING | Requires safe handoff and restoration. |
| Lock and unlock workspace | MISSING | Require authentication and revoke active access. |
| Per-session settings, privacy, proxy and Tor UI | MISSING | No workspace settings editor. |
| Encrypt app-controlled sensitive data at rest | MISSING | Need authenticated encryption bound to workspace and record; document provider limits. |
| Android Keystore and secure credentials | MISSING | Require scoped keys, authentication and denial on invalidation. |
| Never share cookies or tokens across sessions | MISSING | Gate downloads, exports, callbacks and background work. |
| Protect databases and sidecars | MISSING | Namespace SQLite, WAL, SHM and icons. |
| Scope imports and exports; exclude private state from backup | MISSING | BackupUtils uses app-wide paths; manifest enables backup. |
| Secure deletion | MISSING | Revoke keys and verify closed-store cleanup; no flash erasure guarantee. |
| Avoid secret logging | UNVERIFIED | Audit logs, errors and diagnostics for sensitive values. |
| Recover after crashes without mixing state | MISSING | Validate committed identity, lock state and pending cleanup before reopening. |

## Privacy and network

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Block third-party trackers, scripts and domains | UNVERIFIED | AdBlock and BannerBlock exist; verify hostile subresources and redirects. |
| Configurable fingerprinting defenses | UNVERIFIED | TrackingUtils injection depends on provider; measure limitations. |
| Limit WebRTC IP leaks where possible | UNVERIFIED | Need controlled ICE and network observations. |
| DNS leak protection on supported routes | MISSING | Verify resolution path independently; document VPN requirements. |
| SOCKS5 proxy | MISSING | Only the requested endpoint is stored. No SOCKS5 routing or egress verification. |
| HTTP proxy | MISSING | Only the requested endpoint is stored. No HTTP proxy applied to WebView or native requests. |
| HTTPS proxy | MISSING | Verify transport to proxy, not just HTTPS destinations. |
| Optional Tor | MISSING | Require live Tor service and route evidence. |
| Apply proxy per workspace | MISSING | Gate first navigation, restored pages, popups and workers on route readiness. |
| Avoid direct fallback on proxy or Tor failure | MISSING | Block protected requests when unsupported, unavailable or transitioning. |
| Route or suspend native network work | MISSING | List updates use URLConnection; protected downloads must not use system manager. |
| No unnecessary telemetry | UNVERIFIED | Audit outbound traffic; no automatic public IP probes. |
| Clear identity status without false anonymity claims | UNVERIFIED | README states limitations; distinguish requested, applied and observed routes in app. |
| Dashboard: current route and proxy/Tor status | MISSING | No verified route display. |
| Dashboard: tracker statistics | MISSING | Need scoped blocking counts. |
| Dashboard: privacy settings | MISSING | Need workspace-specific controls. |
| Dashboard: potential IP leaks | MISSING | Show unknown when unmeasured; proxy callback is not proof. |

## Performance, tests and deliverables

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lazy-load sessions, avoid idle processes and inactive WebViews | MISSING | Architecture proposes one active browser; measure process lifecycle. |
| Optimize RAM and storage on low-end devices | UNVERIFIED | Measure cold start, switch p50/p95, PSS and disk for 1/10/100 workspaces. |
| Preserve tabs, bookmarks, downloads, adblock, settings, navigation and UI | UNVERIFIED | Run regressions including gestures, reader, media and backup. |
| Avoid unnecessary dependencies and rewrites | UNVERIFIED | Compare build and functional changes at checkpoints. |
| Automated cookie and login A/B isolation | MISSING | Same controlled origin, distinct accounts, verify both directions. |
| Automated LocalStorage and IndexedDB isolation | MISSING | Write/read/mutate distinct markers; compare after restart. |
| Automated worker and cache isolation | MISSING | Inspect Cache Storage and HTTP cache independently. |
| Automated history, bookmark and app data isolation | MISSING | Check DBs, prefs, permissions, files, downloads and exports outside UI. |
| Automated switching and restoration | MISSING | Switch A/B/A, restore tabs and selection after process death. |
| Automated clear and deletion isolation | MISSING | Clear then delete A and compare B against original markers. |
| Automated proxy routing and IP leak checks | MISSING | Observe direct, proxy, failed route, Tor, DNS, WebRTC, native jobs and workers. |
| Automated crash recovery and data integrity | MISSING | Inject faults during switch, lock and delete; prove A cannot read or modify B. |
| Complete implementation without placeholder security | MISSING | Shared context remains; no isolation guarantee. |
| Architecture documentation | WORKS | ARCHITECTURE-ISOLATION.md tracks baseline, decision and gates. |
| Security and isolation report | MISSING | Record verified boundaries, residual risks and failure cases. |
| Test results with OS and provider versions | MISSING | Execute tests and distinguish host from device evidence. |
| Document known WebView limitations | WORKS | Architecture documents process, provider, routing and encryption constraints. |
| Performance and memory analysis | MISSING | No device measurements yet. |
| Update build configuration as needed | UNVERIFIED | Check SDK 37, JDK 21 and dependencies during build. |
| Compile debug APK and resolve errors before advancing | BROKEN | **APK BROKEN** — Gradle daemon dies under memory pressure (reported build failure). An earlier attempt also failed to fetch Android Gradle Plugin 9.3.3. No verified APK, install or launch. Host tests do not establish Android build success. |
| Final MISSION-REPORT.md with checklist evidence | MISSING | Only after all deliverables are verified. |
| Clean committed tree and MISSION-DONE marker | MISSING | Final gate only; do not publish APK or release without separate approval. |
