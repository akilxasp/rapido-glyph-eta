package dev.akil.rapidoglyph

import android.app.Notification
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.content.SharedPreferences
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

// Keep the component name so existing notification-access grants survive updates.
class RapidoNotificationListener : NotificationListenerService() {
    private lateinit var store: EtaStore
    private var connected = false
    private val handler = Handler(Looper.getMainLooper())
    private val rescan = Runnable { if (connected) refreshFromActive() }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == EtaStore.KEY_SELECTED_APPS && connected) refreshFromActive()
    }

    override fun onCreate() {
        super.onCreate()
        store = EtaStore(this)
        store.register(preferenceListener)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        store.clear() // Drop legacy raw payloads before rebuilding from active notifications.
        refreshFromActive()
    }

    override fun onListenerDisconnected() {
        connected = false
        handler.removeCallbacks(rescan)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        handler.removeCallbacks(rescan)
        store.unregister(preferenceListener)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName in store.selectedApps()) refreshFromActive(replacement = sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName in store.selectedApps()) refreshFromActive(removedKey = sbn.key)
    }

    private fun refreshFromActive(replacement: StatusBarNotification? = null, removedKey: String? = null) {
        handler.removeCallbacks(rescan)
        val selected = store.selectedApps()
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrElse {
            DiagnosticLog.record(this, "Active notifications unavailable", it)
            return
        }
        val items = (active.filter { it.key != removedKey && it.key != replacement?.key } +
            listOfNotNull(replacement))
            .filter { it.packageName in selected && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .map { sbn ->
                val n = sbn.notification
                val extras = n.extras
                val lines = listOf(
                    Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT,
                    Notification.EXTRA_SUB_TEXT, Notification.EXTRA_SUMMARY_TEXT,
                ).mapNotNull { extras.getCharSequence(it)?.toString() } +
                    extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map { it.toString() }
                TimedNotification(
                    sbn.key, sbn.packageName, sbn.postTime, lines,
                    if (Build.VERSION.SDK_INT >= 36) n.shortCriticalText?.toString() else null,
                    n.`when`,
                    extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) &&
                        !extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
                )
            }
        if (connected && items.isNotEmpty()) handler.postDelayed(rescan, 60_000L)
        val winner = selectTimedNotification(items, selected, System.currentTimeMillis())
        if (winner == null) {
            if (store.read().etaAtMillis != 0L) store.clear()
        } else {
            // Persist derived timing and source only, never notification message contents.
            store.saveNotification(winner.atMillis, winner.notification.packageName, winner.notification.postedAt)
        }
    }
}
