package com.example

import com.example.util.DateTimeFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class DateTimeFormattersTest {

    private val utc = ZoneOffset.UTC

    @Test
    fun `formatDate and formatTimestamp strictly use dd-MM-yyyy and 24-hour HH-mm-ss`() {
        val odt = OffsetDateTime.of(2026, 12, 23, 17, 4, 9, 0, utc)
        val epoch = odt.toInstant().toEpochMilli()

        assertEquals("23/12/2026", DateTimeFormatters.formatDate(epoch, utc))
        assertEquals("23/12/2026 17:04:09", DateTimeFormatters.formatTimestamp(epoch, utc))
        assertEquals("23-12-2026", DateTimeFormatters.formatBackupFileDate(epoch, utc))
    }

    @Test
    fun `parseUploadDateDisplay prefers OffsetDateTime and shows time only when non-midnight`() {
        val midnight = OffsetDateTime.of(2026, 12, 23, 0, 0, 0, 0, utc)
        val midnightRes = DateTimeFormatters.parseUploadDateDisplay(midnight, "Dec 23, 2026", utc)
        assertEquals("23/12/2026", midnightRes.shortDisplay)
        assertEquals("23/12/2026", midnightRes.detailDisplay)
        assertTrue(midnightRes.epochMs > 0L)

        val nonMidnight = OffsetDateTime.of(2026, 12, 23, 15, 30, 45, 0, utc)
        val detailRes = DateTimeFormatters.parseUploadDateDisplay(nonMidnight, null, utc)
        assertEquals("23/12/2026", detailRes.shortDisplay)
        assertEquals("23/12/2026 15:30:45", detailRes.detailDisplay)
    }

    @Test
    fun `parseUploadDateDisplay parses ISO strings without leaking T00-00-00Z`() {
        val isoMidnight = DateTimeFormatters.parseUploadDateDisplay(null, "2026-07-04T00:00:00Z", utc)
        assertEquals("04/07/2026", isoMidnight.shortDisplay)
        assertEquals("04/07/2026", isoMidnight.detailDisplay)
        assertFalse(isoMidnight.shortDisplay.contains("T00:00:00"))

        val isoTime = DateTimeFormatters.parseUploadDateDisplay(null, "2026-07-04T19:15:02Z", utc)
        assertEquals("04/07/2026", isoTime.shortDisplay)
        assertEquals("04/07/2026 19:15:02", isoTime.detailDisplay)
    }

    @Test
    fun `parseUploadDateDisplay converts English and US textual dates to dd-MM-yyyy`() {
        val usLong = DateTimeFormatters.parseUploadDateDisplay(null, "Dec 23, 2026", utc)
        assertEquals("23/12/2026", usLong.shortDisplay)

        val ukLong = DateTimeFormatters.parseUploadDateDisplay(null, "4 Jul 2026", utc)
        assertEquals("04/07/2026", ukLong.shortDisplay)

        val prefixed = DateTimeFormatters.parseUploadDateDisplay(null, "Streamed live on Jan 9, 2026", utc)
        assertEquals("09/01/2026", prefixed.shortDisplay)

        val isoDate = DateTimeFormatters.parseUploadDateDisplay(null, "2026-01-05", utc)
        assertEquals("05/01/2026", isoDate.shortDisplay)
    }

    @Test
    fun `parseUploadDateDisplay preserves relative dates and handles null or invalid literals`() {
        val rel = DateTimeFormatters.parseUploadDateDisplay(null, "3 days ago", utc)
        assertEquals("3 days ago", rel.shortDisplay)
        assertEquals("3 days ago", rel.detailDisplay)

        assertEquals("", DateTimeFormatters.parseUploadDateDisplay(null, null, utc).shortDisplay)
        assertEquals("", DateTimeFormatters.parseUploadDateDisplay(null, "   ", utc).shortDisplay)
        assertEquals("", DateTimeFormatters.parseUploadDateDisplay(null, "null", utc).shortDisplay)
        assertEquals("", DateTimeFormatters.formatDate(0L, utc))
    }

    @Test
    fun `parseRelativeUploadEpochMs anchors numeric and non-numeric phrases strictly to fetchedAt`() {
        val anchor = OffsetDateTime.of(2026, 12, 24, 12, 0, 0, 0, utc).toInstant().toEpochMilli()
        val minute = 60_000L
        val hour = 3_600_000L
        val day = 86_400_000L

        assertEquals(anchor, DateTimeFormatters.parseRelativeUploadEpochMs("just now", anchor, utc))
        assertEquals(anchor - day, DateTimeFormatters.parseRelativeUploadEpochMs("yesterday", anchor, utc))
        assertEquals(anchor - minute, DateTimeFormatters.parseRelativeUploadEpochMs("a minute ago", anchor, utc))
        assertEquals(anchor - hour, DateTimeFormatters.parseRelativeUploadEpochMs("an hour ago", anchor, utc))
        assertEquals(anchor - day, DateTimeFormatters.parseRelativeUploadEpochMs("a day ago", anchor, utc))
        assertEquals(anchor - 7L * day, DateTimeFormatters.parseRelativeUploadEpochMs("a week ago", anchor, utc))
        assertEquals(anchor - 30L * day, DateTimeFormatters.parseRelativeUploadEpochMs("a month ago", anchor, utc))
        assertEquals(anchor - 365L * day, DateTimeFormatters.parseRelativeUploadEpochMs("a year ago", anchor, utc))

        assertEquals(anchor - 5L * minute, DateTimeFormatters.parseRelativeUploadEpochMs("5 minutes ago", anchor, utc))
        assertEquals(anchor - 2L * hour, DateTimeFormatters.parseRelativeUploadEpochMs("2 hours ago", anchor, utc))
        assertEquals(anchor - 3L * day, DateTimeFormatters.parseRelativeUploadEpochMs("3 days ago", anchor, utc))
        assertEquals(anchor - 7L * day, DateTimeFormatters.parseRelativeUploadEpochMs("1 week ago", anchor, utc))
        assertEquals(anchor - 60L * day, DateTimeFormatters.parseRelativeUploadEpochMs("2 months ago", anchor, utc))
        assertEquals(anchor - 365L * day, DateTimeFormatters.parseRelativeUploadEpochMs("1 year ago", anchor, utc))

        assertEquals(anchor - 4L * hour, DateTimeFormatters.parseRelativeUploadEpochMs("Streamed 4 hours ago", anchor, utc))
        assertEquals(anchor - 2L * day, DateTimeFormatters.parseRelativeUploadEpochMs("Premiered 2 days ago", anchor, utc))

        // Returns 0L when anchor is missing (<= 0L)
        assertEquals(0L, DateTimeFormatters.parseRelativeUploadEpochMs("2 hours ago", 0L, utc))

        // Verify parseUploadDateDisplay uses provided referenceEpochMs
        val parsed = DateTimeFormatters.parseUploadDateDisplay(null, "3 days ago", utc, referenceEpochMs = anchor)
        assertEquals(anchor - 3L * day, parsed.epochMs)
        assertEquals("3 days ago", parsed.shortDisplay)
    }

    @Test
    fun `formatSubscriptionCardDate enforces rolling 24-48h Yesterday window and dd-MM-yyyy at 7 days`() {
        val now = OffsetDateTime.of(2026, 12, 24, 12, 0, 0, 0, utc).toInstant().toEpochMilli()
        val min = 60_000L
        val hr = 3_600_000L
        val day = 86_400_000L

        assertEquals("Unknown date", DateTimeFormatters.formatSubscriptionCardDate(0L, now, utc))
        assertEquals("Unknown date", DateTimeFormatters.formatSubscriptionCardDate(-100L, now, utc))
        assertEquals("Just now", DateTimeFormatters.formatSubscriptionCardDate(now - 20_000L, now, utc))
        assertEquals("14 min ago", DateTimeFormatters.formatSubscriptionCardDate(now - 14 * min, now, utc))
        assertEquals("1 hour ago", DateTimeFormatters.formatSubscriptionCardDate(now - 1 * hr, now, utc))
        assertEquals("4 hours ago", DateTimeFormatters.formatSubscriptionCardDate(now - 4 * hr, now, utc))
        assertEquals("23 hours ago", DateTimeFormatters.formatSubscriptionCardDate(now - 23 * hr - 30 * min, now, utc))
        assertEquals("Yesterday", DateTimeFormatters.formatSubscriptionCardDate(now - 24 * hr, now, utc))
        assertEquals("Yesterday", DateTimeFormatters.formatSubscriptionCardDate(now - 47 * hr, now, utc))
        assertEquals("2 days ago", DateTimeFormatters.formatSubscriptionCardDate(now - 48 * hr, now, utc))
        assertEquals("6 days ago", DateTimeFormatters.formatSubscriptionCardDate(now - 6 * day - hr, now, utc))
        assertEquals("17/12/2026", DateTimeFormatters.formatSubscriptionCardDate(now - 7 * day, now, utc))
    }

    @Test
    fun `parseUploadDateDisplay handles approximate dates and clamps future skew`() {
        val anchor = OffsetDateTime.of(2026, 12, 24, 12, 0, 0, 0, utc).toInstant().toEpochMilli()
        val approxOdt = OffsetDateTime.of(2026, 12, 23, 0, 0, 0, 0, utc)

        // When approximate and textual relative string exists, prefer textual anchored to fetchedAt
        val withText = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = approxOdt,
            textualUploadDate = "2 hours ago",
            zoneId = utc,
            referenceEpochMs = anchor,
            isApproximation = true,
        )
        assertEquals(anchor - 2L * 3_600_000L, withText.epochMs)

        // When approximate and textual is blank/unparseable, fall back to approximate OffsetDateTime instead of 0L
        val fallback = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = approxOdt,
            textualUploadDate = "",
            zoneId = utc,
            referenceEpochMs = anchor,
            isApproximation = true,
        )
        assertEquals(approxOdt.toInstant().toEpochMilli(), fallback.epochMs)

        // Exact date beats textual string
        val exact = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = approxOdt,
            textualUploadDate = "2 hours ago",
            zoneId = utc,
            referenceEpochMs = anchor,
            isApproximation = false,
        )
        assertEquals(approxOdt.toInstant().toEpochMilli(), exact.epochMs)

        // Future skew (> referenceEpochMs + 5 min) is clamped
        val futureOdt = OffsetDateTime.of(2026, 12, 25, 12, 0, 0, 0, utc)
        val clamped = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = futureOdt,
            textualUploadDate = null,
            zoneId = utc,
            referenceEpochMs = anchor,
            isApproximation = false,
        )
        assertTrue(clamped.epochMs <= anchor)
    }
}
