package dev.akil.rapidoglyph

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeExperienceTest {
    @Test fun freshInstallStartsWithAppChoiceEvenWithLegacyDefault() {
        assertEquals(HomeScreen.CHOOSE_APPS, homeScreen(false, true, false, false, null))
    }

    @Test fun clearingSourcesTurnsTrackingOff() {
        assertEquals(HomeScreen.CHOOSE_APPS,
            homeScreen(true, false, true, true, DisplayEtaSource.RAPIDO))
    }

    @Test fun permissionsComeAfterSourceChoice() {
        assertEquals(HomeScreen.ALLOW_NOTIFICATIONS, homeScreen(true, true, false, false, null))
    }

    @Test fun glyphSetupIsSeparateFromNotificationAccess() {
        assertEquals(HomeScreen.CONNECT_GLYPH, homeScreen(true, true, true, false, null))
    }

    @Test fun completeSetupHasCalmWaitingState() {
        assertEquals(HomeScreen.WAITING, homeScreen(true, true, true, true, null))
    }

    @Test fun liveEtaIsShownEvenWhenGlyphIsNotConfigured() {
        assertEquals(HomeScreen.LIVE, homeScreen(true, true, true, false, DisplayEtaSource.RAPIDO))
    }

    @Test fun revokedNotificationAccessDoesNotPresentStaleEtaAsLive() {
        assertEquals(HomeScreen.ALLOW_NOTIFICATIONS,
            homeScreen(true, true, false, true, DisplayEtaSource.RAPIDO))
    }

    @Test fun demoWorksWithoutAppChoiceOrPermission() {
        assertEquals(HomeScreen.DEMO, homeScreen(false, false, false, false, DisplayEtaSource.TEST))
    }
}
