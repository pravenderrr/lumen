package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.config.AppConfig
import com.example.domain.VideoSorter
import com.example.model.CaptionTextSize
import com.example.model.CollectionViewMode
import com.example.model.DefaultAudioMode
import com.example.model.DefaultCaptionsMode
import com.example.model.FullscreenResizeMode
import com.example.model.GroupIconKey
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.IOException

private val Context.lumenDataStore: DataStore<Preferences> by preferencesDataStore(name = "lumen_prefs")

data class AppPreferences(
    val themeMode: ThemeMode = if (AppConfig.DEFAULT_DARK_MODE) ThemeMode.DARK else ThemeMode.LIGHT,
    val wifiQualityLabel: String = AppConfig.DEFAULT_WIFI_QUALITY_LABEL,
    val mobileQualityLabel: String = AppConfig.DEFAULT_MOBILE_QUALITY_LABEL,
    val downloadQualityLabel: String = AppConfig.DEFAULT_DOWNLOAD_QUALITY_LABEL,
    val prefer60fpsWifi: Boolean = AppConfig.DEFAULT_PREFER_60FPS_WIFI,
    val prefer60fpsMobile: Boolean = AppConfig.DEFAULT_PREFER_60FPS_MOBILE,
    val preferredCodec: String = AppConfig.DEFAULT_PREFERRED_CODEC,
    val wifiOnlyDownloads: Boolean = AppConfig.DEFAULT_WIFI_ONLY_DOWNLOADS,
    val hideShorts: Boolean = AppConfig.DEFAULT_HIDE_SHORTS,
    val sponsorBlockEnabled: Boolean = AppConfig.DEFAULT_SPONSORBLOCK_ENABLED,
    val sponsorBlockCategories: Set<String> = AppConfig.DEFAULT_SPONSORBLOCK_CATEGORIES,
    val skipSilenceEnabled: Boolean = AppConfig.DEFAULT_SKIP_SILENCE,
    val loudnessNormEnabled: Boolean = AppConfig.DEFAULT_LOUDNESS_NORM,
    val collectionViewMode: CollectionViewMode = if (AppConfig.DEFAULT_GRID_VIEW) CollectionViewMode.GRID else CollectionViewMode.LIST,
    val downloadFolderUri: String? = null,
    val downloadFolderLabel: String = "App Storage (Default)",
    val countryCode: String = AppConfig.DEFAULT_COUNTRY_CODE,
    val backgroundAudioMode: Boolean = AppConfig.DEFAULT_BACKGROUND_AUDIO_MODE,
    val pipEnabled: Boolean = AppConfig.DEFAULT_PIP_ENABLED,
    val pauseWatchHistory: Boolean = false,
    val sortPreferences: Map<String, SortPreference> = emptyMap(),
    val pinnedDownloadedPlaylistIds: Set<String> = emptySet(),
    val defaultAudioMode: DefaultAudioMode = DefaultAudioMode.ORIGINAL_AUDIO,
    val groupIcons: Map<Long, GroupIconKey> = emptyMap(),
    val rememberVideoPosition: Boolean = AppConfig.DEFAULT_REMEMBER_VIDEO_POSITION,
    val subsFeedSortBackfillDone: Boolean = false,
    val defaultPlaybackSpeed: Float = AppConfig.DEFAULT_PLAYBACK_SPEED,
    val longPressBoostSpeed: Float = AppConfig.DEFAULT_LONG_PRESS_BOOST_SPEED,
    val defaultCaptionsMode: DefaultCaptionsMode = DefaultCaptionsMode.OFF,
    val captionTextSize: CaptionTextSize = CaptionTextSize.NORMAL,
    val doubleTapSeekSeconds: Int = AppConfig.DEFAULT_DOUBLE_TAP_SEEK_SECONDS,
    val defaultFullscreenResizeMode: FullscreenResizeMode = FullscreenResizeMode.FIT,
    val autoplayNextVideo: Boolean = AppConfig.DEFAULT_AUTOPLAY_NEXT_VIDEO,
    val defaultAudioDownloadQuality: String = AppConfig.DEFAULT_AUDIO_DOWNLOAD_QUALITY,
) {
    fun sortFor(viewKey: String, default: SortPreference = SortPreference()): SortPreference {
        return sortPreferences[viewKey] ?: default
    }
}

class PreferencesManager(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WIFI_QUALITY = stringPreferencesKey("wifi_quality")
        val MOBILE_QUALITY = stringPreferencesKey("mobile_quality")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val PREFER_60FPS_WIFI = booleanPreferencesKey("prefer_60fps_wifi")
        val PREFER_60FPS_MOBILE = booleanPreferencesKey("prefer_60fps_mobile")
        val PREFERRED_CODEC = stringPreferencesKey("preferred_codec")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val HIDE_SHORTS = booleanPreferencesKey("hide_shorts")
        val SPONSORBLOCK_ENABLED = booleanPreferencesKey("sponsorblock_enabled")
        val SPONSORBLOCK_CATEGORIES = stringSetPreferencesKey("sponsorblock_categories")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val LOUDNESS_NORM = booleanPreferencesKey("loudness_norm")
        val COLLECTION_VIEW_MODE = stringPreferencesKey("collection_view_mode")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val COUNTRY_CODE = stringPreferencesKey("country_code")
        val BACKGROUND_AUDIO_MODE = booleanPreferencesKey("background_audio_mode")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val PAUSE_WATCH_HISTORY = booleanPreferencesKey("pause_watch_history")
        val SORT_PREFERENCES = stringPreferencesKey("sort_preferences_v1")
        val PINNED_DOWNLOADED_PLAYLIST_IDS = stringSetPreferencesKey("pinned_downloaded_playlist_ids")
        val DEFAULT_AUDIO_MODE = stringPreferencesKey("default_audio_mode")
        val GROUP_ICONS = stringPreferencesKey("group_icons_v1")
        val REMEMBER_VIDEO_POSITION = booleanPreferencesKey("remember_video_position")
        val SUBS_FEED_SORT_BACKFILL_DONE = booleanPreferencesKey("subs_feed_sort_backfill_done_v1")
        val DEFAULT_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        val LONG_PRESS_BOOST_SPEED = floatPreferencesKey("long_press_boost_speed")
        val DEFAULT_CAPTIONS_MODE = stringPreferencesKey("default_captions_mode")
        val CAPTION_TEXT_SIZE = stringPreferencesKey("caption_text_size")
        val DOUBLE_TAP_SEEK_SECONDS = intPreferencesKey("double_tap_seek_seconds")
        val DEFAULT_FULLSCREEN_RESIZE_MODE = stringPreferencesKey("default_fullscreen_resize_mode")
        val AUTOPLAY_NEXT_VIDEO = booleanPreferencesKey("autoplay_next_video")
        val DEFAULT_AUDIO_DOWNLOAD_QUALITY = stringPreferencesKey("default_audio_download_quality")
    }

    val preferences: Flow<AppPreferences> = context.lumenDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { p ->
        AppPreferences(
            themeMode = p[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: if (AppConfig.DEFAULT_DARK_MODE) ThemeMode.DARK else ThemeMode.LIGHT,
            wifiQualityLabel = p[Keys.WIFI_QUALITY]?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_WIFI_QUALITY_LABEL,
            mobileQualityLabel = p[Keys.MOBILE_QUALITY]?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_MOBILE_QUALITY_LABEL,
            // Non-destructive migration: preserve any previously saved explicit download quality;
            // only unset/blank preferences default to "Ask every time".
            downloadQualityLabel = p[Keys.DOWNLOAD_QUALITY]?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_DOWNLOAD_QUALITY_LABEL,
            prefer60fpsWifi = p[Keys.PREFER_60FPS_WIFI] ?: AppConfig.DEFAULT_PREFER_60FPS_WIFI,
            prefer60fpsMobile = p[Keys.PREFER_60FPS_MOBILE] ?: AppConfig.DEFAULT_PREFER_60FPS_MOBILE,
            preferredCodec = p[Keys.PREFERRED_CODEC] ?: AppConfig.DEFAULT_PREFERRED_CODEC,
            wifiOnlyDownloads = p[Keys.WIFI_ONLY_DOWNLOADS] ?: AppConfig.DEFAULT_WIFI_ONLY_DOWNLOADS,
            hideShorts = p[Keys.HIDE_SHORTS] ?: AppConfig.DEFAULT_HIDE_SHORTS,
            sponsorBlockEnabled = p[Keys.SPONSORBLOCK_ENABLED] ?: AppConfig.DEFAULT_SPONSORBLOCK_ENABLED,
            sponsorBlockCategories = p[Keys.SPONSORBLOCK_CATEGORIES] ?: AppConfig.DEFAULT_SPONSORBLOCK_CATEGORIES,
            skipSilenceEnabled = p[Keys.SKIP_SILENCE] ?: AppConfig.DEFAULT_SKIP_SILENCE,
            loudnessNormEnabled = p[Keys.LOUDNESS_NORM] ?: AppConfig.DEFAULT_LOUDNESS_NORM,
            collectionViewMode = p[Keys.COLLECTION_VIEW_MODE]?.let { runCatching { CollectionViewMode.valueOf(it) }.getOrNull() }
                ?: if (AppConfig.DEFAULT_GRID_VIEW) CollectionViewMode.GRID else CollectionViewMode.LIST,
            downloadFolderUri = p[Keys.DOWNLOAD_FOLDER_URI],
            downloadFolderLabel = p[Keys.DOWNLOAD_FOLDER_LABEL] ?: "App Storage (Default)",
            countryCode = p[Keys.COUNTRY_CODE] ?: AppConfig.DEFAULT_COUNTRY_CODE,
            backgroundAudioMode = p[Keys.BACKGROUND_AUDIO_MODE] ?: AppConfig.DEFAULT_BACKGROUND_AUDIO_MODE,
            pipEnabled = p[Keys.PIP_ENABLED] ?: AppConfig.DEFAULT_PIP_ENABLED,
            pauseWatchHistory = p[Keys.PAUSE_WATCH_HISTORY] ?: false,
            sortPreferences = decodeSortMap(p[Keys.SORT_PREFERENCES].orEmpty()),
            pinnedDownloadedPlaylistIds = p[Keys.PINNED_DOWNLOADED_PLAYLIST_IDS] ?: emptySet(),
            defaultAudioMode = p[Keys.DEFAULT_AUDIO_MODE]?.let {
                runCatching { DefaultAudioMode.valueOf(it) }.getOrNull()
            } ?: DefaultAudioMode.ORIGINAL_AUDIO,
            groupIcons = decodeGroupIconMap(p[Keys.GROUP_ICONS].orEmpty()),
            rememberVideoPosition = p[Keys.REMEMBER_VIDEO_POSITION] ?: AppConfig.DEFAULT_REMEMBER_VIDEO_POSITION,
            subsFeedSortBackfillDone = p[Keys.SUBS_FEED_SORT_BACKFILL_DONE] ?: false,
            defaultPlaybackSpeed = (p[Keys.DEFAULT_PLAYBACK_SPEED] ?: AppConfig.DEFAULT_PLAYBACK_SPEED).coerceIn(0.5f, 2.0f),
            longPressBoostSpeed = (p[Keys.LONG_PRESS_BOOST_SPEED] ?: AppConfig.DEFAULT_LONG_PRESS_BOOST_SPEED).coerceIn(1.5f, 3.0f),
            defaultCaptionsMode = p[Keys.DEFAULT_CAPTIONS_MODE]?.let {
                runCatching { DefaultCaptionsMode.valueOf(it) }.getOrNull()
            } ?: DefaultCaptionsMode.OFF,
            captionTextSize = p[Keys.CAPTION_TEXT_SIZE]?.let {
                runCatching { CaptionTextSize.valueOf(it) }.getOrNull()
            } ?: CaptionTextSize.NORMAL,
            doubleTapSeekSeconds = (p[Keys.DOUBLE_TAP_SEEK_SECONDS] ?: AppConfig.DEFAULT_DOUBLE_TAP_SEEK_SECONDS).coerceIn(5, 30),
            defaultFullscreenResizeMode = p[Keys.DEFAULT_FULLSCREEN_RESIZE_MODE]?.let {
                runCatching { FullscreenResizeMode.valueOf(it) }.getOrNull()
            } ?: FullscreenResizeMode.FIT,
            autoplayNextVideo = p[Keys.AUTOPLAY_NEXT_VIDEO] ?: AppConfig.DEFAULT_AUTOPLAY_NEXT_VIDEO,
            defaultAudioDownloadQuality = p[Keys.DEFAULT_AUDIO_DOWNLOAD_QUALITY]?.takeIf { it.isNotBlank() }
                ?: AppConfig.DEFAULT_AUDIO_DOWNLOAD_QUALITY,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.lumenDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setWifiQuality(label: String) = context.lumenDataStore.edit { it[Keys.WIFI_QUALITY] = label }
    suspend fun setMobileQuality(label: String) = context.lumenDataStore.edit { it[Keys.MOBILE_QUALITY] = label }
    suspend fun setDownloadQuality(label: String) = context.lumenDataStore.edit { it[Keys.DOWNLOAD_QUALITY] = label }
    suspend fun setPrefer60fpsWifi(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.PREFER_60FPS_WIFI] = enabled }
    suspend fun setPrefer60fpsMobile(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.PREFER_60FPS_MOBILE] = enabled }
    suspend fun setPreferredCodec(codec: String) = context.lumenDataStore.edit { it[Keys.PREFERRED_CODEC] = codec }
    suspend fun setWifiOnlyDownloads(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = enabled }
    suspend fun setHideShorts(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.HIDE_SHORTS] = enabled }
    suspend fun setSponsorBlockEnabled(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.SPONSORBLOCK_ENABLED] = enabled }
    suspend fun setSponsorBlockCategories(categories: Set<String>) = context.lumenDataStore.edit { it[Keys.SPONSORBLOCK_CATEGORIES] = categories }
    suspend fun setSkipSilence(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.SKIP_SILENCE] = enabled }
    suspend fun setLoudnessNorm(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.LOUDNESS_NORM] = enabled }
    suspend fun setCollectionViewMode(mode: CollectionViewMode) = context.lumenDataStore.edit { it[Keys.COLLECTION_VIEW_MODE] = mode.name }
    suspend fun setCountryCode(code: String) = context.lumenDataStore.edit { it[Keys.COUNTRY_CODE] = code }
    suspend fun setBackgroundAudioMode(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.BACKGROUND_AUDIO_MODE] = enabled }
    suspend fun setPipEnabled(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.PIP_ENABLED] = enabled }
    suspend fun setPauseWatchHistory(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.PAUSE_WATCH_HISTORY] = enabled }
    suspend fun setRememberVideoPosition(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.REMEMBER_VIDEO_POSITION] = enabled }
    suspend fun setSubsFeedSortBackfillDone(done: Boolean) = context.lumenDataStore.edit { it[Keys.SUBS_FEED_SORT_BACKFILL_DONE] = done }
    suspend fun setDefaultPlaybackSpeed(speed: Float) = context.lumenDataStore.edit { it[Keys.DEFAULT_PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    suspend fun setLongPressBoostSpeed(speed: Float) = context.lumenDataStore.edit { it[Keys.LONG_PRESS_BOOST_SPEED] = speed.coerceIn(1.5f, 3.0f) }
    suspend fun setDefaultCaptionsMode(mode: DefaultCaptionsMode) = context.lumenDataStore.edit { it[Keys.DEFAULT_CAPTIONS_MODE] = mode.name }
    suspend fun setCaptionTextSize(size: CaptionTextSize) = context.lumenDataStore.edit { it[Keys.CAPTION_TEXT_SIZE] = size.name }
    suspend fun setDoubleTapSeekSeconds(seconds: Int) = context.lumenDataStore.edit { it[Keys.DOUBLE_TAP_SEEK_SECONDS] = seconds.coerceIn(5, 30) }
    suspend fun setDefaultFullscreenResizeMode(mode: FullscreenResizeMode) = context.lumenDataStore.edit { it[Keys.DEFAULT_FULLSCREEN_RESIZE_MODE] = mode.name }
    suspend fun setAutoplayNextVideo(enabled: Boolean) = context.lumenDataStore.edit { it[Keys.AUTOPLAY_NEXT_VIDEO] = enabled }
    suspend fun setDefaultAudioDownloadQuality(quality: String) = context.lumenDataStore.edit { it[Keys.DEFAULT_AUDIO_DOWNLOAD_QUALITY] = quality }

    /** Restores strictly playback, caption, and gesture defaults without touching user data or downloads. */
    suspend fun resetPlaybackDefaults() {
        context.lumenDataStore.edit {
            it[Keys.WIFI_QUALITY] = AppConfig.DEFAULT_WIFI_QUALITY_LABEL
            it[Keys.MOBILE_QUALITY] = AppConfig.DEFAULT_MOBILE_QUALITY_LABEL
            it[Keys.PREFER_60FPS_WIFI] = AppConfig.DEFAULT_PREFER_60FPS_WIFI
            it[Keys.PREFER_60FPS_MOBILE] = AppConfig.DEFAULT_PREFER_60FPS_MOBILE
            it[Keys.PREFERRED_CODEC] = AppConfig.DEFAULT_PREFERRED_CODEC
            it[Keys.DEFAULT_AUDIO_MODE] = DefaultAudioMode.ORIGINAL_AUDIO.name
            it[Keys.DEFAULT_PLAYBACK_SPEED] = AppConfig.DEFAULT_PLAYBACK_SPEED
            it[Keys.LONG_PRESS_BOOST_SPEED] = AppConfig.DEFAULT_LONG_PRESS_BOOST_SPEED
            it[Keys.DEFAULT_CAPTIONS_MODE] = DefaultCaptionsMode.OFF.name
            it[Keys.CAPTION_TEXT_SIZE] = CaptionTextSize.NORMAL.name
            it[Keys.DOUBLE_TAP_SEEK_SECONDS] = AppConfig.DEFAULT_DOUBLE_TAP_SEEK_SECONDS
            it[Keys.DEFAULT_FULLSCREEN_RESIZE_MODE] = FullscreenResizeMode.FIT.name
            it[Keys.AUTOPLAY_NEXT_VIDEO] = AppConfig.DEFAULT_AUTOPLAY_NEXT_VIDEO
            it[Keys.REMEMBER_VIDEO_POSITION] = AppConfig.DEFAULT_REMEMBER_VIDEO_POSITION
            it[Keys.BACKGROUND_AUDIO_MODE] = AppConfig.DEFAULT_BACKGROUND_AUDIO_MODE
            it[Keys.PIP_ENABLED] = AppConfig.DEFAULT_PIP_ENABLED
            it[Keys.SKIP_SILENCE] = AppConfig.DEFAULT_SKIP_SILENCE
            it[Keys.LOUDNESS_NORM] = AppConfig.DEFAULT_LOUDNESS_NORM
        }
    }

    suspend fun setSortPreference(viewKey: String, preference: SortPreference) {
        val normalized = if (viewKey == "subs_feed") {
            VideoSorter.canonicalSubscriptionSort(preference)
        } else {
            preference
        }
        context.lumenDataStore.edit { prefs ->
            val current = decodeSortMap(prefs[Keys.SORT_PREFERENCES].orEmpty()).toMutableMap()
            current[viewKey] = normalized
            prefs[Keys.SORT_PREFERENCES] = encodeSortMap(current)
        }
    }

    suspend fun setDownloadedPlaylistPinned(playlistId: String, pinned: Boolean) {
        context.lumenDataStore.edit { prefs ->
            val current = (prefs[Keys.PINNED_DOWNLOADED_PLAYLIST_IDS] ?: emptySet()).toMutableSet()
            if (pinned) current.add(playlistId) else current.remove(playlistId)
            prefs[Keys.PINNED_DOWNLOADED_PLAYLIST_IDS] = current
        }
    }

    suspend fun setDownloadFolder(uri: String?, label: String) {
        context.lumenDataStore.edit {
            if (uri == null) {
                it.remove(Keys.DOWNLOAD_FOLDER_URI)
            } else {
                it[Keys.DOWNLOAD_FOLDER_URI] = uri
            }
            it[Keys.DOWNLOAD_FOLDER_LABEL] = label
        }
    }

    suspend fun setDefaultAudioMode(mode: DefaultAudioMode) =
        context.lumenDataStore.edit { it[Keys.DEFAULT_AUDIO_MODE] = mode.name }

    suspend fun setGroupIcon(groupId: Long, icon: GroupIconKey) {
        context.lumenDataStore.edit { prefs ->
            val current = decodeGroupIconMap(prefs[Keys.GROUP_ICONS].orEmpty()).toMutableMap()
            current[groupId] = icon
            prefs[Keys.GROUP_ICONS] = encodeGroupIconMap(current)
        }
    }

    suspend fun removeGroupIcon(groupId: Long) {
        context.lumenDataStore.edit { prefs ->
            val current = decodeGroupIconMap(prefs[Keys.GROUP_ICONS].orEmpty()).toMutableMap()
            if (current.remove(groupId) != null) {
                prefs[Keys.GROUP_ICONS] = encodeGroupIconMap(current)
            }
        }
    }

    private fun encodeSortMap(map: Map<String, SortPreference>): String {
        val root = JSONObject()
        map.forEach { (k, v) ->
            root.put(
                k,
                JSONObject()
                    .put("option", v.option.name)
                    .put("ascending", v.ascending),
            )
        }
        return root.toString()
    }

    private fun decodeSortMap(raw: String): Map<String, SortPreference> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyMap()
        if (trimmed.startsWith("{")) {
            val parsedJson = runCatching {
                val root = JSONObject(trimmed)
                val out = mutableMapOf<String, SortPreference>()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.isBlank()) continue
                    val entry = root.optJSONObject(key) ?: continue
                    val opt = entry.optString("option").let {
                        runCatching { SortOption.valueOf(it) }.getOrNull()
                    } ?: continue
                    val asc = entry.optBoolean("ascending", false)
                    val pref = SortPreference(opt, asc)
                    out[key] = if (key == "subs_feed") {
                        VideoSorter.canonicalSubscriptionSort(pref)
                    } else {
                        pref
                    }
                }
                out
            }.getOrNull()
            if (parsedJson != null) return parsedJson
        }
        // Legacy fallback for previously saved `;`/`=`/`:` encoded strings
        val result = mutableMapOf<String, SortPreference>()
        trimmed.split(";").forEach { entry ->
            val keyVal = entry.split("=", limit = 2)
            if (keyVal.size == 2) {
                val parts = keyVal[1].split(":")
                val opt = parts.getOrNull(0)?.let { runCatching { SortOption.valueOf(it) }.getOrNull() }
                val asc = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false
                if (opt != null && keyVal[0].isNotBlank()) {
                    val pref = SortPreference(opt, asc)
                    result[keyVal[0]] = if (keyVal[0] == "subs_feed") {
                        VideoSorter.canonicalSubscriptionSort(pref)
                    } else {
                        pref
                    }
                }
            }
        }
        return result
    }

    private fun encodeGroupIconMap(map: Map<Long, GroupIconKey>): String {
        return map.entries.joinToString(";") { (k, v) -> "$k=${v.name}" }
    }

    private fun decodeGroupIconMap(raw: String): Map<Long, GroupIconKey> {
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<Long, GroupIconKey>()
        raw.split(";").forEach { entry ->
            val parts = entry.split("=")
            if (parts.size == 2) {
                val id = parts[0].toLongOrNull()
                val icon = runCatching { GroupIconKey.valueOf(parts[1]) }.getOrNull()
                if (id != null && icon != null) {
                    result[id] = icon
                }
            }
        }
        return result
    }
}
