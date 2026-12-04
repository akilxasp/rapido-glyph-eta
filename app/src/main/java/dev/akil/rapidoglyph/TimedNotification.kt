package dev.akil.rapidoglyph

import java.time.ZoneId

data class TimedNotification(
    val key: String,
    val packageName: String,
    val postedAt: Long,
    val lines: List<String>,
    val criticalText: String? = null,
    val whenMillis: Long = 0L,
    val countUp: Boolean = false,
)

data class NotificationDeadline(val notification: TimedNotification, val atMillis: Long)

fun selectTimedNotification(
    notifications: List<TimedNotification>,
    selectedApps: Set<String>,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): NotificationDeadline? = notifications.asSequence()
    .filter { it.packageName in selectedApps && !it.countUp }
    .mapNotNull { item ->
        val anchor = item.postedAt.coerceAtMost(nowMillis)
        val lines = item.lines.filterNot {
            Regex("(?i)\\b(ago|elapsed|offer|discount)\\b").containsMatchIn(it)
        }
        val eta = NotificationEtaResolver.resolve(
            lines, item.criticalText, 0L, anchor, zoneId,
        )
        // Relative text belongs to the notification update time, never to a rescan.
        val deadline = if (eta != null) anchor + eta.minutes * 60_000L
            else if (item.whenMillis - anchor in 1..180 * 60_000L) item.whenMillis
            else return@mapNotNull null
        if (deadline < nowMillis - 5 * 60_000L) null else NotificationDeadline(item, deadline)
    }
    .sortedWith(compareBy<NotificationDeadline> { it.atMillis < nowMillis }
        .thenBy { it.atMillis }.thenBy { it.notification.key })
    .firstOrNull()
