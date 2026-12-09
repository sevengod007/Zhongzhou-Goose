/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

/** Only the takeover distance changes; sampling, timeouts and stroke geometry stay unchanged. */
internal object StrokeGestureSensitivity {
    const val MIN_VALUE = 0
    const val MAX_VALUE = 100
    const val DEFAULT_VALUE = 50

    fun thresholdPx(sensitivity: Int, density: Float, touchSlopPx: Float): Float {
        val value = sensitivity.coerceIn(MIN_VALUE, MAX_VALUE)
        // 0 / 50 / 100 correspond to 24 / 18 / 12 dp before the platform safety floor.
        // The highest sensitivity matches the original 12dp threshold; the default is 50 (18dp).
        val scale = 2f - (value - MIN_VALUE).toFloat() / (MAX_VALUE - MIN_VALUE)
        val safeDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
        val safeSlop = touchSlopPx.takeIf { it.isFinite() && it >= 0f } ?: 0f
        return maxOf(12f * safeDensity * scale, safeSlop)
    }
}
