package dev.akil.rapidoglyph

private val etaCue = Regex(
    """(?i)\b(?:eta|arriv(?:al|e|es|ing)|pickup|deliver(?:y|ed|ing)|timer|remaining|time left|ready in|drop in)\b""",
)

internal fun resolveWatchedEta(
    lines: List<String>,
    shortText: String?,
    whenMillis: Long,
    postedAt: Long,
    isRapido: Boolean,
    isProgress: Boolean,
): ParsedEta? {
    if (!isRapido && !isProgress && lines.none { etaCue.containsMatchIn(it) }) return null
    return NotificationEtaResolver.resolve(lines, shortText,
        if (isProgress || isRapido) whenMillis else 0L, postedAt)
}
