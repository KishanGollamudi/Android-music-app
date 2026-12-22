# Naada (नाद)

**Native Android Music Streaming App — Built by Kishan Gollamudi**

Naada is a sleek, high-contrast dark music streaming client built with Kotlin, Jetpack Compose, Material Design 3, and AndroidX Media3. Designed around an obsidian-dark canvas (`#0B0C10`) with soft **Iris (`#9D8DF1`) → Mint (`#7CE7C7`)** pastel accents and a minimalist geometric **damru** identity, it delivers smooth native playback backed by the live server.

---

## Features

- **Hybrid Native Playback (`Media3`):** Powered by `ExoPlayer` inside a `foregroundServiceType="mediaPlayback"` `MediaSessionService` with lock-screen controls, album art metadata, seeking, audio focus, and `ACTION_AUDIO_BECOMING_NOISY` auto-pause.
- **Dual Stream Resolution (`302` / `200`):** Manual OkHttp redirect handling on `GET /stream?id=<trackId>` plays direct JioSaavn `302` audio streams natively via `ExoPlayer`, while `200 OK` JSON YouTube responses fall back seamlessly to a lazily mounted off-screen YouTube IFrame audio engine.
- **Graceful Embed-Restriction Handling:** If a YouTube track blocks embedded playback (Error `101`, `150`, `152`, or `153`), playback resets cleanly and displays a Material 3 `Snackbar` with an **Open on YouTube** action button.
- **Persistent Auth & Local Cache:** DataStore-backed OkHttp `CookieJar` persists session cookies across restarts and redirects cleanly to **Sign In** on HTTP `401`. Room + DataStore cache the Home feed, liked songs, recent searches, and playback history.
- **Soft Pastel Themes & Dynamic Tinting:** Switch between **Iris** (default), **Mint**, **Cloud**, and **Cyberpunk Lavender** themes, with dynamic album-art ambient gradient tinting in **Now Playing**.
- **Minimalist Damru Branding:** Custom adaptive and splash icons featuring a symmetrical hourglass damru with dual soundwave resonance arcs, plus creator attribution on the splash screen and **Settings → About**.

---

## Screenshots

| Splash Screen (`Built by Kishan Gollamudi`) | Sign In | Home Feed |
| :---: | :---: | :---: |
| ![Splash Screen](docs/screenshots/splash.png) | ![Sign In](docs/screenshots/login.png) | ![Home Feed](docs/screenshots/home.png) |

| Search / Discover | Now Playing | Settings & Themes |
| :---: | :---: | :---: |
| ![Search / Discover](docs/screenshots/search.png) | ![Now Playing](docs/screenshots/now_playing.png) | ![Settings & Themes](docs/screenshots/settings.png) |

---

## Build & Run

Make sure you have Android Studio / JDK 11+ and the Android SDK configured.

```bash
# Build the debug APK
./gradlew assembleDebug

# Install directly onto a connected device or emulator
./gradlew installDebug
```

### Capturing Live Screenshots

Once the app is running on a device or emulator, capture each screen directly into `docs/screenshots/`:

```bash
mkdir -p docs/screenshots

adb exec-out screencap -p > docs/screenshots/splash.png
adb exec-out screencap -p > docs/screenshots/login.png
adb exec-out screencap -p > docs/screenshots/home.png
adb exec-out screencap -p > docs/screenshots/search.png
adb exec-out screencap -p > docs/screenshots/now_playing.png
adb exec-out screencap -p > docs/screenshots/settings.png
```

---

## Attribution

Designed and built by **Kishan Gollamudi**.
