package com.example.domain

import com.example.config.AppConfig

/**
 * Pure Kotlin policy helper for resume-position eligibility and byte-range chunk planning.
 */
object ResumePositionPolicy {
    fun eligibleResumeMs(
        lastPositionMs: Long,
        durationMs: Long,
        minPositionMs: Long = AppConfig.RESUME_MIN_POSITION_MS,
        endMarginMs: Long = AppConfig.RESUME_END_MARGIN_MS,
        maxRatio: Float = AppConfig.HISTORY_RESUME_COMPLETION_RATIO,
    ): Long {
        if (lastPositionMs < minPositionMs) return 0L
        if (durationMs > 0L) {
            if (lastPositionMs >= durationMs - endMarginMs) return 0L
            if (lastPositionMs.toFloat() / durationMs.toFloat() >= maxRatio) return 0L
        }
        return lastPositionMs
    }
}

data class DownloadChunkRange(
    val index: Int,
    val start: Long,
    val end: Long,
) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
}

object DownloadChunkPlanner {
    /**
     * Splits [contentLength] into non-overlapping inclusive byte ranges of [chunkSizeBytes].
     */
    fun planChunks(
        contentLength: Long,
        chunkSizeBytes: Long = AppConfig.DOWNLOAD_CHUNK_BYTES.toLong(),
    ): List<DownloadChunkRange> {
        if (contentLength <= 0L || chunkSizeBytes <= 0L) return emptyList()
        val chunks = mutableListOf<DownloadChunkRange>()
        var start = 0L
        var index = 0
        while (start < contentLength) {
            val end = (start + chunkSizeBytes - 1L).coerceAtMost(contentLength - 1L)
            chunks.add(DownloadChunkRange(index = index, start = start, end = end))
            start = end + 1L
            index++
        }
        return chunks
    }

    /**
     * Parses a Content-Range header such as "bytes 2097152-4194303/10485760" and validates that
     * its start byte strictly matches [expectedStart].
     */
    fun parseAndValidateContentRangeStart(
        contentRangeHeader: String?,
        expectedStart: Long,
    ): Long? {
        if (contentRangeHeader.isNullOrBlank()) return null
        val match = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)
            .find(contentRangeHeader.trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        if (start != expectedStart || end < start) return null
        return start
    }
}
