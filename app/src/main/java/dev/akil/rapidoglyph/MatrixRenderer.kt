package dev.akil.rapidoglyph

import kotlin.math.roundToInt

object MatrixRenderer {
    const val SIZE = 13
    private const val MAX_BRIGHTNESS = 255

    private val glyphs = mapOf(
        '0' to listOf("111", "101", "101", "101", "111"),
        '1' to listOf("010", "110", "010", "010", "111"),
        '2' to listOf("111", "001", "111", "100", "111"),
        '3' to listOf("111", "001", "111", "001", "111"),
        '4' to listOf("101", "101", "111", "001", "001"),
        '5' to listOf("111", "100", "111", "001", "111"),
        '6' to listOf("111", "100", "111", "101", "111"),
        '7' to listOf("111", "001", "010", "010", "010"),
        '8' to listOf("111", "101", "111", "101", "111"),
        '9' to listOf("111", "101", "111", "001", "111"),
        'm' to listOf("000", "000", "111", "111", "101"),
    )

    fun eta(minutes: Int?, restingFrame: IntArray? = null): IntArray {
        if (minutes == null) {
            return restingFrame
                ?.takeIf { it.size == SIZE * SIZE }
                ?.copyOf()
                ?: idle()
        }
        val text = minutes.coerceIn(0, 99).toString().plus("m")
        val width = text.length * 3 + (text.length - 1)
        val startX = (SIZE - width) / 2
        val startY = (SIZE - 5) / 2
        val frame = IntArray(SIZE * SIZE)

        text.forEachIndexed { index, character ->
            val glyph = glyphs.getValue(character)
            val offsetX = startX + index * 4
            glyph.forEachIndexed { y, row ->
                row.forEachIndexed { x, pixel ->
                    if (pixel == '1') {
                        frame[(startY + y) * SIZE + offsetX + x] = MAX_BRIGHTNESS
                    }
                }
            }
        }
        return frame
    }

    fun idle(): IntArray =
        IntArray(SIZE * SIZE).also { frame ->
            val rows = listOf(
                "0000000000000",
                "0000000000000",
                "0000000000000",
                "0001100001000",
                "0000220002000",
                "0000022222000",
                "0020020220000",
                "0022032222000",
                "0002024440000",
                "0001242420000",
                "0000241140000",
                "0000000000000",
                "0000000000000",
            )
            val brightnessByLevel = intArrayOf(0, 69, 255, 97, 184)
            rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, level ->
                    frame[indexOf(x, y)] = brightnessByLevel[level.digitToInt()]
                }
            }
        }

    fun withBrightness(frame: IntArray, percent: Int): IntArray {
        val safePercent = percent.coerceIn(MIN_BRIGHTNESS_PERCENT, MAX_BRIGHTNESS_PERCENT)
        if (safePercent == MAX_BRIGHTNESS_PERCENT) return frame.copyOf()
        val factor = safePercent / MAX_BRIGHTNESS_PERCENT.toFloat()
        return IntArray(frame.size) { index ->
            (frame[index] * factor).roundToInt().coerceIn(0, MAX_BRIGHTNESS)
        }
    }

    private const val MIN_BRIGHTNESS_PERCENT = 1
    private const val MAX_BRIGHTNESS_PERCENT = 100

    private fun indexOf(x: Int, y: Int) = y * SIZE + x

    private fun brightness(fraction: Float): Int =
        (MAX_BRIGHTNESS * fraction.coerceIn(0f, 1f)).roundToInt()
}
