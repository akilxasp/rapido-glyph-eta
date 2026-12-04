package dev.akil.rapidoglyph

import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class TimedNotificationTest {
    private val now = 1_800_000_000_000L
    private fun item(key: String, app: String, text: String, posted: Long = now) =
        TimedNotification(key, app, posted, listOf(text))
    private fun choose(items: List<TimedNotification>, selected: Set<String> = setOf("ride", "food"), at: Long = now) =
        selectTimedNotification(items, selected, at, ZoneOffset.UTC)

    @Test fun onlySelectedAppsCompeteAndEarliestWins() {
        val items = listOf(item("a", "ride", "7 min"), item("b", "food", "3 min"), item("c", "other", "1 min"))
        assertEquals("b", choose(items)?.notification?.key)
        assertEquals("a", choose(items, setOf("ride"))?.notification?.key)
        assertNull(choose(items, emptySet()))
        assertEquals("a", choose(items.filterNot { it.key == "b" })?.notification?.key)
    }

    @Test fun rescanningDoesNotExtendRelativeDeadline() {
        val items = listOf(item("a", "ride", "7 min"))
        assertEquals(choose(items)?.atMillis, choose(items, at = now + 120_000)?.atMillis)
        assertNull(choose(items, at = now + 13 * 60_000))
    }

    @Test fun ignoresElapsedCountUpPercentAndUnrelatedNotifications() {
        assertNull(choose(listOf(item("a", "ride", "10 minutes ago"))))
        assertNull(choose(listOf(item("a", "ride", "Download 75%"))))
        assertNull(choose(listOf(item("a", "ride", "OTP 123456"))))
        assertNull(choose(listOf(item("a", "ride", "4 hours 30 minutes"))))
        assertNull(choose(listOf(item("a", "ride", "10 min").copy(countUp = true))))
    }

    @Test fun supportsHoursCriticalTextAndCountdownTimestamp() {
        assertEquals(now + 90 * 60_000, choose(listOf(item("a", "ride", "Arriving in 1 hour 30 min")))?.atMillis)
        assertEquals(now + 4 * 60_000, choose(listOf(item("a", "ride", "Trip started").copy(criticalText = "4 min")))?.atMillis)
        assertEquals(now + 60_001, choose(listOf(item("a", "ride", "").copy(lines = emptyList(), whenMillis = now + 60_001)))?.atMillis)
    }

    @Test fun upcomingDeadlineTakesOverAfterEarlierOneExpires() {
        val items = listOf(item("a", "ride", "1 min"), item("b", "food", "3 min"))
        assertEquals("b", choose(items, at = now + 60_001)?.notification?.key)
    }
}
