# SHS-FOSS mission checklist

**Incomplete at `d7668b64`** (architecture baseline `2ad183dc`). **APK BROKEN** — reported Gradle memory pressure. **Proxy routing MISSING** — saving an endpoint does not route traffic. **UNVERIFIED-ON-DEVICE** — no Android install, launch or isolation proof. Do not rely on these sessions to separate accounts or hide network identity.

[Mission report](MISSION-REPORT.md) · [Security and isolation report](SECURITY-ISOLATION-REPORT.md) · [Architecture and acceptance gates](ARCHITECTURE-ISOLATION.md)

`WORKS` means evidence for the stated scope only. `PARTIAL` means part of the demand exists but work remains. `BROKEN` means an observed failure. `MISSING` means the required capability is absent. `UNVERIFIED` means the outcome is not established. All Android runtime behavior remains **UNVERIFIED-ON-DEVICE**, even where host tests pass.

**86 demands:** 14 `WORKS`, 23 `PARTIAL`, 2 `BROKEN`, 34 `MISSING`, 13 `UNVERIFIED`.

## Baseline and delivery order

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Inspect code, dependencies, navigation, WebView, storage, cookies and settings | WORKS | Source audit in ARCHITECTURE-ISOLATION.md, Current boundaries; app/build.gradle. |
| Evaluate profile APIs vs process/data-directory isolation and document limits before coding | WORKS | Architecture decision at `2ad183dc`: one immutable directory per browser process; provider limitations documented. |
| Identify security risks, blockers and incremental design | WORKS | Architecture: transition order, routing gaps, data controls and acceptance gates. |
| Rename app to SHS-FOSS, preserve application ID | WORKS | Branding checkpoint `2ad183dc`; app/build.gradle retains de.baumann.browser. |
| Full README, build instructions, limitations, upstream attribution and licence | WORKS | README.md at `2ad183dc` distinguishes current from planned features. |
| Confirm approved upload to SHSLabs/SHS-FOSS | WORKS | Before this documentation update, `git ls-remote` confirmed `SHSLabs/SHS-FOSS` `main` matched local `d7668b64`. |
| Maintain per-demand checklist with evidence | WORKS | This file; update in each implementation checkpoint. |
| Commit and push verified slices only to approved repository | PARTIAL | Checkpoints through `d7668b64` are on the approved branch. Android build and device gates have not passed. No release. |

## Session boundaries — highest priority

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Resource-limited number of independent workspaces without fixed slots | PARTIAL | `SessionStore` uses a dynamic registry and UUIDs, not fixed slots. Resource limits and independent workspaces are untested. |
| Bind real WebView data directory before initialization; never fall back to shared storage | UNVERIFIED | `BrowserApplication.attachBaseContext` calls `WebView.setDataDirectorySuffix` for a selected profile and does not retry on failure. Verify provider initialization order on device. |
| Preserve legacy data exclusively in original workspace | PARTIAL | `profileForStartup` allows unsuffixed startup before enrollment. A first named profile gets a fresh suffix; migration, return to legacy data and recovery are not established. |
| Prevent cross-session reads and writes on all normal entry points | PARTIAL | Selected tab writes and some lifecycle paths are guarded. Verify exported entries, popups, services, restores and callbacks across restarts. |
| Independent tabs and selected tab | PARTIAL | `SessionManager.State` persists URL lists and selected index by ID. Host round trips pass; `BrowserActivity` save/restore is unverified on Android. |
| Separate cookies | UNVERIFIED | Named profiles request distinct WebView directories. No provider cookie read/write or download test. |
| Independent same-site logins and tokens | UNVERIFIED | No two-account login, logout or token separation evidence for a real WebView. |
| Separate saved passwords | MISSING | No workspace-scoped credential boundary. |
| Separate autofill | MISSING | External providers not isolated; disable until safe. |
| Separate bookmarks | MISSING | RecordHelper opens shared Ninja4.db. |
| Separate history | MISSING | RecordHelper uses shared app database. |
| Separate HTTP cache, previews and icons | PARTIAL | A suffix may separate provider cache. App previews, favicon storage and cache cleanup still need independent scoping and tests. |
| Separate LocalStorage | UNVERIFIED | Suffix requested at startup; no same-origin LocalStorage marker test on device. |
| Separate IndexedDB | UNVERIFIED | Suffix requested at startup; no same-origin IndexedDB marker test on device. |
| Separate service workers and Cache Storage | UNVERIFIED | No device evidence for worker lifetime, Cache Storage or requests after a switch. |
| Separate site permissions and grants | MISSING | Site policies are not workspace grants. |
| Separate downloads and metadata | MISSING | NinjaDownloadListener delegates to system DownloadManager. |
| Separate preferences | PARTIAL | Session profiles hold proxy and privacy choices. General browser and site preferences are not partitioned. |
| Separate proxy configuration | WORKS | Storage only: `SessionProxyTest` covers HTTP/SOCKS5 endpoint validation, legacy profiles and persistence by ID. No credentials, editor or routing. |
| Separate privacy configuration | WORKS | Storage and rule calculation only: `SessionPrivacyTest` covers tracker, fingerprinting and WebRTC flags, inheritance and malformed settings. No browser enforcement demonstrated. |
| Switch safely; restore tabs and state | PARTIAL | Host tests cover selection, stale writes and tab restoration. `BrowserApplication` requires a cold restart; no complete UI handoff or proof the outgoing process stopped. |
| Clear one workspace without touching others | PARTIAL | `DeleteUtils` skips pending restarts and limits hard-coded legacy cleanup. No complete scoped clear or comparison of other sessions on device. |
| Delete one workspace without touching others | BROKEN | `deleteInactive` removes the registry entry but a host check found the deleted profile’s `tabs-<id>.json` unchanged. No verified WebView removal. |

## Session manager and security

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lightweight manager preserving existing UI | PARTIAL | Settings, strings and manifest entries exist at `00fbac7f`, but `Fragment_settings` references `SessionManagerActivity` and the tracked tree has no implementation. |
| Create empty workspace | PARTIAL | `createFirstSession` and `SessionStore.create` allocate new IDs and directory names. No verified empty browser or manager flow. |
| Rename workspace | WORKS | Registry only: rename preserves ID, directory and settings in host tests. No verified UI. |
| Delete from manager | MISSING | Inactive registry removal is not a confirmed manager deletion flow or data wipe. |
| Duplicate configuration only | MISSING | Allowlist non-sensitive settings; no secrets, browsing data or URLs. |
| Switch from manager | MISSING | No tracked manager activity to invoke the restart-based switch from settings. |
| Lock and unlock workspace | MISSING | Require authentication and revoke active access. |
| Per-session settings, privacy, proxy and Tor UI | MISSING | Stored options and a read-only status screen are not settings editors. |
| Encrypt app-controlled sensitive data at rest | MISSING | Need authenticated encryption bound to workspace and record; document provider limits. |
| Android Keystore and secure credentials | MISSING | Require scoped keys, authentication and denial on invalidation. |
| Never share cookies or tokens across sessions | UNVERIFIED | Provider isolation, downloads, exports, callbacks and background work have not been verified together. |
| Protect databases and sidecars | MISSING | Namespace SQLite, WAL, SHM and icons. |
| Scope imports and exports; exclude private state from backup | MISSING | `active-session` and tab snapshots use no-backup storage, but `sessions.json` is in files storage, backup is enabled and exports are not session-scoped. |
| Secure deletion | MISSING | No key revocation or verified closed-store cleanup. Inactive deletion leaves URL data behind. |
| Avoid secret logging | UNVERIFIED | Audit logs, errors and diagnostics for sensitive values. |
| Recover after crashes without mixing state | PARTIAL | Staged enrollment, atomic file replacement and rejection of invalid selections exist. No end-to-end crash, backup restore or interrupted cleanup tests. |

## Privacy and network

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Block third-party trackers, scripts and domains | UNVERIFIED | Existing blocking code and the session tracker flag do not prove per-session filtering of subresources or redirects. |
| Configurable fingerprinting defenses | PARTIAL | Privacy flags combine with site rules in host tests. No verified WebView application or measured effect. |
| Limit WebRTC IP leaks where possible | UNVERIFIED | A saved WebRTC restriction is not an ICE policy. No controlled network observations. |
| DNS leak protection on supported routes | MISSING | Verify resolution path independently; document VPN requirements. |
| SOCKS5 proxy | MISSING | Only the requested endpoint is stored. No SOCKS5 routing or egress verification. |
| HTTP proxy | MISSING | Only the requested endpoint is stored. No HTTP proxy applied to WebView or native requests. |
| HTTPS proxy | MISSING | Verify transport to proxy, not just HTTPS destinations. |
| Optional Tor | MISSING | Require live Tor service and route evidence. |
| Apply proxy per workspace | MISSING | Gate first navigation, restored pages, popups and workers on route readiness. |
| Avoid direct fallback on proxy or Tor failure | MISSING | Block protected requests when unsupported, unavailable or transitioning. |
| Route or suspend native network work | MISSING | List updates use URLConnection; protected downloads must not use system manager. |
| No unnecessary telemetry | UNVERIFIED | Audit outbound traffic; no automatic public IP probes. |
| Clear identity status without false anonymity claims | PARTIAL | Dashboard strings separate saved settings from unknown network state. No verified navigation to the screen or observed identity. |
| Dashboard: current route and proxy/Tor status | PARTIAL | `PrivacyDashboardActivity` and variant manifests exist. Saved proxy type is labeled unapplied; route and Tor are unknown. No live measurement. |
| Dashboard: tracker statistics | MISSING | Dashboard says unavailable; no scoped counts. |
| Dashboard: privacy settings | MISSING | No interactive session privacy controls on the dashboard. |
| Dashboard: potential IP leaks | MISSING | No IP leak measurement or leak panel; unknown route is not a leak test. |

## Performance, tests and deliverables

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Lazy-load sessions, avoid idle processes and inactive WebViews | PARTIAL | One startup profile is bound per process by design. No measurements of idle WebViews, workers or processes. |
| Optimize RAM and storage on low-end devices | UNVERIFIED | Measure cold start, switch p50/p95, PSS and disk for 1/10/100 workspaces. |
| Preserve tabs, bookmarks, downloads, adblock, settings, navigation and UI | UNVERIFIED | Run regressions including gestures, reader, media and backup. |
| Avoid unnecessary dependencies and rewrites | WORKS | Dependency diff from `2ad183dc` adds only test-scoped JUnit and Android JSON to `app/build.gradle`; no new runtime library. |
| Automated cookie and login A/B isolation | MISSING | Same controlled origin, distinct accounts, verify both directions. |
| Automated LocalStorage and IndexedDB isolation | MISSING | Write/read/mutate distinct markers; compare after restart. |
| Automated worker and cache isolation | MISSING | Inspect Cache Storage and HTTP cache independently. |
| Automated history, bookmark and app data isolation | PARTIAL | Host tests check profile metadata, settings and tabs. No Android history, bookmark, permission, download, export or database comparisons. |
| Automated switching and restoration | PARTIAL | `SessionIsolationTest` reopens files, switches selections and verifies URLs and index. No real Android process restart or UI test. |
| Automated clear and deletion isolation | PARTIAL | Host tests check inactive deletion, surviving state and name reuse. A separate host check found retained URLs. No full clear/delete device tests. |
| Automated proxy routing and IP leak checks | MISSING | Observe direct, proxy, failed route, Tor, DNS, WebRTC, native jobs and workers. |
| Automated crash recovery and data integrity | PARTIAL | Tests reject invalid IDs, duplicate directories, unreadable snapshots and stale writes. No process-kill or interrupted lock/delete tests. |
| Complete implementation without placeholder security | MISSING | Shared app storage, incomplete UI, retained data, missing routing and unverified runtime boundaries prevent an isolation guarantee. |
| Architecture documentation | WORKS | ARCHITECTURE-ISOLATION.md tracks baseline, decision and gates. |
| Security and isolation report | WORKS | [Security and isolation report](SECURITY-ISOLATION-REPORT.md) records tested boundaries, retained data, shared stores and required device checks. |
| Test results with OS and provider versions | PARTIAL | 15 host JUnit tests passed (7 isolation, 4 privacy, 4 proxy). No device run; Android OS and WebView provider/version not measured. |
| Document known WebView limitations | WORKS | Architecture documents process, provider, routing and encryption constraints. |
| Performance and memory analysis | MISSING | No device measurements yet. |
| Update build configuration as needed | PARTIAL | Test dependencies added; the wrapper is not executable in Git. Invoking via `bash` did not produce a verified build. |
| Compile debug APK and resolve errors before advancing | BROKEN | **APK BROKEN** — reported Gradle daemon death under memory pressure. Offline retry exited 1: could not dispatch a message to the daemon. No debug APK, install or launch verified. |
| Final MISSION-REPORT.md with checklist evidence | PARTIAL | [Mission report](MISSION-REPORT.md) delivered for this checkpoint. Final acceptance and sign-off remain open. |
| Clean committed tree and MISSION-DONE marker | MISSING | Do not mark the mission complete or release an APK while build, security and device gates are open. |
