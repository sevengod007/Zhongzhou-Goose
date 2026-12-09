/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.Context
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceUi
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.ui.main.settings.behavior.KeyboardGroupFragment
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorApplicationShadow
import org.fcitx.fcitx5.android.ui.main.settings.search.SettingsSearchIndex
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = FcitxApplication::class, shadows = [EditorApplicationShadow::class])
class StrokeGestureSensitivityPreferenceTest {
    private val context = RuntimeEnvironment.getApplication()
    private val storage = context.getSharedPreferences("stroke-gesture-sensitivity-test", Context.MODE_PRIVATE)
    private val key = "stroke_gesture_sensitivity"

    @Before fun clearStorage() { assertTrue(storage.edit().clear().commit()) }

    @Test fun freshInstallPreservesOptInAndUsesMiddleDefaultWithoutWritingIt() {
        val prefs = AppPrefs(storage).keyboard
        assertFalse(prefs.strokeGestureEnabled.getValue())
        assertEquals(50, prefs.strokeGestureSensitivity.getValue())
        assertFalse(storage.contains(key))
        assertEquals(18f, StrokeGestureSensitivity.thresholdPx(prefs.strokeGestureSensitivity.getValue(), 1f, 8f), 0f)
    }

    @Test fun sliderFollowsTheSwitchAndIsKeptInTheBehaviorGroup() {
        val prefs = AppPrefs(storage).keyboard
        val ui = prefs.managedPreferencesUi
        val switchIndex = ui.indexOfFirst { it.key == prefs.strokeGestureEnabled.key }
        val sensitivity = ui[switchIndex + 1] as ManagedPreferenceUi.SeekBarInt
        assertEquals(key, sensitivity.key)
        assertEquals(R.string.stroke_gesture_sensitivity, sensitivity.title)
        assertEquals(0, sensitivity.min)
        assertEquals(100, sensitivity.max)
        assertEquals(50, sensitivity.defaultValue)
        assertEquals(1, sensitivity.step)
        assertFalse(sensitivity.isEnabled())
        prefs.strokeGestureEnabled.setValue(true)
        assertTrue(sensitivity.isEnabled())
        prefs.strokeGestureEnabled.setValue(false)
        assertFalse(sensitivity.isEnabled())
        assertTrue(key in KeyboardGroupFragment.KEYS_BY_GROUP.getValue(KeyboardGroupFragment.GROUP_BEHAVIOR))
    }

    @Test fun sensitivitySurvivesRecreationAndTogglingWithoutChangingOtherSettings() {
        val prefs = AppPrefs(storage).keyboard
        prefs.longPressDelay.setValue(470)
        prefs.strokeGestureSensitivity.setValue(83)
        prefs.strokeGestureEnabled.setValue(true)
        prefs.strokeGestureEnabled.setValue(false)
        val restored = AppPrefs(storage).keyboard
        assertFalse(restored.strokeGestureEnabled.getValue())
        assertEquals(83, restored.strokeGestureSensitivity.getValue())
        assertEquals(470, restored.longPressDelay.getValue())
    }

    @Test fun wrongTypeDefaultsAndOutOfRangeValuesAreSafeAtTheGestureBoundary() {
        assertTrue(storage.edit().putString(key, "invalid").commit())
        val prefs = AppPrefs(storage).keyboard
        assertEquals(50, prefs.strokeGestureSensitivity.getValue())
        for ((value, expected) in listOf(Int.MIN_VALUE to 24f, Int.MAX_VALUE to 12f)) {
            prefs.strokeGestureSensitivity.setValue(value)
            assertEquals(expected, StrokeGestureSensitivity.thresholdPx(prefs.strokeGestureSensitivity.getValue(), 1f, 8f), 0f)
        }
    }

    @Test fun searchEntryTargetsTheBehaviorPageAndExactPreference() {
        val entry = SettingsSearchIndex.entries(context).single { it.titleRes == R.string.stroke_gesture_sensitivity }
        assertEquals(SettingsRoute.KeyboardGroup(KeyboardGroupFragment.GROUP_BEHAVIOR), entry.route)
        assertEquals(key, entry.preferenceKey)
        assertTrue(entry.keywords.contains("灵敏度"))
        assertTrue(entry.keywords.contains("误触"))
    }
}
