package dev.akil.rapidoglyph

internal enum class HomeScreen {
    CHOOSE_APPS, ALLOW_NOTIFICATIONS, CONNECT_GLYPH, WAITING, LIVE, DEMO,
}

/** A real, eligible countdown always outranks setup and the demo. */
internal fun homeScreen(
    hasChosenApps: Boolean,
    hasWatchedApps: Boolean,
    notificationAccess: Boolean,
    glyphSeen: Boolean,
    etaSource: DisplayEtaSource?,
): HomeScreen = when {
    etaSource == DisplayEtaSource.RAPIDO && hasWatchedApps && notificationAccess -> HomeScreen.LIVE
    etaSource == DisplayEtaSource.TEST -> HomeScreen.DEMO
    !hasChosenApps || !hasWatchedApps -> HomeScreen.CHOOSE_APPS
    !notificationAccess -> HomeScreen.ALLOW_NOTIFICATIONS
    !glyphSeen -> HomeScreen.CONNECT_GLYPH
    else -> HomeScreen.WAITING
}
