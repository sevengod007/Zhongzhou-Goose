/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuxBarTabLayoutTest {

    @Test
    fun invalidInputReturnsNoHeights() {
        assertArrayEquals(IntArray(0), resolveVerticalAuxBarTabItemHeights(0, 3))
        assertArrayEquals(IntArray(0), resolveVerticalAuxBarTabItemHeights(-1, 3))
        assertArrayEquals(IntArray(0), resolveVerticalAuxBarTabItemHeights(400, 0))
        assertArrayEquals(IntArray(0), resolveVerticalAuxBarTabItemHeights(400, -1))
    }

    @Test
    fun defaultVisibleCountKeepsSixAndAHalfRowsRegardlessOfItemCount() {
        (1..8).forEach { count ->
            val heights = resolveVerticalAuxBarTabItemHeights(401, count)
            assertArrayEquals(IntArray(count) { 61 }, heights)
            if (count <= 6) assertTrue(heights.sum() < 401)
        }
        val heights = resolveVerticalAuxBarTabItemHeights(containerHeight = 650, itemCount = 8)
        assertArrayEquals(IntArray(8) { 100 }, heights)
        assertEquals(650, 6 * heights.first() + heights.first() / 2)
    }

    @Test
    fun customVisibleCountKeepsFixedRowsAndLeavesUnusedSpace() {
        (1..8).forEach { count ->
            val heights = resolveVerticalAuxBarTabItemHeights(401, count, 5f)
            assertArrayEquals(IntArray(count) { 80 }, heights)
            if (count <= 5) assertTrue(heights.sum() <= 401)
            else assertTrue(heights.sum() > 401)
        }
        val heights = resolveVerticalAuxBarTabItemHeights(containerHeight = 500, itemCount = 8, visibleCount = 5f)
        assertArrayEquals(IntArray(8) { 100 }, heights)
        assertArrayEquals(
            IntArray(6) { 100 },
            resolveVerticalAuxBarTabItemHeights(containerHeight = 500, itemCount = 6, visibleCount = 5f)
        )
    }

    @Test
    fun singleSyllableUsesOnlyOneConfiguredSlot() {
        assertArrayEquals(intArrayOf(100), resolveVerticalAuxBarTabItemHeights(500, 1, 5f))
        assertArrayEquals(intArrayOf(100), resolveVerticalAuxBarTabItemHeights(650, 1))
        assertArrayEquals(intArrayOf(61), resolveVerticalAuxBarTabItemHeights(401, 1))
    }

    @Test
    fun changingItemCountDoesNotResizeExistingRows() {
        listOf(8, 1, 2, 6, 12, 1).forEach { count ->
            assertArrayEquals(IntArray(count) { 100 },
                resolveVerticalAuxBarTabItemHeights(500, count, 5f))
        }
    }

    @Test
    fun rowsFollowViewportChangesAndStayPositiveInTinyViewports() {
        for (count in listOf(1, 3, 8)) {
            assertArrayEquals(IntArray(count) { 60 }, resolveVerticalAuxBarTabItemHeights(300, count, 5f))
            assertArrayEquals(IntArray(count) { 40 }, resolveVerticalAuxBarTabItemHeights(200, count, 5f))
            assertArrayEquals(IntArray(count) { 1 }, resolveVerticalAuxBarTabItemHeights(1, count, 5f))
        }
    }

    @Test
    fun rowHeightsUseNormalizedVisibleCountEvenForOneSyllable() {
        assertArrayEquals(intArrayOf(150), resolveVerticalAuxBarTabItemHeights(450, 1, 0f))
        assertArrayEquals(intArrayOf(50), resolveVerticalAuxBarTabItemHeights(450, 1, 99f))
        for (invalid in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertArrayEquals(intArrayOf(100), resolveVerticalAuxBarTabItemHeights(650, 1, invalid))
        }
    }

    @Test
    fun visibleCountIsClampedToSupportedRange() {
        assertEquals(3f, AuxBarConfig.normalizeTabVisibleCount(0f))
        assertEquals(9f, AuxBarConfig.normalizeTabVisibleCount(99f))
        assertEquals(6.5f, AuxBarConfig.normalizeTabVisibleCount(null))
        assertEquals(6.5f, AuxBarConfig.normalizeTabVisibleCount(Float.NaN))
        assertEquals(5f, AuxBarConfig.normalizeTabVisibleCount(5f))
    }
}
