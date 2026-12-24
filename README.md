# Lumen

Ad-free, zero-login native Android YouTube streaming built with Kotlin, Jetpack Compose, Material 3, Media3 (ExoPlayer), and NewPipeExtractor. Everything runs locally on-device with no accounts, no cloud database, and no API keys required.

## Highlights

- **Zero-login streaming & discovery**: Home, Search, Subscriptions, Channel Groups, and Library powered by NewPipeExtractor and local feeds.
- **Adaptive DASH playback**: Media3 / ExoPlayer with background audio (`LumenPlaybackService`), Picture-in-Picture (`PipController`), queue preloading, radio continuation, and sidecar subtitles (`SidecarSubtitleParser`).
- **SponsorBlock integration**: Automatic segment skipping and markers via `SponsorBlockClient` and `SponsorBlockController`.
- **Smooth Up Next queue management**: Custom gesture-driven drag-and-drop reordering (`QueueDragController`) with anchored viewport stability and lockstep spring settling.
- **Shorts filtering & organization**: Shorts blocking (`VideoContentFilter`), channel groups with pinned entries, playlists, Watch Later, watch history, and channel affinity tracking.
- **Offline MP4 downloads**: Background download service (`LumenDownloadService`), muxing (`Mp4MuxerHelper`), and organized local storage (`DownloadsOrganizer`).
- **Backup & import**: Export/import local state (`LumenExporter`) and subscription lists (`SubscriptionImporter`).
- **Dynamic visual polish**: Material 3 theming with Palette-derived artwork accents, lifecycle-aware animations, and `MotionTokens`.

## Tech Stack

| Layer | Technology | Version |
| --- | --- | --- |
| Language / Build | Kotlin / AGP / KSP | `2.4.21` / `9.1.1` / `2.3.14` |
| SDK Levels | `minSdk` / `targetSdk` / `compileSdk` | `24` / `37` / `37` |
| Java / Desugaring | Java 17 / `desugar_jdk_libs_nio` | `2.1.5` |
| UI | Jetpack Compose BOM + Material 3 + Icons Extended | `2026.06.01` |
| Activity / Core / Lifecycle | Activity Compose / Core KTX / Lifecycle | `1.10.1` / `1.18.0` / `2.8.7` |
| Media Playback | Media3 (ExoPlayer, Session, UI, OkHttp, Database, Extractor, Transformer) | `1.11.2` |
| Extraction | NewPipeExtractor (via JitPack) | `v0.27.1` |
| Persistence | Room (KSP) / DataStore Preferences | `2.7.0` / `1.1.7` |
| Networking & Images | OkHttp / Coil 3 (`compose`, `network-okhttp`) | `4.12.0` / `3.7.0` |
| Other AndroidX | Palette KTX / DocumentFile / Coroutines | `1.0.0` / `1.1.0` / `1.10.2` |
| Testing | JUnit / Robolectric / Coroutines Test | `4.13.2` / `4.16.1` / `1.10.2` |

## Zero API Keys Required

Lumen compiles and runs completely without API keys, Google Sign-In, or Firebase provisioning. `.env.example` keeps `# GEMINI_API_KEY=...` commented out solely for compatibility with the Secrets Gradle Plugin; you do not need to create a `.env` file or configure any secrets.

## Build & Run

Ensure Android Studio or the Android SDK (API 37, JDK 17) is installed. Repositories include `google()`, `mavenCentral()`, and `https://jitpack.io` (configured in `settings.gradle.kts`).

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run local JVM & Robolectric unit tests (16 test suites)
./gradlew :app:testDebugUnitTest
```

Release builds enable R8 minification and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`, `isCrunchPngs = false`).

## CI & Releases (GitHub Actions)

Workflows run on **Temurin JDK 21** using `v5` actions (`actions/checkout@v5`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v5`, `actions/upload-artifact@v5`) and `softprops/action-gh-release@v3`.

- **`.github/workflows/android-ci.yml`**: On pushes and PRs to `main`/`master`, auto-generates an ephemeral `debug.keystore`, runs `:app:testDebugUnitTest`, builds `:app:assembleDebug`, and uploads `lumen-debug.apk`.
- **`.github/workflows/release.yml`**: On `v*` tag pushes (or manual `workflow_dispatch`), runs unit tests and publishes a GitHub Release with the Lumen APK and `SHA256SUMS.txt`.
  - With `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets configured (matching alias `upload`), publishes a signed release `lumen.apk`.
  - Without release secrets, falls back to publishing a debug-signed `lumen-debug.apk`.

## Repository Layout

```text
.
├── README.md                 # Project overview, stack, build & test commands
├── ARCHITECTURE.md           # System architecture, layers, persistence, playback & tests
├── GEMINI.md                 # AI assistant context primer, invariants & gotchas
├── app/
│   ├── build.gradle.kts      # App module build config (namespace: com.example)
│   └── src/
│       ├── main/java/com/example/
│       │   ├── config/       # AppConfig
│       │   ├── data/         # Room DB/DAO/Entities, DataStore, OkHttp, NewPipe, SponsorBlock
│       │   ├── di/           # Manual AppContainer
│       │   ├── diagnostics/  # DiagnosticsLogger
│       │   ├── domain/       # Pure domain policies, sorting, filtering, export/import
│       │   ├── downloads/    # Background downloads, MP4 muxing, folder organization
│       │   ├── model/        # Shared immutable models
│       │   ├── playback/     # Media3 service, controller, cache, subtitles, SponsorBlock
│       │   ├── ui/           # Components, state-driven nav, player, screens, theme, ViewModel
│       │   └── util/         # Formatting & description parsing
│       └── test/             # Unit & Robolectric test suites
├── gradle/libs.versions.toml # Version catalog (includes active and unused template entries)
└── settings.gradle.kts       # Project name ("Lumen") and JitPack repository
```

## Documentation

- **[ARCHITECTURE.md](ARCHITECTURE.md)**: End-to-end architecture diagrams, dependency wiring, navigation state machine, Room schema (v3), Media3 playback and downloads pipelines, theming/motion system, and test inventory.
- **[GEMINI.md](GEMINI.md)**: Concise context primer for AI coding assistants (especially Gemini) covering active vs. commented-out dependencies, critical UX invariants and regression guards, and build/signing boundaries.
