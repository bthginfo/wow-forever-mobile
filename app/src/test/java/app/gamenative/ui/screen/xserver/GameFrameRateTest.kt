package app.gamenative.ui.screen.xserver

import android.os.PowerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameFrameRateTest {
    @Test
    fun hiddenGamesDropToTheBackgroundCapUnlessThePlayerChoseLess() {
        assertEquals(BACKGROUND_FRAME_LIMIT, backgroundFrameLimit(60))
        assertEquals(BACKGROUND_FRAME_LIMIT, backgroundFrameLimit(0))
        assertEquals(5, backgroundFrameLimit(5))
    }

    @Test
    fun aSixtyFpsCapPrefersSixtyHertzOnAOneTwentyHertzPanel() {
        assertEquals(60f, preferredRefreshRate(60, listOf(120f, 60f, 90f)))
        assertEquals(59.94f, preferredRefreshRate(60, listOf(59.94f, 120f)))
    }

    @Test
    fun lowCapsKeepTheOverlayAtSixtyHertzAndOddCapsUseAnEvenMultiple() {
        assertEquals(60f, preferredRefreshRate(30, listOf(30f, 60f, 120f)))
        assertEquals(90f, preferredRefreshRate(45, listOf(60f, 90f, 120f)))
        assertEquals(120f, preferredRefreshRate(40, listOf(60f, 120f)))
    }

    @Test
    fun withoutACapOrAMatchingModeTheSystemKeepsChoosing() {
        assertNull(preferredRefreshRate(0, listOf(60f, 120f)))
        assertNull(preferredRefreshRate(144, listOf(60f, 120f)))
        assertEquals(120f, preferredRefreshRate(100, listOf(60f, 120f)))
    }

    @Test
    fun onlyEvenFrameRatesAreOffered() {
        assertEquals(listOf(30, 60), frameRateChoices(listOf(60f), 60))
        assertEquals(listOf(30, 40, 60, 120), frameRateChoices(listOf(60f, 120f), 60))
        assertEquals(listOf(30, 45, 60, 90), frameRateChoices(listOf(60f, 90f), 60))
        assertEquals(listOf(30, 60), frameRateChoices(listOf(59.94f), 0))
        assertEquals(listOf(30, 50, 60), frameRateChoices(emptyList(), 50))
    }

    @Test
    fun savingPowerNeverRaisesALowerCap() {
        assertEquals(60, foregroundFrameLimit(60, saving = false))
        assertEquals(30, foregroundFrameLimit(60, saving = true))
        assertEquals(30, foregroundFrameLimit(0, saving = true))
        assertEquals(20, foregroundFrameLimit(20, saving = true))
    }

    @Test
    fun heatKeepsTheLimitUntilTheDeviceHasCooledDown() {
        assertFalse(heatLimitsFrames(false, PowerManager.THERMAL_STATUS_MODERATE))
        assertTrue(heatLimitsFrames(false, PowerManager.THERMAL_STATUS_SEVERE))
        assertTrue(heatLimitsFrames(true, PowerManager.THERMAL_STATUS_MODERATE))
        assertFalse(heatLimitsFrames(true, PowerManager.THERMAL_STATUS_LIGHT))
    }
}
