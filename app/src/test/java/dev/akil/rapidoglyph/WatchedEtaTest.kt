package dev.akil.rapidoglyph

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchedEtaTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val posted = millis("2026-12-04T04:03:02Z")
    private val dropOff = millis("2026-12-04T04:25:00Z")
    private fun millis(utc: String) = Instant.parse(utc).toEpochMilli()

    private fun read(
        title: String,
        fallback: Boolean = false,
        now: Long = posted,
        whenMillis: Long = 0,
        promoted: Boolean = false,
        progress: Boolean = false,
        ongoing: Boolean = false,
        isRapido: Boolean = false,
        short: String? = null,
    ) = resolveWatchedDeadline(listOf(title), listOf(title), short, whenMillis, posted, now,
        isRapido, ongoing, promoted, false, progress, fallback, ist)

    @Test fun fallbackIsOptInEvenForOngoingPosts() {
        assertNull(read("Drop-off at 09:55"))
        assertNull(read("Arrival by 09:55", ongoing = true, progress = true))
    }

    @Test fun screenshotFormatUsesExactLocalDeadline() {
        assertEquals(WatchedDeadline(dropOff, 0),
            read("Drop-off at 09:55 Heading to your destination", fallback = true))
        assertEquals(22, glyphTick(dropOff, posted)?.minutes)
        assertEquals(7, glyphTick(dropOff, millis("2026-12-04T04:18:00Z"))?.minutes)
    }

    @Test fun updatedNotificationChangesDeadline() {
        assertEquals(dropOff + 5 * 60_000, read("Drop‑off at 10:00", fallback = true)?.atMillis)
    }

    @Test fun structuredLiveUpdateWinsWithoutRoundingItsEndTime() {
        assertEquals(WatchedDeadline(posted + 90_000, 2),
            read("Drop-off at 09:55", fallback = true, whenMillis = posted + 90_000, promoted = true))
    }

    @Test fun promotedPostWithNoUsableCountdownCanFallBack() {
        assertEquals(WatchedDeadline(dropOff, 0),
            read("Drop-off at 09:55", fallback = true, promoted = true))
    }

    @Test fun expiredNoticeDoesNotRestart() {
        assertNull(read("Drop-off at 09:55", fallback = true, now = dropOff))
        assertNull(read("Timer", fallback = true, now = dropOff, whenMillis = dropOff,
            promoted = true, short = "1 min"))
        assertNull(read("Drop-off at 09:30", fallback = true))
    }

    @Test fun arbitraryTimesAndDriverMessagesAreIgnored() {
        assertNull(read("Message from driver: Drop-off at 09:55", fallback = true))
        assertNull(read("Trip receipt at 09:55", fallback = true, whenMillis = dropOff))
        assertNull(read("Drop-off at 09:99", fallback = true))
        assertNull(read("Drop-off at 9:55 pm", fallback = true))
        assertNull(read("Read in 5 minutes", ongoing = true))
    }

    @Test fun supportsAmPmAndMidnightRollover() {
        assertEquals(dropOff, read("Drop-off at 9:55 AM", fallback = true)?.atMillis)
        assertEquals(millis("2026-12-04T18:40:00Z"), parseArrivalClock(
            listOf("Drop-off at 12:10 AM"), millis("2026-12-04T18:29:59Z"), ist))
    }

    @Test fun preservesLabeledCountdownsAndRapidoShortText() {
        assertEquals(posted + 7 * 60_000, read("Time remaining: 7 min", ongoing = true)?.atMillis)
        assertEquals(posted + 60_000, read("", short = "1 min", isRapido = true)?.atMillis)
    }
}
