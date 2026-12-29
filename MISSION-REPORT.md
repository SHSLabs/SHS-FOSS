# SHS-FOSS isolation mission — checkpoint report

**Mission incomplete. No release or isolation sign-off.** Reviewed code through `d7668b64`, confirmed on `SHSLabs/SHS-FOSS` `main` before this documentation update. This checkpoint changes documentation only.

| Gate | Result |
| --- | --- |
| Debug build | **APK BROKEN** — prior Gradle daemon death reported under memory pressure. The latest offline retry failed communicating with the daemon. No verified APK, install or launch. |
| Session host tests | **15 passed** via direct JUnit, not Android Gradle or instrumentation. |
| Deletion | **BROKEN** — inactive removal leaves the deleted profile’s tab URLs on disk. |
| Networking | **Proxy routing MISSING** — HTTP/SOCKS5 configuration is stored only. No Tor or fail-closed routing. |
| Android verification | **UNVERIFIED-ON-DEVICE** — no device or emulator results, Android OS version, WebView provider/version or performance measurements. |

The [86-demand checklist](CHECKLIST.md) records **14 WORKS, 23 PARTIAL, 2 BROKEN, 34 MISSING and 13 UNVERIFIED**. A working storage or documentation item is not a working browser feature. The [security and isolation report](SECURITY-ISOLATION-REPORT.md) details the residual risks and acceptance checks.

## Implemented slices and limits

| Checkpoint | What is present | What remains |
| --- | --- | --- |
| `2ad183dc`, `ecf8ba21` | Branding, README, [architecture](ARCHITECTURE-ISOLATION.md) and demand checklist. | Design decisions are not runtime evidence. |
| `165e5a0e`, `cece06c2` | Immutable profiles, generated IDs, validated JSON registry, create and rename operations. | No independent Android security principals, lock or session encryption. |
| `8fad6c65`, `92bb660f` | Active selection, per-ID tab URLs and index, startup directory suffix, restart and cleanup guards. | No verified process handoff, separate logins, scoped app data or complete wipe. |
| `00fbac7f` | Session Manager settings entry, strings, manifest reference and enrollment/deletion helpers. | **Partial UI:** the tracked tree lacks `SessionManagerActivity` despite the settings reference. Resolve this source issue independently of Gradle memory failures. |
| `73f88d5a` | Per-session HTTP/SOCKS5 endpoint validation and persistence. | No editor or routing; protected traffic may go direct. |
| `02abcfa2` | Privacy Dashboard activity, resources and variant manifest declarations. | Saved settings are distinguished from unknown route/Tor status. No verified launch, live metrics or leak tests. |
| `0c13c2a0` | Per-session privacy flags and rule-combination helpers. | No demonstrated browser enforcement or settings editor. |
| `d7668b64` | Cross-session host tests for identity, snapshots, invalid state and inactive removal. | No Android WebView, network, process-death or erasure proof. |

## Verification record

**Host JVM:** Compiled the session package and [test sources](app/src/test/java/de/baumann/browser/session) with JDK 21, `javac --release 17`, Android API 37 stubs and Android JSON. Ran JUnit 4.13.2 `JUnitCore` directly. Result: `OK (15 tests)`.

| Suite | Passed | Scope |
| --- | ---: | --- |
| `SessionIsolationTest` | 7 | Identity, uniqueness, switch/reopen, selected tab, stale or invalid state, deletion and name reuse. |
| `SessionPrivacyTest` | 4 | Defaults, restrictions, profile edits and malformed flags. |
| `SessionProxyTest` | 4 | Legacy profiles, endpoint validation, persistence and malformed settings. |

**Separate retention check:** Removing inactive A preserved B, but A’s snapshot remained byte-for-byte unchanged. This check is not one of the 15 tests. It explains why a passing host suite and a broken deletion requirement coexist.

**Android build:** `./gradlew` was not executable in the checkout. Retrying via `bash gradlew --offline --no-daemon --max-workers=1 :app:testDebugUnitTest :app:assembleDebug` with the local Android toolchain exited 1: `Could not dispatch a message to the daemon.` This attempt did not establish the root cause or a fresh out-of-memory diagnosis. Neither Gradle task is counted as passed. An earlier dependency fetch also failed for Android Gradle Plugin 9.3.3.

## Next acceptance steps

1. Restore a reliable build environment with enough memory, resolve the missing activity reference, then run Android unit tests and assemble, install and launch a clean debug build.
2. Complete the restart and manager flows, scope shared app storage and finish deletion. Add a regression test requiring removal of the deleted snapshot alongside preservation of the survivor.
3. Wire privacy controls and implement routing that blocks protected traffic until ready, including native jobs and failure paths. Validate using controlled network observations.
4. Run the [device checks](SECURITY-ISOLATION-REPORT.md#evidence-required-before-relying-on-isolation) and browser regressions. Record startup and switch times, memory and disk usage before reassessing completion.
