package dev.akil.rapidoglyph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchedEtaTest {
    private val now = 1_750_000_000_000L

    @Test fun unrelatedTimeMentionIsIgnored() {
        assertNull(resolveWatchedEta(listOf("Read in 5 minutes"), null, now + 60_000,
            now, isRapido = false, isProgress = false))
    }

    @Test fun labeledCountdownWorksInOtherApps() {
        assertEquals(7, resolveWatchedEta(listOf("Time remaining: 7 min"), null, 0,
            now, isRapido = false, isProgress = false)?.minutes)
    }

    @Test fun structuredCountdownUsesEndTime() {
        assertEquals(2, resolveWatchedEta(listOf("Timer"), null, now + 90_000,
            now, isRapido = false, isProgress = true)?.minutes)
    }

    @Test fun unrelatedFutureTimestampDoesNotBecomeEta() {
        assertNull(resolveWatchedEta(listOf("Delivery receipt"), null, now + 60_000,
            now, isRapido = false, isProgress = false))
    }

    @Test fun rapidoKeepsShortTextSupport() {
        assertEquals(1, resolveWatchedEta(emptyList(), "1 min", 0,
            now, isRapido = true, isProgress = false)?.minutes)
    }
}
