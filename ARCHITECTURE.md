# Lumen Architecture

This document maps Lumen's runtime structure, dependency wiring, state-driven navigation, persistence schema, playback and download pipelines, theming/motion system, and test coverage.

## High-Level System Map

```text
+-----------------------------------------------------------------------+
|                         UI Layer (Jetpack Compose)                    |
|  MainActivity -> LumenNavHost (AppTab + DetailRoute state machine)    |
|  Screens: Home, Search, Subscriptions, Groups, Library, Settings,     |
|           DetailScreens                                               |
|  Persistent WatchPlayerOverlay (MiniPlayerBar <-> Full Watch Sheet)   |
|  Components: LumenChrome, LumenArtworkImage, OrganizeSheet, Sheets    |
+-----------------------------------+-----------------------------------+
                                    | StateFlow / Actions
                                    v
+-----------------------------------------------------------------------+
|                   State & Coordination Layer                          |
|  LumenViewModel + HomeFeedLoader   |   PlaybackController             |
|  QueueDragController               |   QueuePreloader                 |
|  QueueRadioCoordinator             |   SponsorBlockController         |
|  WatchHistoryTracker               |   PipController                  |
+-----------------------------------+-----------------------------------+
                                    |
                                    v
+-----------------------------------------------------------------------+
|                         Domain Layer (Pure Kotlin)                    |
|  ArtworkUrlResolver   AudioTrackSelector   ResumePositionPolicy       |
|  VideoContentFilter   VideoSorter          RecommendationEngine       |
|  PaletteCache         LumenExporter        SubscriptionImporter       |
+-----------------------------------+-----------------------------------+
                                    |
          +-------------------------+-------------------------+
          v                         v                         v
+-------------------+   +-----------------------+   +-------------------+
|  Local Storage    |   |   Network & Extract   |   |  Media & Offline  |
|  LumenDatabase    |   |  YouTubeExtractorSvc  |   |  LumenPlaybackSvc |
|   (Room v3, 13    |   |   (NewPipeExtractor)  |   |  MediaSourceBldr  |
|    entities)      |   |  SponsorBlockClient   |   |  StreamCacheProv  |
|  PreferencesMgr   |   |  OkHttpDownloader     |   |  SidecarSubParser |
|   (DataStore)     |   |  ConnectivityMonitor  |   |  LumenDownloadMgr |
+-------------------+   +-----------------------+   |  LumenDownloadSvc |
                                                    |  Mp4MuxerHelper   |
                                                    |  DownloadsOrg     |
                                                    +-------------------+
```

## Dependency Injection (`AppContainer`)

Lumen uses manual constructor injection via `com.example.di.AppContainer` (no Hilt or Dagger). Singletons wired inside `AppContainer` include:

- **Networking**: `okHttpClient`, `streamingOkHttpClient`, `downloadOkHttpClient`, `okHttpDownloader`, `connectivityMonitor`
- **Persistence**: `database` (`LumenDatabase`), `repository` (`LumenRepository`), `preferencesManager` (`PreferencesManager`)
- **Extraction & Metadata**: `extractor` (`YouTubeExtractorService`), `sponsorBlockClient`, `paletteCache`
- **Playback**: `queuePreloader`, `mediaSourceBuilder`, `playbackController`
- **Downloads**: `downloadManager` (`LumenDownloadManager`), `downloadsOrganizer` (`DownloadsOrganizer`)

## Navigation & Persistent Player Shell

Navigation is **state-driven** rather than `navigation-compose`:

- `LumenNavHost` switches between top-level `AppTab` entries and a `private sealed interface DetailRoute` stack.
- Tab and detail transitions use `AnimatedContent` with pointer-consuming overlays on exiting panes so taps cannot leak through mid-transition.
- **Persistent hosting**: Screen scroll states and the `TextureView` video player surface host live **strictly outside** `AnimatedContent` so switching tabs or opening detail routes never tears down playback or resets scroll positions.
- `WatchPlayerOverlay` sits above tab content and transitions continuously between `MiniPlayerBar` and the full watch sheet using a single `expandProgress` animation driver.
- `PipController` coordinates Android Picture-in-Picture entry and layout adaptation.

## Persistence Layer

### Room Database (`lumen_local.db`, Version 3)

`LumenDatabase` uses `exportSchema = false` with explicit incremental migrations:

- **`MIGRATION_1_2`**: Adds `isPinned` to `channel_groups` and `playlists`.
- **`MIGRATION_2_3`**: Adds `description` to `playlists` and `position` to `watch_later`.

**13 Entities (`data/local/Entities.kt`)**:

| Table / Entity | Purpose |
| --- | --- |
| `SubscriptionEntity` | Subscribed YouTube channels |
| `ChannelGroupEntity` | User-defined channel groups (supports `isPinned`) |
| `ChannelGroupCrossRef` | Join table (`channel_group_cross_ref`) with `CASCADE` foreign keys |
| `WatchHistoryEntity` | Watched video records and resume positions |
| `LikedVideoEntity` | Liked videos |
| `WatchLaterEntity` | Watch Later queue with explicit `position` ordering |
| `DislikedVideoEntity` | Disliked videos used for filtering/recommendations |
| `PlaylistEntity` | User playlists (supports `isPinned` and `description`) |
| `PlaylistItemEntity` | Ordered playlist membership |
| `DownloadEntity` | Offline download metadata, status, and file path |
| `SearchHistoryEntity` | Recent local search queries |
| `ChannelAffinityEntity` | Local channel engagement weights for feed ranking |
| `CachedFeedItemEntity` | Cached feed entries for fast startup |

### DataStore (`PreferencesManager`)

Stores lightweight client-side preferences (playback defaults, Shorts filtering toggles, canonical sort directions, UI/theme options, and organizer preferences).

## Playback & Media3 Pipeline

1. **Extraction**: `YouTubeExtractorService` wraps NewPipeExtractor (`v0.27.1`) using `OkHttpDownloader` to resolve adaptive DASH video/audio streams, metadata, chapters, comments, and subtitle tracks.
2. **Stream Construction & Caching**: `MediaSourceBuilder` builds Media3 sources backed by `StreamCacheProvider` and `streamingOkHttpClient`. `AudioTrackSelector` selects preferred audio tracks.
3. **Background Service**: `LumenPlaybackService` integrates Media3 `MediaSession` for lock-screen/notification controls, background audio, and PiP continuity.
4. **Surface & Gestures**: `PlayerSurfaceWithGestures` hosts a `TextureView` with `RESIZE_MODE_FIT`. `PlaybackScrubber` isolates seek dragging (`isScrubbing`) from periodic playback position updates.
5. **Subtitles**: `SidecarSubtitleParser` parses external subtitle tracks and feeds `SubtitleOverlay` via a dedicated ticker rather than relying on native ExoPlayer subtitle cues.
6. **SponsorBlock**: `SponsorBlockClient` fetches skip segments; `SponsorBlockController` handles automatic skipping and timeline markers.
7. **Queue Management**:
   - `PlaybackController` owns authoritative queue state and applies moves via the pure helper `applyQueueMove(entries, currentIndex, fromIndex, toIndex)`.
   - `QueuePreloader` warms upcoming items; `QueueRadioCoordinator` appends related radio tracks when enabled.
   - `QueueDragController` isolates drag/swap/settle/handoff math (`QueueDragMath`) so 60/90/120 Hz reordering stays flicker-free and scroll-locked.
   - `WatchHistoryTracker` applies `ResumePositionPolicy` to persist watch progress.

## Offline Downloads Pipeline

- `LumenDownloadManager` coordinates download requests via `downloadOkHttpClient` and persists status in `DownloadEntity`.
- `LumenDownloadService` runs downloads in the background.
- `Mp4MuxerHelper` combines separated adaptive video and audio streams into playable local MP4 files.
- `DownloadsOrganizer` manages user-selected storage locations via Android `DocumentFile`.

## Artwork, Theming & Motion

- **Artwork Loading (`LumenArtworkImage.kt`)**: Wraps Coil 3 (`coil3-compose` + `coil3-network-okhttp`) using a canonical shared `memoryCacheKey` (exact resolved URL or `file:<path>`) across Home, Search, Watch, and Queue so cached thumbnails display instantly without re-decoding. Queue rows explicitly pass `crossfade = false`.
- **Theme (`ui/theme/`)**: `Color.kt`, `Type.kt`, `Theme.kt`, and `PaletteCache` provide Material 3 styling with artwork-driven accents.
- **Motion (`MotionTokens.kt`)**: Centralizes `StandardEaseOut`, `StandardEaseIn`, `MICRO_MS` / `CONTENT_MS` / `SCREEN_MS`, non-bouncy springs (`SmoothIntOffsetSpring`, settle springs), `FixedIconSwap`, `pressScale` / `applePressScale` (with shared `MutableInteractionSource` and clipped ripple), and `rememberShouldAnimateInfinite()` (respects both `Lifecycle.State.RESUMED` and system `ANIMATOR_DURATION_SCALE > 0f`).

## Package Map (`app/src/main/java/com/example/`)

| Package | Responsibility |
| --- | --- |
| `(root)` | `LumenApp`, `MainActivity` |
| `config/` | `AppConfig` constants |
| `data/local/` | `Entities`, `LumenDao`, `LumenDatabase` |
| `data/network/` | `ConnectivityMonitor`, `OkHttpDownloader`, `SponsorBlockClient`, `YouTubeExtractorService` |
| `data/preferences/` | `PreferencesManager` (DataStore) |
| `data/repository/` | `LumenRepository` |
| `diagnostics/` | `DiagnosticsLogger` |
| `di/` | `AppContainer` |
| `domain/` | `ArtworkUrlResolver`, `AudioTrackSelector`, `LumenExporter`, `PaletteCache`, `RecommendationEngine`, `ResumePositionPolicy`, `SubscriptionImporter`, `VideoContentFilter`, `VideoSorter` |
| `downloads/` | `DownloadsOrganizer`, `LumenDownloadManager`, `LumenDownloadService`, `Mp4MuxerHelper` |
| `model/` | `Models` |
| `playback/` | `LumenPlaybackService`, `MediaSourceBuilder`, `PlaybackController`, `QueuePreloader`, `QueueRadioCoordinator`, `SidecarSubtitleParser`, `SponsorBlockController`, `StreamCacheProvider`, `WatchHistoryTracker` |
| `ui/components/` | `BackupSheets`, `CollectionComponents`, `DownloadsOrganizerDialogs`, `GroupSheets`, `LumenArtworkImage`, `LumenChrome`, `OrganizeSheet`, `VideoActionDialogs` |
| `ui/navigation/` | `LumenNavHost`, `PipController` |
| `ui/player/` | `ChaptersCommentsSheets`, `MiniPlayerBar`, `PlaybackScrubber`, `PlayerControlsOverlay`, `PlayerSurfaceWithGestures`, `QueueDragController`, `QueueSection`, `SubtitleOverlay`, `VideoMetaSection`, `WatchPlayerOverlay` |
| `ui/screens/` | `DetailScreens`, `GroupsScreen`, `HomeScreen`, `LibraryScreen`, `SearchScreen`, `SettingsScreen`, `SubscriptionsScreen` |
| `ui/theme/` | `Color`, `MotionTokens`, `Theme`, `Type` |
| `ui/viewmodel/` | `HomeFeedLoader`, `LumenViewModel` |
| `util/` | `DateTimeFormatters`, `DescriptionParser` |

## Test Suite Overview (`app/src/test/`)

Run all local JVM and Robolectric tests with `./gradlew :app:testDebugUnitTest` (16 test files, configured via `robolectric.properties`):

- **Queue & Playback**: `QueueReorderParityTest`, `AudioTrackSelectorTest`, `ResolutionTierTest`, `SidecarSubtitleParserTest`, `ResumePositionAndChunkTest`
- **Domain & Filtering**: `ArtworkUrlResolverTest`, `VideoContentFilterTest`, `VideoSorterTest`, `DescriptionParserTest`, `DateTimeFormattersTest`
- **Downloads & Backup**: `DownloadsOrganizerTest`, `Mp4MuxerHelperTest`, `LumenExporterTest`, `SubscriptionImporterTest`
- **Baseline / Smoke**: `ExampleRobolectricTest`, `ExampleUnitTest`
