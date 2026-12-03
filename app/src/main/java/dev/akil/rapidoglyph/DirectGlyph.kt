package dev.akil.rapidoglyph

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixFrame
import com.nothing.ketchum.GlyphMatrixManager

internal fun directGlyphSupported(): Boolean =
    Build.MANUFACTURER.equals("Nothing", true) &&
        runCatching { Common.getDeviceMatrixLength() == MatrixRenderer.SIZE }.getOrDefault(false)

internal fun glyphDeadline(state: EtaState, selected: Set<String>, now: Long): Long? =
    state.etaAtMillis.takeIf { it > now && state.sourcePackage in selected }
        ?: state.testEtaAtMillis.takeIf { it > now }

internal data class GlyphTick(val minutes: Int, val nextMillis: Long)

internal fun glyphTick(deadline: Long, now: Long): GlyphTick? {
    val left = deadline - now
    if (left <= 0L) return null
    val wholeMinutes = 1L + (left - 1L) / 60_000L
    // For capped countdowns, stay asleep until the displayed value changes.
    val delay = if (wholeMinutes > 99L) left - 98L * 60_000L
        else left - (wholeMinutes - 1L) * 60_000L
    return GlyphTick(wholeMinutes.coerceAtMost(99L).toInt(), delay)
}

/** Owned by the already-authorized notification listener. No toy, foreground service or wake lock. */
internal class DirectGlyph(private val context: Context, private val store: EtaStore) {
    private val handler = Handler(Looper.getMainLooper())
    private val supported = directGlyphSupported()
    private var manager: GlyphMatrixManager? = null
    private var generation = 0
    private var ready = false
    private var failedDeadline: Long? = null
    private var sent: Pair<Int, Int>? = null
    private val tick = Runnable { refresh() }
    private val bindTimeout = Runnable {
        if (!ready && manager != null) fail("Direct Glyph connection timed out")
    }

    fun refresh() {
        handler.removeCallbacks(tick)
        if (!supported || !store.directGlyphEnabled()) {
            failedDeadline = null
            close()
            return
        }
        val now = System.currentTimeMillis()
        val deadline = glyphDeadline(store.read(), store.selectedApps(), now)
        val next = deadline?.let { glyphTick(it, now) }
        if (next == null) {
            failedDeadline = null
            close()
            return
        }
        handler.postDelayed(tick, next.nextMillis.coerceAtMost(60_000L))
        if (deadline == failedDeadline) return
        if (manager == null) {
            connect()
            return
        }
        if (!ready) return
        val brightness = store.glyphBrightnessPercent()
        val current = next.minutes to brightness
        if (sent == current) return
        try {
            val frame = GlyphMatrixFrame.Builder()
                .addTop(MatrixRenderer.withBrightness(MatrixRenderer.eta(next.minutes), brightness))
                .build(context)
            checkNotNull(manager).setAppMatrixFrame(frame)
            sent = current
            DiagnosticLog.record(context, "Direct Glyph frame requested: ${next.minutes} min")
        } catch (error: Exception) {
            fail("Direct Glyph frame failed", error)
        } catch (error: LinkageError) {
            fail("Direct Glyph API unavailable", error)
        }
    }

    private fun connect() {
        val session = ++generation
        val callback = object : GlyphMatrixManager.Callback {
            override fun onServiceConnected(component: ComponentName?) {
                handler.post {
                    if (session != generation || manager == null) return@post
                    handler.removeCallbacks(bindTimeout)
                    if (glyphDeadline(store.read(), store.selectedApps(), System.currentTimeMillis()) == null ||
                        !store.directGlyphEnabled()
                    ) {
                        close()
                        return@post
                    }
                    try {
                        checkNotNull(manager).register(Glyph.DEVICE_25111p)
                        ready = true
                        DiagnosticLog.record(context, "Direct Glyph SDK connected")
                        refresh()
                    } catch (error: Exception) {
                        fail("Direct Glyph registration failed", error)
                    } catch (error: LinkageError) {
                        fail("Direct Glyph API unavailable", error)
                    }
                }
            }

            override fun onServiceDisconnected(component: ComponentName?) {
                handler.post {
                    if (session == generation) fail("Direct Glyph SDK disconnected")
                }
            }
        }
        try {
            val sdk = checkNotNull(GlyphMatrixManager.getInstance(context))
            manager = sdk
            handler.postDelayed(bindTimeout, 5_000L)
            sdk.init(callback)
        } catch (error: Exception) {
            fail("Direct Glyph connection failed", error)
        } catch (error: LinkageError) {
            fail("Direct Glyph API unavailable", error)
        }
    }

    private fun fail(message: String, error: Throwable? = null) {
        failedDeadline = glyphDeadline(store.read(), store.selectedApps(), System.currentTimeMillis())
        DiagnosticLog.record(context, message, error)
        close()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        failedDeadline = null
        close()
    }

    private fun close() {
        handler.removeCallbacks(bindTimeout)
        ++generation
        val sdk = manager ?: return
        val wasReady = ready
        manager = null
        ready = false
        sent = null
        if (wasReady) runCatching { sdk.closeAppMatrix() }
            .onFailure { DiagnosticLog.record(context, "Direct Glyph close failed", it) }
        runCatching { sdk.unInit() }
            .onFailure { DiagnosticLog.record(context, "Direct Glyph unbind failed", it) }
    }
}
