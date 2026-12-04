package dev.akil.rapidoglyph

import android.app.Notification
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class RapidoNotificationListener : NotificationListenerService() {
    private val store by lazy { EtaStore(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val direct by lazy { DirectGlyph(applicationContext, store) }
    private val refreshGlyph = Runnable { if (connected) direct.refresh() }
    private val checkExpiry = Runnable {
        if (connected) chooseLatest(activeNotifications.orEmpty().asSequence())
    }
    private var currentKey: String? = null
    private var connected = false
    private val selection = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == EtaStore.KEY_SELECTED_APPS || key == EtaStore.KEY_CLOCK_FALLBACK) handler.post {
            if (connected) chooseLatest(activeNotifications.orEmpty().asSequence())
        }
        if (key in setOf(EtaStore.KEY_SELECTED_APPS, EtaStore.KEY_ETA_AT,
                EtaStore.KEY_TEST_ETA_AT, EtaStore.KEY_GLYPH_BRIGHTNESS_PERCENT,
                EtaStore.KEY_DIRECT_GLYPH)) {
            handler.removeCallbacks(refreshGlyph)
            handler.post(refreshGlyph)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        store.register(selection)
        chooseLatest(activeNotifications.orEmpty().asSequence())
        direct.refresh()
    }

    override fun onListenerDisconnected() {
        connected = false
        direct.stop()
        store.unregister(selection)
        handler.removeCallbacks(checkExpiry)
        currentKey = null
        store.clear()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        connected = false
        direct.stop()
        store.unregister(selection)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!connected || sbn.packageName !in store.selectedApps()) return
        chooseLatest(activeNotifications.orEmpty().asSequence().filter { it.key != sbn.key } + sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (connected && sbn.key == currentKey) {
            chooseLatest(activeNotifications.orEmpty().asSequence().filter { it.key != sbn.key })
        }
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap) {
        if (connected) chooseLatest(activeNotifications.orEmpty().asSequence())
    }

    private fun chooseLatest(notifications: Sequence<StatusBarNotification>) {
        val selected = store.selectedApps()
        val now = System.currentTimeMillis()
        val fallbackEnabled = store.clockFallbackEnabled()
        val candidate = notifications.filter { it.packageName in selected }
            .mapNotNull { asCandidate(it, now, fallbackEnabled) }
            .groupBy { it.notification.packageName }.values
            .mapNotNull { candidates -> candidates.maxWithOrNull(compareBy<Candidate>(
                { it.deadline.priority }, { it.notification.postTime },
            )) }.maxByOrNull { it.notification.postTime }
        handler.removeCallbacks(checkExpiry)
        val state = store.read()
        if (candidate == null) {
            currentKey = null
            if (state.etaAtMillis != 0L) store.clear()
            return
        }
        val sbn = candidate.notification
        if (currentKey != sbn.key || state.etaAtMillis != candidate.deadline.atMillis ||
            state.etaUpdatedAtMillis != sbn.postTime || state.rawNotification != candidate.diagnostic
        ) {
            currentKey = sbn.key
            store.save(candidate.deadline.atMillis, sbn.packageName, candidate.diagnostic, sbn.postTime)
        }
        handler.postDelayed(checkExpiry, (candidate.deadline.atMillis - System.currentTimeMillis()).coerceAtLeast(1))
    }

    private data class Candidate(
        val notification: StatusBarNotification,
        val deadline: WatchedDeadline,
        val diagnostic: String,
    )

    private fun asCandidate(sbn: StatusBarNotification, now: Long, fallbackEnabled: Boolean): Candidate? {
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val extras = notification.extras ?: return null
        val promoted = Build.VERSION.SDK_INT >= 36 &&
            notification.flags and Notification.FLAG_PROMOTED_ONGOING != 0
        val chronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) &&
            extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        val progress = extras.getString(Notification.EXTRA_TEMPLATE)?.endsWith("ProgressStyle") == true
        val isRapido = sbn.packageName == EtaStore.DEFAULT_SOURCE
        val ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
        val lines = extractText(notification)
        val deadline = resolveWatchedDeadline(
            lines = lines,
            titles = listOfNotNull(extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()),
            shortText = notification.shortCriticalText?.toString(),
            whenMillis = notification.`when`,
            postedAt = sbn.postTime,
            now = now,
            isRapido = isRapido,
            ongoing = ongoing,
            promoted = promoted,
            chronometer = chronometer,
            progress = progress,
            fallbackEnabled = fallbackEnabled,
        ) ?: return null
        val diagnostic = if (deadline.priority == CLOCK_FALLBACK_PRIORITY) "Notification arrival time (fallback)"
            else lines.joinToString("\n")
        return Candidate(sbn, deadline, diagnostic)
    }

    private fun extractText(notification: Notification): List<String> {
        val extras = notification.extras
        val preferredKeys = listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT,
            Notification.EXTRA_INFO_TEXT,
        )

        val values = buildList {
            notification.shortCriticalText
                ?.toString()
                ?.takeIf(String::isNotBlank)
                ?.let { add("shortCriticalText=$it") }
            preferredKeys.forEach { key -> extras.get(key)?.toString()?.let(::add) }
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.map(CharSequence::toString)
                ?.let(::addAll)

            // Diagnostic fallback: useful if Rapido puts the status-bar ETA in a custom extra.
            extras.keySet().sorted().forEach { key ->
                val value = extras.get(key)
                if (value is CharSequence && key !in preferredKeys) {
                    add("$key=$value")
                }
            }
        }

        return values.distinct()
    }

}
