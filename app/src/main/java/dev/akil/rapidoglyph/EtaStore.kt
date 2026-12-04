package dev.akil.rapidoglyph

import android.content.Context

data class EtaState(
    val etaAtMillis: Long,
    val rawNotification: String,
    val etaUpdatedAtMillis: Long,
    val payloadUpdatedAtMillis: Long,
    val glyphConfirmedAtMillis: Long,
    val testEtaAtMillis: Long = 0L,
    val testStartedAtMillis: Long = 0L,
    val sourcePackage: String = "",
) {
    fun displayMinutes(nowMillis: Long = System.currentTimeMillis()): Int? {
        return displayEta(nowMillis)?.minutes
    }

    fun displayEta(nowMillis: Long = System.currentTimeMillis()): DisplayEta? {
        liveMinutes(nowMillis)?.let {
            return DisplayEta(it, DisplayEtaSource.RAPIDO)
        }
        testMinutes(nowMillis)?.let {
            return DisplayEta(it, DisplayEtaSource.TEST)
        }
        return null
    }

    fun liveMinutes(nowMillis: Long = System.currentTimeMillis()): Int? =
        countdownMinutes(etaAtMillis, nowMillis, STALE_GRACE_MILLIS)

    fun testMinutes(nowMillis: Long = System.currentTimeMillis()): Int? =
        countdownMinutes(testEtaAtMillis, nowMillis, graceMillis = 0L)

    private fun countdownMinutes(
        arrivalAtMillis: Long,
        nowMillis: Long,
        graceMillis: Long,
    ): Int? {
        if (arrivalAtMillis <= 0L) return null
        if (nowMillis > arrivalAtMillis + graceMillis) return null
        return ((arrivalAtMillis - nowMillis).coerceAtLeast(0L) + MILLIS_PER_MINUTE - 1L)
            .div(MILLIS_PER_MINUTE)
            .toInt()
            .coerceAtMost(99)
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
        const val STALE_GRACE_MILLIS = 5 * MILLIS_PER_MINUTE
    }
}

data class DisplayEta(
    val minutes: Int,
    val source: DisplayEtaSource,
)

enum class DisplayEtaSource {
    RAPIDO,
    TEST,
}

data class GlyphPreview(
    val token: Long,
    val minutes: Int,
)

internal fun isPreviewRequestFresh(requestedAtMillis: Long, nowMillis: Long): Boolean =
    requestedAtMillis > 0L &&
        nowMillis >= requestedAtMillis &&
        nowMillis - requestedAtMillis <= PREVIEW_REQUEST_TTL_MILLIS

class EtaStore(context: Context) {
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun read(): EtaState = EtaState(
        etaAtMillis = preferences.getLong(KEY_ETA_AT, 0L),
        rawNotification = preferences.getString(KEY_RAW, "").orEmpty(),
        etaUpdatedAtMillis = preferences.getLong(
            KEY_ETA_UPDATED_AT,
            preferences.getLong(LEGACY_KEY_UPDATED_AT, 0L),
        ),
        payloadUpdatedAtMillis = preferences.getLong(
            KEY_PAYLOAD_UPDATED_AT,
            preferences.getLong(LEGACY_KEY_UPDATED_AT, 0L),
        ),
        glyphConfirmedAtMillis = preferences.getLong(KEY_GLYPH_CONFIRMED_AT, 0L),
        testEtaAtMillis = preferences.getLong(KEY_TEST_ETA_AT, 0L),
        testStartedAtMillis = preferences.getLong(KEY_TEST_STARTED_AT, 0L),
        sourcePackage = preferences.getString(KEY_SOURCE_PACKAGE, "").orEmpty(),
    )

    fun selectedApps(): Set<String> =
        preferences.getStringSet(KEY_SELECTED_APPS, setOf(DEFAULT_SOURCE)).orEmpty().toSet()

    fun setSelectedApps(apps: Set<String>) {
        if (apps == selectedApps()) return
        val editor = preferences.edit().putStringSet(KEY_SELECTED_APPS, apps.toSet())
        if (read().sourcePackage !in apps) {
            editor.remove(KEY_ETA_AT).remove(KEY_RAW).remove(KEY_ETA_UPDATED_AT).remove(KEY_SOURCE_PACKAGE)
        }
        editor.apply()
    }

    fun save(etaAtMillis: Long, sourcePackage: String, raw: String, postedAt: Long) {
        if (sourcePackage !in selectedApps()) return
        preferences.edit()
            .putLong(KEY_ETA_AT, etaAtMillis)
            .putString(KEY_SOURCE_PACKAGE, sourcePackage)
            .putString(KEY_RAW, raw)
            .putLong(KEY_ETA_UPDATED_AT, postedAt)
            .putLong(KEY_PAYLOAD_UPDATED_AT, postedAt)
            .remove(KEY_TEST_ETA_AT)
            .remove(KEY_TEST_STARTED_AT)
            .apply()
    }

    fun saveDiagnostic(rawNotification: String, nowMillis: Long = System.currentTimeMillis()) {
        preferences.edit()
            .putString(KEY_RAW, rawNotification)
            .putLong(KEY_PAYLOAD_UPDATED_AT, nowMillis)
            .apply()
    }

    fun endPreview() {
        preferences.edit().remove(KEY_TEST_ETA_AT).remove(KEY_TEST_STARTED_AT)
            .remove(KEY_PREVIEW_REQUESTED_AT).apply()
    }

    fun requestPreview(
        minutes: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val nextToken = preferences.getLong(KEY_PREVIEW_REQUEST, 0L) + 1L
        val safeMinutes = minutes.coerceIn(1, 99)
        preferences.edit()
            .putInt(KEY_PREVIEW_MINUTES, safeMinutes)
            .putLong(KEY_PREVIEW_REQUESTED_AT, nowMillis)
            .putLong(KEY_TEST_STARTED_AT, nowMillis)
            .putLong(KEY_TEST_ETA_AT, nowMillis + safeMinutes * MILLIS_PER_MINUTE)
            .putLong(KEY_PREVIEW_REQUEST, nextToken)
            .apply()
    }

    fun takePendingPreview(
        nowMillis: Long = System.currentTimeMillis(),
    ): GlyphPreview? {
        val token = preferences.getLong(KEY_PREVIEW_REQUEST, 0L)
        if (token <= preferences.getLong(KEY_PREVIEW_HANDLED, 0L)) return null

        val requestedAt = preferences.getLong(KEY_PREVIEW_REQUESTED_AT, 0L)
        preferences.edit().putLong(KEY_PREVIEW_HANDLED, token).apply()
        if (!isPreviewRequestFresh(requestedAt, nowMillis)) {
            return null
        }

        return GlyphPreview(
            token = token,
            minutes = preferences.getInt(KEY_PREVIEW_MINUTES, 7).coerceIn(1, 99),
        )
    }

    fun requestGlyphRefresh() {
        val nextToken = preferences.getLong(KEY_FORCE_REFRESH, 0L) + 1L
        preferences.edit().putLong(KEY_FORCE_REFRESH, nextToken).apply()
    }

    fun clockFallbackEnabled(): Boolean = preferences.getBoolean(KEY_CLOCK_FALLBACK, false)

    fun setClockFallbackEnabled(enabled: Boolean) {
        if (enabled != clockFallbackEnabled()) {
            preferences.edit().putBoolean(KEY_CLOCK_FALLBACK, enabled).apply()
        }
    }

    fun directGlyphEnabled(): Boolean = preferences.getBoolean(KEY_DIRECT_GLYPH, true)

    fun setDirectGlyphEnabled(enabled: Boolean) {
        if (enabled != directGlyphEnabled()) preferences.edit().putBoolean(KEY_DIRECT_GLYPH, enabled).apply()
    }

    fun glyphBrightnessPercent(): Int =
        preferences.getInt(KEY_GLYPH_BRIGHTNESS_PERCENT, DEFAULT_GLYPH_BRIGHTNESS_PERCENT)
            .coerceIn(MIN_GLYPH_BRIGHTNESS_PERCENT, MAX_GLYPH_BRIGHTNESS_PERCENT)

    fun setGlyphBrightnessPercent(percent: Int) {
        val safePercent = percent.coerceIn(
            MIN_GLYPH_BRIGHTNESS_PERCENT,
            MAX_GLYPH_BRIGHTNESS_PERCENT,
        )
        if (safePercent == glyphBrightnessPercent()) return
        preferences.edit().putInt(KEY_GLYPH_BRIGHTNESS_PERCENT, safePercent).apply()
    }

    fun restingGlyphFrame(): IntArray? {
        val encoded = preferences.getString(KEY_RESTING_GLYPH_FRAME, null) ?: return null
        val values = encoded.split(',').mapNotNull(String::toIntOrNull)
        if (values.size != MatrixRenderer.SIZE * MatrixRenderer.SIZE) return null
        if (values.any { it !in 0..255 }) return null
        return values.toIntArray()
    }

    fun setRestingGlyphFrame(frame: IntArray) {
        require(frame.size == MatrixRenderer.SIZE * MatrixRenderer.SIZE)
        require(frame.all { it in 0..255 })
        preferences.edit()
            .putString(KEY_RESTING_GLYPH_FRAME, frame.joinToString(","))
            .apply()
    }

    fun clearRestingGlyphFrame() {
        preferences.edit().remove(KEY_RESTING_GLYPH_FRAME).apply()
    }

    fun markGlyphConfirmed(nowMillis: Long = System.currentTimeMillis()) {
        preferences.edit().putLong(KEY_GLYPH_CONFIRMED_AT, nowMillis).apply()
    }

    fun clear() {
        preferences.edit()
            .remove(KEY_SOURCE_PACKAGE)
            .putLong(KEY_ETA_AT, 0L)
            .putString(KEY_RAW, "")
            .putLong(KEY_ETA_UPDATED_AT, 0L)
            .putLong(KEY_PAYLOAD_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    fun register(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        preferences.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregister(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val KEY_CLOCK_FALLBACK = "clock_fallback"
        const val KEY_DIRECT_GLYPH = "direct_glyph"
        const val KEY_SELECTED_APPS = "selected_apps"
        const val DEFAULT_SOURCE = "com.rapido.passenger"
        private const val KEY_SOURCE_PACKAGE = "source_package"
        const val KEY_ETA_AT = "eta_at"
        const val KEY_FORCE_REFRESH = "force_refresh"
        const val KEY_PREVIEW_REQUEST = "preview_request"
        const val KEY_TEST_ETA_AT = "test_eta_at"
        const val KEY_GLYPH_BRIGHTNESS_PERCENT = "glyph_brightness_percent"
        const val KEY_RESTING_GLYPH_FRAME = "resting_glyph_frame"
        const val DEFAULT_GLYPH_BRIGHTNESS_PERCENT = 100
        const val MIN_GLYPH_BRIGHTNESS_PERCENT = 1
        const val MAX_GLYPH_BRIGHTNESS_PERCENT = 100

        private const val KEY_RAW = "raw_notification"
        private const val KEY_ETA_UPDATED_AT = "eta_updated_at"
        private const val KEY_PAYLOAD_UPDATED_AT = "payload_updated_at"
        private const val KEY_GLYPH_CONFIRMED_AT = "glyph_confirmed_at"
        private const val KEY_PREVIEW_MINUTES = "preview_minutes"
        private const val KEY_PREVIEW_REQUESTED_AT = "preview_requested_at"
        private const val KEY_PREVIEW_HANDLED = "preview_handled"
        private const val KEY_TEST_STARTED_AT = "test_started_at"
        private const val LEGACY_KEY_UPDATED_AT = "updated_at"
        private const val PREFERENCES_NAME = "rapido_eta"
        private const val MILLIS_PER_MINUTE = 60_000L
    }
}

private const val PREVIEW_REQUEST_TTL_MILLIS = 2 * 60_000L
