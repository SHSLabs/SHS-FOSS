# SHS-FOSS isolation architecture

Baseline: FOSS Browser v26 (`27314908`). Source audit, not a device test. **Only one shared browsing context exists today.** The design below is a migration plan, not a privacy guarantee.

## Current boundaries

The Java Android app targets SDK 37 (minimum 29). Material and AndroidX Preference supply UI, DocumentFile handles documents, AndroidX WebKit 1.18 bridges the installed WebView provider. OS version alone does not establish provider capabilities.

| Surface | Evidence under `app/src/main` | Consequence |
| --- | --- | --- |
| Navigation | Manifest exports BrowserActivity, ActivityShare and ActivityCustomSearches. BrowserActivity.addAlbum constructs NinjaWebView; NinjaWebChromeClient also constructs popups. | Gate cold launches, new intents, restores and popups before loading. |
| Tabs and sites | BrowserActivity.saveTabs/restoreTabsIfNeeded and Settings_ProfileList use preferences. NinjaWebView.getProfile is a site policy selector. | Site rules are not storage profiles. Default preferences and Settings_Menu's named preferences span tabs. |
| Engine | NinjaWebView, NinjaWebViewClient and NinjaDownloadListener use CookieManager.getInstance(). DeleteUtils uses WebStorage.getInstance(), a new WebView, global cache and a hard-coded app_webview/Default. | Shared credentials and origin stores; global clears are unsafe for multiple sessions. |
| App state | RecordHelper opens Ninja4.db; FaviconHelper has a separate SQLite store. BrowserActivity writes previews into cache. BackupUtils operates on app-wide paths. Manifest enables Android backup. | Namespace all stores including icons, temp files, sidecars and export/import. No session-specific encryption boundary. |
| Network | AdBlock and BannerBlock fetch lists with URLConnection. NinjaDownloadListener hands requests and cookies to Android DownloadManager. TrackingUtils uses provider-dependent script injection. | WebView routing alone misses native requests and public downloads. Scripts cannot guarantee anonymity. |
| Lifecycle | MediaPlaybackService, callbacks, permission prompts, static helpers and Android autofill can outlive a tab. | Destroying a tab does not revoke delegated access. |

## Decision: one active browser process, one immutable data directory

Use a small coordinator process without WebView and a single restartable `:browser` process, not a manifest process per session. An opaque random UUID identifies a workspace; names are mutable display data, never paths. No fixed number of stored sessions. The coordinator owns a durable registry, serialized transitions and an exclusive browser lease. Never trust an ID from a link or accept a missing registry as permission to open the default store.

In the browser process, obtain the committed lease and call `WebView.setDataDirectorySuffix` before **any** WebView, cookie, storage, provider or startup-library initialization. API 28+ covers minSdk. A suffix cannot be switched in a live process. Keep the original unsuffixed store exclusively for the legacy workspace, with explicit provenance. Reject bootstrap failures; never retry without the suffix. Audit merged manifest initializers and keep exported dispatchers out of the browser process. Move settings, media and background work behind the same lease. No multi-session UI until all paths are gated.

Alternative: AndroidX `MULTI_PROFILE` with ProfileStore and WebViewCompat.setProfile can bind views on supporting providers. It requires early binding of every popup, profile-specific manager APIs, and verified provider support for deletion and routing. It does not namespace Android data or guarantee independent process-wide proxy state. Do not substitute a shared default profile on unsupported devices.

1. Enroll legacy state once. Create new workspaces empty. Duplicate only allowlisted non-sensitive configuration, never arbitrary preference maps, URLs, cookies or proxy secrets.
2. On switch, block new requests, persist the outgoing tabs and selected index, revoke grants, stop media and jobs, close stores and end the old browser. Wait for confirmed process death before granting the next lease. Reject callbacks carrying stale generations.
3. Persist transition intent and commit atomically. On crash recover only a validated committed ID, require unlock again and resume pending deletion before browsing. Never replay another workspace's intent or restore bundle.
4. Tombstone before deletion. Revoke keys, remove that workspace's app files and provider data only when closed. Retry interrupted cleanup; never reuse IDs. Verify actual provider layout and cache removal on each supported version. No promise of physical erasure on flash or of exported copies.

## Data and network controls required before rollout

Bind every store to the immutable lease (including DB WAL/SHM, tab snapshots, site grants, cached icons, list preferences, downloads and metadata). No dynamic global 'current ID' in async code. Use Android Keystore keys per workspace, authenticated encryption with workspace and record identity as associated data, user authentication for locked keys, and deny on invalidation. Exclude private state from OS backup and device transfer. Separate explicit legacy backup from scoped exports. Avoid logging URLs and secrets. WebView-managed data is protected by Android's sandbox and device encryption, not an app-controlled encrypted vault. Independent encrypted WebView stores and external autofill isolation cannot be assumed. Disable external autofill for isolated sessions until a safe integration exists.

Apply routing before first navigation, including restores and workers. Feature-check proxy support, wait for completion and block protected traffic on failure. Route native jobs separately or suspend them. Never send protected downloads to the system manager. Verify proxy scheme support, DNS and WebRTC with controlled endpoints and network observation. Report requested vs applied vs independently observed routes separately. Tor requires an actual available Tor service. A proxy callback is not proof of egress or a kill switch. Device VPN enforcement may be necessary. No automatic public IP probes.

## Acceptance gates

Use the same controlled origin and distinct markers in A and B. Read and mutate each store, switch both ways, reopen after process death, clear then delete A, and compare B with its original state. Include login cookies, storage, IndexedDB, worker caches, HTTP cache, grants, tabs, app DBs, preferences, downloads and exports. Inject failures during switch, lock and delete. Test direct, proxied, unavailable proxy and Tor routes including subresources, updates and downloads. Regression-test normal navigation, gestures, reader, adblock and backup. Record OS and WebView versions with results.

One live browser bounds active renderer demand by active tabs, not stored session count. Disk still grows with each profile and process restart costs latency. Measure cold start, switch p50/p95, PSS and disk deltas for 1/10/100 workspaces on a low-memory device before claiming performance. Same-UID isolation protects normal operations, not compromised app code, root, malicious providers or user-shared files.
