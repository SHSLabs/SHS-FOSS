# SHS-FOSS performance and memory — working tree after 4839bdd9

**Unmeasured on Android.** This is a source-based cost analysis and a measurement plan, not a benchmark. No verified APK, device, provider version, timing, PSS or disk figures are available from this run.

## Costs to investigate

- `BrowserApplication.attachBaseContext` must establish identity before initializing WebView. `SessionArchive.read` decrypts and validates every profile, so selection has linear work in the number of profiles even though inactive profiles do not each get a browser. Registry mutations reseal all profiles. Pending migration and deletion can add startup I/O.
- `BrowserActivity` reads the selected snapshot before creating browsing UI, then restores every URL. `BrowserApplication.sessionTabs` caches the result within the process. Startup memory and page loads may grow with restored tab count. Measure zero, one and many tabs separately. Tab writes run serially but each save reads the registry; a burst may queue multiple snapshots. A killed process can lose writes that have not reached atomic replacement.
- PIN enrollment and verification use 600,000 PBKDF2 iterations off the UI thread. Measure verification separately from time spent entering digits. The Orbot check runs off the UI thread, with one-second connect and socket-read timeouts, not a total startup deadline. The provider callback itself has no timeout.
- The document-start script is registered per WebView when policy changes. Canvas copies, pixel loops and audio sampling can affect page rendering and temporary allocations. Compare the same local fixture with protections on and off.
- Separate record databases, indexes, sidecars and WebView directories consume disk. Deleting a profile does not prove WebView data reclamation. Icons remain shared.

## Reproducible device checks

1. Record revision, build type, Android version, device and RAM, WebView package/version (`adb shell dumpsys webviewupdate`), power and network conditions. Use a disposable install and synthetic origins only.
2. Compare 1, 10 and 100 named sessions with identical inactive data. Vary active tab count independently (0, 1, 20). Keep the same local pages, cache state and route within each comparison.
3. For each case collect at least 30 cold launches and 30 switches where applicable. Record failures separately. Capture `adb shell am start -W -n de.baumann.browser/.activity.BrowserActivity` after stopping the test app. The first frame can be a gate: also time to usable content and switch confirmation through cold reopen. Report median and p95 in milliseconds, not a combined average.
4. Record app and renderer PSS in KiB separately using `adb shell dumpsys meminfo` after settling and after five minutes idle. Verify old processes exit and check for workers or background traffic. On a debuggable install, use `adb shell run-as de.baumann.browser du -sk .` before and after enrollment, browsing, switching and deletion. Capture aggregate sizes only.
5. Repeat after interrupted writes, blocked routes and renderer death. Verify selected ID, PIN prompt, tab order, and both sessions’ marker data before accepting performance comparisons. Do not trade isolation checks for faster startup.
