<div align="center">

# naada. (नाद)

**Song-adaptive music streaming, mood radio, live stations & synced lyrics for Android.**

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Media3 ExoPlayer**, **NewPipeExtractor**, and **Room + DataStore**.

*Built by Kishan Gollamudi* • `v1.0.0` • **MIT License**

</div>

---

## Screenshots

> **Note:** Because this cloud build environment runs without an Android Emulator or ADB access, the previews below are design-faithful visual renders of the built Naada screens (`Iris` default theme & `Mint` song-adaptive state). To replace them with live emulator captures at any time, run `adb exec-out screencap -p > docs/screenshots/<name>.png` or execute the Maestro flow in `.maestro/mehfil_e2e.yaml`.

<table align="center">
  <tr>
    <td align="center" width="33%">
      <strong>Splash & Attribution</strong><br /><br />
      <img src="docs/screenshots/splash.jpg" alt="Naada Splash Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Sign In</strong><br /><br />
      <img src="docs/screenshots/login.jpg" alt="Naada Login Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Home & Mini-Player</strong><br /><br />
      <img src="docs/screenshots/home.jpg" alt="Naada Home Screen" width="240" />
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <strong>Search & History</strong><br /><br />
      <img src="docs/screenshots/search.jpg" alt="Naada Search Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Now Playing (Adaptive Theme)</strong><br /><br />
      <img src="docs/screenshots/now_playing.jpg" alt="Naada Now Playing Screen" width="240" />
    </td>
    <td align="center" width="33%">
      <strong>Settings, Themes & About</strong><br /><br />
      <img src="docs/screenshots/settings.jpg" alt="Naada Settings Sheet" width="240" />
    </td>
  </tr>
</table>

---

## Highlights

- **Unified ExoPlayer Playback (JioSaavn Native + On-Device NewPipeExtractor)**
  - **Priority 1 (`NATIVE_SAAVN`):** Inspects `GET /stream?id=` redirect headers manually (`followRedirects(false)`) and streams direct HTTP `302` audio URLs immediately in Media3 `ExoPlayer`.
  - **Priority 2 (`ON_DEVICE_NEWPIPE`):** Resolves international / non-native tracks directly on-device via **NewPipeExtractor** (highest-bitrate `M4A`/`OPUS` audio-only stream) and plays them straight inside `ExoPlayer`—eliminating YouTube WebView embed blocks (`101`/`150`/`152`/`153`).
  - **Fast Startup & Prefetching:** Shares a single OkHttp connection pool across API, stream resolution, lyrics, and artwork; uses tuned `DefaultLoadControl` (`bufferForPlaybackMs = 1500`); and prefetches the next queued track's stream URL on `Dispatchers.IO` for instant skips.
- **System Integration & Background Reliability**
  - Unified `MediaSessionService` powers lock-screen artwork, play/pause, skip next/previous, and seek bar controls for both JioSaavn Native and NewPipeExtractor tracks under the **`Naada Playback`** notification channel.
  - Proper audio focus handling and `ACTION_AUDIO_BECOMING_NOISY` pause playback cleanly when headphones/Bluetooth disconnect.
- **Persistent Playlists & Add-to-Playlist Everywhere**
  - Room database (v2 with non-destructive migration) persists Liked Songs, user-created playlists, ordered track lists, and a 20-minute TTL search cache across app restarts and device reboots.
  - Create, rename, delete, shuffle, and remove tracks from playlists in **Library**, or add any song via the overflow menu on Home/Search/Library/Detail and inside **Now Playing**.
- **Time-Synced Lyrics (LRCLib)**
  - Fetches synced LRC lyrics directly on-device from `lrclib.net` with automatic fallback to plain lyrics, cached per track in memory.
  - Highlights the active lyric line in real time with smooth auto-scroll (pausing on manual scroll) and **tap-to-seek** on any line.
- **Pastel Dark Theme System & Dynamic Palette**
  - Built-in soft pastel themes (**Iris**, **Mint**, **Cloud**, **Cyberpunk Lavender**) blended dynamically with active album-art colors via AndroidX `Palette`.
- **Launch & Polish**
  - AndroidX **SplashScreen API** transitioning into `NaadaSplashScreen` with **`Built by Kishan Gollamudi`** attribution (minimum 1.5s hold), edge-to-edge layout, predictive back, and haptic feedback.

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge host, SplashScreen, off-screen WebView mount
├── MehfilApplication.kt             # AppContainer, OkHttp clients, Coil ImageLoaderFactory
├── data/
│   ├── local/                       # Room database (v2), DAOs, Entities, encrypted DataStore
│   ├── model/                       # Models, StreamResolution sealed interface, ThemeInfo
│   ├── remote/                      # Retrofit API, AuthInterceptor, CookieJar, JSON parser
│   └── repository/                  # Offline-first sync, manual-redirect /stream resolver
├── player/
│   ├── HybridPlaybackBridge.kt      # Shared state & transport delegate for MediaSession
│   ├── MehfilPlaybackController.kt  # Unified ExoPlayer + YouTube hybrid controller
│   ├── MehfilPlaybackService.kt     # MediaSessionService + Naada Playback channel + Noisy receiver
│   └── YouTubeAudioEngine.kt        # Reusable off-screen YouTube IFrame API engine
└── ui/
    ├── MainViewModel.kt             # StateFlow orchestration & cached home hydration
    ├── components/                  # NaadaWordmark, MiniPlayerDock, WaveformScrubber, nav bar
    ├── screens/                     # Splash, Login, Home, Search, Moods, Library, NowPlaying, Settings
    └── theme/                       # Color presets, Typography, DynamicColorEngine, Theme
docs/screenshots/                    # README preview screenshots
.maestro/mehfil_e2e.yaml             # End-to-end Maestro UI test flow
```

---

## Build & Run

### Prerequisites
- Android Studio (latest) or JDK 17+
- Android SDK (`compileSdk 37`, `minSdk 24`)

### Build Debug APK
```bash
./gradlew assembleDebug
```

The APK will be generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Run Maestro E2E Flow
Provide credentials via environment variables (no hardcoded credentials are stored in the repo):
```bash
MEHFIL_USER=<your-username> MEHFIL_PASS=<your-password> maestro test .maestro/mehfil_e2e.yaml
```

### Notes on Identifiers
- **Display Name / Branding:** `Naada` (`नाद`), notification channel `Naada Playback`.
- **Backend Endpoint:** `https://mehfil-fm.onrender.com` (unchanged API contract).
- **`applicationId` / `namespace`:** `com.aistudio.mehfil.krmfxq` / `com.example` (kept unchanged to preserve existing Gradle, DataStore/Room, and signing configurations).

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

## Credits

**Built by Kishan Gollamudi** • Naada `v1.0.0`
