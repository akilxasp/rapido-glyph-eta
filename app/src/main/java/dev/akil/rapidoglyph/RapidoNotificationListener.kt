package dev.akil.rapidoglyph

import android.app.Notification
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class RapidoNotificationListener : NotificationListenerService() {
    private val store by lazy { EtaStore(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val direct by lazy { DirectGlyph(applicationContext, store) }
    private val refreshGlyph = Runnable { if (connected) direct.refresh() }
    private var currentKey: String? = null
    private var connected = false
    private val selection = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == EtaStore.KEY_SELECTED_APPS) handler.post {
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
        if (sbn.packageName !in store.selectedApps()) return
        val candidate = asCandidate(sbn)
        if (candidate != null) {
            if (sbn.postTime >= store.read().etaUpdatedAtMillis) show(candidate)
        } else if (currentKey == sbn.key) {
            chooseLatest(activeNotifications.orEmpty().asSequence().filter { it.key != sbn.key })
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == currentKey) {
            chooseLatest(activeNotifications.orEmpty().asSequence().filter { it.key != sbn.key })
        }
    }

    private fun chooseLatest(notifications: Sequence<StatusBarNotification>) {
        val selected = store.selectedApps()
        val candidate = notifications.filter { it.packageName in selected }
            .mapNotNull(::asCandidate).maxByOrNull { it.notification.postTime }
        if (candidate == null) {
            currentKey = null
            store.clear()
        } else {
            show(candidate)
        }
    }

    private fun show(candidate: Candidate) {
        currentKey = candidate.notification.key
        store.save(candidate.eta, candidate.notification.packageName,
            candidate.lines.joinToString("\n"), candidate.notification.postTime)
    }

    private data class Candidate(
        val notification: StatusBarNotification,
        val eta: ParsedEta,
        val lines: List<String>,
    )

    private fun asCandidate(sbn: StatusBarNotification): Candidate? {
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val isRapido = sbn.packageName == EtaStore.DEFAULT_SOURCE
        val ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
        if (!isRapido && !ongoing) return null
        val lines = extractText(notification)
        val isProgress = notification.extras.getString(Notification.EXTRA_TEMPLATE)
            ?.endsWith("ProgressStyle") == true ||
            notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        val eta = resolveWatchedEta(
            lines, notification.shortCriticalText?.toString(), notification.`when`,
            sbn.postTime, isRapido, isProgress,
        ) ?: return null
        if (System.currentTimeMillis() > sbn.postTime + (eta.minutes + 5L) * 60_000L) return null
        return Candidate(sbn, eta, lines)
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
