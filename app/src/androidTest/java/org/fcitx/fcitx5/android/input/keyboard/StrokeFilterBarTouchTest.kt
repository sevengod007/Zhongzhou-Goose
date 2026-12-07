/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.StrokeActionContext
import org.fcitx.fcitx5.android.core.StrokeActionTarget
import org.fcitx.fcitx5.android.core.StrokeFilterState
import org.fcitx.fcitx5.android.core.StrokeOperation
import org.fcitx.fcitx5.android.data.theme.ThemePreset
import org.fcitx.fcitx5.android.ui.main.update.UpdateMirrorListActivity
import org.junit.Assert.*
import org.junit.Test

/** Real Android widgets/touch routing. Test source only until run on an emulator/device. */
class StrokeFilterBarTouchTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val first = StrokeActionContext(21, 8)

    private fun texts(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun button(bar: StrokeFilterBar, label: Int): TextView =
        texts(bar).single { it.contentDescription?.toString() == bar.context.getString(label) }

    private fun touch(view: View, action: Int, down: Long) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
            view.width / 2f, view.height / 2f, 0)
        try { view.dispatchTouchEvent(event) } finally { event.recycle() }
    }

    @Test fun fiveCategoriesAndUndoClearRemainSeparateInBothOrientations() = withWindow { host ->
        for (vertical in listOf(true, false)) {
            val calls = mutableListOf<StrokeActionTarget>()
            val bar = create(host, vertical, calls)
            bar.bind(StrokeFilterState("hs", true, false, first))
            val labels = listOf(R.string.stroke_filter_horizontal, R.string.stroke_filter_vertical,
                R.string.stroke_filter_left_falling, R.string.stroke_filter_dot, R.string.stroke_filter_turn)
            val operations = listOf(StrokeOperation.HORIZONTAL, StrokeOperation.VERTICAL,
                StrokeOperation.LEFT_FALLING, StrokeOperation.DOT, StrokeOperation.TURN)
            assertEquals(7, texts(bar).count { it.isClickable })
            labels.forEachIndexed { index, label ->
                val key = button(bar, label)
                assertTrue(key.width > 0 && key.height > 0)
                assertTrue(key.isEnabled)
                key.performClick()
                assertEquals(StrokeActionTarget(first, operations[index]), calls.last())
            }
            button(bar, R.string.stroke_filter_undo).performClick()
            assertEquals(StrokeOperation.UNDO, calls.last().operation)
            button(bar, R.string.stroke_filter_clear).performClick()
            assertEquals(StrokeOperation.CLEAR, calls.last().operation)
            host.removeView(bar)
        }
    }

    @Test fun zeroMatchesAndUnavailableAppendStillAllowUndoAndClear() = withWindow { host ->
        val calls = mutableListOf<StrokeActionTarget>()
        val bar = create(host, true, calls)
        bar.bind(StrokeFilterState("zzzz", false, true, first))
        assertEquals(View.VISIBLE, bar.visibility)
        val status = texts(bar).single { !it.isClickable }
        assertTrue(status.text.contains(host.context.getString(R.string.stroke_filter_incomplete)))
        assertTrue(status.contentDescription.toString().contains(host.context.getString(R.string.stroke_filter_truncated)))
        assertFalse(button(bar, R.string.stroke_filter_horizontal).isEnabled)
        assertTrue(button(bar, R.string.stroke_filter_undo).isEnabled)
        assertTrue(button(bar, R.string.stroke_filter_clear).isEnabled)
        button(bar, R.string.stroke_filter_undo).performClick()
        assertEquals(StrokeOperation.UNDO, calls.single().operation)
        bar.bind(StrokeFilterState("", false, false, first))
        assertFalse(button(bar, R.string.stroke_filter_undo).isEnabled)
    }

    @Test fun heldTapKeepsDownIdentityAndCancelDoesNotDispatch() {
        lateinit var bar: StrokeFilterBar
        lateinit var key: TextView
        val calls = mutableListOf<StrokeActionTarget>()
        val next = StrokeActionContext(22, 1)
        val down = SystemClock.uptimeMillis()
        withWindowAsync { host, onMain ->
            onMain {
                bar = create(host, false, calls)
                bar.bind(StrokeFilterState("", true, false, first))
                key = button(bar, R.string.stroke_filter_horizontal)
                touch(key, MotionEvent.ACTION_DOWN, down)
                bar.bind(StrokeFilterState("", true, false, next))
                touch(key, MotionEvent.ACTION_UP, down)
            }
            instrumentation.waitForIdleSync()
            onMain {
                // Native/backend rejects this stale target; the view must not silently retarget.
                assertEquals(listOf(StrokeActionTarget(first, StrokeOperation.HORIZONTAL)), calls)
                calls.clear()
                val again = SystemClock.uptimeMillis()
                touch(key, MotionEvent.ACTION_DOWN, again)
                touch(key, MotionEvent.ACTION_CANCEL, again)
            }
            instrumentation.waitForIdleSync()
            onMain { assertTrue(calls.isEmpty()) }
        }
    }

    private fun create(host: FrameLayout, vertical: Boolean, calls: MutableList<StrokeActionTarget>): StrokeFilterBar {
        val bar = StrokeFilterBar(host.context, ThemePreset.MaterialLight, vertical) { calls += it }
        val width = if (vertical) 120 else 700
        val height = if (vertical) 560 else 140
        host.addView(bar, FrameLayout.LayoutParams(width, height))
        bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        bar.layout(0, 0, width, height)
        assertTrue(bar.isAttachedToWindow)
        return bar
    }

    private fun withWindow(block: (FrameLayout) -> Unit) = withWindowAsync { host, onMain ->
        onMain { block(host) }
    }

    private fun withWindowAsync(block: (FrameLayout, (() -> Unit) -> Unit) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, UpdateMirrorListActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
        instrumentation.waitForIdleSync()
        lateinit var host: FrameLayout
        try {
            onMain { host = FrameLayout(activity); activity.setContentView(host) }
            block(host, ::onMain)
        } finally {
            onMain { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun onMain(block: () -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync { try { block() } catch (error: Throwable) { failure = error } }
        failure?.let { throw it }
    }
}
