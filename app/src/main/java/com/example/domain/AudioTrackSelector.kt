package com.example.domain

import com.example.model.AudioTrackKind
import com.example.model.AudioTrackOption
import com.example.model.DefaultAudioMode
import org.schabi.newpipe.extractor.stream.AudioTrackType
import java.util.Locale

/**
 * Shared pure-Kotlin audio track classification, selection, deduplication, and cache-key helper
 * used consistently across NewPipe extraction, ExoPlayer streaming, retry recovery, downloads,
 * and the in-player Audio Track picker.
 */
object AudioTrackSelector {

    private val SANITIZE_REGEX = Regex("[^a-zA-Z0-9_-]+")

    fun mapTrackKind(
        rawType: AudioTrackType?,
        trackName: String?,
        trackId: String?,
    ): AudioTrackKind {
        val combined = "${trackName.orEmpty()} ${trackId.orEmpty()}".lowercase(Locale.US)
        val hasAutoDubHint = combined.contains("auto") &&
            (combined.contains("dub") || combined.contains("generated"))

        return when (rawType) {
            AudioTrackType.ORIGINAL -> AudioTrackKind.ORIGINAL
            AudioTrackType.DUBBED -> if (hasAutoDubHint) AudioTrackKind.DUBBED_AUTO else AudioTrackKind.DUBBED
            AudioTrackType.DESCRIPTIVE -> AudioTrackKind.DESCRIPTIVE
            AudioTrackType.SECONDARY -> when {
                combined.contains("descriptive") -> AudioTrackKind.DESCRIPTIVE
                hasAutoDubHint -> AudioTrackKind.DUBBED_AUTO
                combined.contains("dubbed") -> AudioTrackKind.DUBBED
                combined.contains("original") -> AudioTrackKind.ORIGINAL
                else -> AudioTrackKind.UNKNOWN
            }
            null -> when {
                combined.contains("descriptive") -> AudioTrackKind.DESCRIPTIVE
                hasAutoDubHint -> AudioTrackKind.DUBBED_AUTO
                combined.contains("dubbed") -> AudioTrackKind.DUBBED
                combined.contains("original") -> AudioTrackKind.ORIGINAL
                else -> AudioTrackKind.UNKNOWN
            }
        }
    }

    /**
     * Produces a safe, deterministic SimpleCache key suffix distinguishing multi-language tracks
     * served under the same YouTube itag. Falls back to "default" when untagged.
     */
    fun sanitizeCacheDiscriminator(
        trackId: String,
        localeCode: String,
        trackKind: AudioTrackKind,
    ): String {
        val raw = when {
            trackId.isNotBlank() -> "${trackId}_${trackKind.name.lowercase(Locale.US)}"
            localeCode.isNotBlank() -> "${localeCode}_${trackKind.name.lowercase(Locale.US)}"
            trackKind != AudioTrackKind.UNKNOWN -> trackKind.name.lowercase(Locale.US)
            else -> return "default"
        }
        val cleaned = raw
            .replace(SANITIZE_REGEX, "_")
            .trim('_')
            .lowercase(Locale.US)
            .take(48)
        return cleaned.ifBlank { "default" }
    }

    fun isAacOrMp4Compatible(track: AudioTrackOption): Boolean {
        val c = track.codec.lowercase(Locale.US)
        val m = track.mimeType.lowercase(Locale.US)
        return c.contains("mp4a") || c.contains("aac") || m.contains("mp4") || m.contains("m4a")
    }

    private fun isOpusOrAac(track: AudioTrackOption): Boolean {
        val c = track.codec.lowercase(Locale.US)
        val m = track.mimeType.lowercase(Locale.US)
        return c.contains("opus") || c.contains("mp4a") || c.contains("aac") || m.contains("webm") || m.contains("mp4")
    }

    private fun hasOriginalHint(track: AudioTrackOption): Boolean {
        if (track.trackKind == AudioTrackKind.DUBBED ||
            track.trackKind == AudioTrackKind.DUBBED_AUTO ||
            track.trackKind == AudioTrackKind.DESCRIPTIVE
        ) {
            return false
        }
        val combined = "${track.trackName} ${track.trackId} ${track.label}".lowercase(Locale.US)
        return combined.contains("original") &&
            !combined.contains("dubbed") &&
            !combined.contains("descriptive")
    }

    private fun localeMatches(trackLocale: String, deviceLanguageTag: String): Boolean {
        val tNorm = trackLocale.trim().replace('_', '-').lowercase(Locale.US)
        val dNorm = deviceLanguageTag.trim().replace('_', '-').lowercase(Locale.US)
        if (tNorm.isBlank() || dNorm.isBlank()) return false
        if (tNorm == dNorm) return true
        val tBase = tNorm.substringBefore('-')
        val dBase = dNorm.substringBefore('-')
        return tBase.isNotBlank() && tBase == dBase
    }

    private fun localeExactMatch(trackLocale: String, deviceLanguageTag: String): Boolean {
        val tNorm = trackLocale.trim().replace('_', '-').lowercase(Locale.US)
        val dNorm = deviceLanguageTag.trim().replace('_', '-').lowercase(Locale.US)
        return tNorm.isNotBlank() && tNorm == dNorm
    }

    /**
     * Picks the best track from [candidates] based on codec compatibility and bitrate.
     */
    private fun pickBestQuality(
        candidates: List<AudioTrackOption>,
        preferOpusOrAac: Boolean,
        deviceLanguageTag: String = "",
    ): AudioTrackOption? {
        if (candidates.isEmpty()) return null
        return candidates.maxWithOrNull(
            compareBy<AudioTrackOption> {
                if (deviceLanguageTag.isNotBlank() && localeExactMatch(it.localeCode, deviceLanguageTag)) 1 else 0
            }.thenBy {
                if (preferOpusOrAac && isOpusOrAac(it)) 1 else 0
            }.thenBy {
                it.bitrateKbps
            },
        )
    }

    /**
     * Selects the default audio track strictly following Lumen's rules:
     *
     * When [mode] is [DefaultAudioMode.ORIGINAL_AUDIO]:
     * 1. Explicit [AudioTrackKind.ORIGINAL]
     * 2. Track name/ID/label contains "original" (strictly excluding DUBBED/DUBBED_AUTO/DESCRIPTIVE)
     * 3. Untagged / non-dubbed ([AudioTrackKind.UNKNOWN]) at highest quality (never matching device locale)
     * 4. Last resort (any remaining track)
     *
     * When [mode] is [DefaultAudioMode.DEVICE_LANGUAGE]:
     * 1. Matching device-locale human [AudioTrackKind.DUBBED]
     * 2. Matching device-locale [AudioTrackKind.DUBBED_AUTO]
     * 3. Fallback to [DefaultAudioMode.ORIGINAL_AUDIO] priority
     *
     * When [requireAacOrMp4] is true (e.g. MediaMuxer MP4 downloads or H.264/MP4 retry fallback),
     * restricts selection to AAC/MP4-compatible tracks if any exist; otherwise falls back safely.
     */
    fun selectDefaultTrack(
        tracks: List<AudioTrackOption>,
        mode: DefaultAudioMode = DefaultAudioMode.ORIGINAL_AUDIO,
        deviceLanguageTag: String = Locale.getDefault().toLanguageTag(),
        requireAacOrMp4: Boolean = false,
        preferOpusOrAac: Boolean = true,
    ): AudioTrackOption? {
        if (tracks.isEmpty()) return null

        val pool = if (requireAacOrMp4) {
            val aac = tracks.filter(::isAacOrMp4Compatible)
            aac.ifEmpty { tracks }
        } else {
            tracks
        }

        if (mode == DefaultAudioMode.DEVICE_LANGUAGE) {
            val matchingHumanDub = pool.filter {
                it.trackKind == AudioTrackKind.DUBBED && localeMatches(it.localeCode, deviceLanguageTag)
            }
            pickBestQuality(matchingHumanDub, preferOpusOrAac, deviceLanguageTag)?.let { return it }

            val matchingAutoDub = pool.filter {
                it.trackKind == AudioTrackKind.DUBBED_AUTO && localeMatches(it.localeCode, deviceLanguageTag)
            }
            pickBestQuality(matchingAutoDub, preferOpusOrAac, deviceLanguageTag)?.let { return it }
        }

        return selectOriginalPriority(pool, preferOpusOrAac)
    }

    private fun selectOriginalPriority(
        pool: List<AudioTrackOption>,
        preferOpusOrAac: Boolean,
    ): AudioTrackOption? {
        // 1. Explicit AudioTrackType.ORIGINAL
        val explicitOriginal = pool.filter { it.trackKind == AudioTrackKind.ORIGINAL }
        pickBestQuality(explicitOriginal, preferOpusOrAac)?.let { return it }

        // 2. Name/ID contains "original" (excluding DUBBED, DUBBED_AUTO, DESCRIPTIVE)
        val hintedOriginal = pool.filter(::hasOriginalHint)
        pickBestQuality(hintedOriginal, preferOpusOrAac)?.let { return it }

        // 3. Untagged / non-dubbed (strictly ignoring device locale)
        val untaggedNonDubbed = pool.filter { it.trackKind == AudioTrackKind.UNKNOWN }
        pickBestQuality(untaggedNonDubbed, preferOpusOrAac)?.let { return it }

        // 4. Last resort
        return pickBestQuality(pool, preferOpusOrAac)
    }

    /**
     * Deduplicates audio streams into one best-bitrate entry per distinct track identity
     * (track ID when available, otherwise normalized locale + kind + display label),
     * sorted with Original first, then Dubbed, Auto-dubbed, Untagged, and Descriptive.
     */
    fun deduplicateTracks(tracks: List<AudioTrackOption>): List<AudioTrackOption> {
        if (tracks.isEmpty()) return emptyList()
        val grouped = tracks.groupBy { track ->
            val keyBase = when {
                track.trackId.isNotBlank() -> track.trackId.trim().lowercase(Locale.US)
                track.localeCode.isNotBlank() -> track.localeCode.trim().replace('_', '-').lowercase(Locale.US)
                else -> track.label.trim().lowercase(Locale.US)
            }
            "${keyBase}__${track.trackKind.name}"
        }
        return grouped.values
            .mapNotNull { group -> pickBestQuality(group, preferOpusOrAac = true) }
            .sortedWith(
                compareBy<AudioTrackOption> { kindSortOrder(it.trackKind) }
                    .thenBy { it.label.lowercase(Locale.US) }
                    .thenByDescending { it.bitrateKbps },
            )
    }

    private fun kindSortOrder(kind: AudioTrackKind): Int = when (kind) {
        AudioTrackKind.ORIGINAL -> 0
        AudioTrackKind.UNKNOWN -> 1
        AudioTrackKind.DUBBED -> 2
        AudioTrackKind.DUBBED_AUTO -> 3
        AudioTrackKind.DESCRIPTIVE -> 4
    }
}
