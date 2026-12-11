/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.update

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodSubtype
import androidx.preference.PreferenceManager
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.fcitx.fcitx5.android.BuildConfig
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.utils.Const
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class FxBuildIdentityTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val release = ReleaseInfo("fx-test", "FX test", "", emptyList(), publishedAt = 1L)

    @Before fun clearBefore() { prefs.edit().clear().commit() }
    @After fun clearAfter() { prefs.edit().clear().commit() }

    @Test fun fxIdentityUsesItsOwnRepositoryAndKeepsUpstreamManualsSeparate() {
        assertEquals("io.github.sandyyur.zhongzhougoose.fx.debug", BuildConfig.APPLICATION_ID)
        assertEquals("中州鹅 FX", context.getString(R.string.direct_rime_app_name))
        assertEquals("中州鹅 FX", context.getString(R.string.direct_rime_ime_name))
        assertEquals("中州鹅 FX", context.getString(R.string.app_name))
        assertEquals("https://github.com/sevengod007/Zhongzhou-Goose", Const.githubRepo)
        assertTrue(Const.sourceUrl.startsWith(Const.githubRepo + "/tree/"))
        assertTrue(Const.directRimeGuideUrl.startsWith(Const.upstreamGithubRepo + "/blob/docs/"))
        assertEquals(Const.githubRepo + "/releases", Const.releasesUrl)
        assertFalse(BuildConfig.UPDATE_CHECKS_ENABLED)
    }

    @Test fun pickerShowsRimeSubtypeAboveTheFxImeName() {
        val android = "http://schemas.android.com/apk/res/android"
        val parser = context.resources.getXml(R.xml.input_method)
        try {
            while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && parser.name != "subtype") { }
            assertEquals("subtype", parser.name)
            assertEquals("keyboard", parser.getAttributeValue(android, "imeSubtypeMode"))
            assertTrue(parser.getAttributeBooleanValue(android, "isAsciiCapable", false))
            assertFalse(parser.getAttributeBooleanValue(android, "overridesImplicitlyEnabledSubtype", true))
            assertEquals(R.string.direct_rime_picker_name, parser.getAttributeResourceValue(android, "label", 0))
        } finally { parser.close() }
        assertEquals("中州韵", context.getString(R.string.direct_rime_picker_name))
        assertEquals("中州鹅 FX", context.getString(R.string.app_name))
        val service = context.packageManager.getServiceInfo(ComponentName(context,
            org.fcitx.fcitx5.android.input.FcitxInputMethodService::class.java), PackageManager.GET_META_DATA)
        assertEquals("中州鹅 FX", service.loadLabel(context.packageManager).toString())
        assertEquals("中州鹅 FX", context.applicationInfo.loadLabel(context.packageManager).toString())
    }

    @Test fun legacyUpstreamCacheIsIgnoredAndFxCacheRoundTripsIndependently() {
        val legacy = Json.encodeToString(release.copy(tagName = "legacy-upstream"))
        prefs.edit().putString("update_release_cache_v1", legacy).commit()
        assertNull(UpdatePrefs.loadReleaseCache(context))
        UpdatePrefs.saveReleaseCache(context, release)
        assertEquals(release, UpdatePrefs.loadReleaseCache(context))
        assertEquals(legacy, prefs.getString("update_release_cache_v1", null))
    }

    @Test fun disabledUpdateCheckRejectsEvenAValidCacheBeforeNetworking() = runBlocking {
        UpdatePrefs.saveReleaseCache(context, release)
        for (forceRefresh in listOf(false, true)) {
            try {
                UpdateRepository.fetchLatestRelease(context, forceRefresh)
                fail("FX must not offer upstream or stale cached APKs")
            } catch (expected: IOException) {
                assertEquals(context.getString(R.string.stroke_test_update_disabled), expected.message)
            }
        }
    }
}
