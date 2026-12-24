package com.example.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

data class UploadDateResult(
    val shortDisplay: String = "",
    val detailDisplay: String = "",
    val epochMs: Long = 0L,
)

/**
 * Centralized java.time date & time formatting utility for Lumen (desugar_jdk_libs_nio compatible).
 *
 * Conventions:
 * - Dates strictly: dd/MM/yyyy (e.g., 23/12/2026)
 * - Timestamps strictly: dd/MM/yyyy HH:mm:ss (24-hour clock)
 * - Backup filenames strictly: dd-MM-yyyy
 */
object DateTimeFormatters {

    val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH)
    val TIMESTAMP_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH)
    val BACKUP_FILE_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)

    private val ABSOLUTE_DATE_PARSERS: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d, yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMMM yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.ENGLISH),
    )

    private val ABSOLUTE_DATETIME_PREFIX_REGEX = Regex(
        """^\s*(?:streamed live on|premiered|published|uploaded|started streaming on|live on)?\s*(.+?)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val RELATIVE_HINT_REGEX = Regex(
        """\b(?:ago|just now|today|yesterday|seconds?|minutes?|hours?|days?|weeks?|months?|years?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val INVALID_LITERALS = setOf("null", "undefined", "n/a", "none")

    fun formatDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (epochMs <= 0L) return ""
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(DATE_FORMATTER)
    }

    fun formatTimestamp(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (epochMs <= 0L) return ""
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(TIMESTAMP_FORMATTER)
    }

    fun formatNowTimestamp(zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.now().atZone(zoneId).format(TIMESTAMP_FORMATTER)
    }

    fun formatBackupFileDate(
        epochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(BACKUP_FILE_DATE_FORMATTER)
    }

    fun formatOffsetDateTimeDate(
        odt: OffsetDateTime,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return odt.atZoneSameInstant(zoneId).format(DATE_FORMATTER)
    }

    fun formatOffsetDateTimeDetail(
        odt: OffsetDateTime,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val zoned = odt.atZoneSameInstant(zoneId)
        val isMidnight = odt.toLocalTime() == LocalTime.MIDNIGHT &&
            zoned.toLocalTime() == LocalTime.MIDNIGHT
        return if (isMidnight) {
            zoned.format(DATE_FORMATTER)
        } else {
            zoned.format(TIMESTAMP_FORMATTER)
        }
    }

    private val RELATIVE_NUMBERED_REGEX = Regex(
        """\b(\d+)\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?|days?|weeks?|months?|years?)\s*ago\b""",
        RegexOption.IGNORE_CASE,
    )

    private val RELATIVE_ARTICLE_REGEX = Regex(
        """\b(?:a|an)\s+(second|minute|hour|day|week|month|year)\s+ago\b""",
        RegexOption.IGNORE_CASE,
    )

    private const val FUTURE_SKEW_TOLERANCE_MS: Long = 5L * 60_000L
    private const val MINUTE_MS: Long = 60_000L
    private const val HOUR_MS: Long = 3_600_000L
    private const val DAY_MS: Long = 86_400_000L

    /**
     * Parses YouTube upload date from NewPipe's OffsetDateTime + textualUploadDate safely.
     *
     * Precedence:
     * 1. Structured `offsetDateTime` when present AND `!isApproximation`.
     * 2. When `offsetDateTime == null` or `isApproximation == true`, parse `textualUploadDate`
     *    (relative English phrases anchored strictly to [referenceEpochMs], then ISO/calendar formats).
     * 3. If `isApproximation == true` and `textualUploadDate` is missing/unparseable, fall back to
     *    `offsetDateTime` rather than returning 0L ("Unknown date").
     * 4. Clamp any future-skewed timestamp > referenceEpochMs + 5 min down to referenceEpochMs.
     */
    fun parseUploadDateDisplay(
        offsetDateTime: OffsetDateTime?,
        textualUploadDate: String?,
        zoneId: ZoneId = ZoneId.systemDefault(),
        referenceEpochMs: Long = System.currentTimeMillis(),
        isApproximation: Boolean = false,
    ): UploadDateResult {
        val clampFuture: (Long) -> Long = { rawEpoch ->
            if (rawEpoch <= 0L) 0L
            else if (referenceEpochMs > 0L && rawEpoch > referenceEpochMs + FUTURE_SKEW_TOLERANCE_MS) referenceEpochMs
            else rawEpoch
        }

        // 1. Exact structured OffsetDateTime wins immediately
        if (offsetDateTime != null && !isApproximation) {
            val zoned = offsetDateTime.atZoneSameInstant(zoneId)
            val short = zoned.format(DATE_FORMATTER)
            val detail = formatOffsetDateTimeDetail(offsetDateTime, zoneId)
            val epoch = clampFuture(offsetDateTime.toInstant().toEpochMilli())
            return UploadDateResult(shortDisplay = short, detailDisplay = detail, epochMs = epoch)
        }

        val cleaned = sanitizeRawDateText(textualUploadDate)

        // 2. Parse textualUploadDate (relative phrases anchored to referenceEpochMs, or ISO/calendar dates)
        if (cleaned.isNotEmpty()) {
            // Try ISO OffsetDateTime / ZonedDateTime / Instant (e.g. 2026-12-23T14:30:00Z)
            parseIsoDateTimeOrNull(cleaned, zoneId)?.let { zoned ->
                val short = zoned.format(DATE_FORMATTER)
                val isMidnight = cleaned.contains("T00:00:00", ignoreCase = true) ||
                    zoned.toLocalTime() == LocalTime.MIDNIGHT
                val detail = if (isMidnight) short else zoned.format(TIMESTAMP_FORMATTER)
                return UploadDateResult(
                    shortDisplay = short,
                    detailDisplay = detail,
                    epochMs = clampFuture(zoned.toInstant().toEpochMilli()),
                )
            }

            // Relative phrases ("2 hours ago", "Streamed 3 hours ago", "Yesterday", "a week ago")
            if (RELATIVE_HINT_REGEX.containsMatchIn(cleaned)) {
                val relativeEpoch = clampFuture(parseRelativeUploadEpochMs(cleaned, referenceEpochMs, zoneId))
                if (relativeEpoch > 0L) {
                    return UploadDateResult(
                        shortDisplay = cleaned,
                        detailDisplay = cleaned,
                        epochMs = relativeEpoch,
                    )
                }
            }

            // Explicit calendar formats (dd/MM/yyyy, ISO local date, MMM d, yyyy, d MMM yyyy, etc.)
            val coreCandidate = ABSOLUTE_DATE_PARSERS.firstNotNullOfOrNull { parser ->
                val extracted = extractDateCandidate(cleaned)
                runCatching { LocalDate.parse(extracted, parser) }.getOrNull()
            } ?: parseIsoLocalDatePrefixOrNull(cleaned)

            if (coreCandidate != null) {
                val formatted = coreCandidate.format(DATE_FORMATTER)
                val epoch = clampFuture(coreCandidate.atStartOfDay(zoneId).toInstant().toEpochMilli())
                return UploadDateResult(shortDisplay = formatted, detailDisplay = formatted, epochMs = epoch)
            }
        }

        // 3. Safeguard: if uploadDate existed as an approximation and text was missing/unparseable,
        //    use the approximate OffsetDateTime instead of degrading to 0L ("Unknown date").
        if (offsetDateTime != null) {
            val zoned = offsetDateTime.atZoneSameInstant(zoneId)
            val short = zoned.format(DATE_FORMATTER)
            val detail = formatOffsetDateTimeDetail(offsetDateTime, zoneId)
            val epoch = clampFuture(offsetDateTime.toInstant().toEpochMilli())
            return UploadDateResult(shortDisplay = short, detailDisplay = detail, epochMs = epoch)
        }

        if (cleaned.isEmpty()) return UploadDateResult()

        // Fallback: strip any raw ISO timestamp suffix like T00:00:00Z if still present
        val stripped = cleaned
            .replace(Regex("""T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?""", RegexOption.IGNORE_CASE), "")
            .trim()
        return UploadDateResult(shortDisplay = stripped, detailDisplay = stripped, epochMs = 0L)
    }

    /**
     * Single-source Subscriptions card label derived strictly from numeric [uploadEpochMs]:
     * - <= 0L            -> "Unknown date"
     * - < 60 min         -> "Just now" / "X min ago"
     * - 1..23 hours      -> "1 hour ago" / "X hours ago"
     * - rolling 24..48 h -> "Yesterday"
     * - 2..6 days        -> "X days ago"
     * - >= 7 days        -> dd/MM/yyyy
     */
    fun formatSubscriptionCardDate(
        uploadEpochMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (uploadEpochMs <= 0L) return "Unknown date"
        val ageMs = (nowMs - uploadEpochMs).coerceAtLeast(0L)
        return when {
            ageMs < MINUTE_MS -> "Just now"
            ageMs < HOUR_MS -> {
                val mins = (ageMs / MINUTE_MS).coerceAtLeast(1L)
                "$mins min ago"
            }
            ageMs < 24L * HOUR_MS -> {
                val hours = (ageMs / HOUR_MS).coerceAtLeast(1L)
                if (hours == 1L) "1 hour ago" else "$hours hours ago"
            }
            ageMs < 48L * HOUR_MS -> "Yesterday"
            ageMs < 7L * DAY_MS -> {
                val days = (ageMs / DAY_MS).coerceAtLeast(2L)
                "$days days ago"
            }
            else -> formatDate(uploadEpochMs, zoneId)
        }
    }

    /**
     * Converts relative English upload strings into a comparable epoch timestamp anchored
     * strictly to [referenceEpochMs]. Returns 0L when missing, unparseable, or non-positive anchor.
     */
    fun parseRelativeUploadEpochMs(
        rawText: String?,
        referenceEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        if (referenceEpochMs <= 0L) return 0L
        val cleaned = sanitizeRawDateText(rawText)
        if (cleaned.isEmpty()) return 0L

        val stripped = cleaned
            .replace(
                Regex("""^\s*(?:streamed live|streamed|premiered|published|uploaded|started streaming|aired)\s+""", RegexOption.IGNORE_CASE),
                "",
            )
            .trim()
            .lowercase(Locale.ENGLISH)

        if (stripped == "just now" || stripped.contains("just now")) {
            return referenceEpochMs
        }
        if (stripped == "today" || stripped.startsWith("today ")) {
            return referenceEpochMs
        }
        if (stripped == "yesterday" || stripped.startsWith("yesterday ")) {
            val yesterdayStart = Instant.ofEpochMilli(referenceEpochMs)
                .atZone(zoneId)
                .minusDays(1)
                .toInstant()
                .toEpochMilli()
            return yesterdayStart.coerceAtLeast(1L)
        }

        RELATIVE_NUMBERED_REGEX.find(stripped)?.let { match ->
            val count = match.groupValues[1].toLongOrNull() ?: return 0L
            val unitMs = unitDurationMs(match.groupValues[2]) ?: return 0L
            return (referenceEpochMs - count * unitMs).coerceAtLeast(1L)
        }

        RELATIVE_ARTICLE_REGEX.find(stripped)?.let { match ->
            val unitMs = unitDurationMs(match.groupValues[1]) ?: return 0L
            return (referenceEpochMs - unitMs).coerceAtLeast(1L)
        }

        return 0L
    }

    private fun unitDurationMs(unitToken: String): Long? = when (unitToken.lowercase(Locale.ENGLISH)) {
        "second", "seconds", "sec", "secs" -> 1_000L
        "minute", "minutes", "min", "mins" -> 60_000L
        "hour", "hours", "hr", "hrs" -> 3_600_000L
        "day", "days" -> 86_400_000L
        "week", "weeks" -> 7L * 86_400_000L
        "month", "months" -> 30L * 86_400_000L
        "year", "years" -> 365L * 86_400_000L
        else -> null
    }

    /**
     * Defensive helper for UI rows that may receive cached Room uploadDateText strings.
     */
    fun formatDisplayDate(
        rawText: String?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = parseUploadDateDisplay(offsetDateTime = null, textualUploadDate = rawText, zoneId = zoneId).shortDisplay

    private fun sanitizeRawDateText(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.lowercase(Locale.ENGLISH) in INVALID_LITERALS) return ""
        return trimmed
    }

    private fun extractDateCandidate(raw: String): String {
        val strippedPrefix = raw.replace(
            Regex("""^(?:streamed live on|premiered on|premiered|published on|published|uploaded on|uploaded|started streaming on|live on)\s+""", RegexOption.IGNORE_CASE),
            "",
        ).trim()
        return strippedPrefix.trimEnd('.')
    }

    private fun parseIsoDateTimeOrNull(raw: String, zoneId: ZoneId): ZonedDateTime? {
        runCatching { return OffsetDateTime.parse(raw).atZoneSameInstant(zoneId) }
        runCatching { return ZonedDateTime.parse(raw).withZoneSameInstant(zoneId) }
        runCatching { return Instant.parse(raw).atZone(zoneId) }
        runCatching {
            val ldt = LocalDateTime.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            return ldt.atZone(zoneId)
        }
        return null
    }

    private fun parseIsoLocalDatePrefixOrNull(raw: String): LocalDate? {
        val match = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""").find(raw) ?: return null
        return runCatching { LocalDate.parse(match.value, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
    }
}
