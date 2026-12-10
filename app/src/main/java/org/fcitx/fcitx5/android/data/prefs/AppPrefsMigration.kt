/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.prefs

import android.content.SharedPreferences
import androidx.core.content.edit
import org.fcitx.fcitx5.android.input.keyboard.StrokeGestureSensitivity
import org.fcitx.fcitx5.android.utils.DeviceUtil
import timber.log.Timber

object AppPrefsMigration {

    private const val MIGRATION_VERSION_KEY = "app_prefs_migration_version"
    private const val KEYPRESS_WORKAROUND_MIGRATION_VERSION = 2
    private const val STROKE_SENSITIVITY_MIGRATION_VERSION = 3
    private const val STROKE_SENSITIVITY_KEY = "stroke_gesture_sensitivity"

    fun apply(sharedPreferences: SharedPreferences) {
        val version = sharedPreferences.getInt(MIGRATION_VERSION_KEY, 0)
        if (version >= STROKE_SENSITIVITY_MIGRATION_VERSION) {
            return
        }

        val legacySensitivity = if (sharedPreferences.contains(STROKE_SENSITIVITY_KEY)) {
            sharedPreferences.all[STROKE_SENSITIVITY_KEY] as? Int
        } else null
        sharedPreferences.edit(commit = true) {
            if (version < KEYPRESS_WORKAROUND_MIGRATION_VERSION) {
                val enabled = DeviceUtil.isVivoOriginOS || DeviceUtil.isMIUI
                putBoolean("vivo_keypress_workaround", enabled)
            }
            if (legacySensitivity != null) {
                putString(
                    STROKE_SENSITIVITY_KEY,
                    StrokeGestureSensitivity.fromLegacyValue(legacySensitivity).name
                )
            }
            putInt(MIGRATION_VERSION_KEY, STROKE_SENSITIVITY_MIGRATION_VERSION)
        }
        if (legacySensitivity != null) {
            Timber.i("Migrated stroke gesture sensitivity=$legacySensitivity to named level")
        }
    }
}
