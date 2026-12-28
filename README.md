<div align="center">

# naada. (नाद)

**Open-source, privacy-first Android music streaming with song-adaptive UI, synced LRCLib lyrics, offline audio caching, and no forced login.**

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Media3 ExoPlayer**, **NewPipeExtractor**, and **Room + DataStore**.

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-7CE7C7?style=flat-square&logo=android&logoColor=0B0C10)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-9D8DF1?style=flat-square&logo=kotlin&logoColor=white)
![Media3](https://img.shields.io/badge/Playback-Media3%20ExoPlayer-93C5FD?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-D98BFF?style=flat-square)

*Built by Kishan Gollamudi* • `v1.0` • **[Latest Releases](https://github.com/KishanGollamudi/Android-music-app/releases)**

</div>

---

## About Naada

**Naada** (*नाद* — Sanskrit for sound and resonance) is a sleek, obsidian-dark Android music player designed for effortless listening across both Indian and international catalogs. Built around a deep dark canvas (`#0B0C10`) with soft **Iris (`#9D8DF1`) → Mint (`#7CE7C7`)** pastel accents and a minimalist geometric **damru** (hourglass drum) identity, Naada adapts its ambient interface dynamically to the artwork of whatever song is playing.

Unlike closed streaming clients that lock basic browsing behind mandatory accounts or suffer from broken YouTube WebView embeds, Naada lets you launch directly into a local profile, browse and search immediately with zero forced sign-in, stream audio natively through **Media3 ExoPlayer**, cache tracks offline, read live time-synced lyrics, and back up your entire library to a portable JSON file on your device.

---

## Screenshots

> **Note:** Because this cloud build environment runs without an Android Emulator or ADB access, the previews below are design-faithful visual renders of the latest Naada screens (`Iris` default theme & `Mint` song-adaptive state). To replace them with live device captures at any time, run `adb exec-out screencap -p > docs/screenshots/<name>.png` or execute the Maestro flow in `.maestro/mehfil_e2e.yaml`.

<table align="center">
  <tr>
    <td align="center" width="33%">
      <strong>Local Profile Onboarding</strong><br /><br />
      <img src="docs/screenshots/onboarding.jpg" alt="Naada Onboarding Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Home & Mini-Player</strong><br /><br />
      <img src="docs/screenshots/home.jpg" alt="Naada Home Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Discover & Search</strong><br /><br />
      <img src="docs/screenshots/search.jpg" alt="Naada Discover and Search Screen" width="240" />
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <strong>Now Playing (Adaptive Theme & Lyrics)</strong><br /><br />
      <img src="docs/screenshots/now_playing.jpg" alt="Naada Now Playing Screen" width="240" />
    </td>
    <td align="center" width="50%">
      <strong>Settings, Cache & Backup</strong><br /><br />
      <img src="docs/screenshots/settings.jpg" alt="Naada Settings and Profile Screen" width="240" />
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
  - Validates candidate streams through `StreamMatchValidator` before playback: normalized core title match, primary artist token check, junk/cover/karaoke/lofi/remix/slowed/8D rejection, and `±8s` duration tolerance.
  - Scores YouTube search candidates (`official audio` and `- Topic` studio channels favored; non-matching/cover uploads rejected).
  - Includes a **"Wrong song? Try Alternate Source"** action in Now Playing that bypasses the cached source and restarts cleanly from `0:00`.
- **No-Login Discover & Search**
  - Public `/api/search` and `/api/home` requests never require a backend session—stale cookies are automatically cleared and retried anonymously on HTTP `401` without interrupting the user with sign-in errors.
  - Automatically falls back to unauthenticated on-device **NewPipeExtractor** YouTube search if the backend search is unreachable.
  - Includes a **`Native Only`** filter chip, mood/genre discovery cards, recent search history, and a 20-minute Room-backed search cache.
- **Local Profile, Stats & JSON Backup**
  - Lightweight first-launch onboarding lets you set a display name and optional favorite genres—stored locally in **DataStore** with **no forced cloud account**.
  - Tracks simple listening stats (plays, total listening time, liked tracks, and playlists) right inside **Settings & Profile**.
  - **Export / Import Backup (JSON)** using Android's Storage Access Framework lets you back up and restore your profile, theme, stats, Likes, and all playlists to/from device storage.
- **Offline Audio Caching**
  - Powered by Media3 `SimpleCache` / `CacheDataSource` with a configurable storage cap (`128 MB`, `256 MB`, `512 MB`, `1 GB`, or `2 GB`).
  - Pin or unpin individual tracks for offline playback from track menus or Now Playing, monitor live cache size, and clear cached audio in one tap.
- **Time-Synced Lyrics (LRCLib)**
  - Fetches synced LRC lyrics directly on-device from `lrclib.net` with fallback to plain lyrics from the backend.
  - Highlights the active lyric line in real time with smooth auto-scroll and **tap-to-seek** support.
- **Library, Playlists & Rich Player Controls**
  - **Room Database (v2)** persists Liked Songs, user playlists, ordered track lists, and listening history across app restarts and device reboots.
  - Full-featured **Now Playing** screen with dynamic artwork tinting (`Palette`), **WaveformScrubber**, drag-to-reorder interactive queue, **Sleep Timer** (`15`/`30`/`45`/`60 min` or end of track), system **Equalizer** shortcut, and share sheet.
  - Floating frosted bottom navigation bar (**Home**, **Search**, **Library**, **Profile**) anchored by an elevated glowing Now Playing / Equalizer button.
- **Soft Pastel Themes & In-App Updates**
  - Choose between **Iris** (default), **Mint**, **Cloud**, and **Cyberpunk** accent presets, each blending smoothly with active album artwork.
  - Background **MediaSessionService** (`Naada Playback` notification channel) handles lock-screen metadata, seeking, audio focus, and headphone disconnect (`ACTION_AUDIO_BECOMING_NOISY`).
  - Lightweight **GitHub Releases** update checker compares the installed version against the latest published release and lets you download new APKs right from **Settings**.

---

## Tech Stack

| Layer | Libraries & Technologies |
| :--- | :--- |
| **UI & Styling** | Kotlin, Jetpack Compose, Material Design 3, AndroidX `Palette`, `SplashScreen` API, `Coil` |
| **Architecture** | MVVM (`AndroidViewModel` + `StateFlow`), manual `AppContainer` DI, Kotlin Coroutines & Flow |
| **Playback & Audio** | AndroidX `Media3 ExoPlayer`, `MediaSessionService`, `SimpleCache` / `CacheDataSource` |
| **Stream Extraction** | `NewPipeExtractor` with OkHttp downloader bridge + custom `StreamMatchValidator` |
| **Networking** | `OkHttp` (shared connection pool), persistent DataStore-backed `CookieJar`, LRCLib client |
| **Persistence** | `Room` (v2 with non-destructive migrations), Jetpack `DataStore` Preferences, SAF JSON backup |
| **Testing & CI** | JUnit, Robolectric (SDK 34), `kotlinx-coroutines-test`, Android Lint, GitHub Actions |

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge host, SplashScreen, SAF backup launchers
├── NaadaApplication.kt              # AppContainer, shared OkHttpClient, Coil, cache, resolver
├── data/
│   ├── backup/
│   │   └── NaadaBackupManager.kt    # JSON export/import serialization for profile, Likes & playlists
│   ├── local/
│   │   ├── NaadaDatabase.kt         # Room DB (v2), DAOs, Entities (Likes, Playlists, Cache, History)
│   │   └── SessionStore.kt          # DataStore preferences (local profile, stats, theme, cache cap)
│   ├── model/
│   │   └── Models.kt                # Track, SearchResults, PlaybackState, LocalProfile, ReleaseInfo
│   ├── remote/
│   │   ├── LrcLibClient.kt          # Direct on-device LRCLib synced lyrics client
│   │   ├── NaadaApiClient.kt        # OkHttp client with public anonymous retry & manual redirects
│   │   ├── NaadaJsonParser.kt       # Resilient JSON parsing for home, search & detail collections
│   │   └── UpdateChecker.kt         # GitHub Releases API update checker
│   └── repository/
│       └── NaadaRepository.kt       # Cache-first search with NewPipe fallback, playlists & stats
├── player/
│   ├── AudioCacheManager.kt         # Media3 SimpleCache management & per-track offline pinning
│   ├── NaadaPlaybackController.kt   # Unified ExoPlayer controller, matching, cooldown & prefetch
│   ├── NaadaPlaybackService.kt      # MediaSessionService, Naada Playback channel & noisy receiver
│   ├── OnDeviceStreamResolver.kt    # NewPipeExtractor audio resolver & fallback track search
│   ├── StreamMatchValidator.kt      # Strict title, artist, junk-term & duration validator
│   └── YouTubeAudioEngine.kt        # Legacy fallback helper
└── ui/
    ├── NaadaViewModel.kt            # StateFlow orchestration, search, playback, cache & updates
    ├── components/                  # Damru logo, FloatingBottomNavBar, MiniPlayerBar, WaveformScrubber
    ├── screens/                     # Splash, Onboarding, Home, Discover, Library, Detail, NowPlaying, Settings
    └── theme/                       # Accent presets (Iris, Mint, Cloud, Cyberpunk), DynamicColorEngine
docs/screenshots/                    # README preview screenshots
.github/workflows/android-release.yml# Automated lint, debug APK build & GitHub Release publishing
.maestro/mehfil_e2e.yaml             # End-to-end Maestro UI flow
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
```

The debug APK is generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Automated Releases (GitHub Actions)
Pushes to `main` (ignoring docs/Markdown changes) trigger `.github/workflows/android-release.yml`, which runs Android Lint, auto-bumps the version tag (`v0.0.1` → `v0.0.2` …), builds and DEX-verifies `Naada-<tag>.apk`, and publishes it to **GitHub Releases**. Unit tests run automatically on the `test` branch with retry handling for transient Maven Central rate limits.

### Notes on Identifiers
- **Display Name / Branding:** `naada.` (`नाद`), notification channel `Naada Playback`.
- **Backend Endpoint:** `https://mehfil-fm.onrender.com` (public discovery/search works without sign-in; cloud sync is optional).
- **`applicationId` / `namespace`:** `com.aistudio.mehfil.krmfxq` / `com.example` (kept unchanged to preserve existing Gradle, Room/DataStore, and signing compatibility).

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

## Credits

**Built by Kishan Gollamudi** • Naada (`नाद`) `v1.0`
