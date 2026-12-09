/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import org.junit.Assert.*
import org.junit.Test

class StrokeGestureSensitivityTest {
    @Test fun middleDefaultIsLessSensitiveWhileMaximumPreservesPreviousThreshold() {
        assertEquals(100, StrokeGestureSensitivity.MAX_VALUE)
        assertEquals(50, StrokeGestureSensitivity.DEFAULT_VALUE)
        for (density in listOf(0.75f, 1f, 1.5f, 2f, 3.5f)) {
            for (slop in listOf(0f, 8f * density, 18f * density, 36f * density)) {
                assertEquals(maxOf(12f * density, slop), threshold(StrokeGestureSensitivity.MAX_VALUE, density, slop), 0f)
                assertEquals(maxOf(18f * density, slop), threshold(StrokeGestureSensitivity.DEFAULT_VALUE, density, slop), 0f)
            }
        }
    }

    @Test fun higherSensitivityMeansShorterTakeoverDistanceButNeverShorterThanOriginal() {
        assertEquals(24f, threshold(0), 0f)
        assertEquals(21f, threshold(25), 0f)
        assertEquals(18f, threshold(50), 0f)
        assertEquals(15f, threshold(75), 0f)
        assertEquals(12f, threshold(100), 0f)
        for (value in 0 until 100) {
            assertTrue(threshold(value) > threshold(value + 1))
        }
        for (density in listOf(0.75f, 1f, 2f, 3.5f)) {
            for (slop in listOf(0f, 8f * density, 18f * density, 36f * density)) {
                for (value in 0..100) {
                    assertTrue(threshold(value, density, slop) >= maxOf(12f * density, slop))
                }
            }
        }
    }

    @Test fun platformTouchSlopIsAlwaysTheLowerBound() {
        for (value in 0..100) {
            assertTrue(threshold(value, 2f, 18f) >= 18f)
            assertEquals(60f, threshold(value, 2f, 60f), 0f)
        }
        assertEquals(12f, threshold(100, 1f, 8f), 0f)
    }

    @Test fun densityScalesAllDistancesWithoutChangingSensitivityDirection() {
        for (value in 0..100) {
            assertEquals(threshold(value) * 3f, threshold(value, 3f), 0.00001f)
        }
    }

    @Test fun restoredOutOfRangeValuesAreBoundedWithoutIntegerOverflow() {
        for (value in listOf(Int.MIN_VALUE, -1)) assertEquals(threshold(0), threshold(value), 0f)
        for (value in listOf(101, Int.MAX_VALUE)) assertEquals(threshold(100), threshold(value), 0f)
    }

    @Test fun malformedDisplayMetricsNeverProduceNaNOrAnUnboundedThreshold() {
        for (density in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, -2f)) {
            assertEquals(18f, threshold(StrokeGestureSensitivity.DEFAULT_VALUE, density), 0f)
        }
        for (slop in listOf(Float.NaN, Float.POSITIVE_INFINITY, -2f)) {
            assertEquals(18f, threshold(StrokeGestureSensitivity.DEFAULT_VALUE, 1f, slop), 0f)
        }
    }

    @Test fun sameMovementPassesThroughAtLowSensitivityButCapturesAtHighSensitivity() {
        val low = tracker(0)
        low.begin(0f, 0f, 0)
        low.move(16f, 0f, 20, finalPoint = true)
        assertEquals(StrokeGestureTracker.Stage.PENDING, low.stage)
        assertNull(low.finish())
        val high = tracker(100)
        high.begin(0f, 0f, 0)
        high.move(16f, 0f, 20, finalPoint = true)
        assertEquals(StrokeGestureTracker.Stage.CAPTURED, high.stage)
        assertEquals('h', high.finish())
    }

    @Test fun highestSensitivityCapturesAtOriginalBoundaryButNotBelowIt() {
        for (density in listOf(0.75f, 1f, 2f, 3.5f)) {
            val highest = StrokeGestureTracker(threshold(100, density, 8f * density), 1.5f * density, 300)
            highest.begin(0f, 0f, 0)
            highest.move(11f * density, 0f, 20, finalPoint = true)
            assertEquals(StrokeGestureTracker.Stage.PENDING, highest.stage)
            assertNull(highest.finish())
            highest.begin(0f, 0f, 0)
            highest.move(12f * density, 0f, 20, finalPoint = true)
            assertEquals(StrokeGestureTracker.Stage.CAPTURED, highest.stage)
            assertEquals('h', highest.finish())

            val middle = StrokeGestureTracker(threshold(50, density, 8f * density), 1.5f * density, 300)
            middle.begin(0f, 0f, 0)
            middle.move(12f * density, 0f, 20, finalPoint = true)
            assertEquals(StrokeGestureTracker.Stage.PENDING, middle.stage)
            assertNull(middle.finish())
            middle.begin(0f, 0f, 0)
            middle.move(17f * density, 0f, 20, finalPoint = true)
            assertEquals(StrokeGestureTracker.Stage.PENDING, middle.stage)
            assertNull(middle.finish())
            middle.begin(0f, 0f, 0)
            middle.move(18f * density, 0f, 20, finalPoint = true)
            assertEquals(StrokeGestureTracker.Stage.CAPTURED, middle.stage)
            assertEquals('h', middle.finish())
        }
    }

    @Test fun sensitivityDoesNotBypassLongPressCancellationOrGeometry() {
        for (value in listOf(0, 50, 100)) {
            val tracker = tracker(value)
            tracker.begin(0f, 0f, 0)
            tracker.move(100f, 0f, 300, finalPoint = true)
            assertEquals(StrokeGestureTracker.Stage.PASSTHROUGH, tracker.stage)
            assertNull(tracker.finish())
            tracker.begin(0f, 0f, 0)
            tracker.move(100f, 0f, 20)
            tracker.cancel()
            tracker.move(200f, 0f, 30, finalPoint = true)
            assertNull(tracker.finish())
            tracker.begin(0f, 0f, 0)
            tracker.move(-100f, 100f, 20, finalPoint = true)
            assertEquals('p', tracker.finish())
        }
    }

    private fun threshold(value: Int, density: Float = 1f, slop: Float = 0f) =
        StrokeGestureSensitivity.thresholdPx(value, density, slop)

    private fun tracker(value: Int) = StrokeGestureTracker(threshold(value, slop = 8f), 1.5f, 300)
}
