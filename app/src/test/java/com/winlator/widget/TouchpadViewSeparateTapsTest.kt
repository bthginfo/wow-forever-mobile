package com.winlator.widget

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.winlator.renderer.XServerRenderer
import com.winlator.xserver.Pointer
import com.winlator.xserver.ScreenInfo
import com.winlator.xserver.XServer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class TouchpadViewSeparateTapsTest {
    private val server = mockk<XServer>(relaxed = true).also {
        XServer::class.java.getField("screenInfo").apply { isAccessible = true }.set(it, ScreenInfo(1000, 500))
        every { it.renderer } returns mockk<XServerRenderer>(relaxed = true)
        every { it.isRelativeMouseMovement } returns false
    }
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val view = TouchpadView(activity, server, false).apply {
        activity.setContentView(this, ViewGroup.LayoutParams(1000, 500))
        measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY),
        )
        layout(0, 0, 1000, 500)
        setTouchscreenMode(true)
        setSeparateWideTaps(true)
    }

    @Test
    fun twoThumbsOnBothSkillArcsClickBothSkills() {
        tapTogether(150f, 850f)
        shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS)
        verifyOrder {
            server.injectPointerMove(150, 300)
            server.injectPointerButtonPress(Pointer.Button.BUTTON_LEFT)
            server.injectPointerButtonRelease(Pointer.Button.BUTTON_LEFT)
            server.injectPointerMove(850, 300)
            server.injectPointerButtonPress(Pointer.Button.BUTTON_LEFT)
            server.injectPointerButtonRelease(Pointer.Button.BUTTON_LEFT)
        }
        verify(exactly = 0) { server.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT) }
    }

    @Test
    fun twoFingersCloseTogetherStillRightClick() {
        tapTogether(450f, 550f)
        shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS)
        verify(exactly = 1) { server.injectPointerButtonPress(Pointer.Button.BUTTON_RIGHT) }
        verify(exactly = 0) { server.injectPointerButtonPress(Pointer.Button.BUTTON_LEFT) }
    }

    private fun tapTogether(first: Float, second: Float) {
        val secondDown = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val secondUp = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        send(MotionEvent.ACTION_DOWN, first)
        send(secondDown, first, second)
        send(secondUp, first, second)
        send(MotionEvent.ACTION_UP, first)
    }

    private fun send(action: Int, vararg xs: Float) {
        val event = MotionEvent.obtain(
            0L, 10L, action, xs.size,
            Array(xs.size) { index ->
                MotionEvent.PointerProperties().apply {
                    id = index
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                }
            },
            Array(xs.size) { index ->
                MotionEvent.PointerCoords().apply {
                    x = xs[index]
                    y = 300f
                }
            },
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        view.onTouchEvent(event)
        event.recycle()
    }
}
