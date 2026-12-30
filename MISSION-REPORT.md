# SHS-FOSS isolation mission: local checkpoint

**2026-12-30, local checkpoint `7e43af31`. Mission incomplete.** All 39 host tests passed and the debug APK was rebuilt. No Android target was attached. Installation, launch, account isolation and network privacy remain unverified. No commit, push, release or `MISSION-DONE` marker this pass.

The [86-demand checklist](CHECKLIST.md) records **16 WORKS, 57 PARTIAL, 0 BROKEN, 2 MISSING and 11 UNVERIFIED**. A passing build does not establish a security boundary. The [security report](SECURITY-ISOLATION-REPORT.md) describes an earlier revision, `d7668b64`; this report supersedes its build, deletion and routing status.

## Verification

| Check | Result |
| --- | --- |
| Gradle `:app:testDebugUnitTest` | 39 passed, 0 failed, 0 errors, 0 skipped across five XML reports in `app/build/test-results/testDebugUnitTest/`. |
| Gradle `:app:assembleDebug` | Rebuilt successfully. The combined run executed all 38 actionable tasks in 1 min 50 s. `apksigner verify --verbose` confirmed APK Signature Scheme v2. |
| Android | `adb devices` returned no targets. No instrumentation, Android version, WebView package/version, UI screenshots or runtime network observations. |

Local debug output: `app/build/outputs/apk/debug/app-debug.apk`. SHA-256: `781abd3ed6d9abe241db19223898348bcfe5990e8d5abe558b39bbe85ff1f84c`. This identifies this build only, not a release or a reproducibility guarantee.

**Build conditions.** Linux, JDK 21, Gradle 9.5.0, SDK 37 and Build Tools 37.0.0. The launcher and Gradle JVM used `-Xmx384m -XX:+UseSerialGC -XX:ActiveProcessorCount=1` with Gradle instrumentation disabled and IPv4 preferred. One worker, test JVM capped at 128 MiB. Heap caps are not total process memory.

The local invocation was `bash workspace/bookmark-compile-fix/serial-check.sh :app:testDebugUnitTest :app:assembleDebug --rerun-tasks --no-build-cache --no-problems-report`. It runs `bash gradlew --offline --no-daemon --max-workers=1 --no-parallel --no-watch-fs` with a workspace-only init script requesting non-forked compilation, limiting the test JVM and adding flat directories for local JUnit 4.13.2, Hamcrest Core 1.3 and Android JSON jars. These workspace helpers and jars are not tracked. No project dependency changes. A fresh checkout with normal dependency resolution was not tested.

## Coverage and remaining limits

| Suite | Passed | What was verified on the host |
| --- | ---: | --- |
| `SessionIsolationTest` | 23 | Active identity, stale writes and proxy edits, PIN persistence and target authorization, selected tabs, interrupted writes, file retirement, download substitution and survivor preservation. |
| `SessionPrivacyTest` | 5 | Privacy inheritance and persistence, malformed flags, per-tab blocking and process counter snapshots. |
| `SessionProxyTest` | 5 | Endpoint validation, legacy import, persistence by ID, HTTPS distinct from HTTP, malformed records. |
| `ProxyRouterTest` | 4 | HTTP set/clear callback order, HTTPS rule construction with IPv6, unsupported providers and errors via a fake controller. |
| `WebsiteDnsTest` | 2 | Website info supplies no resolver target when legacy services are disabled. Legacy lookups exclude `.local` and `.onion` even with mixed case or a trailing dot. No DNS traffic measured. |

- **Storage and credentials:** The prior inactive-tab retention failure is covered by passing host regressions. Inactive deletion also retires app database sidecars and private downloads. It does not erase WebView data, shared preferences, icons or exported copies. Test keys do not verify Android Keystore. Named WebViews and HTTP auth fields request autofill exclusion; no per-session password vault or external provider validation.
- **Permissions and downloads:** Named sessions deny WebChrome permission and location requests instead of inheriting app grants. They skip native ad and banner list downloads, so cached lists can age. Private downloads support small data URLs only, with encrypted filename and payload up to 4 MiB of data. Network and blob downloads are blocked in that listener. External handoffs, outstanding work and Android exports need device checks.
- **Routing and controls:** The manager can set or remove HTTP, HTTPS and SOCKS5 endpoints for the active session. Saving drops prior proxy credentials and requires restart. There is no proxy authentication integration. WebView override acceptance is not proof of transport, DNS routing or egress. The optional Orbot greeting tests only a loopback SOCKS service. No verified DNS leak protection; do not rely on a WebView proxy for device-wide routing.
- **Dashboard:** Settings opens the dashboard. It shows startup policy, route decisions, aggregate built-in tracker counts and possible IP exposure, and links to privacy editing. It does not probe public IPs or measure leaks. All interaction, permission prompts and restart behavior remain unverified on Android.

## Host scaling

A separate earlier `SessionWorkTest` probe used temporary files, test keys, a 128 MiB JVM heap and one saved URL. It is excluded from the Gradle unit-test totals. The snapshot was 81 bytes at every size. Counts below are calls to the test key lookup method, not Android Keystore timings.

| Profiles | Registry bytes | Startup lookups | Restore | Save | Switch with save |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 390 | 2 | 3 | 3 | n/a |
| 10 | 3,052 | 11 | 12 | 12 | 35 |
| 100 | 29,854 | 101 | 102 | 102 | 305 |

Startup work grew with profile count even with a fixed tab snapshot. No device RAM, renderer PSS, cold-start or switch latency was measured. See the [device measurement plan](PERFORMANCE.md).

## Android probe

The [host driver](app/src/androidTest/isolation.py) requests steps 0–10. [IsolationRunner](app/src/androidTest/java/de/baumann/browser/IsolationRunner.java) accepts only 0–5 and requires a direct route. The [fixture](app/src/androidTest/probe.html) checks cookies and login, LocalStorage, IndexedDB, service workers, Cache Storage and HTTP cache across cold starts. The driver cannot complete as written: the runner rejects step 6, so the later post-clear and proxy checks are unreachable. No instrumentation steps were run or counted as unit tests.

## Remaining acceptance gates

Two demands remain `MISSING`: complete implementation and the clean committed completion marker. The three A/B automation rows and DNS protection are now `PARTIAL` rather than `MISSING`. The probe is incomplete, and the DNS guard covers only the website-info dialog, not route-wide DNS protection.

Align the runner with the driver before running the [A/B isolation and network checks](ARCHITECTURE-ISOLATION.md) on a fresh disposable Android install. Record OS and WebView versions and verify restart, clear, deletion, provider TLS and failure behavior, DNS, WebRTC, native jobs and browser regressions before reassessing release readiness.
