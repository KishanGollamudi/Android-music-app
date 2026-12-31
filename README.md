<div align="center">

# naada. (नाद)

**Open-source, privacy-first Android music streaming with song-adaptive UI, synced LRCLib lyrics, offline audio caching, and no forced login.**

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Media3 ExoPlayer**, **NewPipeExtractor**, and **Room + DataStore**.

![Version](https://img.shields.io/badge/Version-v0.0.5-9D8DF1?style=flat-square)
![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-7CE7C7?style=flat-square&logo=android&logoColor=0B0C10)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-9D8DF1?style=flat-square&logo=kotlin&logoColor=white)
![Media3](https://img.shields.io/badge/Playback-Media3%20ExoPlayer-93C5FD?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-D98BFF?style=flat-square)

*Built by Kishan Gollamudi* • `v0.0.5` • **[Latest Releases](https://github.com/KishanGollamudi/Android-music-app/releases)**

</div>

---

## About Naada

**Naada** (*नाद* — Sanskrit for sound and resonance) is a sleek, obsidian-dark Android music player designed for effortless listening across both Indian and international catalogs. Built around a deep dark canvas (`#0B0C10`) with soft **Iris (`#9D8DF1`) → Mint (`#7CE7C7`)** pastel accents and a minimalist geometric **damru** (hourglass drum) identity, Naada lets you pick a fixed accent preset or let the entire interface adapt dynamically to the artwork of whatever song is playing.

Unlike closed streaming clients that lock basic browsing behind mandatory accounts or suffer from broken YouTube WebView embeds, Naada lets you launch directly into a local profile, browse and search immediately with zero forced sign-in, stream audio natively through **Media3 ExoPlayer**, cache tracks offline, read live time-synced lyrics, and back up your entire library to a portable JSON file on your device.

---

## What's New in `v0.0.5`

- **Swipe Navigation Between Tabs** — Smooth bidirectional `HorizontalPager` syncing between **Home**, **Search**, **Library**, and the floating bottom navigation bar, without fighting inner horizontal carousels.
- **Dedicated Recently Played Screen** — Home now shows a compact **Recently Played** card with **"See All"** opening a dedicated full-screen `RecentlyPlayedScreen` with Play All, Shuffle, and deduplicated listening history.
- **Deduplicated 3-Item Recent Searches** — Trims whitespace, deduplicates case-insensitively, saves only on explicit submit (IME Search/Enter or tapping a result — never partial keystrokes), and caps history to **3 items max**.
- **Working Custom Themes + Dynamic Artwork Mode** — Switching between **Dynamic Artwork**, **Iris**, **Mint**, **Cloud**, and **Cyberpunk** now immediately updates surfaces, backgrounds, accents, bottom bar, and mini-player across the app (persisted in DataStore).
- **List ↔ Grid View Toggle** — Persistent view switcher across **Home**, **Library**, and **Recently Played** so you can browse tracks as compact rows or artwork-forward cards.
- **Fixed Genre Navigation & Upgraded Category Cards** — Removed the hardcoded `"Indie Pop"` lock, added interactive genre selector chips, wired **"Discover Your Sound"** directly to **Search / Discover**, replaced robotic `"Curated"` copy with natural phrasing, and upgraded category cards with blended gradients and spring press feedback.
- **Reliable Synced Lyrics Auto-Scroll** — Active lyric lines center smoothly in real time following `currentPositionMs`, highlight with crisp contrast, support tap-to-seek, pause automatically when you drag manually, and resume after 3.5 seconds.
- **Automated Maestro UI Smoke Tests in CI** — GitHub Actions runs `.maestro/smoke.yaml` on an Android API 34 emulator after every build and gates release publishing on passing UI verification.

---

## Install & Auto-Update

### Option 1: Obtainium (Recommended — One-Tap Automatic Updates)
Stay up to date automatically whenever a new GitHub Release is published:

1. Install **[Obtainium](https://obtainium.imranr.dev/)** on your Android device.
2. Tap **Add App** and paste this repository URL:
   ```text
   https://github.com/KishanGollamudi/Android-music-app
   ```
3. Obtainium will detect releases from `KishanGollamudi/Android-music-app`, download `Naada-<tag>.apk`, and notify you automatically for future updates (same `applicationId`, so upgrades install cleanly in place).

### Option 2: Manual APK Download
Download the latest `Naada-v0.0.5.apk` directly from **[GitHub Releases](https://github.com/KishanGollamudi/Android-music-app/releases)** and install it on Android 7.0+ (`minSdk 24`).

---

## Screenshots

> Commit the latest `v0.0.5` device captures to the paths below (`adb exec-out screencap -p > docs/screenshots/<name>.png`) to populate the gallery grid.

<table align="center">
  <tr>
    <td align="center" width="33%">
      <strong>Home</strong><br /><br />
      <img src="docs/screenshots/home.png" alt="Naada v0.0.5 Home Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Discover & Search</strong><br /><br />
      <img src="docs/screenshots/search.png" alt="Naada v0.0.5 Discover and Search Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Now Playing</strong><br /><br />
      <img src="docs/screenshots/now-playing.png" alt="Naada v0.0.5 Now Playing Screen" width="240" />
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <strong>Synced Lyrics</strong><br /><br />
      <img src="docs/screenshots/lyrics.png" alt="Naada v0.0.5 Synced Lyrics View" width="240" />
    </td>
    <td align="center" width="50%">
      <strong>Recently Played</strong><br /><br />
      <img src="docs/screenshots/recently-played.png" alt="Naada v0.0.5 Recently Played Screen" width="240" />
    </td>
  </tr>
</table>

---

## Features

- **Unified Media3 ExoPlayer Playback**
  - **`NATIVE_SAAVN` (Priority 1):** Manually inspects `GET /stream?id=` redirects (`followRedirects(false)`) and streams direct JioSaavn audio URLs inside **Media3 ExoPlayer**.
  - **`ON_DEVICE_NEWPIPE` (Priority 2):** Resolves international and non-native tracks directly on-device via **NewPipeExtractor** (picking the highest-bitrate `M4A`/`OPUS` audio-only stream) with a 2-hour URL cache—eliminating YouTube WebView embed blocks (`101`/`150`/`152`/`153`).
  - **`OFFLINE_CACHE`:** Plays previously cached or pinned audio immediately from local storage with zero buffering.
  - **Bot-Block Resilience:** Detects YouTube `LOGIN_REQUIRED` / captcha blocks immediately, applies a cooldown window, and falls back to strictly validated direct streams without retry storms.
- **Strict Stream Matching & Wrong-Song Protection**
  - Strips YouTube-style noise tags and generic record label/channel names (`VEVO`, `- Topic`, `T-Series`, etc.) before validating candidate streams through `StreamMatchValidator`.
  - Scores YouTube search candidates (`official audio` and `- Topic` studio channels favored; cover/karaoke/lofi/remix/slowed/8D uploads rejected).
  - Includes a **"Wrong song? Try Alternate Source"** action in Now Playing that bypasses the cached source and restarts cleanly from `0:00`.
- **No-Login Discover & Search**
  - Public `/api/search` and `/api/home` requests never require a backend session—stale cookies are automatically cleared and retried anonymously on HTTP `401` without interrupting the user with sign-in errors.
  - Automatically falls back to unauthenticated on-device **NewPipeExtractor** YouTube search if the backend search is unreachable.
  - Includes a **`Native Only`** filter chip, interactive genre selector chips, upgraded mood/genre discovery cards, deduplicated 3-item recent search history, and a 20-minute Room-backed search cache.
- **Local Profile, Stats & JSON Backup**
  - Lightweight first-launch onboarding lets you set a display name and optional favorite genres—stored locally in **DataStore** with **no forced cloud account**.
  - Tracks simple listening stats (plays, total listening time, liked tracks, and playlists) right inside **Settings & Profile**.
  - **Export / Import Backup (JSON)** using Android's Storage Access Framework lets you back up and restore your profile, theme, stats, Likes, and all playlists to/from device storage.
- **Offline Audio Caching**
  - Powered by Media3 `SimpleCache` / `CacheDataSource` with a configurable storage cap (`128 MB`, `256 MB`, `512 MB`, `1 GB`, or `2 GB`).
  - Pin or unpin individual tracks for offline playback from track menus or Now Playing, monitor live cache size, and clear cached audio in one tap.
- **Time-Synced Lyrics (LRCLib)**
  - Multi-stage lookup on `lrclib.net` with sanitized title/artist matching, plain lyrics fallback, and manual search.
  - Real-time centered auto-scroll, high-contrast active line highlight, **tap-to-seek**, and automatic pause/resume when manually dragging.
- **Library, Playlists & Rich Player Controls**
  - **Room Database (v2)** persists Liked Songs, user playlists, ordered track lists, and deduplicated listening history across app restarts and device reboots.
  - Dedicated **Recently Played** screen plus **List ↔ Grid** view toggle across Home, Library, and Recently Played.
  - Full-featured **Now Playing** screen with dynamic artwork tinting (`Palette`), **WaveformScrubber**, drag-to-reorder interactive queue, **Sleep Timer** (`15`/`30`/`45`/`60 min` or end of track), system **Equalizer** shortcut, and share sheet.
  - Swipeable `HorizontalPager` navigation anchored by a floating frosted bottom navigation bar (**Home**, **Search**, **Library**, **Profile**) and elevated glowing Now Playing button.
- **App Themes & In-App Updates**
  - Choose between **Dynamic Artwork** (default), **Iris**, **Mint**, **Cloud**, and **Cyberpunk** presets—updating backgrounds, surfaces, buttons, bottom bar, and mini-player immediately.
  - Background **MediaSessionService** (`Naada Playback` notification channel) handles lock-screen metadata, seeking, audio focus, and headphone disconnect (`ACTION_AUDIO_BECOMING_NOISY`).
  - Lightweight **GitHub Releases** update checker compares the installed version against the latest published release and lets you download new APKs right from **Settings**.

---

## Tech Stack

| Layer | Libraries & Technologies |
| :--- | :--- |
| **UI & Styling** | Kotlin, Jetpack Compose, Material Design 3, `HorizontalPager`, AndroidX `Palette`, `SplashScreen` API, `Coil` |
| **Architecture** | MVVM (`AndroidViewModel` + `StateFlow`), manual `AppContainer` DI, Kotlin Coroutines & Flow |
| **Playback & Audio** | AndroidX `Media3 ExoPlayer`, `MediaSessionService`, `SimpleCache` / `CacheDataSource` |
| **Stream Extraction** | `NewPipeExtractor` with OkHttp downloader bridge + custom `StreamMatchValidator` |
| **Networking** | `OkHttp` (shared connection pool), persistent DataStore-backed `CookieJar`, LRCLib client |
| **Persistence** | `Room` (v2 with non-destructive migrations), Jetpack `DataStore` Preferences, SAF JSON backup |
| **Testing & CI** | JUnit, Robolectric (SDK 34), Maestro UI smoke tests (API 34 emulator), Android Lint, GitHub Actions |

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge host, HorizontalPager tabs, Recently Played overlay
├── NaadaApplication.kt              # AppContainer, shared OkHttpClient, Coil, cache, resolver
├── data/
│   ├── backup/
│   │   └── NaadaBackupManager.kt    # JSON export/import serialization for profile, Likes & playlists
│   ├── local/
│   │   ├── HistorySanitizer.kt      # Pure-Kotlin deduplication & 3-item cap for search/play history
│   │   ├── NaadaDatabase.kt         # Room DB (v2), DAOs, Entities (Likes, Playlists, Cache, History)
│   │   └── SessionStore.kt          # DataStore preferences (profile, stats, theme, view mode, cache cap)
│   ├── model/
│   │   └── Models.kt                # Track, DisplayViewMode, SearchResults, PlaybackState, ReleaseInfo
│   ├── remote/
│   │   ├── LrcLibClient.kt          # Multi-stage LRCLib synced lyrics client
│   │   ├── NaadaApiClient.kt        # OkHttp client with public anonymous retry & manual redirects
│   │   ├── NaadaJsonParser.kt       # Resilient JSON parsing for home, search & detail collections
│   │   └── UpdateChecker.kt         # GitHub Releases API update checker
│   └── repository/
│       └── NaadaRepository.kt       # Cache-first search with NewPipe fallback, deduplicated history & playlists
├── player/
│   ├── AudioCacheManager.kt         # Media3 SimpleCache management & per-track offline pinning
│   ├── NaadaPlaybackController.kt   # Unified ExoPlayer controller, matching, cooldown & prefetch
│   ├── NaadaPlaybackService.kt      # MediaSessionService, Naada Playback channel & noisy receiver
│   ├── OnDeviceStreamResolver.kt    # NewPipeExtractor audio resolver & fallback track search
│   ├── StreamMatchValidator.kt      # Strict title, artist, label/channel & duration validator
│   └── YouTubeAudioEngine.kt        # Legacy fallback helper
└── ui/
    ├── NaadaViewModel.kt            # StateFlow orchestration, search, playback, themes & view mode
    ├── components/                  # Damru logo, FloatingBottomNavBar, MiniPlayerBar, WaveformScrubber
    ├── screens/                     # Splash, Onboarding, Home, Discover, Library, RecentlyPlayed, Detail, NowPlaying, Settings
    └── theme/                       # Accent presets (Dynamic, Iris, Mint, Cloud, Cyberpunk), DynamicColorEngine
docs/screenshots/                    # README preview screenshots
.github/workflows/android-release.yml# Build, Lint, Maestro API 34 smoke tests & GitHub Release publishing
.maestro/smoke.yaml                  # Automated UI smoke test (Home → Search → Layla → Library → Home)
.maestro/mehfil_e2e.yaml             # Extended end-to-end Maestro UI flow
```

---

## Build & Run

### Prerequisites
- Android Studio (latest) or **JDK 17+**
- Android SDK (`compileSdk 37`, `minSdk 24`)

### Common Commands
```bash
# Build the debug APK
./gradlew assembleDebug

# Run local JVM / Robolectric unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Run Maestro UI smoke test on a connected device/emulator
maestro test .maestro/smoke.yaml
```

The debug APK is generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Automated Releases (GitHub Actions)
Pushes to `main` (ignoring docs/Markdown changes) trigger `.github/workflows/android-release.yml`:
1. **`build`** — Runs Android Lint, computes the next version tag, builds and DEX-verifies `Naada-<tag>.apk`, and uploads the APK artifact (unit tests run on the `test` branch with retry handling for transient Maven Central rate limits).
2. **`maestro-smoke-test`** — Downloads the built APK, boots an Android API 34 (`pixel_6`) emulator with KVM, installs the APK, runs `.maestro/smoke.yaml`, and uploads `maestro-report.xml`.
3. **`release`** — Publishes the verified APK and release notes to **GitHub Releases** only after both `build` and `maestro-smoke-test` succeed.

### Notes on Identifiers
- **Display Name / Branding:** `naada.` (`नाद`), notification channel `Naada Playback`.
- **Backend Endpoint:** `https://mehfil-fm.onrender.com` (public discovery/search works without sign-in; cloud sync is optional).
- **`applicationId` / `namespace`:** `com.aistudio.mehfil.krmfxq` / `com.example` (kept unchanged so users update in place and preserve Gradle, Room/DataStore, and signing compatibility).

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

## Credits

**Built by Kishan Gollamudi** • Naada (`नाद`) `v0.0.5`
