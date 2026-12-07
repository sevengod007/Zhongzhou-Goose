/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import org.junit.Assert.*
import org.junit.Test

/** Pure JVM geometry/state tests; source only, not executed locally. */
class StrokeGestureTrackerTest {
    private fun tracker() = StrokeGestureTracker(12f, 1.5f, 300)

    @Test fun fiveDirectionsAndTurnAreDistinct() {
        val paths = listOf(
            'h' to floatArrayOf(0f, 0f, 100f, 0f),
            's' to floatArrayOf(0f, 0f, 0f, 100f),
            'p' to floatArrayOf(100f, 0f, 0f, 100f),
            'n' to floatArrayOf(0f, 0f, 100f, 100f),
            'z' to floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f)
        )
        paths.forEach { (expected, path) -> assertEquals(expected, StrokeShape.classify(path)) }
        assertEquals('h', StrokeShape.classify(floatArrayOf(0f, 100f, 100f, 0f)))
        assertNull(StrokeShape.classify(floatArrayOf(0f, 100f, 0f, 0f)))
        assertNull(StrokeShape.classify(floatArrayOf(0f, 0f, Float.NaN, 1f)))
    }

    @Test fun shortTapAndLongPressNeverCapture() {
        val t = tracker()
        t.begin(0f, 0f, 0)
        t.move(3f, 2f, 30)
        assertEquals(StrokeGestureTracker.Stage.PENDING, t.stage)
        assertNull(t.finish())
        t.begin(0f, 0f, 0)
        t.move(50f, 0f, 300)
        assertEquals(StrokeGestureTracker.Stage.PASSTHROUGH, t.stage)
        t.move(100f, 0f, 301)
        assertNull(t.finish())
        t.begin(0f, 0f, 0)
        t.move(50f, 0f, 10, held = true)
        assertEquals(StrokeGestureTracker.Stage.PASSTHROUGH, t.stage)
    }

    @Test fun capturedPathSurvivesLongPressDeadlineButCancelNeverRevives() {
        val t = tracker()
        t.begin(0f, 0f, 0)
        t.move(20f, 0f, 20)
        t.move(100f, 0f, 500, held = true)
        assertEquals('h', t.finish())
        t.begin(0f, 0f, 1000)
        t.move(30f, 0f, 1010)
        t.cancel()
        t.move(100f, 0f, 1020)
        assertEquals(StrokeGestureTracker.Stage.CANCELLED, t.stage)
        assertNull(t.finish())
        t.begin(0f, 0f, 2000)
        t.move(0f, 100f, 2010)
        assertEquals('s', t.finish())
    }

    @Test fun pathStorageAndDurationAreBounded() {
        val t = tracker()
        t.begin(0f, 0f, 0)
        repeat(600) { t.move((it + 1) * 2f, 0f, (it + 1).toLong()) }
        assertEquals(StrokeGestureTracker.Stage.CANCELLED, t.stage)
        assertNull(t.finish())
        t.begin(0f, 0f, 0)
        t.move(100f, 0f, 10_001)
        assertEquals(StrokeGestureTracker.Stage.CANCELLED, t.stage)
    }
}
