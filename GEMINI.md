# GEMINI.md — AI Context Primer for Lumen

Quick, high-signal guide for Gemini (or any AI coding assistant) working on **Lumen**, an ad-free, zero-login native Android YouTube streaming app.

## Project Identity & Build Facts

- **App name**: `Lumen` (`rootProject.name = "Lumen"`)
- **Namespace / Application ID**: `com.example` / `com.aistudio.lumen.qxkrmz`
- **Build**: Kotlin `2.4.21`, AGP `9.1.1`, KSP `2.3.14`, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`, Java 17 + `desugar_jdk_libs_nio` `2.1.5`
- **Build features**: `compose = true`, `buildConfig = true`
- **Release config**: `isMinifyEnabled = true`, `isShrinkResources = true`, `isCrunchPngs = false`
- **Repositories**: `google()`, `mavenCentral()`, `https://jitpack.io` (for NewPipeExtractor)
- **Zero-key app**: No API keys, no Google Sign-In, no backend. `.env.example` keeps `# GEMINI_API_KEY=...` commented out for Secrets Gradle Plugin compatibility only.

### Common Commands

```bash
./gradlew :app:assembleDebug       # Compile & package debug APK
./gradlew :app:testDebugUnitTest   # Run all 16 JVM/Robolectric test suites
```

- **CI/CD**: `.github/workflows/android-ci.yml` and `.github/workflows/release.yml` run on Temurin JDK 21 with `v5` GitHub Actions, auto-generate an ephemeral `debug.keystore` per run (matching `debugConfig`), and attach `lumen.apk` (when `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets are set) or fallback `lumen-debug.apk` plus `SHA256SUMS.txt` to `v*` releases.

## Active vs. Unused Dependencies (Do Not Misassume!)

`gradle/libs.versions.toml` and `app/build.gradle.kts` contain template entries that are **commented out**. Verify before suggesting imports:

- **ACTIVE**:
  - Jetpack Compose BOM `2026.06.01`, Material 3, Material Icons Extended, Activity Compose `1.10.1`, Core KTX `1.18.0`, Lifecycle `2.8.7`
  - Media3 `1.11.2` (`exoplayer`, `session`, `ui`, `datasource-okhttp`, `database`, `extractor`, `transformer`)
  - NewPipeExtractor `v0.27.1`
  - Room `2.7.0` (KSP), DataStore Preferences `1.1.7`
  - Coil 3 `3.7.0` (`coil3-compose`, `coil3-network-okhttp`), OkHttp `4.12.0`
  - Palette KTX `1.0.0`, DocumentFile `1.1.0`, Coroutines `1.10.2`
  - Tests: JUnit `4.13.2`, Robolectric `4.16.1`, Coroutines Test `1.10.2`, AndroidX Test Core `1.6.1`, Compose UI Test JUnit4
- **COMMENTED OUT / NOT USED** (do **not** assume or re-enable unless requested):
  - `navigation-compose` (app uses state-driven `AppTab` + `DetailRoute` in `LumenNavHost.kt`)
  - Hilt / Dagger (app uses manual `AppContainer.kt`)
  - `firebase-*` / `google-services` (`missingGoogleServicesStrategy = WARN` plugin only; no Firebase usage)
  - `retrofit`, `moshi`, `logging-interceptor`
  - `coil` v2 (use **Coil 3** `coil3.*`)
  - `accompanist-permissions`, `camerax`, `play-services-location`, `credentials` / `googleid`

## Quick Package Map (`app/src/main/java/com/example/`)

- `di/AppContainer.kt` — manual singleton wiring (`okHttpClient`, `streamingOkHttpClient`, `downloadOkHttpClient`, `database`, `repository`, `preferencesManager`, `connectivityMonitor`, `extractor`, `sponsorBlockClient`, `paletteCache`, `queuePreloader`, `mediaSourceBuilder`, `playbackController`, `downloadManager`, `downloadsOrganizer`).
- `data/local/` — `LumenDatabase.kt` (`"lumen_local.db"`, **version 3**, `exportSchema = false`, `MIGRATION_1_2`, `MIGRATION_2_3`), `Entities.kt` (13 entities), `LumenDao.kt`.
- `data/network/` — `YouTubeExtractorService`, `OkHttpDownloader`, `SponsorBlockClient`, `ConnectivityMonitor`.
- `data/preferences/PreferencesManager.kt` — DataStore Preferences.
- `data/repository/LumenRepository.kt` — unified data access.
- `domain/` — `ArtworkUrlResolver`, `AudioTrackSelector`, `LumenExporter`, `PaletteCache`, `RecommendationEngine`, `ResumePositionPolicy`, `SubscriptionImporter`, `VideoContentFilter`, `VideoSorter`.
- `downloads/` — `LumenDownloadManager`, `LumenDownloadService`, `Mp4MuxerHelper`, `DownloadsOrganizer`.
- `playback/` — `LumenPlaybackService`, `PlaybackController`, `MediaSourceBuilder`, `StreamCacheProvider`, `QueuePreloader`, `QueueRadioCoordinator`, `SidecarSubtitleParser`, `SponsorBlockController`, `WatchHistoryTracker`.
- `ui/navigation/` — `LumenNavHost.kt`, `PipController.kt`.
- `ui/player/` — `WatchPlayerOverlay.kt`, `MiniPlayerBar.kt`, `PlayerSurfaceWithGestures.kt`, `PlayerControlsOverlay.kt`, `PlaybackScrubber.kt`, `SubtitleOverlay.kt`, `QueueSection.kt`, `QueueDragController.kt`, `VideoMetaSection.kt`, `ChaptersCommentsSheets.kt`.
- `ui/screens/` — `HomeScreen`, `SearchScreen`, `SubscriptionsScreen`, `GroupsScreen`, `LibraryScreen`, `DetailScreens`, `SettingsScreen`.
- `ui/components/` — `LumenArtworkImage`, `LumenChrome`, `OrganizeSheet`, `CollectionComponents`, `GroupSheets`, `BackupSheets`, `DownloadsOrganizerDialogs`, `VideoActionDialogs`.
- `ui/theme/` — `Color.kt`, `Type.kt`, `Theme.kt`, `MotionTokens.kt`.
- `ui/viewmodel/` — `LumenViewModel.kt`, `HomeFeedLoader.kt`.

## Critical UX Invariants & Gotchas (Prevent Regressions!)

These constraints represent hard-won fixes. Do **not** break them when editing nearby code:

### 1. Up Next Queue Drag & Reorder Engine (`QueueDragController.kt`, `QueueSection.kt`, `WatchPlayerOverlay.kt`, `PlaybackController.kt`)
- **Gesture isolation**: Queue `LazyColumn` must keep `userScrollEnabled = !dragController.isActive`. Use the custom `PointerEventPass.Initial` `awaitEachGesture` handler (not outer `Main`-pass `detectDragGesturesAfterLongPress`):
  - Track a single `activePointerId` from `DOWN` until lift; ignore secondary fingers.
  - Cancel the pending long-press timer immediately if horizontal or vertical drift exceeds `viewConfiguration.touchSlop`.
  - Consume move/up events while dragging so normal `UP` always calls `finishDrag()`, and reserve `cancelDrag()` for genuine cancellation/disposal.
  - Inside `AwaitPointerEventScope`, call the scope's built-in `withTimeoutOrNull(...)` (not `kotlinx.coroutines.withTimeoutOrNull`).
- **Dynamic header counting & safe anchoring**:
  - Never hardcode header item counts above `Up Next` (conditional metadata/banners can appear). Compute headers dynamically using `contentType == "queue_row"` (`resolveDynamicHeaderCount` / `resolveFirstVisibleQueueIndex`).
  - On non-auto-scrolling swaps, guard with `shouldReanchorOnSwap`, call `requestScrollToItem(...)` with the unmodified global index, and rebase `dragOffsetY` against the post-anchor `LazyListItemInfo.offset`.
  - On `×` row removal, adjust the viewport anchor via `computeRemovalAnchor` (decrement if `removedIndex < anchorIndex`, clamp to end with offset `0`).
- **Edge auto-scroll safety**:
  - Controller owns `edgeAutoScrollJob`; cancel it **first** inside `finishDrag`/`cancelDrag` and re-check active state after `withFrameNanos`.
  - Use `resolveLatchedEdgeDirection` (`~8.dp` cumulative intent relative to `pickupPointerY`) and `shouldAutoScrollForEdge` (against `viewportStartOffset`/`viewportEndOffset`) so picking up a row near the top/bottom does not immediately scroll.
- **Zero-recomposition draw-phase chrome & anti-flicker**:
  - Apply lift scale, translation, `shadowElevation` (with explicit `QueueRowShape`), tinted surface, and crimson border strictly inside `graphicsLayer { ... }` and `drawWithContent { ... }` driven by `liftProgress` (`1f -> 0f` lockstep with `SettleSpring`). Do **not** read `liftProgress` in `Modifier.border(...)` or `Surface` color parameters.
  - Keep `useOpaqueRestingBacking` set to the exact resting Watch Sheet background (`MaterialTheme.colorScheme.background`) while `dragController.isActive` so moving rows never reveal a black void or shift brightness.
  - Queue rows must **not** use `applePressScale` or `AnimatedContent`, and must pass `crossfade = false` to `LumenArtworkImage`.
  - On `animateItem(...)`, pass `fadeInSpec = null, fadeOutSpec = null`, and set `placementSpec = null` on the elevated/dragged row AND during `isAwaitingHandoff` (keep `MotionTokens.SmoothIntOffsetSpring` on non-elevated neighbors during drag/settle).
- **Drop commit & handoff**:
  - Keep pickups locked until `!isActive` (drag, settle, **and** `workingEntries` handoff have all cleared).
  - Re-verify only authoritative external queue mutations right after settle (`isSnapshotValid`); playback ticks (`positionMs`, `isPlaying`, `onMediaItemTransition`, `onPositionDiscontinuity`) must **never** bump the queue mutation version.
  - Mutate queue order exclusively via `applyQueueMove(entries, currentIndex, fromIndex, toIndex)`, returning a new `ArrayList` that preserves exact `QueueEntry`/`queueEntryId` references and allows moves onto `playingIndex`.
  - Keep the bounded `250 ms` handoff hold (`shouldReleaseHandoffHold`) and `BuildConfig.DEBUG`-gated `QueueReorder` Logcat logs.
  - Duplicate-safe track-change auto-scroll keys on `activeQueueEntryId` (fallback `videoId`) and runs only when idle.

### 2. Player Surface, Expand Transition & Scrubber
- **Video surface**: Keep `TextureView` + `RESIZE_MODE_FIT` player host strictly outside `AnimatedContent`.
- **Single-driver expand/minimize**: `WatchPlayerOverlay` drives `MiniPlayerBar` ↔ full watch sheet from a single progress driver. Do not split it into competing animations.
- **Scrubber isolation**: `PlaybackScrubber.kt` isolates drag seeking via `isScrubbing`; do not let periodic position ticks overwrite active scrub position.
- **Sidecar subtitles**: `SubtitleOverlay` uses `SidecarSubtitleParser` and its own ticker (intentionally ignores native ExoPlayer subtitle cues).

### 3. Motion System (`MotionTokens.kt`)
- `rememberShouldAnimateInfinite()` must gate infinite loops on **both** `Lifecycle.State.RESUMED` and `ANIMATOR_DURATION_SCALE > 0f`.
- Shimmer effects in `LumenChrome.kt` use `drawWithCache` translation (avoid allocating gradients per frame).
- `FixedIconSwap` avoids layout shift when swapping icons.
- `pressScale` / `applePressScale` share a `MutableInteractionSource` with clipped ripples — keep them **off** draggable queue rows.
- Exiting `AnimatedContent` panes in `LumenNavHost.kt` must carry a pointer-consuming overlay.
- Keep `AnimatedVisibility` inside nested `BoxScope`/`ColumnScope` qualified as `androidx.compose.animation.AnimatedVisibility(...)` when receiver scopes collide.

### 4. Coil 3 Shared Cache Keys (`LumenArtworkImage.kt`)
- Always use the canonical shared `memoryCacheKey` (exact resolved URL or `file:<path>`). Never introduce screen-specific key prefixes (causes cache misses and thumbnail flashes).

### 5. Subscriptions, Groups & Organize Sheet
- In `OrganizeSheet.kt`, keep `showDirectionToggle = subTab != 0`.
- Keep sort direction canonical across `VideoSorter` and `PreferencesManager`.
- Keep `FilterChip` sizing uniform single-line.
- Tinted group cards derive colors deterministically: `Math.floorMod(groupId.hashCode(), palette.size)`.

### 6. Search IME & Hoisted Scroll State
- `SearchScreen.kt`: apply `.imePadding()` on the `LazyColumn` and position `FloatingScrollToTopButton` in the **layout phase** with `offset { IntOffset(...) }` and `coerceAtLeast(0.dp)`.
- Keep tab scroll states hoisted outside `AnimatedContent` with tab-reselect consume guards.

## Do-Not-Touch Guardrails

- Do **not** modify `debug.keystore*`, `signingConfigs`, or `signingConfig` assignments in `app/build.gradle.kts`.
- Do **not** change `minSdk`, `targetSdk`, `compileSdk`, Kotlin, or AGP versions unless explicitly asked.
- Do **not** change `namespace` (`com.example`) or `applicationId` (`com.aistudio.lumen.qxkrmz`).
- Do **not** modify Room entity schemas (`Entities.kt`) without bumping `LumenDatabase` version and supplying an explicit migration.
- Do **not** rename DataStore keys in `PreferencesManager.kt` without migration handling.
- Preserve `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` in `metadata.json` if working within AI Studio.
- When changing queue reorder logic, update and run `QueueReorderParityTest` (`./gradlew :app:testDebugUnitTest`).
