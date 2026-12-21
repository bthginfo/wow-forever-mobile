package app.gamenative.ui.screen.xserver

import android.app.Application
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.winlator.widget.TouchpadView
import com.winlator.xserver.XKeycode
import com.winlator.xserver.XServer
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MobileTouchFeelTest {
    private val game = mockk<XServer>(relaxed = true)
    private val pad = mockk<TouchpadView>(relaxed = true)
    private val layout = MobileLayout.fit(1536f, 709f, 32f, 0f, 0f)
    private val controls = MobileTouchControls(8f).apply {
        attach(game, pad)
        updateLayout(layout)
        togglePlaying()
    }

    @Test
    fun theStickZoneReachesTheEdgesWithoutCoveringOtherControlsOrTheSkillArc() {
        val zone = layout.stickZone
        assertTrue(zone.contains(layout.stick.topLeft))
        assertTrue(zone.contains(layout.stick.bottomRight - Offset(1f, 1f)))
        assertEquals(32f, zone.left, .001f)
        assertEquals(709f, zone.bottom, .001f)
        assertTrue(zone.right > layout.stick.right + layout.stick.width * .4f)
        // The left skill arc starts 23 % above the bottom edge.
        assertTrue(zone.top > 709f * (1f - .23f))
        assertFalse(zone.overlaps(layout.camera))
        for (bounds in layout.shortcuts.values) assertFalse(zone.overlaps(bounds))
    }

    @Test
    fun aMovedStickTakesItsZoneWithItAndStaysInsideTheSafeArea() {
        val moved = MobileLayout.fit(
            1536f, 709f, 32f, 0f, 0f, 12f,
            positions = mapOf(MobileHudElement.Movement to Offset(0f, 0f)),
        )
        val safeArea = Rect(32f, 12f, 1536f, 709f)
        assertTrue(moved.stickZone.contains(moved.stick.center))
        assertEquals(safeArea.left, moved.stickZone.left, .001f)
        assertEquals(safeArea.top, moved.stickZone.top, .001f)
    }

    @Test
    fun aTouchBesideTheStickMovesTheCharacterInsteadOfClickingTheWorld() {
        val beside = Offset(layout.stick.right + layout.stick.width * .3f, layout.stick.center.y)
        assertFalse(layout.stick.contains(beside))
        assertTrue(layout.stickZone.contains(beside))

        send(MotionEvent.ACTION_DOWN, 3, beside)
        assertNotNull(controls.stickAnchor)
        send(MotionEvent.ACTION_MOVE, 3, beside - Offset(0f, layout.stick.width))
        send(MotionEvent.ACTION_UP, 3, beside - Offset(0f, layout.stick.width))

        verifyOrder {
            game.injectKeyPress(XKeycode.KEY_W, 0, false)
            game.injectKeyRelease(XKeycode.KEY_W)
        }
        verify(exactly = 0) { pad.onTouchEvent(any()) }
        assertNull(controls.stickAnchor)
    }

    @Test
    fun touchesOutsideTheStickZoneStillReachTheGame() {
        val world = Offset(768f, 300f)
        assertFalse(layout.stickZone.contains(world))
        send(MotionEvent.ACTION_DOWN, 3, world)
        assertNull(controls.stickAnchor)
        verify { pad.onTouchEvent(any()) }
    }

    @Test
    fun jumpIsHeldForAsLongAsTheThumbStaysOnIt() {
        val jump = layout.shortcuts.getValue(MobileShortcut.Jump).center
        send(MotionEvent.ACTION_DOWN, 5, jump)
        verify { game.injectKeyPress(XKeycode.KEY_SPACE, 0, false) }
        verify(exactly = 0) { game.injectKeyRelease(XKeycode.KEY_SPACE) }
        assertEquals(setOf(MobileShortcut.Jump), controls.pressedShortcuts)

        send(MotionEvent.ACTION_UP, 5, jump)
        verify(exactly = 1) { game.injectKeyRelease(XKeycode.KEY_SPACE) }
        assertEquals(emptySet<MobileShortcut>(), controls.pressedShortcuts)
    }

    @Test
    fun targetAndInteractFireOnTouchDown() {
        val target = layout.shortcuts.getValue(MobileShortcut.Target).center
        send(MotionEvent.ACTION_DOWN, 6, target)
        verifyOrder {
            game.injectKeyPress(XKeycode.KEY_CTRL_L, 0, false)
            game.injectKeyPress(XKeycode.KEY_SHIFT_L, 0, false)
            game.injectKeyPress(XKeycode.KEY_F12, 0, false)
            game.injectKeyRelease(XKeycode.KEY_F12)
        }
        // Lifting the finger elsewhere neither repeats nor cancels the press.
        send(MotionEvent.ACTION_UP, 6, Offset(768f, 300f))
        verify(exactly = 1) { game.injectKeyPress(XKeycode.KEY_F12, 0, false) }
        verify(exactly = 0) { pad.onTouchEvent(any()) }
    }

    @Test
    fun aCancelledGestureReleasesAHeldJump() {
        val jump = layout.shortcuts.getValue(MobileShortcut.Jump).center
        send(MotionEvent.ACTION_DOWN, 5, jump)
        send(MotionEvent.ACTION_CANCEL, 5, jump)
        verify(exactly = 1) { game.injectKeyRelease(XKeycode.KEY_SPACE) }
        assertEquals(emptySet<MobileShortcut>(), controls.pressedShortcuts)

        send(MotionEvent.ACTION_DOWN, 5, jump)
        controls.useLoginControls()
        verify(exactly = 2) { game.injectKeyRelease(XKeycode.KEY_SPACE) }
    }

    @Test
    fun pushingTheStickFarUpKeepsRunningUntilTheStickIsTouchedAgain() {
        val start = layout.stick.center
        val lock = start - Offset(0f, layout.stick.width * (AUTO_RUN_REACH + .1f))
        send(MotionEvent.ACTION_DOWN, 3, start)
        send(MotionEvent.ACTION_MOVE, 3, start - Offset(0f, layout.stick.width))
        assertFalse(controls.autoRunReady)
        send(MotionEvent.ACTION_MOVE, 3, lock)
        assertTrue(controls.autoRunReady)
        send(MotionEvent.ACTION_UP, 3, lock)
        assertTrue(controls.autoRun)
        assertNull(controls.stickAnchor)
        verify(exactly = 0) { game.injectKeyRelease(XKeycode.KEY_W) }

        // Tapping the world, jumping and opening the bags all leave the character running.
        send(MotionEvent.ACTION_DOWN, 4, Offset(768f, 300f))
        send(MotionEvent.ACTION_UP, 4, Offset(768f, 300f))
        send(MotionEvent.ACTION_DOWN, 5, layout.shortcuts.getValue(MobileShortcut.Jump).center)
        send(MotionEvent.ACTION_UP, 5, layout.shortcuts.getValue(MobileShortcut.Jump).center)
        assertTrue(controls.autoRun)
        verify(exactly = 0) { game.injectKeyRelease(XKeycode.KEY_W) }

        send(MotionEvent.ACTION_DOWN, 3, start)
        send(MotionEvent.ACTION_UP, 3, start)
        assertFalse(controls.autoRun)
        verify(exactly = 1) { game.injectKeyPress(XKeycode.KEY_W, 0, false) }
        verify(exactly = 1) { game.injectKeyRelease(XKeycode.KEY_W) }
    }

    @Test
    fun autoRunEndsInTheBackgroundAndNeedsAStraightPushThatWasNotCancelled() {
        val start = layout.stick.center
        val lock = start - Offset(0f, layout.stick.width * 2f)
        send(MotionEvent.ACTION_DOWN, 3, start)
        send(MotionEvent.ACTION_MOVE, 3, start + Offset(layout.stick.width * 1.6f, -layout.stick.width * 2f))
        assertFalse(controls.autoRunReady)
        send(MotionEvent.ACTION_MOVE, 3, lock)
        send(MotionEvent.ACTION_CANCEL, 3, lock)
        assertFalse(controls.autoRun)

        send(MotionEvent.ACTION_DOWN, 3, start)
        send(MotionEvent.ACTION_MOVE, 3, lock)
        send(MotionEvent.ACTION_UP, 3, lock)
        assertTrue(controls.autoRun)
        controls.onBackgrounding()
        assertFalse(controls.autoRun)
        verify(exactly = 2) { game.injectKeyRelease(XKeycode.KEY_W) }
    }

    @Test
    fun aControllerHidesTheControlsUntilAThumbReturnsToThem() {
        controls.onControllerInput()
        assertTrue(controls.controlsHidden)
        val jump = layout.shortcuts.getValue(MobileShortcut.Jump).center
        send(MotionEvent.ACTION_DOWN, 4, jump)
        // A controller stick that is held during a tap must not cancel the tap.
        controls.onControllerInput()
        send(MotionEvent.ACTION_UP, 4, jump)
        verify(exactly = 2) { pad.onTouchEvent(any()) }
        verify(exactly = 0) { game.injectKeyPress(XKeycode.KEY_SPACE, 0, false) }
        assertTrue(controls.controlsHidden)

        send(MotionEvent.ACTION_DOWN, 3, layout.stick.center)
        assertFalse(controls.controlsHidden)
        assertNotNull(controls.stickAnchor)
        // The controller doesn't take over while a thumb is on the stick.
        controls.onControllerInput()
        assertFalse(controls.controlsHidden)
        send(MotionEvent.ACTION_UP, 3, layout.stick.center)
    }

    @Test
    fun controlsThePlayerHidStayHiddenAndPassAllTouchesToTheGame() {
        controls.hideControls(true)
        send(MotionEvent.ACTION_DOWN, 3, layout.stick.center)
        send(MotionEvent.ACTION_UP, 3, layout.stick.center)
        assertTrue(controls.controlsHidden)
        assertNull(controls.stickAnchor)
        verify(exactly = 2) { pad.onTouchEvent(any()) }
        controls.hideControls(false)
        assertFalse(controls.controlsHidden)
    }

    @Test
    fun scaledControlsStayInsideTheSafeAreaAndApart() {
        for ((width, height) in listOf(1536f to 709f, 1000f to 750f, 800f to 800f)) {
            for (scale in listOf(HUD_SCALE_RANGE.start, 1f, HUD_SCALE_RANGE.endInclusive)) {
                val scaled = MobileLayout.fit(width, height, 0f, 0f, 0f, scale = scale)
                val bounds = listOf(scaled.stick, scaled.camera) + scaled.shortcuts.values
                for ((index, first) in bounds.withIndex()) {
                    assertTrue(first.left >= 0f && first.top >= 0f && first.right <= width && first.bottom <= height)
                    for (second in bounds.drop(index + 1)) assertFalse("$width x $height at $scale", first.overlaps(second))
                }
            }
        }
    }

    @Test
    fun doneLeavesTheSkillEditorEvenWhenTheLauncherCannotReadTheArcs() {
        val pending = mutableListOf<(Boolean) -> Unit>()
        val editing = MobileTouchControls(8f).apply {
            attach(game, pad) { request, complete ->
                request()
                pending += complete
            }
            togglePlaying()
        }
        editing.openHudEditor(MobileHudEditor.Skills)
        editing.closeHudEditor()
        assertTrue(editing.savingArc)
        assertEquals(MobileHudEditor.Skills, editing.hudEditor)

        pending.single()(false)
        assertNull(editing.hudEditor)
        assertFalse(editing.savingArc)
        verifyOrder {
            game.injectKeyPress(XKeycode.KEY_F7, 0, false)
            game.injectKeyPress(XKeycode.KEY_F1, 0, false)
            game.injectKeyPress(XKeycode.KEY_K, 0, false)
        }

        editing.openHudEditor(MobileHudEditor.Skills)
        editing.closeHudEditor()
        pending.last()(true)
        assertNull(editing.hudEditor)
        verify { game.injectKeyPress(XKeycode.KEY_J, 0, false) }
        // Ctrl+Shift+End and Delete open Friends and Collections; the arc transfer must not use them.
        verify(exactly = 0) { game.injectKeyPress(XKeycode.KEY_END, 0, false) }
        verify(exactly = 0) { game.injectKeyPress(XKeycode.KEY_DEL, 0, false) }
    }

    private fun send(action: Int, id: Int, position: Offset) {
        val event = MotionEvent.obtain(
            100L, 140L, action, 1,
            arrayOf(
                MotionEvent.PointerProperties().apply {
                    this.id = id
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                },
            ),
            arrayOf(
                MotionEvent.PointerCoords().apply {
                    x = position.x
                    y = position.y
                },
            ),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        try {
            assertTrue(controls.route(event))
        } finally {
            event.recycle()
        }
    }
}
