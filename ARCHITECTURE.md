# Lumen Architecture

This document maps Lumen's runtime structure, dependency wiring, state-driven navigation, persistence schema, adaptive playback and recovery pipelines, lifecycle/PiP controls, SponsorBlock, offline downloads, theming/motion system, and test coverage.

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
|  QueueDragController               |   QueuePreloader (10 min TTL)    |
|  QueueRadioCoordinator             |   SponsorBlockController         |
|  WatchHistoryTracker               |   PipController                  |
|  AdaptiveQualityPolicy             |   DiagnosticsLogger              |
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

Lumen uses manual constructor injection via `com.example.di.AppContainer` (no Hilt or Dagger). Exposed singletons and context include:

- **Application Context**: `appContext` (used safely by `LumenViewModel` for cache inspection/clearing without leaking an `Activity`)
- **Networking**: `okHttpClient`, `streamingOkHttpClient`, `downloadOkHttpClient`, `okHttpDownloader`, `connectivityMonitor`
- **Persistence**: `database` (`LumenDatabase`), `repository` (`LumenRepository`), `preferencesManager` (`PreferencesManager`)
- **Extraction & Metadata**: `extractor` (`YouTubeExtractorService`), `sponsorBlockClient`, `paletteCache`
- **Playback**: `queuePreloader`, `mediaSourceBuilder`, `playbackController`
- **Downloads**: `downloadManager` (`LumenDownloadManager`), `downloadsOrganizer` (`DownloadsOrganizer`)

## Navigation & Persistent Player Shell

Navigation is **state-driven** rather than `navigation-compose`:

- `LumenNavHost` switches between top-level `AppTab` entries and a `private sealed interface DetailRoute` stack.
- Tab and detail transitions use `AnimatedContent` with pointer-consuming overlays on exiting panes so taps cannot leak through mid-transition.
- **Persistent hosting**: Screen scroll states and the video player surface host live **strictly outside** `AnimatedContent` so switching tabs or opening detail routes never tears down playback or resets scroll positions.
- **Bottom navigation**: Sliding-pill active indicator behind icon and label.
- `WatchPlayerOverlay` sits above tab content and transitions continuously between `MiniPlayerBar` and the full watch sheet using a single `expandProgress` animation driver.

## Persistence Layer

### Room Database (`lumen_local.db`, Version 3)

`LumenDatabase` uses `exportSchema = false` with explicit incremental migrations:

- **`MIGRATION_1_2`**: Adds `isPinned` to `channel_groups` and `playlists`.
- **`MIGRATION_2_3`**: Adds `description` to `playlists` and `position` to `watch_later`.
- **Feed cache hygiene**: `LumenDao.pruneSubscriptionFeedCache(maxRows = 500, minFetchedAtMs = 0L)` caps cached subscription feed growth.
- **Lightweight queries**: `getLikedChannelIds()` runs `SELECT DISTINCT channelId FROM liked_videos WHERE channelId != ''` so `QueueRadioCoordinator` avoids loading full liked-video rows. `completedDownloads` exposes filtered completed rows for accurate storage accounting.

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
| `DownloadEntity` | Offline download metadata, status, byte counts, and file path |
| `SearchHistoryEntity` | Recent local search queries |
| `ChannelAffinityEntity` | Local channel engagement weights for feed ranking |
| `CachedFeedItemEntity` | Cached feed entries for fast startup |

### DataStore (`PreferencesManager` — `lumen_prefs`)

- Stores lightweight client-side preferences: playback & quality defaults, Shorts filtering, canonical sort directions, theme/appearance, SponsorBlock categories, background audio mode, and **`pipEnabled` (default `false`)**.
- Recovers cleanly from `IOException` by emitting `emptyPreferences()`.
- Encodes `sortPreferences` as JSON (`encodeSortMap` / `decodeSortMap`) with a backward-compatible fallback for legacy `;`/`=`/`:` strings.
- `resetPlaybackDefaults()` resets strictly playback, caption, gesture, background audio, and PiP defaults without touching user library data or downloads.

### Backup & Data Extraction (`res/xml/`)

Both `backup_rules.xml` (API < 31) and `data_extraction_rules.xml` (API 31+ `<cloud-backup>` and `<device-transfer>`) explicitly include `datastore/lumen_prefs.preferences_pb` and `lumen_local.db` (plus `-wal` and `-shm`) while excluding `cache/lumen_stream_cache`, `cache/lumen_image_cache`, `cache/lumen_dl_tmp`, `LumenDownloads`, `offline_thumbnails`, and external storage.

## Playback, Adaptive Quality & Recovery Pipeline

1. **Extraction**: `YouTubeExtractorService` wraps NewPipeExtractor (`v0.27.1`) using `OkHttpDownloader` to resolve adaptive DASH video/audio streams, metadata, chapters, comments, and subtitle tracks. Artwork and secondary metadata load asynchronously without blocking playback startup.
2. **Fast-Start Buffering & Service**: `LumenPlaybackService` configures `DefaultLoadControl` with `15_000 ms` min buffer, `45_000 ms` max buffer, `1_000 ms` playback start buffer, and `2_000 ms` post-rebuffer threshold (`setPrioritizeTimeOverSizeThresholds(true)`).
3. **Upstream-Only Bandwidth Metering & `AdaptiveQualityPolicy`**:
   - `LumenPlaybackService` creates `DefaultBandwidthMeter`, passes it to `ExoPlayer.Builder`, and wires it directly into `MediaSourceBuilder.setBandwidthMeter(meter)` so only upstream HTTP transfers (`OkHttpDataSource.Factory`) feed throughput samples (cache hits are excluded). The reference is cleared on `onDestroy()`.
   - `AdaptiveQualityPolicy` (Balanced profile, pure Kotlin) uses EMA smoothing (`alpha = 0.30`), requires **1.30x** headroom and `>= 2` samples before upgrading, downgrades below **0.90x** (accelerated below **0.60x** or after `>= 2` rebuffers in a `30 s` window), enforces **12 s** routine / **3 s** rebuffer cooldowns, and **never** overrides manual quality selection.
4. **Error Recovery**:
   - Expired CDN links and invalid range responses (`HTTP 403`, `410`, `416`) bypass retrying stale cached URLs via `PlaybackController.isExpiredOrRangeError(...)` and go straight to fresh extraction while dropping the stale `QueuePreloader` bundle.
   - `retryStep` resets after `15_000 ms` (`SUSTAINED_PLAYBACK_RESET_MS`) of healthy playback.
5. **Stream Cache (`StreamCacheProvider`)**: Single process-wide 400 MB LRU `SimpleCache` (`lumen_stream_cache`). Provides `evictForVideo(...)`, `getCacheSpaceBytes(context)`, and thread-safe `clearAll(context)` (both active `SimpleCache` key removal and `instance == null` fallback directory deletion run strictly inside `synchronized(lock)` to prevent init-vs-clear races).
6. **Surface & Scrubber**:
   - `PlayerSurfaceWithGestures` renders via `TextureView` (`AppConfig.USE_TEXTURE_VIEW_PLAYER = true`), with a `surfaceView.tag` rebind guard in the `SurfaceView` fallback branch.
   - `PlaybackScrubber` renders a YouTube-style stacked full-width Canvas track (`16.dp` portrait / `24.dp` fullscreen symmetrical margins), scopes `withFrameNanos` smooth interpolation inside the Canvas draw phase, and derives timestamps at 1-second granularity.
7. **Subtitles**: `SidecarSubtitleParser` uses precompiled regex constants to parse WebVTT/SRT/TTML/SRV3 tracks and feeds `SubtitleOverlay` via a dedicated ticker.
8. **Queue, Preloading & Radio**:
   - `PlaybackController` owns authoritative queue state and applies moves via `applyQueueMove(entries, currentIndex, fromIndex, toIndex)`.
   - `QueuePreloader` caches upcoming extracted bundles with a **10-minute TTL** (`DEFAULT_BUNDLE_TTL_MS`).
   - `QueueRadioCoordinator` uses `repository.getLikedChannelIds()` and prunes expired cooldown entries in-place via `pruneExpiredAndCollectCooldownIds(...)`.
   - `WatchHistoryTracker` applies `ResumePositionPolicy` to persist watch progress.

## Lifecycle, PiP & Diagnostics

- **Background Play Enforcement**: `PlaybackUiState.isBackgroundPlayEffective` resolves `videoBackgroundPlayOverride ?: isBackgroundAudioMode`. `MainActivity.onStop()` pauses playback whenever background play is disabled and the activity is neither rotating nor entering/in PiP.
- **Opt-In Picture-in-Picture (`PipController`)**:
  - Gated behind `prefs.pipEnabled` (default `false`): hides the player PiP button, disables API 31+ `autoEnter`, and skips API 26–30 `onUserLeaveHint()` when OFF.
  - Dynamically computes aspect ratio from the active video's `videoWidth` / `videoHeight` (fallback `16:9`), clamped via `computeClampedAspectRatioPair(...)` to `419:1000..239:100` (`0.419..2.39`).
  - Checks the `Boolean` return value of `enterPictureInPictureMode(params)` and resets `isTransitioningToPipState` to `false` immediately if entry fails or params are null.
- **Crash Diagnostics (`DiagnosticsLogger`)**: Installs a chained `UncaughtExceptionHandler` writing to `filesDir/last_crash.txt` and loads saved reports asynchronously on a daemon thread (`lumen-crash-log-loader`) without blocking startup.

## SponsorBlock Integration

- `SponsorBlockClient` queries all configured categories including `"poi_highlight"`, retaining zero-length highlight timestamps (`endMs == startMs`).
- `SponsorBlockController.isAutoSkippable(...)` **never auto-skips** `poi_highlight` segments.
- `PlayerControlsOverlay` isolates the `"Jump to Highlight"` pill inside a standalone `SponsorBlockHighlightPill` composable so 1-second `progressFlow` ticks only recompose the pill. It stays visible until passed, tapped (`jumpToHighlight`), or dismissed (`dismissHighlight`).
- Auto-skip notifications render a polished `"Skipped <Category>"` pill with a category color dot (`sponsorSegmentColor`), `"Undo"`, and a dismiss `×` button.
- `QualitySettingsSheet` renders a `SponsorBlockSummaryCard` listing detected categories, counts, total saved duration, and tap-to-jump support for highlights.

## Offline Downloads & Storage Dashboard

- `LumenDownloadManager` coordinates downloads over `downloadOkHttpClient`, uses `CoroutineStart.LAZY` for atomic job registration before launch, guards Room writes with a mutex/generation pattern, stages temp chunks in `cacheDir/lumen_dl_tmp`, and cleans up orphaned SAF URIs on failure/cancellation.
- `LumenDownloadService` runs foreground download notifications.
- `Mp4MuxerHelper` muxes adaptive video and audio tracks into standalone local MP4 files.
- `DownloadsOrganizer` manages user-chosen SAF storage trees via `DocumentFile`.
- **Storage & Cache Dashboard (`LumenViewModel.refreshStorageUsage`)**: Computes Stream Cache (`StreamCacheProvider.getCacheSpaceBytes`), Image Cache (`cacheDir/lumen_image_cache`, 120 MB cap), and Offline Downloads (`repo.completedDownloads.first()` summing `maxOf(totalBytes, downloadedBytes).coerceAtLeast(0L)`) on `Dispatchers.IO`. One-tap clear buttons clear strictly Stream Cache or Coil 3 memory/disk Image Cache.

## Playlist Organizer & Multi-Select

- **Atomic Room Transactions (`LumenDao`)**: Uses the existing v3 schema (no version bump) via `addItemsToPlaylists` (deduplicates, increments `position`, fills empty `coverThumbnailUrl`), `moveItemsBetweenPlaylists` (copies to targets, removes from source unless `source == target`, compacts `0..n-1`, returns `PlaylistMoveSnapshot`), `restoreMoveSnapshot` (restores removed source items at exact original positions and deletes only newly inserted target copies), `removeDuplicateItemsFromPlaylist` (deduplication/compaction), and `mergePlaylists` (default `deleteSources = false` safe copy).
- **Reusable Organizer & Merge Sheets (`PlaylistOrganizerSheet.kt`)**:
  - `PlaylistOrganizerSheet` supports multi-destination selection with a `Copy` (default) / `Move` toggle for local editable source playlists, search filter (> 5 playlists), inline `+ New Playlist` auto-checked creation, and live `"X/Y already in playlist"` overlap badges backed by `playlistMembershipByVideo`.
  - `MergePlaylistSheet` safely copies unique videos into a target playlist while keeping the source intact.
  - **Local-Only Destination Invariant**: All three pickers (`PlaylistOrganizerSheet`, `MergePlaylistSheet`, and `MultiPlaylistPickerSheet`) filter eligible destinations strictly to `it.isLocal && !it.isDownloaded`, preventing local mutations of saved remote YouTube playlists or offline download folders.
- **Clearance-Aware `BatchActionBar` (`OrganizeSheet.kt`)**: Supports horizontal scrolling when `actions.size > 4`, an optional `Select All` / `Deselect All` toggle, and a `bottomClearance: Dp = 0.dp` parameter. `PlaylistDetailScreen`, `LibraryScreen`, and `SubscriptionsScreen` pass `(bottomContentPadding - 24.dp).coerceAtLeast(0.dp)` and add `128.dp` list padding in multi-select mode; when `bottomClearance > 0.dp`, `.padding(bottom = bottomClearance)` replaces `.navigationBarsPadding()` to avoid double-counting system insets while staying cleanly above the bottom nav bar and active `MiniPlayerBar`.

## Artwork, Theming & Motion

- **Artwork Loading (`LumenArtworkImage.kt`)**: Wraps Coil 3 (`coil3-compose` + `coil3-network-okhttp`) using a canonical shared `memoryCacheKey` across Home, Search, Watch, and Queue so cached thumbnails render instantly. Queue rows disable crossfade (`crossfade = false`).
- **Theme (`ui/theme/`)**: `Color.kt` (including SponsorBlock & `HighlightColor` tokens), `Type.kt` (`DisplayFontFamily` using `plus_jakarta_sans.ttf` with `FontSynthesis.Weight`), `Theme.kt`, and `PaletteCache`.
- **Launcher & Splash Icon**: Centered geometric play prism (`y = 54.0` inside `(54, 54)` outer glow circle) across `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, and all 10 static square/round mipmap PNGs (`mdpi`–`xxxhdpi`).
- **Motion (`MotionTokens.kt`)**: Centralizes easing curves, non-bouncy springs, `FixedIconSwap`, `pressScale` / `applePressScale`, and `rememberShouldAnimateInfinite()`.

## Package Map (`app/src/main/java/com/example/`)

| Package | Responsibility |
| --- | --- |
| `(root)` | `LumenApp`, `MainActivity` |
| `config/` | `AppConfig` constants & defaults |
| `data/local/` | `Entities`, `LumenDao`, `LumenDatabase` |
| `data/network/` | `ConnectivityMonitor`, `OkHttpDownloader`, `SponsorBlockClient`, `YouTubeExtractorService` |
| `data/preferences/` | `PreferencesManager` (DataStore) |
| `data/repository/` | `LumenRepository` |
| `diagnostics/` | `DiagnosticsLogger` |
| `di/` | `AppContainer` |
| `domain/` | `ArtworkUrlResolver`, `AudioTrackSelector`, `LumenExporter`, `PaletteCache`, `RecommendationEngine`, `ResumePositionPolicy`, `SubscriptionImporter`, `VideoContentFilter`, `VideoSorter` |
| `downloads/` | `DownloadsOrganizer`, `LumenDownloadManager`, `LumenDownloadService`, `Mp4MuxerHelper` |
| `model/` | `Models` & formatters |
| `playback/` | `AdaptiveQualityPolicy`, `LumenPlaybackService`, `MediaSourceBuilder`, `PlaybackController`, `QueuePreloader`, `QueueRadioCoordinator`, `SidecarSubtitleParser`, `SponsorBlockController`, `StreamCacheProvider`, `WatchHistoryTracker` |
| `ui/components/` | `BackupSheets`, `CollectionComponents`, `DownloadsOrganizerDialogs`, `GroupSheets`, `LumenArtworkImage`, `LumenChrome`, `OrganizeSheet`, `PlaylistOrganizerSheet`, `VideoActionDialogs` |
| `ui/navigation/` | `LumenNavHost`, `PipController` |
| `ui/player/` | `ChaptersCommentsSheets`, `MiniPlayerBar`, `PlaybackScrubber`, `PlayerControlsOverlay`, `PlayerSurfaceWithGestures`, `QueueDragController`, `QueueSection`, `SubtitleOverlay`, `VideoMetaSection`, `WatchPlayerOverlay` |
| `ui/screens/` | `DetailScreens`, `GroupsScreen`, `HomeScreen`, `LibraryScreen`, `SearchScreen`, `SettingsScreen`, `SubscriptionsScreen` |
| `ui/theme/` | `Color`, `MotionTokens`, `Theme`, `Type` |
| `ui/viewmodel/` | `HomeFeedLoader`, `LumenViewModel` |
| `util/` | `DateTimeFormatters`, `DescriptionParser` |

## Test Suite Overview (`app/src/test/`)

Run all **20** local JVM and Robolectric test files with `./gradlew :app:testDebugUnitTest`:

- **Playback, Adaptive Quality, PiP & SponsorBlock (7)**:
  - `playback/AdaptiveQualityPolicyTest.kt`
  - `playback/PlaybackRecoveryPolicyTest.kt`
  - `playback/PipSponsorCooldownTest.kt`
  - `playback/QueueReorderParityTest.kt`
  - `AudioTrackSelectorTest.kt`
  - `ResolutionTierTest.kt`
  - `SidecarSubtitleParserTest.kt`
- **Database & Playlist Organizer (1)**:
  - `data/PlaylistOrganizerDaoTest.kt`
- **Domain, Filtering & Formatting (6)**:
  - `domain/ResumePositionAndChunkTest.kt`
  - `ArtworkUrlResolverTest.kt`
  - `VideoContentFilterTest.kt`
  - `VideoSorterTest.kt`
  - `DescriptionParserTest.kt`
  - `DateTimeFormattersTest.kt`
- **Downloads & Backup (4)**:
  - `DownloadsOrganizerTest.kt`
  - `Mp4MuxerHelperTest.kt`
  - `LumenExporterTest.kt`
  - `SubscriptionImporterTest.kt`
- **Baseline / Smoke (2)**:
  - `ExampleRobolectricTest.kt`
  - `ExampleUnitTest.kt`
