/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AuxBarT9LayoutTest {
    private val invalidPercents = listOf(
        null, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
        -100f, 0f, 0.5f, 100.01f, Float.MAX_VALUE
    )

    @Test
    fun visibleLimitIsFourNotAKeyCountLimit() {
        assertEquals(4, AuxBarT9Layout.MAX_VISIBLE_KEYS)
        assertArrayEquals(IntArray(8) { 100 }, AuxBarT9Layout.idleItemHeights(400, 4, List(9) { null }))
    }

    @Test
    fun zeroKeysNeverCreateAnIdleOrSeparateKey() {
        for (height in listOf(Int.MIN_VALUE, -1, 0, 1, 400, Int.MAX_VALUE)) {
            assertEquals(0, AuxBarT9Layout.lastKeyHeight(height, 4, emptyList(), 25f))
            assertArrayEquals(IntArray(0), AuxBarT9Layout.idleItemHeights(height, 4, emptyList()))
        }
    }

    @Test
    fun nonPositiveDimensionsReturnZeroOrEmptyForExistingKeys() {
        for (height in listOf(Int.MIN_VALUE, -1, 0)) {
            for (count in listOf(1, 4, 5, 9)) {
                val keys = List<Float?>(count) { 25f }
                assertEquals(0, AuxBarT9Layout.lastKeyHeight(height, 4, keys, 25f))
                assertArrayEquals(IntArray(0), AuxBarT9Layout.idleItemHeights(height, 4, keys))
            }
        }
    }

    @Test
    fun oneKeyIsOnlyTheActualLastKeyAndStillReservesSyllableRoom() {
        for (rows in listOf(3, 4, 6)) {
            assertEquals(200, AuxBarT9Layout.lastKeyHeight(401, rows, listOf(null), 25f))
            assertArrayEquals(IntArray(0), AuxBarT9Layout.idleItemHeights(401, rows, listOf(40f)))
        }
    }

    @Test
    fun keyCountAndKeyboardRowMatrixKeepsFourPlusOneAnExplicitChoice() {
        val counts = listOf(0, 1, 4, 5, 9)
        val expectedLast = mapOf(
            3 to listOf(0, 300, 180, 180, 180),
            4 to listOf(0, 300, 150, 180, 180),
            6 to listOf(0, 300, 150, 120, 180)
        )
        val expectedIdle = mapOf(
            3 to listOf(intArrayOf(), intArrayOf(), intArrayOf(201, 200, 200), intArrayOf(151, 150, 150, 150), intArrayOf(151, 150, 150, 150, 151, 150, 150, 150)),
            4 to listOf(intArrayOf(), intArrayOf(), intArrayOf(200, 200, 201), intArrayOf(151, 150, 150, 150), intArrayOf(151, 150, 150, 150, 151, 150, 150, 150)),
            6 to listOf(intArrayOf(), intArrayOf(), intArrayOf(200, 200, 201), intArrayOf(150, 150, 150, 151), intArrayOf(151, 150, 150, 150, 151, 150, 150, 150))
        )
        for (rows in listOf(3, 4, 6)) {
            counts.forEachIndexed { index, count ->
                val keys = List<Float?>(count) { null }
                val message = "rows=$rows count=$count"
                assertEquals(message, expectedLast.getValue(rows)[index], AuxBarT9Layout.lastKeyHeight(600, rows, keys, 30f))
                assertArrayEquals(message, expectedIdle.getValue(rows)[index], AuxBarT9Layout.idleItemHeights(601, rows, keys))
            }
        }
    }

    @Test
    fun sparseLastUsesRemainderInsteadOfRoundingItsOwnPercent() {
        assertEquals(100, AuxBarT9Layout.lastKeyHeight(403, 4, List(4) { null }, 10f))
        assertEquals(79, AuxBarT9Layout.lastKeyHeight(400, 4, listOf(null, null, null, 20f), 10f))
    }

    @Test
    fun sparseNullsShareOnlyTheRemainingPercent() {
        val keys = listOf(10f, null, null, 20f)
        assertEquals(80, AuxBarT9Layout.lastKeyHeight(400, 4, keys, 99f))
        assertArrayEquals(intArrayOf(30, 135, 135), AuxBarT9Layout.idleItemHeights(300, 4, keys))
    }

    @Test
    fun fullyDefinedSparsePercentsAreNormalizedEvenBelowOneHundred() {
        assertEquals(134, AuxBarT9Layout.lastKeyHeight(400, 4, listOf(10f, 10f, 10f), 1f))
        assertArrayEquals(intArrayOf(151, 150), AuxBarT9Layout.idleItemHeights(301, 4, listOf(10f, 10f, 10f)))
    }

    @Test
    fun sparseIdleNormalizesOnlyTheGroupWithoutTheActualLast() {
        assertArrayEquals(intArrayOf(50, 100, 151), AuxBarT9Layout.idleItemHeights(301, 4, listOf(10f, 20f, 30f, 40f)))
        assertArrayEquals(intArrayOf(50, 100, 151), AuxBarT9Layout.idleItemHeights(301, 4, listOf(10f, 20f, 30f, 100f)))
    }

    @Test
    fun overfullSparsePercentsNormalizeAndLeaveNullsAtZero() {
        val keys = listOf(80f, 80f, null, 40f)
        assertEquals(80, AuxBarT9Layout.lastKeyHeight(400, 4, keys, 25f))
        assertArrayEquals(intArrayOf(150, 150, 0), AuxBarT9Layout.idleItemHeights(300, 4, keys))
    }

    @Test
    fun aFullyUsedSparseShareStillLeavesTheActualLastOnePixel() {
        val keys = listOf(100f, null, null, null)
        assertEquals(1, AuxBarT9Layout.lastKeyHeight(400, 4, keys, 25f))
        assertArrayEquals(intArrayOf(300, 0, 0), AuxBarT9Layout.idleItemHeights(300, 4, keys))
    }

    @Test
    fun invalidSparsePercentsAreUnsetRatherThanWeightsOrNaN() {
        for (invalid in invalidPercents) {
            val keys = listOf(invalid, invalid, invalid, 20f)
            assertEquals(79, AuxBarT9Layout.lastKeyHeight(400, 4, keys, 25f))
            assertArrayEquals(intArrayOf(100, 100, 101), AuxBarT9Layout.idleItemHeights(301, 4, keys))
        }
    }

    @Test
    fun allUnsetOrInvalidPercentsFallBackToEqualShares() {
        for (invalid in invalidPercents) {
            val keys = List(4) { invalid }
            assertEquals(100, AuxBarT9Layout.lastKeyHeight(403, 4, keys, Float.NaN))
            assertArrayEquals(intArrayOf(101, 101, 100), AuxBarT9Layout.idleItemHeights(302, 4, keys))
        }
    }

    @Test
    fun validPercentEndpointsAreInclusiveInBothBranches() {
        assertEquals(10, AuxBarT9Layout.lastKeyHeight(1000, 4, listOf(33f, 33f, 33f, 1f), 25f))
        assertEquals(500, AuxBarT9Layout.lastKeyHeight(1000, 4, listOf(null, null, null, 100f), 25f))
        assertEquals(10, AuxBarT9Layout.lastKeyHeight(1000, 3, listOf(null, null, null, 1f), 25f))
        assertEquals(500, AuxBarT9Layout.lastKeyHeight(1000, 3, listOf(null, null, null, 100f), 25f))
    }

    @Test
    fun denseLastUsesTheActualFinalCustomPercentNotTheFourthKey() {
        val keys = listOf(90f, 80f, 70f, 60f, 50f, 40f, 30f, 20f, 10f)
        assertEquals(40, AuxBarT9Layout.lastKeyHeight(400, 4, keys, 25f))
        assertArrayEquals(IntArray(8) { 100 }, AuxBarT9Layout.idleItemHeights(400, 4, keys))
    }

    @Test
    fun denseLastPercentIsAbsoluteNotRenormalizedAgainstOtherKeys() {
        assertEquals(120, AuxBarT9Layout.lastKeyHeight(400, 4, listOf(100f, 100f, 100f, 100f, 30f), 10f))
    }

    @Test
    fun denseMissingOrInvalidLastUsesValidMainKeyboardLastRow() {
        for (invalid in invalidPercents) {
            assertEquals(72, AuxBarT9Layout.lastKeyHeight(400, 4, listOf(100f, 100f, 100f, 100f, invalid), 18f))
        }
    }

    @Test
    fun denseExplicitFinalPercentWinsEvenWhenTheMainRowIsInvalid() {
        for (invalidMain in invalidPercents.filterNotNull()) {
            assertEquals(68, AuxBarT9Layout.lastKeyHeight(400, 4, listOf(null, null, null, null, 17f), invalidMain))
        }
    }

    @Test
    fun denseInvalidCustomAndMainPercentsFallBackToKeyboardRowCount() {
        for (rows in listOf(3, 4, 6)) {
            for (invalid in invalidPercents) {
                for (invalidMain in invalidPercents.filterNotNull()) {
                    assertEquals(600 / rows, AuxBarT9Layout.lastKeyHeight(600, rows, List(9) { invalid }, invalidMain))
                }
            }
        }
    }

    @Test
    fun denseIdleIgnoresCustomWeightsAndKeepsAllScrollableExtras() {
        assertArrayEquals(intArrayOf(134, 133, 133), AuxBarT9Layout.idleItemHeights(400, 3, listOf(1f, 99f, null, 10f)))
        assertArrayEquals(intArrayOf(101, 101, 101, 100), AuxBarT9Layout.idleItemHeights(403, 4, List(5) { 99f }))
        val heights = AuxBarT9Layout.idleItemHeights(403, 6, List(9) { Float.NaN })
        assertArrayEquals(intArrayOf(101, 101, 101, 100, 101, 101, 101, 100), heights)
        assertTrue(heights.sum() > 403)
    }

    @Test
    fun oversizedFinalKeyIsClampedInSparseAndDenseModes() {
        for (rows in listOf(3, 4, 6)) {
            assertEquals(200, AuxBarT9Layout.lastKeyHeight(401, rows, listOf(1f, 99f), 25f))
            assertEquals(200, AuxBarT9Layout.lastKeyHeight(401, rows, List(9) { 100f }, 25f))
            assertEquals(200, AuxBarT9Layout.lastKeyHeight(401, rows, List(9) { null }, 100f))
        }
    }

    @Test
    fun rowCountIsCoercedBeforeBranchingOrDividing() {
        for (rows in listOf(Int.MIN_VALUE, -1, 0, 1)) {
            assertEquals(200, AuxBarT9Layout.lastKeyHeight(400, rows, listOf(null), Float.NaN))
            assertEquals(200, AuxBarT9Layout.lastKeyHeight(400, rows, listOf(null, null), Float.NaN))
            assertArrayEquals(intArrayOf(401), AuxBarT9Layout.idleItemHeights(401, rows, listOf(null, null)))
            assertArrayEquals(intArrayOf(134, 134, 133), AuxBarT9Layout.idleItemHeights(401, rows, List(4) { null }))
        }
    }

    @Test
    fun tinyDimensionsPreserveTheHalfHeightCapWithoutDivisionByZero() {
        for (count in listOf(1, 4, 5, 9)) {
            for (rows in listOf(0, 3, 4, 6)) {
                val keys = List<Float?>(count) { 100f }
                assertEquals(0, AuxBarT9Layout.lastKeyHeight(1, rows, keys, 100f))
                assertEquals(1, AuxBarT9Layout.lastKeyHeight(2, rows, keys, 100f))
                assertEquals(1, AuxBarT9Layout.lastKeyHeight(3, rows, keys, 100f))
            }
        }
        assertArrayEquals(IntArray(8) { 1 }, AuxBarT9Layout.idleItemHeights(1, 4, List(9) { null }))
    }

    @Test
    fun sparseRoundingCannotOverallocateATinyViewport() {
        assertArrayEquals(intArrayOf(1, 1, 0, 0), AuxBarT9Layout.idleItemHeights(2, 6, List(5) { null }))
        assertArrayEquals(intArrayOf(0, 0, 0, 1), AuxBarT9Layout.idleItemHeights(1, 6, List(5) { null }))
        assertEquals(1, AuxBarT9Layout.lastKeyHeight(2, 4, List(4) { null }, 25f))
    }

    @Test
    fun finalIdleItemUsesRemainderForExactPixelFill() {
        assertArrayEquals(intArrayOf(34, 34, 33), AuxBarT9Layout.idleItemHeights(101, 4, List(4) { null }))
        assertArrayEquals(intArrayOf(101, 101, 100), AuxBarT9Layout.idleItemHeights(302, 4, List(4) { null }))
    }

    @Test
    fun resizingRecomputesSparseAndDenseHeightsWithoutCachedState() {
        val sparse = List<Float?>(4) { null }
        val dense = List<Float?>(9) { null }
        val heights = listOf(400, 401, 0, -1, 2, 800, 400)
        val expectedSparseLast = listOf(100, 101, 0, 0, 1, 200, 100)
        val expectedDenseLast = listOf(100, 100, 0, 0, 1, 200, 100)
        val expectedSparseIdle = listOf(intArrayOf(133, 133, 134), intArrayOf(134, 134, 133), intArrayOf(), intArrayOf(), intArrayOf(1, 1, 0), intArrayOf(267, 267, 266), intArrayOf(133, 133, 134))
        val expectedDenseIdle = listOf(IntArray(8) { 100 }, intArrayOf(101, 100, 100, 100, 101, 100, 100, 100), intArrayOf(), intArrayOf(), IntArray(8) { 1 }, IntArray(8) { 200 }, IntArray(8) { 100 })
        heights.forEachIndexed { index, height ->
            assertEquals(expectedSparseLast[index], AuxBarT9Layout.lastKeyHeight(height, 4, sparse, 25f))
            assertEquals(expectedDenseLast[index], AuxBarT9Layout.lastKeyHeight(height, 4, dense, 25f))
            assertArrayEquals(expectedSparseIdle[index], AuxBarT9Layout.idleItemHeights(height, 4, sparse))
            assertArrayEquals(expectedDenseIdle[index], AuxBarT9Layout.idleItemHeights(height, 4, dense))
        }
    }

    @Test
    fun maximumIntDimensionsDoNotOverflowOrProduceNegativeHeights() {
        val height = Int.MAX_VALUE
        assertEquals(height / 2, AuxBarT9Layout.lastKeyHeight(height, 4, listOf(100f), 25f))
        assertEquals(height / 2, AuxBarT9Layout.lastKeyHeight(height, 4, List(9) { 100f }, 25f))
        assertArrayEquals(IntArray(8) { if (it % 4 < 3) height / 4 + 1 else height / 4 },
            AuxBarT9Layout.idleItemHeights(height, 4, List(9) { null }))
        val sparse = AuxBarT9Layout.idleItemHeights(height, Int.MAX_VALUE, List(9) { null })
        assertEquals(height.toLong(), sparse.sumOf { it.toLong() })
        assertTrue(sparse.all { it >= 0 })
    }

    @Test
    fun sparseMatrixExactlyFillsTheViewportAcrossRoundingAndInvalidInputs() {
        val patterns = listOf<List<Float?>>(
            listOf(null), listOf(10f, 20f, null), listOf(80f, 80f, null),
            listOf(1f, 100f), invalidPercents
        )
        for (rows in listOf(1, 3, 4, 6)) {
            for (count in 2..rows) {
                for (height in 1..127) {
                    for (pattern in patterns) {
                        val keys = List(count) { pattern[it % pattern.size] }
                        val idle = AuxBarT9Layout.idleItemHeights(height, rows, keys)
                        assertEquals(count - 1, idle.size)
                        assertEquals(height, idle.sum())
                        assertTrue(idle.all { it in 0..height })
                        assertTrue(AuxBarT9Layout.lastKeyHeight(height, rows, keys, 25f) in 0..height / 2)
                    }
                }
            }
        }
    }

    @Test
    fun deterministicMixedInputFuzzPreservesBoundsLengthAndModeInvariants() {
        val random = Random(20261212)
        val pool = invalidPercents + listOf(1f, 7f, 20f, 33.333f, 50f, 80f, 100f)
        val dimensions = listOf(Int.MIN_VALUE, -1, 0, 1, 2, 3, 7, 127, 400, 601, Int.MAX_VALUE)
        val rows = listOf(Int.MIN_VALUE, -1, 0, 1, 3, 4, 6, Int.MAX_VALUE)
        repeat(4000) {
            val height = dimensions[random.nextInt(dimensions.size)]
            val rowCount = rows[random.nextInt(rows.size)]
            val count = random.nextInt(13)
            val keys = List(count) { pool[random.nextInt(pool.size)] }
            val mainPercent = pool[random.nextInt(pool.size)] ?: Float.NaN
            val last = AuxBarT9Layout.lastKeyHeight(height, rowCount, keys, mainPercent)
            val idle = AuxBarT9Layout.idleItemHeights(height, rowCount, keys)
            if (height <= 0 || count == 0) assertEquals(0, last)
            else assertTrue(last in 0..height / 2)
            if (height <= 0 || count <= 1) {
                assertEquals(0, idle.size)
            } else {
                assertEquals(count - 1, idle.size)
                if (count <= rowCount.coerceAtLeast(1)) {
                    assertEquals(height.toLong(), idle.sumOf { it.toLong() })
                    assertTrue(idle.all { it in 0..height })
                } else {
                    val slots = minOf(count - 1, 4)
                    val base = height / slots
                    val remainder = height % slots
                    idle.forEachIndexed { index, item ->
                        val expected = if (height < slots) 1
                            else base + if (index % slots < remainder) 1 else 0
                        assertEquals(expected, item)
                    }
                    if (height >= slots) assertEquals(height.toLong(), idle.take(slots).sumOf { it.toLong() })
                }
            }
        }
    }

    @Test
    fun everyDenseFourSlotWindowFillsOddPixelViewportsExactly() {
        for (height in listOf(4, 7, 401, 403, 407, Int.MAX_VALUE)) {
            val heights = AuxBarT9Layout.idleItemHeights(height, 4, List(13) { null })
            assertEquals(12, heights.size)
            for (first in 0..8) {
                assertEquals(height.toLong(), heights.slice(first until first + 4).sumOf { it.toLong() })
            }
            assertTrue(heights.all { it > 0 })
        }
    }

    @Test
    fun finalKeyRemainsPresentWhenOtherSparseKeysConsumeAllWeight() {
        for (height in listOf(2, 3, 400, 403, Int.MAX_VALUE)) {
            assertEquals(1, AuxBarT9Layout.lastKeyHeight(height, 4, listOf(100f, null, null, null), 25f))
        }
        assertEquals(0, AuxBarT9Layout.lastKeyHeight(1, 4, listOf(100f, null, null, null), 25f))
    }

    @Test
    fun tinyDenseViewportsKeepEveryScrollableKeyAtLeastOnePixelHigh() {
        for (height in 1..3) {
            val heights = AuxBarT9Layout.idleItemHeights(height, 4, List(9) { null })
            assertEquals(8, heights.size)
            assertTrue(heights.all { it == 1 })
        }
    }

    @Test
    fun callsDoNotMutateInputsOrShareReturnedArrays() {
        val keys = mutableListOf<Float?>(10f, null, 30f, 20f)
        val before = keys.toList()
        val idle = AuxBarT9Layout.idleItemHeights(300, 4, keys)
        val expected = idle.copyOf()
        AuxBarT9Layout.lastKeyHeight(400, 4, keys, 25f)
        idle[0] = -123
        assertEquals(before, keys)
        assertArrayEquals(expected, AuxBarT9Layout.idleItemHeights(300, 4, keys))
    }
}
