package dev.akil.rapidoglyph

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private val etaCue = Regex(
    """(?i)\b(?:eta|arriv(?:al|e|es|ing)|pickup|deliver(?:y|ed|ing)|timer|remaining|time left|ready in|drop in)\b""",
)

internal const val CLOCK_FALLBACK_PRIORITY = 0
private const val MINUTE_MILLIS = 60_000L
private const val MAX_TRIP_MILLIS = 180 * MINUTE_MILLIS

internal data class WatchedDeadline(val atMillis: Long, val priority: Int)

internal fun resolveWatchedDeadline(
    lines: List<String>,
    titles: List<String>,
    shortText: String?,
    whenMillis: Long,
    postedAt: Long,
    now: Long,
    isRapido: Boolean,
    ongoing: Boolean,
    promoted: Boolean,
    chronometer: Boolean,
    progress: Boolean,
    fallbackEnabled: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): WatchedDeadline? {
    fun exact(at: Long, priority: Int) = at.takeIf {
        it > now && it - postedAt in 1..MAX_TRIP_MILLIS
    }?.let { WatchedDeadline(it, priority) }

    fun parsed(eta: ParsedEta?, priority: Int) =
        eta?.let { exact(postedAt + it.minutes * MINUTE_MILLIS, priority) }

    val structured = promoted || chronometer || (ongoing && progress)
    val hasCountdownEnd = (promoted || chronometer || isRapido || (ongoing && progress)) &&
        whenMillis - postedAt in 1..MAX_TRIP_MILLIS
    if (hasCountdownEnd) {
        // An expired structured endpoint must not be extended by stale text in the same post.
        exact(whenMillis, if (structured) 2 else 1)?.let { return it }
    } else if (structured) {
        parsed(NotificationEtaResolver.resolve(lines, shortText, 0, postedAt, zone, allowClock = false), 2)
            ?.let { return it }
    } else if (isRapido || (ongoing && lines.any { etaCue.containsMatchIn(it) })) {
        // Preserve the existing Rapido and ongoing minute-based notification formats.
        parsed(NotificationEtaResolver.resolve(lines, shortText, 0, postedAt, zone, allowClock = false), 1)
            ?.let { return it }
    }

    if (!fallbackEnabled) return null
    return parseArrivalClock(titles, postedAt, zone)?.let { exact(it, CLOCK_FALLBACK_PRIORITY) }
}

private val arrivalClock = Regex(
    """(?i)^\s*(?:drop[\s\p{Zs}\p{Pd}]*off|pick[\s\p{Zs}\p{Pd}]*up|arrival|arriv(?:e|es|ing)|delivery|estimated arrival)\s+(?:at|by)\s+(\d{1,2}):(\d{2})(?:[\s\p{Zs}]*(am|pm))?(?=$|[\s\p{Zs},.;])""",
)

internal fun parseArrivalClock(
    titles: List<String>,
    postedAt: Long,
    zone: ZoneId,
): Long? {
    val day = Instant.ofEpochMilli(postedAt).atZone(zone).toLocalDate()
    for (title in titles) {
        val parts = arrivalClock.find(title)?.groupValues ?: continue
        val hour = parts[1].toInt()
        val minute = parts[2].toInt()
        val marker = parts[3].lowercase(Locale.ROOT)
        if (minute !in 0..59 || (marker.isEmpty() && hour !in 0..23) ||
            (marker.isNotEmpty() && hour !in 1..12)
        ) continue
        val hour24 = if (marker.isEmpty()) hour else hour % 12 + if (marker == "pm") 12 else 0
        for (date in listOf(day, day.plusDays(1))) {
            val wallTime = date.atTime(hour24, minute)
            val target = zone.rules.getValidOffsets(wallTime)
                .map { wallTime.toInstant(it).toEpochMilli() }
                .filter { it - postedAt in 1..MAX_TRIP_MILLIS }
                .minOrNull()
            if (target != null) return target
        }
    }
    return null
}
