<p align="center">
  <img src="fastlane/metadata/android/en-US/images/featuresGraphic.png" width="700" alt="FOSS Browser banner on a cream background. Left: Text reading FOSS Browser - free and open source software, underlined by a thin line and your privacy | your data. Right: Circular olive-green logo featuring a keyhole silhouette."/>
</p>

<p align="center">
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/README.md"><strong>Readme</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki"><strong>Wiki</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/releases"><strong>Releases</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/CHANGELOG.md"><strong>Changelog</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/issues"><strong>Issues</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/SCREENSHOTS.md"><strong>Screenshots</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/PRIVACY.md"><strong>Privacy</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/LICENSE.md"><strong>License</strong></a>
</p>

<br>

> **A lightweight, privacy-focused Android browser built on the Android WebView.**  
> **FOSS Browser** combines granular per-site privacy controls, a hardened Reader & Overview mode, background media playback, and effortless one-handed navigation - without the bloat of heavy custom rendering engines.

---

### Why Free & Open Source?

Software that respects your privacy shouldn't be a black box. Licensed under **GPL-3.0**, FOSS Browser guarantees the **Four Essential Freedoms**:

- 🚀 **Run:** Use the browser freely for any purpose.
- 🔍 **Study & Change:** Inspect and modify the full source code anytime.
- 📦 **Redistribute:** Share exact copies with friends or the community.
- 🛠️ **Improve & Share:** Distribute your own modified versions (and keep them open for everyone).

---

### Key Features

#### 🛡️ Privacy & Per-Site Control
Configure a global **Standard Profile** and save custom rule sets for individual domains - toggling JavaScript, cookies, AdBlock, fingerprint protection, and hardware permissions per site.

* **Built-in AdBlock:** Auto-updates in the background with curated hosts lists (e.g., Steven Black, HaGeZi) or your own custom blocklists.
* **Cookie & Banner Blocking:** Block third-party cookies, auto-reject consent banners, and hide intrusive *"Install our app"* prompts.
* **Anti-Tracking:** Strip tracking parameters (`?utm_...`, `?fbclid=...`), send `Sec-GPC: 1` (Global Privacy Control), suppress `X-Requested-With`, and enable fingerprint protection.
* **Clean Exit:** Automatically wipe history, cookies, cache, and DOM storage when closing the app, and optionally disable Android Autofill.
* **Zero Telemetry:** No analytics, no tracking, no data collection. Read the full [Privacy Policy](/Gaukler_Faun/FOSS_Browser/src/branch/master/PRIVACY.md).

#### 📖 Distraction-Free Reader Mode
Turn cluttered news sites and blogs into a calm, fast reading experience that adapts to your system theme.

* **Clean Article View:** Extracts the main article via Mozilla Readability (with automatic retry on delayed loads), strips ads and teaser blocks, deduplicates images, adapts to your app's Material theme, and displays the domain, full lead/subhead teaser, word count, publication and update dates, and author.
* **Homepage Overview Mode:** Automatically converts root domains and landing pages into a distraction-free card feed with article previews, thumbnails, and article counts.
* **Hardened & Accessible (WCAG 2.1 AA):** Enforces a strict Content-Security-Policy (CSP) blocking external scripts and trackers, flags paywalled articles (`🔒`) or stripped interactive embeds (`ⓘ`) next to the domain for one-tap access to the original page, and includes semantic landmarks, screen-reader-only metadata labels, localized ARIA descriptions, and native long-press tooltip toasts.

#### 🎧 Background Media Playback
Keep audio streams and web media playing smoothly in the background, even when switching apps or turning off the screen.

* **Native Background Service:** Can be toggled globally in the settings and hands off direct media streams to a dedicated Android foreground service (`FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK`) with a partial WakeLock for uninterrupted playback.
* **Lightweight & Self-Cleaning:** Automatically stops playback, releases system resources, and removes the notification when the stream ends, encounters an error, or when you swipe away the player notification.
* **Supported Media:** Works best with direct HTML5 audio/video files, podcasts, and web radio streams. Fragmented MSE/`blob:` streams (such as YouTube) and cross-origin `<iframe>` embeds are not supported by the native player.

#### 📱 One-Handed UI & Power Tools
Designed with **Material You**, FOSS Browser adapts to your Day/Night theme and Android 12+ dynamic wallpaper colors - with all controls placed right at the bottom of your screen.

* **Smart Toolbar & Gestures:** Auto-hides while scrolling and supports nearly 20 customizable actions via **4-way swipe gestures** and **long-press shortcuts**.
* **Bookmark Filters:** Organize large bookmark lists with color-coded custom labels (e.g., *News*, *Work*, *Shopping*) and open them via long-press on the bookmark icon.
* **Tab & Session Control:** Open external links silently in background tabs, restore sessions after reboot, keep the screen awake while reading, or enable the playful **Cat Mode** 😺.
* **Local Backups:** Export and restore bookmarks, history, saved domain profiles, and settings offline whenever you switch devices.

#### ♿ Accessibility & Languages
FOSS Browser is designed to be inclusive, comfortable to read, and accessible to everyone:

* **Screen Reader with Navigation Support (WCAG 2.1 AA) and Visual Comfort:** Uses semantic HTML landmarks, localized ARIA labels, screen-reader-only metadata descriptions, generous touch targets, visible focus indicators, and native long-press tooltip toasts across the Reader Mode. Automatically adapts to your system's Material light or dark theme, supports `prefers-reduced-motion` to disable animations, and offers a built-in Night Mode for websites.
* **29 Supported Languages:** Available in a wide range of languages (including RTL support for Arabic, Persian, and Hebrew). Missing a language or spotted a translation issue? Please [open an issue](/Gaukler_Faun/FOSS_Browser/issues) so we can add or improve it!

<p align="center">
  🇬🇧 English · 🇸🇦 العربية · 🖖 tlhIngan Hol · 🇨🇿 Čeština · 🇩🇪 Deutsch · 🇬🇷 Ελληνικά · 🌍 Esperanto · 🇪🇸 Español · 🇪🇪 Eesti · 🇮🇷 فارسی · 🇫🇷 Français · 🇮🇱 עברית · 🇭🇺 Magyar · 🇮🇩 Bahasa Indonesia · 🇮🇹 Italiano · 🇯🇵 日本語 · 🇳🇱 Nederlands · 🇵🇱 Polski · 🇵🇹 Português · 🇷🇴 Română · 🇷🇺 Русский · 🇭🇷 Srpskohrvatski · 🇷🇸 Српски · 🇸🇪 Svenska · 🇹🇷 Türkçe · 🇺🇦 Українська · 🇻🇳 Tiếng Việt · 🇨🇳 简体中文 · 🇹🇼 繁體中文
</p>

---

<p align="center">
  <strong>UI</strong> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Context-menu"><strong>Context menu</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Filter-Dialog"><strong>Filter-Dialog</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Main-screen"><strong>Main screen</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Overview"><strong>Overview</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Reading-mode"><strong>Reader mode</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Search-Dialog.-"><strong>Search-Dialog</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Settings-Dialog.-"><strong>Settings-Dialog</strong></a>
  <br><br>
  <strong>Settings</strong> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Backup"><strong>Backup</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Bookmark-filter"><strong>Bookmark filter</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Browser-settings"><strong>Browser</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Delete"><strong>Delete</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Gestures"><strong>Gestures</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Menu"><strong>Menu</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Saved-websites"><strong>Saved websites</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki/Edit-standard-profile"><strong>Standard profile</strong></a>
  <br><br>
  <strong>Links</strong> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/CHANGELOG.md"><strong>Changelog</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/issues"><strong>Issues</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/LICENSE.md"><strong>License</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/PRIVACY.md"><strong>Privacy</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/README.md"><strong>README</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/releases"><strong>Releases</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/src/branch/master/SCREENSHOTS.md"><strong>Screenshots</strong></a> &nbsp;•&nbsp;
  <a href="/Gaukler_Faun/FOSS_Browser/wiki"><strong>Wiki</strong></a>
  <br><br>
  📦 <a href="https://f-droid.org/de/packages/de.baumann.browser/" target="_blank" rel="noopener noreferrer"><strong>Get it on F-Droid</strong></a> &nbsp;•&nbsp;
  ☕ <a href="https://paypal.me/GauklerFaun" target="_blank" rel="noopener noreferrer"><strong>Support via PayPal</strong></a>
</p>
