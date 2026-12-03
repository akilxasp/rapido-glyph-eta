package dev.akil.rapidoglyph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectGlyphTest {
    private val now = 1_800_000_000_000L
    private fun state(live: Long = 0L, demo: Long = 0L, app: String = "ride") =
        EtaState(live, "", 0, 0, 0, testEtaAtMillis = demo, sourcePackage = app)

    @Test fun exitsAtDeadlineEvenWhenUiKeepsDueState() {
        val s = state(live = now)
        assertEquals(0, s.liveMinutes(now))
        assertNull(glyphDeadline(s, setOf("ride"), now))
        assertNull(glyphTick(now, now))
    }

    @Test fun picksOnlyASelectedLiveSourceAndPrefersItOverTest() {
        val s = state(live = now + 60_000, demo = now + 90_000)
        assertEquals(now + 60_000, glyphDeadline(s, setOf("ride"), now))
        assertEquals(now + 90_000, glyphDeadline(s, emptySet(), now))
        assertNull(glyphDeadline(state(live = now + 60_000), emptySet(), now))
    }

    @Test fun inactiveNeverProducesAnIdleFrame() {
        assertNull(glyphDeadline(state(), setOf("ride"), now))
        assertNull(glyphDeadline(state(demo = now - 1), setOf("ride"), now))
    }

    @Test fun schedulesNextVisibleMinuteBoundaryAndFinalClose() {
        assertEquals(GlyphTick(2, 1), glyphTick(now + 60_001, now))
        assertEquals(GlyphTick(1, 60_000), glyphTick(now + 60_000, now))
        assertEquals(GlyphTick(1, 1), glyphTick(now + 1, now))
        assertEquals(GlyphTick(99, 2 * 60_000), glyphTick(now + 100 * 60_000, now))
    }
}
