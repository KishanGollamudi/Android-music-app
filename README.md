<div align="center">

# naada. (नाद)

**Song-adaptive music streaming, mood radio, live stations & synced lyrics for Android.**

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Media3 ExoPlayer**, and **Room + DataStore**.

*Built by Kishan Gollamudi* • `v1.0.0`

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

- **Hybrid Playback Architecture (`GET /stream?id=`)**
  - Inspects redirect status codes manually (`followRedirects(false)`).
  - **Direct Audio (`302 Redirect`)** streams via Media3 `ExoPlayer` inside a foreground `MediaSessionService`.
  - **YouTube Fallback (`200 JSON`)** plays seamlessly via an off-screen `WebView` YouTube IFrame API engine (`YouTubeAudioEngine`).
  - Strict mutual exclusion prevents dual audio; request-ID tokens guard against race conditions during rapid track skipping.
  - Silent next-track pre-fetch warms the backend cache at ~20% progress.
- **System Integration & Background Reliability**
  - Unified `MediaSession` (`HybridMediaSessionPlayer`) powers lock-screen artwork, play/pause, skip next/previous, and seek bar controls for both ExoPlayer and YouTube tracks under the **`Naada Playback`** notification channel.
  - Audio Focus (`GAIN`, `LOSS`, `LOSS_TRANSIENT`, `CAN_DUCK`) and `ACTION_AUDIO_BECOMING_NOISY` immediately pause playback across both engines when headphones/Bluetooth disconnect.
- **Pastel Dark Theme System & Dynamic Palette**
  - Four built-in soft pastel themes: **Iris** (default), **Mint**, **Cloud**, and **Cyberpunk Lavender** (synced with `/api/themes`).
  - AndroidX `Palette` blends active album-art colors smoothly into the player canvas.
- **Local Persistence & Cold-Start Resilience**
  - **Room** caches recent searches, recently played tracks, liked songs, playlists, saved albums/artists, and the latest Home feed payload.
  - **DataStore (Keystore AES-GCM encrypted)** persists session cookies/tokens, playback snapshot, theme preset, and volume.
  - Gentle wake-up banner and retry handling keep the app responsive during Render backend cold starts.
- **Launch & Polish**
  - AndroidX **SplashScreen API** transitioning seamlessly into `NaadaSplashScreen` with subtle breathing animation and **`Built by Kishan Gollamudi`** attribution (minimum 1.5s hold).
  - Edge-to-edge layout, predictive back (`enableOnBackInvokedCallback="true"`), swipe-left/right mini-player gestures, and subtle haptic feedback on transport and like actions.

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

## Credits

**Built by Kishan Gollamudi** • Naada `v1.0.0`
