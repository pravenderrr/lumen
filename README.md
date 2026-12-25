# Lumen

Ad-free, zero-login native Android YouTube streaming built with Kotlin, Jetpack Compose, Material 3, Media3 (ExoPlayer), and NewPipeExtractor. Everything runs locally on-device with no accounts, no cloud database, and no API keys required.

## Highlights & Features

- **Zero-login streaming & discovery**: Home, Search, Subscriptions, Channel Groups, and Library powered by NewPipeExtractor (`v0.27.1`) and local feeds.
- **Bandwidth-driven adaptive video quality**: In `Auto` mode, `AdaptiveQualityPolicy` smooths upstream HTTP throughput from `DefaultBandwidthMeter` via EMA (1.30x upgrade headroom, <0.90x downgrade, <0.60x severe downgrade, 12 s routine / 3 s rebuffer cooldown) while never overriding manual selections.
- **Fast-start buffering & smart recovery**: `DefaultLoadControl` (1 s playback / 2 s rebuffer / 15–45 s buffer window), fail-fast streaming timeouts, timestamped `QueuePreloader` bundles (10 min TTL), and automatic fresh-extract recovery on expired CDN URLs (`403`/`410`/`416`) and transient errors.
- **Background playback & persistent quality defaults**: Strict `MainActivity.onStop()` enforcement with a global Settings toggle, a per-video background-play override inside Quality Settings, and a persistent `"Also set as default"` quality switch.
- **Opt-in Picture-in-Picture (PiP)**: **OFF by default** in Settings; supports dynamic clamped aspect ratios for vertical Shorts and ultrawide streams (`0.419..2.39`), safe transition rollback, API 31+ `autoEnter`, and API 26–30 `onUserLeaveHint()` fallback.
- **Interactive SponsorBlock**: Auto-skips enabled categories with a polished `"Skipped <Category> · Undo"` pill (category color dot + dismiss `×`), surfaces a non-auto-skipping `"Jump to Highlight"` (`poi_highlight`) pill shown until passed, tapped, or dismissed (isolated in `SponsorBlockHighlightPill`), and renders a category summary card inside Quality Settings.
- **Live Storage & Cache Dashboard**: Settings displays a segmented breakdown bar for **Stream Cache** (400 MB cap), **Image Cache** (120 MB cap), and **Offline Downloads** (`maxOf(totalBytes, downloadedBytes)` across completed downloads), with individual one-tap safe cache clear buttons that never touch downloads, playlists, or watch history.
- **Refined player & navigation UI**: YouTube-style stacked full-width Canvas scrubber (draw-phase interpolation, 1 s timestamp updates, balanced `16.dp` portrait / `24.dp` fullscreen margins, drag preview bubble), `LumenBrandMark` + `Plus Jakarta Sans` Home wordmark, and a sliding-pill bottom navigation bar.
- **Smooth Up Next queue management**: Gesture-driven drag-and-drop reordering (`QueueDragController`) with anchored viewport stability and lockstep spring settling.
- **Offline MP4 downloads & local backup**: Background download service (`LumenDownloadService`), MP4 muxing (`Mp4MuxerHelper`), SAF folder organization (`DownloadsOrganizer`), JSON backup export/restore (`LumenExporter`), and Takeout CSV / NewPipe JSON subscription import (`SubscriptionImporter`).
- **Playlist Organizer & multi-select**: Dedicated `PlaylistOrganizerSheet` for copying (default) or moving single/selected videos into one or more local editable playlists (`isLocal && !isDownloaded`), live overlap badges (`"X/Y already in playlist"`), search (> 5 playlists), inline `+ New Playlist` auto-checked creation, exact snapshot-backed Undo on Move, safe-copy playlist merging from Library, and a horizontally scrollable `BatchActionBar` that floats cleanly above the bottom nav bar and `MiniPlayerBar`.
- **Dynamic visual polish**: Material 3 OLED dark & crisp light themes with Palette-derived artwork accents, centered adaptive/monochrome launcher icons, lifecycle-aware animations, and `MotionTokens`.

## Tech Stack

| Layer | Technology | Version |
| --- | --- | --- |
| Language / Build | Kotlin / AGP / KSP | `2.4.21` / `9.1.1` / `2.3.14` |
| SDK Levels | `minSdk` / `targetSdk` / `compileSdk` | `24` / `37` / `37` |
| Java / Desugaring | JDK 17 (source/target) / `desugar_jdk_libs_nio` | `2.1.5` |
| UI | Jetpack Compose BOM + Material 3 + Icons Extended | `2026.06.01` |
| Activity / Core / Lifecycle | Activity Compose / Core KTX / Lifecycle | `1.10.1` / `1.18.0` / `2.8.7` |
| Media Playback | Media3 (ExoPlayer, Session, UI, OkHttp, Database, Extractor, Transformer) | `1.11.2` |
| Extraction | NewPipeExtractor (via JitPack) | `v0.27.1` |
| Persistence | Room (KSP) / DataStore Preferences | `2.7.0` / `1.1.7` |
| Networking & Images | OkHttp / Coil 3 (`compose`, `network-okhttp`) | `4.12.0` / `3.7.0` |
| Other AndroidX | Palette KTX / DocumentFile / Coroutines | `1.0.0` / `1.1.0` / `1.10.2` |
| Testing | JUnit / Robolectric / Coroutines Test | `4.13.2` / `4.16.1` / `1.10.2` |

## Zero API Keys Required

Lumen compiles and runs completely without API keys, Google Sign-In, or Firebase files. `.env.example` keeps `# GEMINI_API_KEY=...` commented out solely for compatibility with the Secrets Gradle Plugin; creating a `.env` file is completely optional and not required to build or run the app.

## Reconstruct & Build From Scratch

### 1. Prerequisites
- **JDK 17** (CI workflows use Temurin JDK 21, which compiles `JavaVersion.VERSION_17` bytecode cleanly)
- **Android SDK** with Platform **API 37** (`compileSdk 37`, `targetSdk 37`) and Build-Tools
- Internet access for Maven Central, Google Maven, and `https://jitpack.io` (configured in `settings.gradle.kts`)

### 2. Clone & Build Debug APK
```bash
git clone https://github.com/pravenderrr/lumen.git
cd lumen

# Optional: generate a local debug keystore if debug.keystore is not present
keytool -genkeypair -v \
  -keystore debug.keystore \
  -storepass android \
  -alias androiddebugkey \
  -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"

# Build debug APK
./gradlew :app:assembleDebug

# Run all 20 local JVM & Robolectric unit test suites
./gradlew :app:testDebugUnitTest
```

Or open the repository directly in Android Studio and let Gradle sync automatically (zero manual configuration required).

### 3. Release Signing (APK / AAB)
Release builds enable R8 minification and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`, `isCrunchPngs = false`) and read signing credentials from environment variables (`keyAlias = "upload"`):

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password

# Signed release APK
./gradlew :app:assembleRelease

# Signed release App Bundle (AAB)
./gradlew :app:bundleRelease
```

### 4. CI & Releases (GitHub Actions)
Workflows run on **Temurin JDK 21** using `v5` actions (`actions/checkout@v5`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v5`, `actions/upload-artifact@v5`) and `softprops/action-gh-release@v3`:

- **`.github/workflows/android-ci.yml`**: On pushes and PRs to `main`/`master`, auto-generates an ephemeral `debug.keystore`, runs `:app:testDebugUnitTest`, builds `:app:assembleDebug`, and uploads `lumen-debug.apk`.
- **`.github/workflows/release.yml`**: On `v*` tag pushes (or manual `workflow_dispatch`), runs unit tests and publishes a GitHub Release with `SHA256SUMS.txt` and either a signed `lumen.apk` (when `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets are configured) or a debug-signed `lumen-debug.apk` fallback.

## Project Structure

```text
.
├── README.md                 # Project overview, features, stack, build-from-scratch guide
├── ARCHITECTURE.md           # System architecture, pipelines, schema, policies & tests
├── GEMINI.md                 # AI assistant context primer, invariants & gotchas
├── app/
│   ├── build.gradle.kts      # App module build config (namespace: com.example)
│   ├── proguard-rules.pro    # R8 / ProGuard keep rules
│   └── src/
│       ├── main/
│       │   ├── java/com/example/
│       │   │   ├── config/       # AppConfig constants & defaults
│       │   │   ├── data/         # Room DB/DAO/Entities, DataStore, OkHttp, NewPipe, SponsorBlock
│       │   │   ├── di/           # Manual AppContainer
│       │   │   ├── diagnostics/  # Async DiagnosticsLogger & crash reports
│       │   │   ├── domain/       # Pure policies, sorting, filtering, export/import
│       │   │   ├── downloads/    # Background downloads, MP4 muxing, SAF organization
│       │   │   ├── model/        # Shared immutable models & formatters
│       │   │   ├── playback/     # Media3 service, controller, adaptive quality, cache, subtitles, SponsorBlock
│       │   │   ├── ui/           # Components, state-driven nav, PiP, player, screens, theme, ViewModel
│       │   │   └── util/         # Formatting & description parsing
│       │   └── res/              # Centered adaptive/monochrome/PNG icons, fonts, backup & extraction XML
│       └── test/                 # 20 JVM & Robolectric unit test suites
├── gradle/libs.versions.toml     # Version catalog
└── settings.gradle.kts           # Project name ("Lumen") and JitPack repository
```

## Documentation

- **[ARCHITECTURE.md](ARCHITECTURE.md)**: End-to-end architecture diagrams, dependency wiring, adaptive quality & recovery policies, lifecycle/PiP invariants, SponsorBlock flow, Playlist Organizer transactions, Room v3 schema, downloads concurrency, and full 20-file test inventory.
- **[GEMINI.md](GEMINI.md)**: Concise context primer for AI coding assistants covering active vs. commented-out dependencies, UX invariants, and build/signing boundaries.
