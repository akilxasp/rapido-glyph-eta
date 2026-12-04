package dev.akil.rapidoglyph

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** Soft edge lighting stays behind content; no bitmap assets or animation loop. */
class AuroraPanel(private val radius: Float, private val warm: Boolean = false) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas) {
        val rect = RectF(bounds)
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val save = canvas.save()
        canvas.clipPath(clip)
        canvas.drawColor(Color.rgb(17, 19, 27))
        paint.color = Color.WHITE
        paint.shader = RadialGradient(rect.right, rect.top, rect.width() * 0.95f,
            if (warm) 0xDDF52B96.toInt() else 0x994C69EB.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(rect, paint)
        paint.shader = RadialGradient(rect.left, rect.bottom, rect.width() * 0.85f,
            if (warm) 0xBDF77D33.toInt() else 0x805EDFC4.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(rect, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = 0x40FFFFFF
        canvas.drawRoundRect(RectF(rect.left + 1, rect.top + 1, rect.right - 1, rect.bottom - 1), radius, radius, paint)
        paint.style = Paint.Style.FILL
        canvas.restoreToCount(save)
    }
    override fun setAlpha(alpha: Int) { /* Surfaces are always opaque. */ }
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
