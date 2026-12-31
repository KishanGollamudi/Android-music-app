<div align="center">

# naada. (नाद)

**Open-source, privacy-first Android music streaming with song-adaptive UI, synced LRCLib lyrics, offline audio caching, and no forced login.**

[![Latest Release](https://img.shields.io/badge/Release-v0.0.6-9D8DF1?style=flat-square)](https://github.com/KishanGollamudi/Android-music-app/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024%2B)-7CE7C7?style=flat-square&logo=android&logoColor=0B0C10)](https://github.com/KishanGollamudi/Android-music-app/releases/latest)
[![Stack](https://img.shields.io/badge/Stack-Kotlin%20%C2%B7%20Jetpack%20Compose%20%C2%B7%20Media3-93C5FD?style=flat-square&logo=kotlin&logoColor=white)](#tech-stack)
[![AI-QA Automation](https://img.shields.io/badge/CI%2FQA-AI--QA%20Automation%20(qa)-22C55E?style=flat-square&logo=githubactions&logoColor=white)](https://github.com/KishanGollamudi/Android-music-app/actions)
[![License](https://img.shields.io/badge/License-MIT-D98BFF?style=flat-square)](LICENSE)

*Built by Kishan Gollamudi* • `v0.0.7` • Package: `com.aistudio.mehfil.krmfxq`

**[⬇ Download Latest APK (`v0.0.7`)](https://github.com/KishanGollamudi/Android-music-app/releases/latest)**

</div>

---

## About Naada

**Naada** (*नाद* — Sanskrit for sound and resonance) is a sleek, obsidian-dark Android music player designed for fast, effortless listening across Indian and international music catalogs. Built around a deep dark canvas (`#0B0C10`) with **Iris (`#9D8DF1`) → Mint (`#7CE7C7`)** pastel accents and a geometric **damru** (hourglass drum) identity, Naada lets you pick a fixed accent preset or let the entire interface adapt dynamically to the artwork of whatever song is playing.

Launch straight into a local profile with **zero forced sign-in**, stream directly inside **Media3 ExoPlayer**, pin songs offline, read live time-synced lyrics, and back up your entire library as a portable JSON file on your device.

---

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.jpg" alt="Naada Home & Trending Screen" width="230" /><br />
      <sub><strong>Home &amp; Trending</strong><br />Featured picks, mood shortcuts, multi-language shelf &amp; mini-player</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/search.jpg" alt="Naada Search & Instant Suggestions Screen" width="230" /><br />
      <sub><strong>Search &amp; Discover</strong><br /><code>Native Only</code> filter, recent searches, mood browser &amp; instant suggestions</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/now_playing.jpg" alt="Naada Now Playing & Synced Lyrics Screen" width="230" /><br />
      <sub><strong>Now Playing &amp; Synced Lyrics</strong><br />Dynamic artwork tinting, waveform scrubber, offline pin &amp; share</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/onboarding.jpg" alt="Naada Local Profile Onboarding Screen" width="230" /><br />
      <sub><strong>No-Login Onboarding</strong><br />Local profile &amp; favorite genres stored on-device with zero required account</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/settings.jpg" alt="Naada Settings, Cache Manager & Backup Screen" width="230" /><br />
      <sub><strong>Settings, Cache &amp; Backup</strong><br />Themes, cache cap &amp; smart cleanup, JSON export/import &amp; app updates</sub>
    </td>
  </tr>
</table>

---

## Install & Update

### Option 1: Direct APK Download
Download the latest signed APK directly from **[GitHub Releases](https://github.com/KishanGollamudi/Android-music-app/releases/latest)** and install it on any device running **Android 7.0+ (`API 24+`)**.

### Option 2: Obtainium (Automatic In-Place Updates)
1. Install **[Obtainium](https://obtainium.imranr.dev/)** on your Android device.
2. Tap **Add App** and paste:
   ```text
   https://github.com/KishanGollamudi/Android-music-app
   ```
3. Obtainium automatically detects new releases from `KishanGollamudi/Android-music-app` and installs updates in place (same `applicationId`: `com.aistudio.mehfil.krmfxq`).

---

## Features (`v0.0.7`)

### Playback & Audio Engine
- **Background Media3 Playback:** Foreground `NaadaPlaybackService` (`MediaSessionService`) with lock-screen metadata, seeking, audio focus, notification controls (`Naada Playback`), and headphone-disconnect handling.
- **Synchronized Inline Play/Pause:** Tapping the inline Play/Pause control on the active track toggles playback consistently across **Search**, **Home**, **Library**, **Detail**, **Recently Played**, and the bottom **MiniPlayerBar**.
- **Faster Movie-Name Search Playback:** Lightweight background prefetching resolves stream URLs for the top 3 search results (respecting the 2-hour stream cache and cooldown rules), with immediate buffering/loading indicators on tapped rows and the mini-player.
- **Audio Caching & Offline Pinning:** Powered by `Media3 SimpleCache` / `CacheDataSource` with per-track **Offline Pinning** that survives expiring stream URLs.
- **Subtle Haptic Feedback:** Crisp tactile feedback on Play/Pause toggles, Like heart toggles, and synced lyric tap-to-seek.
- **Dual-Source Resolution & Wrong-Song Guard:** Streams direct native audio when available and resolves international/non-native tracks on-device via `NewPipeExtractor` (no YouTube WebView embed blocks), backed by `StreamMatchValidator` and a *"Try Alternate Source"* option in Now Playing.

### Discovery & Search
- **Multi-Language Trending Songs Shelf:** Scrollable language selector on Home (`All`, `Telugu`, `Hindi`, `Tamil`, `English`, `Kannada`, `Bengali`) with persisted preference in `DataStore` and in-memory caching for instant switching.
- **Music-Only Filtering & Official Channel Boosting:** Filters out non-music uploads (news channels, comedy/serial clips, movie reviews, debates, full movies, and videos over 12 minutes in song lists) while boosting official labels, `VEVO`, and `- Topic` channels.
- **Instant Search Suggestions:** Debounced autocomplete suggestion chips appear as you type before hitting Search.
- **Focused History:** Deduplicated **Recent Searches** capped to the last **3** submitted queries, plus a dedicated **Recently Played** screen with deduplicated history, Play All, and Shuffle.
- **Fluid Navigation:** Bidirectional swipeable `HorizontalPager` tabs (**Home**, **Search**, **Library**) and a persistent **List ↔ Grid** (`DisplayViewMode`) toggle across Home, Library, and Recently Played.

### Now Playing & Lyrics
- **Song-Reactive Dynamic UI:** Automatically tints backgrounds, surfaces, and accents from the current track's album art, alongside persistent theme presets (**Dynamic**, **Iris**, **Mint**, **Cloud**, **Cyberpunk**).
- **Synced LRCLib Lyrics:** Multi-stage `lrclib.net` lookup with plain lyrics fallback, manual search, centered auto-scroll, **tap-to-seek**, and **long-press to copy** any lyric line to the clipboard.
- **One-Tap Share Song:** Native Android share sheet including song title, artist, and track link.
- **Queue & Controls:** `WaveformScrubber`, drag-to-reorder queue, Sleep Timer, and system Equalizer shortcut.

### Library, Offline & Storage
- **Persistent Room Database:** Stores custom playlists, ordered tracks, Liked Songs, search cache, and listening history across app restarts and device reboots.
- **One-Tap Offline Filter Chip:** Filter **Library** to **Offline** to instantly play all pinned offline tracks (with a clear empty state when nothing is pinned yet).
- **Smart Cache Manager:** Settings displays non-pinned cached audio size with configurable cache limits (`128 MB` – `2 GB`) and a **Clear Audio Cache** button that frees streaming cache **without deleting pinned offline songs**.
- **Backup & Restore UI:** Export and import your local profile, theme, listening stats, Liked Songs, and playlists as JSON via Android's Storage Access Framework (`Export` / `Import` in Settings, showing restored playlist and liked-song counts).

### Visual Polish
- **Adaptive & Themed Launcher Icon:** Custom geometric damru adaptive icon with a dedicated `<monochrome>` layer for Material You themed icons on Android 13–16.
- **Security & Release Hygiene:** Cleartext traffic disabled (`usesCleartextTraffic="false"`), KTX `.toUri()` conversions, clean manifest annotations, and unused template resources removed.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language & UI** | Kotlin, Jetpack Compose, Material 3, `HorizontalPager`, AndroidX `Palette`, `SplashScreen` API |
| **Architecture** | MVVM (`AndroidViewModel` + `StateFlow`), manual `AppContainer` DI, Kotlin Coroutines & Flow |
| **Playback & Audio** | Media3 (`ExoPlayer`, `MediaSessionService`, `SimpleCache`, `CacheDataSource`) |
| **Discovery & Streams** | `NewPipeExtractor` (OkHttp downloader bridge), `StreamMatchValidator`, `LrcLibClient` (`lrclib.net`) |
| **Networking & Media** | `OkHttp` (shared pool + DataStore-backed cookies), `Coil` image loading |
| **Local Storage** | `Room` (persistent playlists, Likes, history, search cache), Jetpack `DataStore` Preferences, SAF JSON backup |
| **Testing & QA** | JUnit 4, Robolectric (SDK 34), Android Lint, Maestro UI tests, Trivy, GitHub Actions |

---

## Build & QA Pipeline

### Local Development
Requires **JDK 17+** and Android SDK (`minSdk 24`, `compileSdk 37`):

```bash
# Build the debug APK
./gradlew assembleDebug

# Run local JVM & Robolectric unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug
```

Debug APKs are output to `app/build/outputs/apk/debug/app-debug.apk`.

### CI / QA Architecture
- **`qa` branch (`AI-QA Automation` workflow):** Runs a 3-job verification pipeline:
  1. **Unit Tests & Android Lint** — JVM/Robolectric tests and static lint checks.
  2. **Trivy Vulnerability & Secret Scan** — Scans dependencies and source for vulnerabilities and leaked credentials.
  3. **Maestro E2E** — Runs automated UI flows on an API 34 Android emulator with failure screenshot and UI-dump capture.
- **`main` branch (`.github/workflows/android-release.yml`):** Builds the release APK, runs Android Lint and `.maestro/smoke.yaml` on an API 34 emulator, and publishes the signed APK to **GitHub Releases** as a full release.

### Identifiers
- **App Name:** `Naada` (`नाद`)
- **Package / `applicationId`:** `com.aistudio.mehfil.krmfxq` (kept stable for seamless in-place updates)
- **Notification Channel:** `Naada Playback`

---

## License & Credits

Licensed under the **MIT License** — see [LICENSE](LICENSE) for details.

**Built by Kishan Gollamudi** • Naada (`नाद`) `v0.0.7`
