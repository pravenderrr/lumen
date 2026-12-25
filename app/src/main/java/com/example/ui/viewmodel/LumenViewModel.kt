package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.example.BuildConfig
import com.example.config.AppConfig
import com.example.playback.StreamCacheProvider
import java.io.File
import com.example.data.local.CachedFeedItemEntity
import com.example.data.local.ChannelGroupEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.LumenBackupSnapshot
import com.example.di.AppContainer
import com.example.diagnostics.DiagnosticsLogger
import com.example.domain.ExportFormat
import com.example.domain.ExportSelection
import com.example.domain.LumenExporter
import com.example.domain.RecommendationEngine
import com.example.domain.SubscriptionImporter
import com.example.domain.VideoContentFilter
import com.example.domain.VideoSorter
import com.example.downloads.OrganizerDryRunReport
import com.example.downloads.OrganizerProgress
import com.example.downloads.OrganizerSummary
import com.example.model.CaptionTextSize
import com.example.model.ChannelItem
import com.example.model.ChannelTabKind
import com.example.model.ClearHistoryScope
import com.example.model.CollectionViewMode
import com.example.model.DefaultAudioMode
import com.example.model.DefaultCaptionsMode
import com.example.model.DownloadStatus
import com.example.model.FullscreenResizeMode
import com.example.model.GroupIconKey
import com.example.model.HomeFilterChip
import com.example.model.ImportedChannelPreview
import com.example.model.PlaylistItem
import com.example.model.SearchFilter
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.ThemeMode
import com.example.model.VideoItem
import com.example.util.DateTimeFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler

import java.util.concurrent.atomic.AtomicInteger

data class HomeUiState(
    val videos: List<VideoItem> = emptyList(),
    val chips: List<HomeFilterChip> = RecommendationEngine.defaultHomeChips(),
    val activeChip: HomeFilterChip = RecommendationEngine.defaultHomeChips().first(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
)

data class StorageUsageSummary(
    val streamCacheBytes: Long = 0L,
    val imageCacheBytes: Long = 0L,
    val downloadsBytes: Long = 0L,
    val isLoading: Boolean = false,
    val isClearingStreamCache: Boolean = false,
    val isClearingImageCache: Boolean = false,
) {
    val totalBytes: Long get() = streamCacheBytes + imageCacheBytes + downloadsBytes
}

private data class HomeChipCacheEntry(
    val rawVideos: List<VideoItem>,
    val nextPage: Page? = null,
    val queryHandler: SearchQueryHandler? = null,
    val isExhausted: Boolean = false,
    val fallbackPageIndex: Int = 1,
)

data class SearchUiState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val videos: List<VideoItem> = emptyList(),
    val channels: List<ChannelItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSubmitted: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
)

data class ChannelPageState(
    val channel: ChannelItem? = null,
    val availableTabs: List<ChannelTabKind> = listOf(ChannelTabKind.VIDEOS, ChannelTabKind.ABOUT),
    val activeTab: ChannelTabKind = ChannelTabKind.VIDEOS,
    val videos: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val liveStreams: List<VideoItem> = emptyList(),
    val shorts: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingTab: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isAutoFetchingForSort: Boolean = false,
    val hasMoreCurrentTab: Boolean = false,
    val sortPreference: SortPreference = SortPreference(SortOption.NEWEST_TO_OLDEST, false),
    val error: String? = null,
)

data class PlaylistPageState(
    val playlist: PlaylistItem? = null,
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val sortPreference: SortPreference = SortPreference(SortOption.CUSTOM_ORDER, true),
    val error: String? = null,
)

data class ImportPreviewState(
    val items: List<ImportedChannelPreview> = emptyList(),
    val isVisible: Boolean = false,
    val targetGroupId: Long? = null,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
)

data class UndoAction(
    val message: String,
    val actionLabel: String = "Undo",
    val onUndo: () -> Unit,
)

data class OrganizerUiState(
    val isScanning: Boolean = false,
    val dryRunReport: OrganizerDryRunReport? = null,
    val isRunning: Boolean = false,
    val progress: OrganizerProgress? = null,
    val summary: OrganizerSummary? = null,
)

@OptIn(FlowPreview::class)
class LumenViewModel(
    val container: AppContainer,
) : ViewModel() {

    private val repo = container.repository
    private val extractor = container.extractor
    private val prefsManager = container.preferencesManager
    private val homeFeedLoader = HomeFeedLoader(repo, extractor)
    val playbackController = container.playbackController
    val downloadManager = container.downloadManager
    private val downloadsOrganizer = container.downloadsOrganizer
    val networkStatus = container.connectivityMonitor.status
    val lastCrashReport = DiagnosticsLogger.lastCrashReport

    val preferences: StateFlow<AppPreferences> = prefsManager.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val subscriptions: StateFlow<List<ChannelItem>> = repo.subscriptions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val channelGroups: StateFlow<List<ChannelGroupEntity>> = repo.channelGroups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchHistory: StateFlow<List<VideoItem>> = repo.watchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val likedVideos: StateFlow<List<VideoItem>> = repo.likedVideos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchLater: StateFlow<List<VideoItem>> = repo.watchLater
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistItem>> = repo.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlistMembershipByVideo: StateFlow<Map<String, Set<String>>> = repo.playlistMembershipByVideo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val downloads: StateFlow<List<DownloadEntity>> = repo.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchHistory: StateFlow<List<String>> = repo.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val subscriptionFeedVideos: StateFlow<List<VideoItem>> = combine(
        repo.subscriptionFeed,
        preferences,
    ) { items, prefs ->
        val mapped = items.map {
            VideoItem(
                id = it.videoId,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelId = it.channelId,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                viewCount = it.viewCount,
                uploadDateText = it.uploadDateText,
                isShort = it.isShort,
                publishedAtMs = it.publishedSortKey,
                fetchedAtMs = it.fetchedAt,
            )
        }
        val filtered = VideoContentFilter.filterVideos(mapped, hideShorts = prefs.hideShorts, excludeLive = true)
        if (BuildConfig.DEBUG && filtered.isNotEmpty()) {
            val nowMs = System.currentTimeMillis()
            val preview = filtered
                .sortedByDescending { it.publishedAtMs }
                .take(15)
                .joinToString("\n") { v ->
                    val label = DateTimeFormatters.formatSubscriptionCardDate(v.publishedAtMs, nowMs)
                    "  [${v.channelName}] raw='${v.uploadDateText}' pub=${v.publishedAtMs} fetch=${v.fetchedAtMs} -> '$label'"
                }
            Log.d("LumenSubsDates", "First ${minOf(15, filtered.size)} merged subscription items:\n$preview")
        }
        filtered
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _homeState = MutableStateFlow(HomeUiState(isLoading = true))
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _isRefreshingSubs = MutableStateFlow(false)
    val isRefreshingSubs: StateFlow<Boolean> = _isRefreshingSubs.asStateFlow()

    private val _storageUsage = MutableStateFlow(StorageUsageSummary())
    val storageUsage: StateFlow<StorageUsageSummary> = _storageUsage.asStateFlow()

    private val _selectedGroupId = MutableStateFlow<Long?>(null)
    val selectedGroupId: StateFlow<Long?> = _selectedGroupId.asStateFlow()

    private val _importPreview = MutableStateFlow(ImportPreviewState())
    val importPreview: StateFlow<ImportPreviewState> = _importPreview.asStateFlow()

    private val _searchQueryFlow = MutableStateFlow("")
    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()
    private var lastSearchPage: Page? = null
    private var lastSearchHandler: SearchQueryHandler? = null
    private val searchRequestId = AtomicInteger(0)
    private var activeSearchJob: Job? = null

    private val _channelPage = MutableStateFlow(ChannelPageState())
    val channelPage: StateFlow<ChannelPageState> = _channelPage.asStateFlow()
    private var channelTabHandlers: Map<ChannelTabKind, ListLinkHandler> = emptyMap()
    private val channelTabNextPages = mutableMapOf<ChannelTabKind, Page?>()
    private val channelTabLoaded = mutableSetOf<ChannelTabKind>()
    private var rawChannelVideos: List<VideoItem> = emptyList()

    private val _playlistPage = MutableStateFlow(PlaylistPageState())
    val playlistPage: StateFlow<PlaylistPageState> = _playlistPage.asStateFlow()
    private var rawPlaylistVideos: List<VideoItem> = emptyList()
    private var playlistNextPage: Page? = null

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _subscribeBannerEvent = MutableStateFlow<ChannelItem?>(null)
    val subscribeBannerEvent: StateFlow<ChannelItem?> = _subscribeBannerEvent.asStateFlow()

    fun clearSubscribeBannerEvent() {
        _subscribeBannerEvent.value = null
    }

    private val _undoEvent = MutableStateFlow<UndoAction?>(null)
    val undoEvent: StateFlow<UndoAction?> = _undoEvent.asStateFlow()

    private val _organizerState = MutableStateFlow(OrganizerUiState())
    val organizerState: StateFlow<OrganizerUiState> = _organizerState.asStateFlow()
    private val organizerCancelled = java.util.concurrent.atomic.AtomicBoolean(false)

    private val homeChipCache = mutableMapOf<String, HomeChipCacheEntry>()
    private var activeHomeLoadJob: Job? = null
    private var homeRequestId = AtomicInteger(0)
    private var subsRefreshJob: Job? = null

    init {
        refreshHome(isPullRefresh = false)
        observeSearchDebounce()

        // One-time legacy cache timestamp backfill for older subscription feed rows
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsManager.preferences.first()
            if (!prefs.subsFeedSortBackfillDone) {
                runCatching { repo.backfillLegacyFeedTimestamps() }
                    .onSuccess { prefsManager.setSubsFeedSortBackfillDone(true) }
            }
        }

        viewModelScope.launch {
            preferences.collect { prefs ->
                val activeId = _homeState.value.activeChip.id
                val cached = homeChipCache[activeId]
                if (cached != null && cached.rawVideos.isNotEmpty()) {
                    _homeState.update {
                        it.copy(
                            videos = VideoContentFilter.filterVideos(
                                cached.rawVideos,
                                hideShorts = prefs.hideShorts,
                                excludeLive = true,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun postUndoEvent(message: String, onUndo: () -> Unit) {
        _undoEvent.value = UndoAction(message = message, onUndo = onUndo)
    }

    fun clearUndoEvent() {
        _undoEvent.value = null
    }

    fun clearCrashReport() {
        DiagnosticsLogger.clearCrashReport()
        showToast("Cleared crash report")
    }

    // --- Home (10 Category Chips, Live Hidden Everywhere, Per-Chip Cache & Pagination) ---
    fun selectHomeChip(rawChip: HomeFilterChip) {
        val chip = RecommendationEngine.migrateHomeChip(rawChip)
        if (chip.id == _homeState.value.activeChip.id && _homeState.value.videos.isNotEmpty()) return

        activeHomeLoadJob?.cancel()
        val cached = homeChipCache[chip.id]
        if (cached != null && cached.rawVideos.isNotEmpty()) {
            val prefs = preferences.value
            val filtered = VideoContentFilter.filterVideos(
                cached.rawVideos,
                hideShorts = prefs.hideShorts,
                excludeLive = true,
            )
            _homeState.update {
                it.copy(
                    activeChip = chip,
                    videos = filtered,
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    error = null,
                )
            }
            return
        }

        _homeState.update {
            it.copy(
                activeChip = chip,
                videos = emptyList(),
                isLoading = true,
                isRefreshing = false,
                isLoadingMore = false,
                error = null,
            )
        }
        refreshHome(isPullRefresh = false)
    }

    fun refreshHome(isPullRefresh: Boolean = true) {
        activeHomeLoadJob?.cancel()
        val reqId = homeRequestId.incrementAndGet()
        val activeChip = RecommendationEngine.migrateHomeChip(_homeState.value.activeChip)
        activeHomeLoadJob = viewModelScope.launch {
            val existingCached = homeChipCache[activeChip.id]
            _homeState.update {
                if (isPullRefresh) {
                    it.copy(activeChip = activeChip, isRefreshing = true, isLoadingMore = false, error = null)
                } else {
                    it.copy(
                        activeChip = activeChip,
                        isLoading = existingCached == null || existingCached.rawVideos.isEmpty(),
                        isLoadingMore = false,
                        error = null,
                    )
                }
            }
            val prefs = prefsManager.preferences.first()
            homeFeedLoader.loadFeed(prefs.countryCode, activeChip, prefs.hideShorts)
                .onSuccess { result ->
                    if (reqId != homeRequestId.get() || activeChip.id != _homeState.value.activeChip.id) return@onSuccess
                    val deduped = result.videos.distinctBy { it.id }
                    homeChipCache[activeChip.id] = HomeChipCacheEntry(
                        rawVideos = deduped,
                        nextPage = result.nextPage,
                        queryHandler = result.queryHandler,
                        isExhausted = result.isExhausted,
                        fallbackPageIndex = 1,
                    )
                    _homeState.update {
                        it.copy(
                            videos = deduped,
                            chips = result.chips,
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    if (reqId != homeRequestId.get()) return@onFailure
                    DiagnosticsLogger.recordNonFatal("HomeFeed", "Failed loading Home feed (${activeChip.id})", err)
                    _homeState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (it.videos.isEmpty()) (err.localizedMessage ?: "Unable to load feed") else null,
                        )
                    }
                }
        }
    }

    fun loadMoreHome() {
        val state = _homeState.value
        if (state.isLoadingMore || state.isLoading || state.isRefreshing) return
        val chip = RecommendationEngine.migrateHomeChip(state.activeChip)
        val cached = homeChipCache[chip.id] ?: return
        if (cached.isExhausted && cached.nextPage == null && chip.kind == HomeFilterChip.Kind.CATEGORY) return

        val reqId = homeRequestId.get()
        viewModelScope.launch {
            _homeState.update { it.copy(isLoadingMore = true) }
            val prefs = prefsManager.preferences.first()
            homeFeedLoader.loadMoreForChip(
                chip = chip,
                existingIds = cached.rawVideos.map { it.id }.toSet(),
                currentPage = cached.nextPage,
                currentHandler = cached.queryHandler,
                fallbackPageIndex = cached.fallbackPageIndex,
                hideShorts = prefs.hideShorts,
            )
                .onSuccess { res ->
                    if (reqId != homeRequestId.get() || chip.id != _homeState.value.activeChip.id) {
                        _homeState.update { it.copy(isLoadingMore = false) }
                        return@onSuccess
                    }
                    val merged = (cached.rawVideos + res.videos).distinctBy { it.id }
                    homeChipCache[chip.id] = HomeChipCacheEntry(
                        rawVideos = merged,
                        nextPage = res.nextPage,
                        queryHandler = res.queryHandler,
                        isExhausted = res.isExhausted,
                        fallbackPageIndex = cached.fallbackPageIndex + 1,
                    )
                    _homeState.update {
                        it.copy(
                            videos = VideoContentFilter.filterVideos(
                                merged,
                                hideShorts = prefs.hideShorts,
                                excludeLive = true,
                            ),
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _homeState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    // --- Subscriptions & Channel Groups ---
    fun selectChannelGroup(groupId: Long?) {
        _selectedGroupId.value = groupId
    }

    fun createChannelGroup(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            repo.createChannelGroup(trimmed)
            showToast("Created group \"$trimmed\"")
        }
    }

    fun renameChannelGroup(groupId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            repo.renameChannelGroup(groupId, trimmed)
            showToast("Renamed group to \"$trimmed\"")
        }
    }

    fun deleteChannelGroup(groupId: Long) {
        viewModelScope.launch {
            if (_selectedGroupId.value == groupId) _selectedGroupId.value = null
            repo.deleteChannelGroup(groupId)
            prefsManager.removeGroupIcon(groupId)
            showToast("Deleted group (channels kept)")
        }
    }

    fun setGroupIcon(groupId: Long, icon: GroupIconKey) {
        viewModelScope.launch { prefsManager.setGroupIcon(groupId, icon) }
    }

    fun saveGroupWithMembers(
        groupId: Long?,
        name: String,
        icon: GroupIconKey,
        channelIds: Set<String>,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            onResult(false, "Group name cannot be empty")
            return
        }
        val duplicate = channelGroups.value.any {
            it.groupId != groupId && it.name.equals(trimmed, ignoreCase = true)
        }
        if (duplicate) {
            onResult(false, "A group named \"$trimmed\" already exists")
            return
        }
        viewModelScope.launch {
            val savedId = repo.saveGroupWithMembers(groupId, trimmed, channelIds)
            if (savedId <= 0L) {
                onResult(false, "Could not save group (name may already exist)")
                return@launch
            }
            prefsManager.setGroupIcon(savedId, icon)
            val msg = if (groupId == null) {
                "Created \"$trimmed\" (${channelIds.size} channels)"
            } else {
                "Saved \"$trimmed\" (${channelIds.size} channels)"
            }
            showToast(msg)
            onResult(true, null)
        }
    }

    fun createGroupAndAssignChannel(
        name: String,
        channelId: String,
        icon: GroupIconKey = GroupIconKey.FOLDER,
        onCreated: (Long?) -> Unit = {},
    ) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            onCreated(null)
            return
        }
        val existing = channelGroups.value.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
        if (existing != null) {
            viewModelScope.launch {
                repo.addChannelsToGroup(setOf(channelId), existing.groupId)
                onCreated(existing.groupId)
            }
            return
        }
        viewModelScope.launch {
            val newId = repo.saveGroupWithMembers(null, trimmed, setOf(channelId))
            if (newId > 0L) {
                prefsManager.setGroupIcon(newId, icon)
                showToast("Created \"$trimmed\" and added channel")
                onCreated(newId)
            } else {
                onCreated(null)
            }
        }
    }

    fun setChannelGroupPinned(groupId: Long, pinned: Boolean) {
        viewModelScope.launch { repo.setChannelGroupPinned(groupId, pinned) }
    }

    fun reorderChannelGroups(orderedIds: List<Long>) {
        viewModelScope.launch { repo.reorderChannelGroups(orderedIds) }
    }

    fun setChannelGroups(channelId: String, groupIds: Set<Long>) {
        viewModelScope.launch { repo.setChannelGroups(channelId, groupIds) }
    }

    fun addChannelsToGroup(channelIds: Set<String>, groupId: Long) {
        viewModelScope.launch {
            repo.addChannelsToGroup(channelIds, groupId)
            showToast("Added ${channelIds.size} channels to group")
        }
    }

    fun replaceGroupMembers(groupId: Long, channelIds: Set<String>) {
        viewModelScope.launch {
            repo.replaceGroupMembers(groupId, channelIds)
            showToast("Updated group (${channelIds.size} channels)")
        }
    }

    fun deleteSubscriptions(channelIds: Set<String>) {
        viewModelScope.launch {
            repo.deleteSubscriptions(channelIds)
            showToast("Unsubscribed from ${channelIds.size} channels")
        }
    }

    fun toggleSubscription(channel: ChannelItem) {
        viewModelScope.launch {
            val subscribed = repo.toggleSubscription(channel)
            if (subscribed) {
                _subscribeBannerEvent.value = channel
            } else {
                showToast("Unsubscribed from ${channel.name}")
            }
        }
    }

    fun parseImportFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
            }
            val existingIds = repo.getAllSubscriptions().map { it.channelId }.toSet()
            val previews = withContext(Dispatchers.Default) {
                SubscriptionImporter.parse(content, existingIds)
            }
            if (previews.isEmpty()) {
                showToast("No YouTube channels found in that file")
            } else {
                _importPreview.value = ImportPreviewState(
                    items = previews,
                    isVisible = true,
                    targetGroupId = null,
                )
            }
        }
    }

    fun setImportTargetGroup(groupId: Long?) {
        _importPreview.update { it.copy(targetGroupId = groupId) }
    }

    fun dismissImportPreview() {
        _importPreview.value = ImportPreviewState()
    }

    fun confirmImportSubscriptions() {
        val state = _importPreview.value
        val newItems = state.items.filterNot { it.isDuplicate }
        if (newItems.isEmpty()) {
            _importPreview.value = ImportPreviewState()
            showToast("All channels are already subscribed")
            return
        }
        viewModelScope.launch {
            _importPreview.update { it.copy(isImporting = true) }
            val entities = newItems.map {
                SubscriptionEntity(
                    channelId = it.channelId,
                    url = it.url,
                    name = it.name,
                    avatarUrl = it.avatarUrl,
                    lastRefreshedAt = 0L,
                )
            }
            repo.importSubscriptions(entities, state.targetGroupId)
            _importPreview.value = ImportPreviewState()
            showToast("Imported ${entities.size} channels — syncing avatars & feeds")
            refreshSubscriptions(force = false, maxHydrate = 18)
        }
    }

    fun refreshSubscriptions(force: Boolean = true, maxHydrate: Int = 25) {
        if (subsRefreshJob?.isActive == true) return
        subsRefreshJob = viewModelScope.launch {
            _isRefreshingSubs.value = true
            try {
                val allSubs = repo.getAllSubscriptions()
                val now = System.currentTimeMillis()
                val targets = allSubs
                    .filter { sub ->
                        force || sub.avatarUrl.isBlank() || (now - sub.lastRefreshedAt) > AppConfig.CHANNEL_REFRESH_COOLDOWN_MS
                    }
                    .sortedWith(
                        compareBy<SubscriptionEntity> { it.avatarUrl.isNotBlank() }
                            .thenBy { it.lastRefreshedAt },
                    )
                    .take(maxHydrate)

                val semaphore = Semaphore(AppConfig.SUBSCRIPTION_REFRESH_CONCURRENCY)
                coroutineScope {
                    targets.map { sub ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                extractor.fetchChannelLatestUploads(sub.url)
                                    .onSuccess { (ch, videos) ->
                                        repo.updateSubscriptionMeta(
                                            channelId = sub.channelId,
                                            avatarUrl = ch.avatarUrl.ifBlank { sub.avatarUrl },
                                            subscriberCount = ch.subscriberCount,
                                        )
                                        val extractedAt = System.currentTimeMillis()
                                        val feedEntities = videos.map { v ->
                                            CachedFeedItemEntity(
                                                videoId = v.id,
                                                url = v.url,
                                                title = v.title,
                                                channelName = ch.name.ifBlank { v.channelName },
                                                channelId = sub.channelId,
                                                channelUrl = ch.url.ifBlank { sub.url },
                                                channelAvatarUrl = ch.avatarUrl.ifBlank { sub.avatarUrl },
                                                thumbnailUrl = v.thumbnailUrl,
                                                durationSeconds = v.durationSeconds,
                                                viewCount = v.viewCount,
                                                uploadDateText = v.uploadDateText,
                                                publishedSortKey = v.publishedAtMs.takeIf { it > 0L } ?: 0L,
                                                isShort = v.isShort,
                                                fetchedAt = v.fetchedAtMs.takeIf { it > 0L } ?: extractedAt,
                                            )
                                        }
                                        repo.saveChannelFeed(feedEntities)
                                    }
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                _isRefreshingSubs.value = false
            }
        }
    }

    // --- Backup & Restore ---
    suspend fun loadBackupSnapshot(): LumenBackupSnapshot = repo.loadBackupSnapshot()

    fun exportBackupToUri(
        context: Context,
        uri: Uri,
        selection: ExportSelection,
        format: ExportFormat,
    ) {
        viewModelScope.launch {
            runCatching {
                val snapshot = repo.loadBackupSnapshot()
                val json = withContext(Dispatchers.Default) {
                    LumenExporter.exportToJson(snapshot, selection, format)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output file")
                }
            }.onSuccess {
                showToast("Backup saved successfully")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                DiagnosticsLogger.recordNonFatal("ExportBackup", "Failed exporting backup", err)
                showToast("Export failed: ${err.localizedMessage ?: "unknown error"}")
            }
        }
    }

    fun restoreBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }
                val parsed = withContext(Dispatchers.Default) {
                    LumenExporter.parseBackupJson(raw).getOrThrow()
                }
                repo.restoreBackupSnapshot(parsed)
            }.onSuccess { result ->
                showToast("Restored ${result.totalAdded} new items (${result.subscriptionsAdded} subs, ${result.playlistsAdded} playlists)")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                DiagnosticsLogger.recordNonFatal("RestoreBackup", "Failed restoring backup", err)
                showToast("Invalid backup file")
            }
        }
    }

    // --- Search ---
    private fun observeSearchDebounce() {
        viewModelScope.launch {
            _searchQueryFlow
                .debounce(AppConfig.SEARCH_DEBOUNCE_MS)
                .distinctUntilChanged()
                .collectLatest { query ->
                    val reqId = searchRequestId.get()
                    if (query.isBlank() || _searchState.value.hasSubmitted) {
                        _searchState.update { it.copy(suggestions = emptyList()) }
                    } else {
                        val suggestions = extractor.fetchSuggestions(query)
                        if (reqId == searchRequestId.get() && _searchState.value.query.isNotBlank() && !_searchState.value.hasSubmitted) {
                            _searchState.update { it.copy(suggestions = suggestions) }
                        }
                    }
                }
        }
    }

    fun onSearchQueryChange(query: String) {
        if (query.isBlank()) {
            searchRequestId.incrementAndGet()
            activeSearchJob?.cancel()
            lastSearchPage = null
            lastSearchHandler = null
            _searchState.update {
                SearchUiState(filter = it.filter)
            }
        } else {
            _searchState.update { it.copy(query = query, hasSubmitted = false) }
        }
        _searchQueryFlow.value = query
    }

    fun setSearchFilter(filter: SearchFilter) {
        _searchState.update { it.copy(filter = filter) }
        val q = _searchState.value.query
        if (q.isNotBlank() && _searchState.value.hasSubmitted) {
            executeSearch(q, filter)
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val query = (queryOverride ?: _searchState.value.query).trim()
        if (query.isBlank()) return
        _searchState.update { it.copy(query = query, hasSubmitted = true, suggestions = emptyList()) }
        _searchQueryFlow.value = query
        viewModelScope.launch { repo.saveSearchQuery(query) }
        executeSearch(query, _searchState.value.filter)
    }

    private fun executeSearch(query: String, filter: SearchFilter) {
        activeSearchJob?.cancel()
        val reqId = searchRequestId.incrementAndGet()
        activeSearchJob = viewModelScope.launch {
            _searchState.update {
                it.copy(
                    isSearching = true,
                    isLoadingMore = false,
                    error = null,
                    videos = emptyList(),
                    channels = emptyList(),
                    playlists = emptyList(),
                )
            }
            val prefs = prefsManager.preferences.first()
            extractor.search(query, filter)
                .onSuccess { res ->
                    if (reqId != searchRequestId.get()) return@onSuccess
                    lastSearchPage = res.nextPage
                    lastSearchHandler = res.queryHandler
                    val hideShorts = prefs.hideShorts && filter != SearchFilter.SHORTS
                    _searchState.update {
                        it.copy(
                            videos = VideoContentFilter.filterVideos(res.videos, hideShorts = hideShorts),
                            channels = res.channels,
                            playlists = res.playlists,
                            isSearching = false,
                            hasMore = res.nextPage != null,
                            error = null,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    if (reqId != searchRequestId.get()) return@onFailure
                    _searchState.update {
                        it.copy(
                            isSearching = false,
                            error = err.localizedMessage ?: "Search failed",
                        )
                    }
                }
        }
    }

    fun loadMoreSearchResults() {
        val state = _searchState.value
        val page = lastSearchPage ?: return
        val handler = lastSearchHandler ?: return
        if (state.isLoadingMore || state.isSearching) return
        val reqId = searchRequestId.get()
        viewModelScope.launch {
            _searchState.update { it.copy(isLoadingMore = true) }
            val prefs = prefsManager.preferences.first()
            extractor.searchNextPage(handler, page, state.filter)
                .onSuccess { res ->
                    if (reqId != searchRequestId.get()) {
                        _searchState.update { it.copy(isLoadingMore = false) }
                        return@onSuccess
                    }
                    lastSearchPage = res.nextPage
                    val hideShorts = prefs.hideShorts && state.filter != SearchFilter.SHORTS
                    val moreVideos = VideoContentFilter.filterVideos(res.videos, hideShorts = hideShorts)
                    _searchState.update {
                        it.copy(
                            videos = (it.videos + moreVideos).distinctBy { v -> v.id },
                            channels = (it.channels + res.channels).distinctBy { c -> c.id },
                            playlists = (it.playlists + res.playlists).distinctBy { p -> p.id },
                            isLoadingMore = false,
                            hasMore = res.nextPage != null,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    if (reqId == searchRequestId.get()) {
                        _searchState.update { it.copy(isLoadingMore = false) }
                    }
                }
        }
    }

    fun clearSearchAndReset() {
        searchRequestId.incrementAndGet()
        activeSearchJob?.cancel()
        lastSearchPage = null
        lastSearchHandler = null
        val keepFilter = _searchState.value.filter
        _searchQueryFlow.value = ""
        _searchState.value = SearchUiState(filter = keepFilter)
    }

    fun deleteSearchHistoryQuery(query: String) {
        viewModelScope.launch { repo.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repo.clearSearchHistory()
            showToast("Search history cleared")
        }
    }

    // --- Channel Detail (Videos, Playlists, Live, Shorts, About + Sorting) ---
    fun openChannelPage(channelUrl: String, seedChannel: ChannelItem? = null) {
        channelTabHandlers = emptyMap()
        channelTabNextPages.clear()
        channelTabLoaded.clear()
        rawChannelVideos = emptyList()
        val savedSort = preferences.value.sortFor("channel_videos", SortPreference(SortOption.NEWEST_TO_OLDEST, false))
        _channelPage.value = ChannelPageState(channel = seedChannel, isLoading = true, sortPreference = savedSort)

        viewModelScope.launch {
            val prefs = prefsManager.preferences.first()
            extractor.fetchChannel(channelUrl)
                .onSuccess { res ->
                    channelTabHandlers = res.availableTabs
                    channelTabNextPages[ChannelTabKind.VIDEOS] = res.nextPage
                    channelTabLoaded.add(ChannelTabKind.VIDEOS)
                    val filtered = VideoContentFilter.filterVideos(res.videos, hideShorts = prefs.hideShorts)
                    rawChannelVideos = filtered

                    val visibleTabs = buildList {
                        add(ChannelTabKind.VIDEOS)
                        if (res.availableTabs.containsKey(ChannelTabKind.PLAYLISTS)) add(ChannelTabKind.PLAYLISTS)
                        if (res.availableTabs.containsKey(ChannelTabKind.LIVE)) add(ChannelTabKind.LIVE)
                        if (!prefs.hideShorts && res.availableTabs.containsKey(ChannelTabKind.SHORTS)) add(ChannelTabKind.SHORTS)
                        add(ChannelTabKind.ABOUT)
                    }
                    _channelPage.value = ChannelPageState(
                        channel = res.channel,
                        availableTabs = visibleTabs,
                        activeTab = ChannelTabKind.VIDEOS,
                        videos = VideoSorter.sortVideos(filtered, savedSort),
                        hasMoreCurrentTab = res.nextPage != null,
                        sortPreference = savedSort,
                        isLoading = false,
                    )
                }
                .onFailure { err ->
                    _channelPage.update {
                        it.copy(isLoading = false, error = err.localizedMessage ?: "Could not load channel")
                    }
                }
        }
    }

    fun selectChannelTab(tab: ChannelTabKind) {
        val state = _channelPage.value
        val ch = state.channel ?: return
        _channelPage.update {
            it.copy(
                activeTab = tab,
                hasMoreCurrentTab = channelTabNextPages[tab] != null,
            )
        }
        if (tab == ChannelTabKind.ABOUT || tab in channelTabLoaded) return
        val handler = channelTabHandlers[tab] ?: return
        viewModelScope.launch {
            _channelPage.update { it.copy(isLoadingTab = true) }
            extractor.fetchChannelTab(ch, handler)
                .onSuccess { res ->
                    channelTabLoaded.add(tab)
                    channelTabNextPages[tab] = res.nextPage
                    _channelPage.update { cur ->
                        when (tab) {
                            ChannelTabKind.PLAYLISTS -> cur.copy(
                                playlists = res.playlists,
                                hasMoreCurrentTab = res.nextPage != null,
                                isLoadingTab = false,
                            )
                            ChannelTabKind.LIVE -> cur.copy(
                                liveStreams = res.videos,
                                hasMoreCurrentTab = res.nextPage != null,
                                isLoadingTab = false,
                            )
                            ChannelTabKind.SHORTS -> cur.copy(
                                shorts = res.videos,
                                hasMoreCurrentTab = res.nextPage != null,
                                isLoadingTab = false,
                            )
                            else -> cur.copy(isLoadingTab = false)
                        }
                    }
                }
                .onFailure {
                    _channelPage.update { it.copy(isLoadingTab = false) }
                }
        }
    }

    fun loadMoreChannelTab() {
        val state = _channelPage.value
        val tab = state.activeTab
        val ch = state.channel ?: return
        val handler = channelTabHandlers[tab] ?: return
        val next = channelTabNextPages[tab] ?: return
        if (state.isLoadingMore || state.isLoadingTab) return

        viewModelScope.launch {
            _channelPage.update { it.copy(isLoadingMore = true) }
            val prefs = prefsManager.preferences.first()
            extractor.fetchMoreChannelTab(ch, handler, next)
                .onSuccess { res ->
                    channelTabNextPages[tab] = res.nextPage
                    _channelPage.update { cur ->
                        when (tab) {
                            ChannelTabKind.VIDEOS -> {
                                val merged = (rawChannelVideos + VideoContentFilter.filterVideos(res.videos, prefs.hideShorts))
                                    .distinctBy { it.id }
                                rawChannelVideos = merged
                                cur.copy(
                                    videos = VideoSorter.sortVideos(merged, cur.sortPreference),
                                    hasMoreCurrentTab = res.nextPage != null,
                                    isLoadingMore = false,
                                )
                            }
                            ChannelTabKind.PLAYLISTS -> cur.copy(
                                playlists = (cur.playlists + res.playlists).distinctBy { it.id },
                                hasMoreCurrentTab = res.nextPage != null,
                                isLoadingMore = false,
                            )
                            ChannelTabKind.LIVE -> cur.copy(
                                liveStreams = (cur.liveStreams + res.videos).distinctBy { it.id },
                                hasMoreCurrentTab = res.nextPage != null,
                                isLoadingMore = false,
                            )
                            ChannelTabKind.SHORTS -> cur.copy(
                                shorts = (cur.shorts + res.videos).distinctBy { it.id },
                                hasMoreCurrentTab = res.nextPage != null,
                                isLoadingMore = false,
                            )
                            else -> cur.copy(isLoadingMore = false)
                        }
                    }
                }
                .onFailure {
                    _channelPage.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    fun setChannelSortPreference(pref: SortPreference) {
        viewModelScope.launch { prefsManager.setSortPreference("channel_videos", pref) }
        _channelPage.update {
            it.copy(
                sortPreference = pref,
                videos = VideoSorter.sortVideos(rawChannelVideos, pref),
            )
        }
        // Auto-fetch deeper pages (capped) when sorting Oldest or Most Popular
        if ((pref.option == SortOption.OLDEST_TO_NEWEST || pref.option == SortOption.MOST_POPULAR) &&
            channelTabNextPages[ChannelTabKind.VIDEOS] != null
        ) {
            autoFetchChannelPagesForDeepSort()
        }
    }

    private fun autoFetchChannelPagesForDeepSort() {
        val state = _channelPage.value
        val ch = state.channel ?: return
        val handler = channelTabHandlers[ChannelTabKind.VIDEOS] ?: return
        if (state.isAutoFetchingForSort) return

        viewModelScope.launch {
            _channelPage.update { it.copy(isAutoFetchingForSort = true) }
            val prefs = prefsManager.preferences.first()
            var pagesFetched = 0
            while (pagesFetched < AppConfig.MAX_SORT_AUTO_FETCH_PAGES) {
                val next = channelTabNextPages[ChannelTabKind.VIDEOS] ?: break
                val pageRes = extractor.fetchMoreChannelTab(ch, handler, next).getOrNull() ?: break
                pagesFetched++
                channelTabNextPages[ChannelTabKind.VIDEOS] = pageRes.nextPage
                val merged = (rawChannelVideos + VideoContentFilter.filterVideos(pageRes.videos, prefs.hideShorts))
                    .distinctBy { it.id }
                rawChannelVideos = merged
                _channelPage.update {
                    it.copy(
                        videos = VideoSorter.sortVideos(merged, it.sortPreference),
                        hasMoreCurrentTab = pageRes.nextPage != null,
                    )
                }
            }
            _channelPage.update { it.copy(isAutoFetchingForSort = false) }
        }
    }

    // --- Playlist Detail (with sorting & pagination) ---
    fun openRemotePlaylist(playlist: PlaylistItem) {
        val savedSort = preferences.value.sortFor("playlist_detail", SortPreference(SortOption.CUSTOM_ORDER, true))
        rawPlaylistVideos = emptyList()
        playlistNextPage = null
        _playlistPage.value = PlaylistPageState(playlist = playlist, isLoading = true, sortPreference = savedSort)
        viewModelScope.launch {
            extractor.fetchPlaylist(playlist.url)
                .onSuccess { res ->
                    rawPlaylistVideos = res.videos.mapIndexed { idx, v -> v.copy(positionOrder = idx) }
                    playlistNextPage = res.nextPage
                    _playlistPage.value = PlaylistPageState(
                        playlist = res.playlist,
                        videos = VideoSorter.sortVideos(rawPlaylistVideos, savedSort),
                        hasMore = res.nextPage != null,
                        sortPreference = savedSort,
                        isLoading = false,
                    )
                }
                .onFailure { err ->
                    _playlistPage.update {
                        it.copy(isLoading = false, error = err.localizedMessage ?: "Could not load playlist")
                    }
                }
        }
    }

    fun loadMorePlaylistItems() {
        val state = _playlistPage.value
        val pl = state.playlist ?: return
        val next = playlistNextPage ?: return
        if (state.isLoadingMore || pl.isLocal) return
        viewModelScope.launch {
            _playlistPage.update { it.copy(isLoadingMore = true) }
            extractor.fetchMorePlaylistItems(pl.url, next)
                .onSuccess { (more, newNext) ->
                    playlistNextPage = newNext
                    val startIdx = rawPlaylistVideos.size
                    val numbered = more.mapIndexed { idx, v -> v.copy(positionOrder = startIdx + idx) }
                    rawPlaylistVideos = (rawPlaylistVideos + numbered).distinctBy { it.id }
                    _playlistPage.update {
                        it.copy(
                            videos = VideoSorter.sortVideos(rawPlaylistVideos, it.sortPreference),
                            hasMore = newNext != null,
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure {
                    _playlistPage.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    fun openLocalPlaylist(playlist: PlaylistItem) {
        val savedSort = preferences.value.sortFor("playlist_detail", SortPreference(SortOption.CUSTOM_ORDER, true))
        playlistNextPage = null
        _playlistPage.value = PlaylistPageState(playlist = playlist, isLoading = true, sortPreference = savedSort)
        viewModelScope.launch {
            val items = repo.getPlaylistItems(playlist.id).map {
                VideoItem(
                    id = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelId = it.channelId,
                    channelUrl = it.channelUrl,
                    channelAvatarUrl = it.channelAvatarUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    playlistId = it.playlistId,
                    addedAtMs = it.addedAt,
                    positionOrder = it.position,
                )
            }
            rawPlaylistVideos = items
            _playlistPage.value = PlaylistPageState(
                playlist = playlist,
                videos = VideoSorter.sortVideos(items, savedSort),
                sortPreference = savedSort,
                isLoading = false,
            )
        }
    }

    fun setPlaylistSortPreference(pref: SortPreference) {
        viewModelScope.launch { prefsManager.setSortPreference("playlist_detail", pref) }
        _playlistPage.update {
            it.copy(
                sortPreference = pref,
                videos = VideoSorter.sortVideos(rawPlaylistVideos, pref),
            )
        }
    }

    fun reorderActivePlaylistItem(fromIndex: Int, toIndex: Int) {
        val pl = _playlistPage.value.playlist ?: return
        val mutable = _playlistPage.value.videos.toMutableList()
        if (fromIndex !in mutable.indices || toIndex !in mutable.indices || fromIndex == toIndex) return
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        val renumbered = mutable.mapIndexed { idx, v -> v.copy(positionOrder = idx) }
        rawPlaylistVideos = renumbered
        _playlistPage.update {
            it.copy(
                videos = renumbered,
                sortPreference = SortPreference(SortOption.CUSTOM_ORDER, true),
            )
        }
        if (pl.isLocal) {
            viewModelScope.launch { repo.reorderPlaylistItems(pl.id, renumbered.map { it.id }) }
        }
    }

    fun openOfflineDownloadedPlaylist(playlistId: String, playlistName: String, coverUrl: String) {
        viewModelScope.launch {
            val entries = repo.getDownloadsForPlaylist(playlistId).filter { it.status == DownloadStatus.COMPLETED.name }
            val totalBytes = entries.sumOf { it.totalBytes }
            val videos = entries.mapIndexed { idx, it ->
                VideoItem(
                    id = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelId = it.channelId,
                    thumbnailUrl = it.thumbnailUrl,
                    localThumbnailPath = it.localThumbnailPath,
                    localFileUri = it.fileUri,
                    durationSeconds = it.durationSeconds,
                    resolvedQualityBadge = it.qualityLabel,
                    playlistId = playlistId,
                    positionOrder = idx,
                )
            }
            val pl = PlaylistItem(
                id = playlistId,
                url = "",
                name = playlistName,
                uploaderName = "Offline Collection",
                thumbnailUrl = coverUrl.ifBlank { videos.firstOrNull()?.localThumbnailPath ?: videos.firstOrNull()?.thumbnailUrl.orEmpty() },
                videoCount = videos.size,
                isLocal = true,
                isDownloaded = true,
                totalSizeBytes = totalBytes,
                subfolderName = entries.firstOrNull()?.subfolderName,
            )
            rawPlaylistVideos = videos
            playlistNextPage = null
            _playlistPage.value = PlaylistPageState(playlist = pl, videos = videos, isLoading = false)
        }
    }

    fun saveRemotePlaylistToLibrary(playlist: PlaylistItem, videos: List<VideoItem>) {
        viewModelScope.launch {
            repo.saveRemotePlaylist(playlist, videos)
            showToast("Saved \"${playlist.name}\" to Library")
        }
    }

    fun createPlaylist(name: String, initialVideo: VideoItem? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repo.createPlaylist(name, initialVideo?.thumbnailUrl.orEmpty())
            if (initialVideo != null) repo.addVideoToPlaylist(id, initialVideo)
            showToast("Created playlist \"$name\"")
        }
    }

    fun setPlaylistPinned(playlistId: String, pinned: Boolean) {
        viewModelScope.launch { repo.setPlaylistPinned(playlistId, pinned) }
    }

    fun addVideoToPlaylist(playlistId: String, playlistName: String, video: VideoItem) {
        viewModelScope.launch {
            repo.addVideoToPlaylist(playlistId, video)
            showToast("Added to $playlistName")
        }
    }

    fun batchAddToPlaylist(playlistId: String, playlistName: String, videos: List<VideoItem>) {
        copyVideosToPlaylists(setOf(playlistId), videos, listOf(playlistName))
    }

    fun copyVideosToPlaylists(
        targetPlaylistIds: Set<String>,
        videos: List<VideoItem>,
        targetNames: List<String> = emptyList(),
    ) {
        if (targetPlaylistIds.isEmpty() || videos.isEmpty()) return
        viewModelScope.launch {
            val result = repo.addVideosToPlaylists(targetPlaylistIds, videos)
            val destination = if (targetPlaylistIds.size == 1 && targetNames.size == 1) {
                targetNames.first()
            } else {
                "${targetPlaylistIds.size} playlists"
            }
            val videoWord = if (videos.size == 1) "video" else "videos"
            val msg = when {
                result.addedTotal == 0 -> "Already in $destination"
                result.skippedDuplicates > 0 && targetPlaylistIds.size == 1 ->
                    "Added ${result.addedTotal} new to $destination (${result.skippedDuplicates} already there)"
                else -> "Added ${videos.size} $videoWord to $destination"
            }
            showToast(msg)
        }
    }

    fun moveVideosBetweenPlaylists(
        sourcePlaylistId: String,
        targetPlaylistIds: Set<String>,
        videos: List<VideoItem>,
        targetNames: List<String> = emptyList(),
    ) {
        if (targetPlaylistIds.isEmpty() || videos.isEmpty()) return
        viewModelScope.launch {
            val snapshot = repo.moveVideosBetweenPlaylists(sourcePlaylistId, targetPlaylistIds, videos)
            refreshActivePlaylistIfMatches(sourcePlaylistId)
            val destination = if (targetPlaylistIds.size == 1 && targetNames.size == 1) {
                targetNames.first()
            } else {
                "${targetPlaylistIds.size} playlists"
            }
            val count = if (snapshot.removedSourceItems.isNotEmpty()) snapshot.removedSourceItems.size else videos.size
            val videoWord = if (count == 1) "video" else "videos"
            if (snapshot.removedSourceItems.isNotEmpty()) {
                postUndoEvent("Moved $count $videoWord to $destination") {
                    viewModelScope.launch {
                        repo.restoreMoveSnapshot(snapshot)
                        refreshActivePlaylistIfMatches(sourcePlaylistId)
                    }
                }
            } else {
                showToast("Added $count $videoWord to $destination")
            }
        }
    }

    fun createPlaylistInline(name: String, onCreated: (String) -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val id = repo.createPlaylist(name = trimmed)
            onCreated(id)
        }
    }

    fun createPlaylistAndOrganize(
        name: String,
        description: String = "",
        videos: List<VideoItem> = emptyList(),
        moveFromPlaylistId: String? = null,
    ) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val cover = videos.firstOrNull()?.thumbnailUrl.orEmpty()
            val id = repo.createPlaylist(name = trimmed, description = description, coverUrl = cover)
            if (videos.isNotEmpty()) {
                if (moveFromPlaylistId != null) {
                    val snapshot = repo.moveVideosBetweenPlaylists(moveFromPlaylistId, setOf(id), videos)
                    refreshActivePlaylistIfMatches(moveFromPlaylistId)
                    val count = if (snapshot.removedSourceItems.isNotEmpty()) snapshot.removedSourceItems.size else videos.size
                    val videoWord = if (count == 1) "video" else "videos"
                    postUndoEvent("Moved $count $videoWord to \"$trimmed\"") {
                        viewModelScope.launch {
                            repo.restoreMoveSnapshot(snapshot)
                            refreshActivePlaylistIfMatches(moveFromPlaylistId)
                        }
                    }
                } else {
                    repo.addVideosToPlaylists(setOf(id), videos)
                    showToast("Created \"$trimmed\" (${videos.size} videos)")
                }
            } else {
                showToast("Created playlist \"$trimmed\"")
            }
        }
    }

    fun mergePlaylists(
        sourcePlaylistIds: Set<String>,
        targetPlaylistId: String,
        targetName: String,
        deleteSources: Boolean = false,
    ) {
        if (sourcePlaylistIds.isEmpty()) return
        viewModelScope.launch {
            val added = repo.mergePlaylists(sourcePlaylistIds, targetPlaylistId, deleteSources)
            refreshActivePlaylistIfMatches(targetPlaylistId)
            val msg = when {
                added == 0 -> "All videos already in \"$targetName\""
                deleteSources -> "Merged $added new videos into \"$targetName\""
                else -> "Merged $added new videos into \"$targetName\" (source kept)"
            }
            showToast(msg)
        }
    }

    fun removeDuplicateItemsFromPlaylist(playlistId: String) {
        viewModelScope.launch {
            val removed = repo.removeDuplicateItemsFromPlaylist(playlistId)
            refreshActivePlaylistIfMatches(playlistId)
            showToast(if (removed > 0) "Removed $removed duplicate items" else "No duplicates found")
        }
    }

    private suspend fun refreshActivePlaylistIfMatches(playlistId: String) {
        val current = _playlistPage.value
        val activePl = current.playlist ?: return
        if (activePl.id != playlistId || !activePl.isLocal || activePl.isDownloaded) return
        val items = repo.getPlaylistItems(playlistId).map {
            VideoItem(
                id = it.videoId,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelId = it.channelId,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                playlistId = it.playlistId,
                addedAtMs = it.addedAt,
                positionOrder = it.position,
            )
        }
        rawPlaylistVideos = items
        _playlistPage.update {
            it.copy(
                playlist = activePl.copy(videoCount = items.size),
                videos = VideoSorter.sortVideos(items, it.sortPreference),
            )
        }
    }

    fun batchAddToWatchLater(videos: List<VideoItem>) {
        viewModelScope.launch {
            repo.batchAddToWatchLater(videos)
            showToast("Added ${videos.size} items to Watch Later")
        }
    }

    fun batchRemoveFromPlaylist(playlistId: String, videoIds: Set<String>) {
        viewModelScope.launch {
            repo.batchRemoveFromPlaylist(playlistId, videoIds)
            rawPlaylistVideos = rawPlaylistVideos.filterNot { it.id in videoIds }
            _playlistPage.update { it.copy(videos = it.videos.filterNot { v -> v.id in videoIds }) }
            showToast("Removed ${videoIds.size} items")
        }
    }

    fun batchRemoveWatchLater(videoIds: Set<String>) {
        viewModelScope.launch {
            repo.batchRemoveWatchLater(videoIds)
            showToast("Removed ${videoIds.size} from Watch Later")
        }
    }

    fun batchRemoveLiked(videoIds: Set<String>) {
        viewModelScope.launch {
            repo.batchRemoveLiked(videoIds)
            showToast("Removed ${videoIds.size} from Liked")
        }
    }

    fun toggleWatchLater(video: VideoItem, save: Boolean) {
        toggleWatchLaterWithUndo(video, save)
    }

    fun toggleWatchLaterWithUndo(video: VideoItem, save: Boolean) {
        viewModelScope.launch {
            val prev = repo.setWatchLater(video, save)
            if (save) {
                showToast("Saved to Watch Later")
            } else if (prev != null) {
                postUndoEvent("Removed from Watch Later") {
                    viewModelScope.launch { repo.restoreWatchLaterItem(prev) }
                }
            } else {
                showToast("Removed from Watch Later")
            }
        }
    }

    fun toggleLike(video: VideoItem) {
        viewModelScope.launch {
            val liked = repo.toggleLike(video)
            showToast(if (liked) "Added to Liked Videos" else "Removed from Liked Videos")
        }
    }

    fun removeLikedWithUndo(video: VideoItem) {
        viewModelScope.launch {
            val prev = repo.removeLikedVideoWithSnapshot(video.id)
            if (prev != null) {
                postUndoEvent("Removed from Liked Videos") {
                    viewModelScope.launch { repo.restoreLikedVideo(prev) }
                }
            }
        }
    }

    fun reorderWatchLaterItem(fromIndex: Int, toIndex: Int) {
        val current = watchLater.value.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        viewModelScope.launch {
            repo.reorderWatchLater(current.map { it.id })
        }
    }

    fun createPlaylistWithDetails(
        name: String,
        description: String = "",
        initialVideos: List<VideoItem> = emptyList(),
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val cover = initialVideos.firstOrNull()?.thumbnailUrl.orEmpty()
            val id = repo.createPlaylist(name = name, description = description, coverUrl = cover)
            if (initialVideos.isNotEmpty()) {
                repo.batchAddToPlaylist(id, initialVideos)
            }
            showToast(
                if (initialVideos.isEmpty()) "Created playlist \"$name\""
                else "Created \"$name\" (${initialVideos.size} videos)",
            )
        }
    }

    fun updatePlaylistDetails(playlistId: String, name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.updatePlaylistDetails(playlistId, name, description)
            _playlistPage.update { state ->
                val cur = state.playlist
                if (cur != null && cur.id == playlistId) {
                    state.copy(playlist = cur.copy(name = name.trim(), description = description.trim()))
                } else state
            }
            showToast("Updated playlist \"$name\"")
        }
    }

    fun updatePlaylistCover(playlistId: String, coverUrl: String) {
        viewModelScope.launch {
            repo.updatePlaylistCover(playlistId, coverUrl)
            val resolved = coverUrl.ifBlank { rawPlaylistVideos.firstOrNull()?.thumbnailUrl.orEmpty() }
            _playlistPage.update { state ->
                val cur = state.playlist
                if (cur != null && cur.id == playlistId) {
                    state.copy(playlist = cur.copy(thumbnailUrl = resolved))
                } else state
            }
            showToast(if (coverUrl.isBlank()) "Cover reset to first video" else "Playlist cover updated")
        }
    }

    fun duplicatePlaylist(playlistId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repo.duplicatePlaylist(playlistId, newName)
            showToast("Duplicated as \"$newName\"")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repo.deletePlaylist(playlistId)
            showToast("Deleted playlist")
        }
    }

    fun toggleVideoInPlaylist(playlistId: String, playlistName: String, video: VideoItem, add: Boolean) {
        viewModelScope.launch {
            if (add) {
                repo.addVideoToPlaylist(playlistId, video)
                showToast("Added to $playlistName")
            } else {
                val removed = repo.removeVideoFromPlaylist(playlistId, video.id)
                if (_playlistPage.value.playlist?.id == playlistId) {
                    rawPlaylistVideos = rawPlaylistVideos.filterNot { it.id == video.id }
                    _playlistPage.update { it.copy(videos = it.videos.filterNot { v -> v.id == video.id }) }
                }
                if (removed != null) {
                    postUndoEvent("Removed from $playlistName") {
                        viewModelScope.launch {
                            repo.restorePlaylistItemAt(removed)
                            if (_playlistPage.value.playlist?.id == playlistId) {
                                refreshLocalPlaylistPage(playlistId)
                            }
                        }
                    }
                }
            }
        }
    }

    fun removeVideoFromPlaylistWithUndo(playlistId: String, videoId: String) {
        viewModelScope.launch {
            val removed = repo.removeVideoFromPlaylist(playlistId, videoId)
            rawPlaylistVideos = rawPlaylistVideos.filterNot { it.id == videoId }
            _playlistPage.update { it.copy(videos = it.videos.filterNot { v -> v.id == videoId }) }
            if (removed != null) {
                postUndoEvent("Removed from playlist") {
                    viewModelScope.launch {
                        repo.restorePlaylistItemAt(removed)
                        if (_playlistPage.value.playlist?.id == playlistId) {
                            refreshLocalPlaylistPage(playlistId)
                        }
                    }
                }
            }
        }
    }

    fun movePlaylistItemToTop(playlistId: String, videoId: String) {
        viewModelScope.launch {
            repo.movePlaylistItemToTop(playlistId, videoId)
            refreshLocalPlaylistPage(playlistId)
            showToast("Moved to top")
        }
    }

    fun movePlaylistItemToBottom(playlistId: String, videoId: String) {
        viewModelScope.launch {
            repo.movePlaylistItemToBottom(playlistId, videoId)
            refreshLocalPlaylistPage(playlistId)
            showToast("Moved to bottom")
        }
    }

    fun batchMovePlaylistItemsToTop(playlistId: String, videoIds: Set<String>) {
        viewModelScope.launch {
            repo.movePlaylistItemsToTop(playlistId, videoIds)
            refreshLocalPlaylistPage(playlistId)
            showToast("Moved ${videoIds.size} items to top")
        }
    }

    fun batchMovePlaylistItemsToBottom(playlistId: String, videoIds: Set<String>) {
        viewModelScope.launch {
            repo.movePlaylistItemsToBottom(playlistId, videoIds)
            refreshLocalPlaylistPage(playlistId)
            showToast("Moved ${videoIds.size} items to bottom")
        }
    }

    private suspend fun refreshLocalPlaylistPage(playlistId: String) {
        val cur = _playlistPage.value.playlist ?: return
        if (cur.id != playlistId || !cur.isLocal) return
        val items = repo.getPlaylistItems(playlistId).map {
            VideoItem(
                id = it.videoId,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelId = it.channelId,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                playlistId = it.playlistId,
                addedAtMs = it.addedAt,
                positionOrder = it.position,
            )
        }
        rawPlaylistVideos = items
        _playlistPage.update {
            it.copy(
                videos = VideoSorter.sortVideos(items, SortPreference(SortOption.CUSTOM_ORDER, true)),
                sortPreference = SortPreference(SortOption.CUSTOM_ORDER, true),
            )
        }
    }

    fun saveQueueAsPlaylist(name: String, description: String = "") {
        val queue = playbackController.uiState.value.queue
        if (queue.isEmpty() || name.isBlank()) return
        createPlaylistWithDetails(name = name, description = description, initialVideos = queue)
    }

    fun deleteHistoryItem(videoId: String) {
        deleteHistoryItemWithUndo(videoId)
    }

    fun deleteHistoryItemWithUndo(videoId: String) {
        viewModelScope.launch {
            val prev = repo.deleteHistoryItem(videoId)
            if (prev != null) {
                postUndoEvent("Removed from history") {
                    viewModelScope.launch { repo.restoreHistoryItem(prev) }
                }
            }
        }
    }

    fun deleteHistoryForChannel(channelId: String, channelName: String) {
        viewModelScope.launch {
            repo.deleteHistoryForChannel(channelId)
            showToast("Removed all videos from $channelName")
        }
    }

    fun deleteDownloadItem(videoId: String) {
        viewModelScope.launch {
            downloadManager.deleteDownload(videoId)
            showToast("Removed offline download")
        }
    }

    fun deletePlaylistDownloads(playlistId: String) {
        viewModelScope.launch {
            downloadManager.deletePlaylistDownloads(playlistId)
            showToast("Removed playlist downloads")
        }
    }

    fun setDownloadedPlaylistPinned(playlistId: String, pinned: Boolean) {
        viewModelScope.launch {
            prefsManager.setDownloadedPlaylistPinned(playlistId, pinned)
            showToast(if (pinned) "Pinned downloaded playlist" else "Unpinned downloaded playlist")
        }
    }

    // --- Downloads Organizer (Dry-run, Safe SAF Migration, Batch Operations) ---
    fun startOrganizerDryRun() {
        if (_organizerState.value.isRunning) return
        _organizerState.value = OrganizerUiState(isScanning = true)
        viewModelScope.launch {
            val activeUri = playbackController.getActiveLocalFileUri()
            val report = downloadsOrganizer.scanDryRun(activeUri)
            _organizerState.value = OrganizerUiState(isScanning = false, dryRunReport = report)
        }
    }

    fun dismissOrganizerDryRun() {
        _organizerState.update { it.copy(isScanning = false, dryRunReport = null) }
    }

    fun runOrganizerMigration(removeBrokenEntries: Boolean) {
        val report = _organizerState.value.dryRunReport ?: return
        organizerCancelled.set(false)
        _organizerState.value = OrganizerUiState(isRunning = true, progress = OrganizerProgress(0, report.totalPendingChanges, "Preparing…"))
        viewModelScope.launch {
            val summary = downloadsOrganizer.executePlan(
                report = report,
                removeBrokenEntries = removeBrokenEntries,
                shouldCancel = { organizerCancelled.get() },
                onProgress = { prog ->
                    _organizerState.update { it.copy(progress = prog) }
                },
            )
            _organizerState.value = OrganizerUiState(summary = summary)
            showToast("Moved ${summary.movedCount}, renamed ${summary.renamedCount}, removed ${summary.removedBrokenCount}, skipped ${summary.skippedCount}")
        }
    }

    fun cancelOrganizerMigration() {
        organizerCancelled.set(true)
    }

    fun dismissOrganizerSummary() {
        _organizerState.update { it.copy(summary = null) }
    }

    fun moveDownloadsToPlaylistSubfolder(
        videoIds: Set<String>,
        targetPlaylistId: String?,
        targetPlaylistName: String?,
    ) {
        if (videoIds.isEmpty()) return
        viewModelScope.launch {
            val targets = repo.getAllDownloads().filter { it.videoId in videoIds && it.status == DownloadStatus.COMPLETED.name }
            val result = downloadsOrganizer.moveDownloadsToPlaylist(
                entities = targets,
                targetPlaylistId = targetPlaylistId,
                targetPlaylistName = targetPlaylistName,
                activePlayingUri = playbackController.getActiveLocalFileUri(),
            )
            val destLabel = targetPlaylistName ?: "Root Downloads"
            val msg = buildString {
                append("Moved ${result.movedCount} to $destLabel")
                if (result.skippedPlayingTitles.isNotEmpty()) append(" · ${result.skippedPlayingTitles.size} playing skipped")
                if (result.failedCount > 0) append(" · ${result.failedCount} failed")
            }
            showToast(msg)
        }
    }

    fun verifySelectedDownloads(videoIds: Set<String>) {
        if (videoIds.isEmpty()) return
        viewModelScope.launch {
            val targets = repo.getAllDownloads().filter { it.videoId in videoIds }
            val (valid, missing) = downloadsOrganizer.verifyFiles(targets)
            showToast("Verified: $valid intact, $missing missing")
        }
    }

    fun batchDeleteDownloads(videoIds: Set<String>) {
        if (videoIds.isEmpty()) return
        viewModelScope.launch {
            videoIds.forEach { downloadManager.deleteDownload(it) }
            showToast("Deleted ${videoIds.size} downloads")
        }
    }

    fun clearHistorySelectively() {
        clearHistoryScoped(ClearHistoryScope.ALL_TIME, clearAffinity = true)
    }

    fun clearHistoryScoped(scope: ClearHistoryScope, clearAffinity: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val minEpochMs: Long? = when (scope) {
                ClearHistoryScope.TODAY -> {
                    val cal = java.util.Calendar.getInstance().apply {
                        set(java.util.Calendar.HOUR_OF_DAY, 0)
                        set(java.util.Calendar.MINUTE, 0)
                        set(java.util.Calendar.SECOND, 0)
                        set(java.util.Calendar.MILLISECOND, 0)
                    }
                    cal.timeInMillis
                }
                ClearHistoryScope.LAST_7_DAYS -> now - (7L * 24L * 60L * 60L * 1000L)
                ClearHistoryScope.ALL_TIME -> null
            }
            repo.clearHistorySelectively(minEpochMs = minEpochMs, clearAffinity = clearAffinity)
            val label = when (scope) {
                ClearHistoryScope.TODAY -> "today's watch history"
                ClearHistoryScope.LAST_7_DAYS -> "last 7 days of history"
                ClearHistoryScope.ALL_TIME -> "all watch history"
            }
            showToast("Cleared $label")
        }
    }

    // --- Settings Actions ---
    fun toggleCollectionViewMode() {
        viewModelScope.launch {
            val next = if (preferences.value.collectionViewMode == CollectionViewMode.GRID) {
                CollectionViewMode.LIST
            } else CollectionViewMode.GRID
            prefsManager.setCollectionViewMode(next)
        }
    }

    fun setPauseWatchHistory(paused: Boolean) {
        viewModelScope.launch {
            prefsManager.setPauseWatchHistory(paused)
            showToast(if (paused) "Watch history paused" else "Watch history resumed")
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsManager.setThemeMode(mode) }
    fun setDefaultAudioMode(mode: DefaultAudioMode) = viewModelScope.launch {
        prefsManager.setDefaultAudioMode(mode)
        showToast("Default audio: ${mode.label}")
    }
    fun setWifiQuality(label: String) = viewModelScope.launch { prefsManager.setWifiQuality(label) }
    fun setMobileQuality(label: String) = viewModelScope.launch { prefsManager.setMobileQuality(label) }
    fun setDownloadQuality(label: String) = viewModelScope.launch { prefsManager.setDownloadQuality(label) }
    fun setDefaultAudioDownloadQuality(label: String) = viewModelScope.launch { prefsManager.setDefaultAudioDownloadQuality(label) }
    fun setPrefer60fpsWifi(enabled: Boolean) = viewModelScope.launch { prefsManager.setPrefer60fpsWifi(enabled) }
    fun setPrefer60fpsMobile(enabled: Boolean) = viewModelScope.launch { prefsManager.setPrefer60fpsMobile(enabled) }
    fun setPreferredCodec(codec: String) = viewModelScope.launch { prefsManager.setPreferredCodec(codec) }
    fun setDefaultPlaybackSpeed(speed: Float) = viewModelScope.launch { prefsManager.setDefaultPlaybackSpeed(speed) }
    fun setLongPressBoostSpeed(speed: Float) = viewModelScope.launch { prefsManager.setLongPressBoostSpeed(speed) }
    fun setDefaultCaptionsMode(mode: DefaultCaptionsMode) = viewModelScope.launch { prefsManager.setDefaultCaptionsMode(mode) }
    fun setCaptionTextSize(size: CaptionTextSize) = viewModelScope.launch { prefsManager.setCaptionTextSize(size) }
    fun setDoubleTapSeekSeconds(seconds: Int) = viewModelScope.launch { prefsManager.setDoubleTapSeekSeconds(seconds) }
    fun setDefaultFullscreenResizeMode(mode: FullscreenResizeMode) = viewModelScope.launch { prefsManager.setDefaultFullscreenResizeMode(mode) }
    fun setAutoplayNextVideo(enabled: Boolean) = viewModelScope.launch { prefsManager.setAutoplayNextVideo(enabled) }
    fun setBackgroundAudioMode(enabled: Boolean) = viewModelScope.launch { prefsManager.setBackgroundAudioMode(enabled) }
    fun setPipEnabled(enabled: Boolean) = viewModelScope.launch { prefsManager.setPipEnabled(enabled) }
    fun setWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { prefsManager.setWifiOnlyDownloads(enabled) }
    fun setHideShorts(enabled: Boolean) = viewModelScope.launch { prefsManager.setHideShorts(enabled) }
    fun setRememberVideoPosition(enabled: Boolean) = viewModelScope.launch {
        prefsManager.setRememberVideoPosition(enabled)
        showToast(if (enabled) "Video resume enabled" else "Videos will start from 0:00")
    }
    fun clearSavedPositions() = viewModelScope.launch {
        repo.clearAllHistoryPositions()
        showToast("Cleared saved video positions")
    }
    fun resetPlaybackDefaults() = viewModelScope.launch {
        prefsManager.resetPlaybackDefaults()
        showToast("Playback defaults restored")
    }
    fun setSponsorBlockEnabled(enabled: Boolean) = viewModelScope.launch { prefsManager.setSponsorBlockEnabled(enabled) }
    fun toggleSponsorBlockCategory(category: String) = viewModelScope.launch {
        val current = preferences.value.sponsorBlockCategories.toMutableSet()
        if (!current.add(category)) current.remove(category)
        prefsManager.setSponsorBlockCategories(current)
    }
    fun setSkipSilence(enabled: Boolean) = viewModelScope.launch { prefsManager.setSkipSilence(enabled) }
    fun setLoudnessNorm(enabled: Boolean) = viewModelScope.launch { prefsManager.setLoudnessNorm(enabled) }
    fun setSortPreference(viewKey: String, preference: SortPreference) = viewModelScope.launch {
        prefsManager.setSortPreference(viewKey, preference)
    }
    fun setCountryCode(code: String) = viewModelScope.launch {
        prefsManager.setCountryCode(code)
        refreshHome(isPullRefresh = true)
    }

    fun setDownloadFolder(uri: Uri?, label: String) = viewModelScope.launch {
        prefsManager.setDownloadFolder(uri?.toString(), label)
        showToast("Download location updated")
    }

    fun refreshStorageUsage() = viewModelScope.launch {
        _storageUsage.update { it.copy(isLoading = true) }
        val appContext = container.appContext
        val (streamBytes, imageBytes, downloadBytes) = withContext(Dispatchers.IO) {
            val sBytes = runCatching { StreamCacheProvider.getCacheSpaceBytes(appContext) }.getOrDefault(0L)
            val iBytes = directorySizeBytes(File(appContext.cacheDir, "lumen_image_cache"))
            val dBytes = runCatching {
                repo.completedDownloads.first()
                    .sumOf { maxOf(it.totalBytes, it.downloadedBytes).coerceAtLeast(0L) }
            }.getOrDefault(0L)
            Triple(sBytes, iBytes, dBytes)
        }
        _storageUsage.update {
            it.copy(
                streamCacheBytes = streamBytes,
                imageCacheBytes = imageBytes,
                downloadsBytes = downloadBytes,
                isLoading = false,
            )
        }
    }

    fun clearStreamCache() = viewModelScope.launch {
        if (_storageUsage.value.isClearingStreamCache) return@launch
        _storageUsage.update { it.copy(isClearingStreamCache = true) }
        withContext(Dispatchers.IO) {
            StreamCacheProvider.clearAll(container.appContext)
        }
        _storageUsage.update { it.copy(isClearingStreamCache = false) }
        refreshStorageUsage()
        showToast("Stream cache cleared")
    }

    fun clearImageCache() = viewModelScope.launch {
        if (_storageUsage.value.isClearingImageCache) return@launch
        _storageUsage.update { it.copy(isClearingImageCache = true) }
        withContext(Dispatchers.IO) {
            runCatching {
                val loader = SingletonImageLoader.get(container.appContext)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }
        _storageUsage.update { it.copy(isClearingImageCache = false) }
        refreshStorageUsage()
        showToast("Image cache cleared")
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) {
                total += runCatching { file.length() }.getOrDefault(0L)
            }
        }
        return total
    }
}
