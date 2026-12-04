package dev.akil.rapidoglyph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatrixRendererTest {
    @Test
    fun producesA13By13Frame() {
        val frame = MatrixRenderer.eta(7)
        assertEquals(169, frame.size)
        assertTrue(frame.any { it == 255 })
        assertTrue(frame.all { it == 0 || it == 255 })
    }

    @Test
    fun everyEtaValueProducesAUniqueValidFrame() {
        val frames = (1..99).map(MatrixRenderer::eta)

        frames.forEach { frame ->
            assertEquals(169, frame.size)
            assertTrue(frame.any { it == 255 })
            assertTrue(frame.all { it == 0 || it == 255 })
        }
        assertEquals(99, frames.map(IntArray::toList).distinct().size)
    }

    @Test
    fun idleFrameMatchesTheShadedRestingFigureAtFullRelativeBrightness() {
        val frame = MatrixRenderer.eta(null)

        assertEquals(169, frame.size)
        assertEquals(38, frame.count { it > 0 })
        assertEquals(6, frame.count { it == 69 })
        assertEquals(1, frame.count { it == 97 })
        assertEquals(7, frame.count { it == 184 })
        assertEquals(24, frame.count { it == 255 })
        assertEquals(69, frame[3 * MatrixRenderer.SIZE + 3])
        assertEquals(255, frame[4 * MatrixRenderer.SIZE + 4])
        assertEquals(97, frame[7 * MatrixRenderer.SIZE + 5])
        assertEquals(184, frame[8 * MatrixRenderer.SIZE + 6])
        assertEquals(0, frame[12 * MatrixRenderer.SIZE + 12])
        assertTrue(frame.all { it in setOf(0, 69, 97, 184, 255) })
    }

    @Test
    fun importedRestingFrameReplacesTheBuiltInFrameWithoutAliasingIt() {
        val imported = IntArray(169).apply { this[42] = 255 }

        val frame = MatrixRenderer.eta(null, imported)
        imported[42] = 0

        assertEquals(255, frame[42])
        assertEquals(1, frame.count { it > 0 })
    }

    @Test
    fun appBrightnessScalesPixelsWithoutChangingTheFrameShape() {
        val frame = intArrayOf(0, 64, 143, 255)

        assertEquals(
            listOf(0, 32, 72, 128),
            MatrixRenderer.withBrightness(frame, 50).toList(),
        )
        assertEquals(frame.toList(), MatrixRenderer.withBrightness(frame, 100).toList())
        assertEquals(listOf(0, 1, 1, 3), MatrixRenderer.withBrightness(frame, 1).toList())
    }

    private fun IntArray.row(y: Int): List<Int> =
        slice(y * MatrixRenderer.SIZE until (y + 1) * MatrixRenderer.SIZE)
}
