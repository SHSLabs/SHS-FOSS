# SHS-FOSS mission checklist

**Incomplete at `5a007f98`** (architecture baseline `2ad183dc`). **APK BROKEN** — reported Gradle memory pressure. **Proxy routing MISSING** — saving an endpoint does not route traffic. **UNVERIFIED-ON-DEVICE** — no Android install, launch or isolation proof. Do not rely on these sessions to separate accounts or hide network identity.

[Mission report](MISSION-REPORT.md) · [Security and isolation report at `d7668b64`](SECURITY-ISOLATION-REPORT.md) · [Architecture and acceptance gates](ARCHITECTURE-ISOLATION.md)

`WORKS` means evidence for the stated scope only. `PARTIAL` means part of the demand exists but work remains. `BROKEN` means an observed failure. `MISSING` means the required capability is absent. `UNVERIFIED` means the outcome is not established. All Android runtime behavior remains **UNVERIFIED-ON-DEVICE**, even where host tests pass.

**86 demands:** 14 `WORKS`, 28 `PARTIAL`, 1 `BROKEN`, 30 `MISSING`, 13 `UNVERIFIED`.

## Baseline and delivery order

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Inspect code, dependencies, navigation, WebView, storage, cookies and settings | WORKS | Source audit in ARCHITECTURE-ISOLATION.md, Current boundaries; app/build.gradle. |
| Evaluate profile APIs vs process/data-directory isolation and document limits before coding | WORKS | Architecture decision at `2ad183dc`: one immutable directory per browser process; provider limitations documented. |
| Identify security risks, blockers and incremental design | WORKS | Architecture: transition order, routing gaps, data controls and acceptance gates. |
| Rename app to SHS-FOSS, preserve application ID | WORKS | Branding checkpoint `2ad183dc`; app/build.gradle retains de.baumann.browser. |
| Full README, build instructions, limitations, upstream attribution and licence | WORKS | README.md at `2ad183dc` distinguishes current from planned features. |
| Confirm approved upload to SHSLabs/SHS-FOSS | WORKS | Before this documentation update, `git ls-remote` confirmed that `SHSLabs/SHS-FOSS` `main` matched local `5a007f98`. |
| Maintain per-demand checklist with evidence | WORKS | This file; update in each implementation checkpoint. |
| Commit and push verified slices only to approved repository | PARTIAL | Checkpoints through `5a007f98` are on the approved branch. Android build and device gates have not passed. No release. |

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
| Separate bookmarks | MISSING | RecordHelper opens shared Ninja4.db. |
| Separate history | MISSING | RecordHelper uses shared app database. |
| Separate HTTP cache, previews and icons | PARTIAL | A suffix may separate provider cache. App previews, favicon storage and cache cleanup still need independent scoping and tests. |
| Separate LocalStorage | UNVERIFIED | Suffix requested at startup; no same-origin LocalStorage marker test on device. |
| Separate IndexedDB | UNVERIFIED | Suffix requested at startup; no same-origin IndexedDB marker test on device. |
| Separate service workers and Cache Storage | UNVERIFIED | No device evidence for worker lifetime, Cache Storage or requests after a switch. |
| Separate site permissions and grants | MISSING | Site policies are not workspace grants. |
| Separate downloads and metadata | MISSING | NinjaDownloadListener delegates to system DownloadManager. |
| Separate preferences | PARTIAL | Session profiles hold proxy and privacy choices. General browser and site preferences are not partitioned. |
| Separate proxy configuration | WORKS | `SessionProxyTest` covers HTTP/SOCKS5 endpoint validation and persistence by ID. Encrypted credential storage exists but is not covered by those tests. No editor or routing. |
| Separate privacy configuration | WORKS | Storage and rule calculation only: `SessionPrivacyTest` covers tracker, fingerprinting and WebRTC flags, inheritance and malformed settings. No browser enforcement demonstrated. |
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
| Duplicate configuration only | MISSING | Allowlist non-sensitive settings; no secrets, browsing data or URLs. |
| Switch from manager | MISSING | No tracked manager activity to invoke the restart-based switch from settings. |
| Lock and unlock workspace | MISSING | Require authentication and revoke active access. |
| Per-session settings, privacy, proxy and Tor UI | MISSING | Stored options and a read-only status screen are not settings editors. |
| Encrypt app-controlled sensitive data at rest | PARTIAL | `3a0d3eb4` adds AES-256-GCM for the registry, active selection, profiles, tab snapshots and optional proxy credentials. This does not cover shared databases or WebView storage. |
| Android Keystore and secure credentials | PARTIAL | `SessionCipher.AndroidKeys` uses separate registry and per-profile aliases. Proxy secrets are bound to the profile and endpoint. No unlock requirement; real key lifecycle and invalidation unverified. |
| Never share cookies or tokens across sessions | UNVERIFIED | Provider isolation, downloads, exports, callbacks and background work have not been verified together. |
| Protect databases and sidecars | MISSING | Namespace SQLite, WAL, SHM and icons. |
| Scope imports and exports; exclude private state from backup | PARTIAL | `sessions.enc` and `tabs-<id>.enc` use no-backup storage. Legacy import cleans up plaintext session files after publication. App backup remains enabled and exports are not session-scoped. |
| Secure deletion | PARTIAL | Inactive deletion drops the profile and proxy secret, requests key revocation and removes plaintext, encrypted and temporary tab files. A pending deletion is retried on read. No device proof of key removal or complete erasure. |
| Avoid secret logging | UNVERIFIED | Audit logs, errors and diagnostics for sensitive values. |
| Recover after crashes without mixing state | PARTIAL | First enrollment and selection commit together. The archive uses atomic replacement and retries pending migration cleanup or deletion. No end-to-end process-kill or backup restore tests. |

## Privacy and network

| Demand | Status | Evidence or outstanding work |
| --- | --- | --- |
| Block third-party trackers, scripts and domains | UNVERIFIED | Existing blocking code and the session tracker flag do not prove per-session filtering of subresources or redirects. |
| Configurable fingerprinting defenses | PARTIAL | Privacy flags combine with site rules in host tests. No verified WebView application or measured effect. |
| Limit WebRTC IP leaks where possible | UNVERIFIED | A saved WebRTC restriction is not an ICE policy. No controlled network observations. |
| DNS leak protection on supported routes | MISSING | Verify resolution path independently; document VPN requirements. |
| SOCKS5 proxy | MISSING | Saved endpoints and optional credentials do not provide SOCKS5 routing or egress verification. |
| HTTP proxy | MISSING | No HTTP proxy applied to WebView or native requests, even with settings saved. |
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
| Lazy-load sessions, avoid idle processes and inactive WebViews | PARTIAL | One startup profile is selected per process, but archive reads decrypt all profile records. No measurements of idle WebViews, workers or processes. |
| Optimize RAM and storage on low-end devices | UNVERIFIED | Measure cold start, switch p50/p95, PSS and disk for 1/10/100 workspaces. |
| Preserve tabs, bookmarks, downloads, adblock, settings, navigation and UI | UNVERIFIED | Run regressions including gestures, reader, media and backup. |
| Avoid unnecessary dependencies and rewrites | WORKS | Dependency diff from `2ad183dc` adds only test-scoped JUnit and Android JSON to `app/build.gradle`; no new runtime library. |
| Automated cookie and login A/B isolation | MISSING | Same controlled origin, distinct accounts, verify both directions. |
| Automated LocalStorage and IndexedDB isolation | MISSING | Write/read/mutate distinct markers; compare after restart. |
| Automated worker and cache isolation | MISSING | Inspect Cache Storage and HTTP cache independently. |
| Automated history, bookmark and app data isolation | PARTIAL | Host tests check profile metadata, settings and tabs. No Android history, bookmark, permission, download, export or database comparisons. |
| Automated switching and restoration | PARTIAL | `SessionIsolationTest` reopens files, switches selections and verifies URLs and index. No real Android process restart or UI test. |
| Automated clear and deletion isolation | PARTIAL | Host tests check inactive deletion, all four snapshot paths, survivor preservation, active deletion refusal and name reuse. No full clear/delete device tests. |
| Automated proxy routing and IP leak checks | MISSING | Observe direct, proxy, failed route, Tor, DNS, WebRTC, native jobs and workers. |
| Automated crash recovery and data integrity | PARTIAL | Host tests reject invalid state and stale writes, and exercise retry on reopen after simulated key deletion failure or a blocked file. No real process-kill tests. |
| Complete implementation without placeholder security | MISSING | Shared app storage, incomplete UI and deletion, missing routing and unverified runtime boundaries prevent an isolation guarantee. |
| Architecture documentation | WORKS | ARCHITECTURE-ISOLATION.md tracks baseline, decision and gates. |
| Security and isolation report | WORKS | The [security report](SECURITY-ISOLATION-REPORT.md) covers `d7668b64`. Its plaintext storage and snapshot retention findings predate `3a0d3eb4` and `5a007f98`; see the [mission report](MISSION-REPORT.md) for current evidence. |
| Test results with OS and provider versions | PARTIAL | 17 host JUnit tests passed (9 isolation, 4 privacy, 4 proxy) with in-memory test keys. No device run; Android OS and WebView provider/version not measured. |
| Document known WebView limitations | WORKS | Architecture documents process, provider, routing and encryption constraints. |
| Performance and memory analysis | MISSING | No device measurements yet. |
| Update build configuration as needed | PARTIAL | Test dependencies added; the wrapper is not executable in Git. Invoking via `bash` did not produce a verified build. |
| Compile debug APK and resolve errors before advancing | BROKEN | **APK BROKEN** — prior memory pressure reported; the recorded offline retry failed communicating with the Gradle daemon. No verified debug APK, install or launch. |
| Final MISSION-REPORT.md with checklist evidence | PARTIAL | [Mission report](MISSION-REPORT.md) delivered for this checkpoint. Final acceptance and sign-off remain open. |
| Clean committed tree and MISSION-DONE marker | MISSING | Do not mark the mission complete or release an APK while build, security and device gates are open. |
