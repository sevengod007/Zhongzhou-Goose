/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import kotlin.math.roundToInt

/** Pure sizing for the T9 side bar; the input always includes the actual last key. */
internal object AuxBarT9Layout {
    const val MAX_VISIBLE_KEYS = 4

    /** The separate last key never takes more than half the syllable container. */
    fun lastKeyHeight(
        containerHeight: Int,
        keyboardRowCount: Int,
        keyRowHeights: List<Float?>,
        lastKeyboardRowPercent: Float
    ): Int {
        if (containerHeight <= 0 || keyRowHeights.isEmpty()) return 0

        val rowCount = keyboardRowCount.coerceAtLeast(1)
        val height = if (keyRowHeights.size <= rowCount) {
            distributeHeight(containerHeight, normalizePercents(keyRowHeights)).last()
        } else {
            val percent = keyRowHeights.last().validPercent()
                ?: lastKeyboardRowPercent.validPercent()
                ?: (100f / rowCount)
            (containerHeight * percent / 100f).roundToInt()
        }
        val minimum = if (containerHeight >= 2) 1 else 0
        return height.coerceIn(minimum, containerHeight / 2)
    }

    /**
     * Heights for every key except the actual last one. Four is a visible-slot limit,
     * not a data limit: additional keys keep their slots and scroll in the caller.
     */
    fun idleItemHeights(
        viewportHeight: Int,
        keyboardRowCount: Int,
        keyRowHeights: List<Float?>
    ): IntArray {
        val groupCount = keyRowHeights.size - 1
        if (viewportHeight <= 0 || groupCount <= 0) return IntArray(0)

        if (keyRowHeights.size > keyboardRowCount.coerceAtLeast(1)) {
            val visibleCount = groupCount.coerceAtMost(MAX_VISIBLE_KEYS)
            if (viewportHeight < visibleCount) return IntArray(groupCount) { 1 }
            // Repeat an exact integer-pixel period. Flooring every item separately
            // would leave a sliver of a fifth key in a 401/403px viewport.
            val base = viewportHeight / visibleCount
            val remainder = viewportHeight % visibleCount
            return IntArray(groupCount) { index ->
                base + if (index % visibleCount < remainder) 1 else 0
            }
        }
        // Normalize the idle group on its own; the separate last key has no weight here.
        return distributeHeight(viewportHeight, normalizePercents(keyRowHeights.dropLast(1)))
    }

    private fun Float?.validPercent(): Float? =
        this?.takeIf { it.isFinite() && it in 1f..100f }

    /** BaseKeyboard's remaining-share/normalization rules, with invalid input unset. */
    private fun normalizePercents(percents: List<Float?>): List<Float> {
        if (percents.isEmpty()) return emptyList()
        val valid = percents.map { it.validPercent() }
        val definedSum = valid.filterNotNull().sum()
        val undefinedCount = valid.count { it == null }
        val distributed = if (undefinedCount == 0) {
            valid.map { it ?: 0f }
        } else {
            val share = (100f - definedSum).coerceAtLeast(0f) / undefinedCount
            valid.map { it ?: share }
        }
        val sum = distributed.sum()
        if (!sum.isFinite() || sum <= 0f) {
            return List(percents.size) { 100f / percents.size }
        }
        return distributed.map { it * 100f / sum }
    }

    /** Bound each rounded allocation to the remaining pixels, then fill exactly. */
    private fun distributeHeight(containerHeight: Int, percents: List<Float>): IntArray {
        var used = 0
        return IntArray(percents.size) { index ->
            val remaining = containerHeight - used
            val height = if (index == percents.lastIndex) {
                remaining
            } else {
                (containerHeight * percents[index] / 100f).roundToInt()
                    .coerceIn(0, remaining)
            }
            used += height
            height
        }
    }
}
