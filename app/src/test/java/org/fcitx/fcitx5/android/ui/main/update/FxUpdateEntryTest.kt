/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.update

import android.content.Intent
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.ui.common.SettingsUiActivity
import org.fcitx.fcitx5.android.ui.main.AboutFragment
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorApplicationShadow
import org.fcitx.fcitx5.android.utils.Const
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = FcitxApplication::class,
    shadows = [EditorApplicationShadow::class])
class FxUpdateEntryTest {
    private class HostActivity : SettingsUiActivity()

    private fun page(block: (HostActivity, AboutFragment) -> Unit) {
        val controller = Robolectric.buildActivity(HostActivity::class.java).setup().visible()
        try {
            val fragment = AboutFragment()
            controller.get().supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, fragment).commitNow()
            block(controller.get(), fragment)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun PreferenceGroup.findTitle(title: CharSequence): Preference {
        for (index in 0 until preferenceCount) {
            val preference = getPreference(index)
            if (preference !is PreferenceGroup && preference.title == title) return preference
            if (preference is PreferenceGroup) {
                runCatching { preference.findTitle(title) }.getOrNull()?.let { return it }
            }
        }
        error("Missing preference: $title")
    }

    @Test fun disabledUpdaterKeepsManualFxReleaseEntryAndVersionWithoutNewVersionBadge() = page { activity, fragment ->
        val brand = requireNotNull(fragment.findPreference<Preference>("about_brand"))
        assertEquals(activity.getString(R.string.direct_rime_app_name), brand.title)
        assertNotNull(brand.icon)
        val builds = fragment.preferenceScreen.findTitle(activity.getString(R.string.direct_rime_about_builds))
        assertEquals(activity.getString(R.string.stroke_test_update_disabled), builds.summary)
        builds.performClick()
        val releases = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, releases.action)
        assertEquals(Const.releasesUrl, releases.data.toString())
        val version = requireNotNull(fragment.findPreference<Preference>("current_version"))
        assertEquals(Const.versionName, version.summary)
        version.performClick()
        assertEquals(Const.releasesUrl, shadowOf(activity).nextStartedActivity.data.toString())
    }

    @Test fun sourceAndUpstreamManualAndCreditsKeepTheirSeparateDestinations() = page { activity, fragment ->
        for ((title, url) in listOf(
            R.string.source_code to Const.sourceUrl,
            R.string.direct_rime_about_guide to Const.directRimeGuideUrl,
            R.string.direct_rime_about_credits to Const.upstreamGithubRepo
        )) {
            fragment.preferenceScreen.findTitle(activity.getString(title)).performClick()
            val intent = shadowOf(activity).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(url, intent.data.toString())
        }
    }
}
