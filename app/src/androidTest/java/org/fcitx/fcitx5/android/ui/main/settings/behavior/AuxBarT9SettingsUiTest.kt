/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.descendants
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.materialswitch.MaterialSwitch
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.config.UserConfigFiles
import org.fcitx.fcitx5.android.input.keyboard.AuxBarConfig
import org.fcitx.fcitx5.android.input.keyboard.AuxBarPosition
import org.fcitx.fcitx5.android.input.keyboard.AuxBarT9Config
import org.fcitx.fcitx5.android.input.keyboard.CandidateFilterMode
import org.fcitx.fcitx5.android.ui.common.MaterialSpinner
import org.fcitx.fcitx5.android.ui.common.SettingsSlider
import org.fcitx.fcitx5.android.ui.main.settings.behavior.data.LayoutDataManager
import org.fcitx.fcitx5.android.ui.main.settings.behavior.dialog.KeyEditorActivity
import org.fcitx.fcitx5.android.ui.main.settings.behavior.dialog.AuxBarT9SymbolsDialog
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

/** Opt-in device regression tests: local source only; no install is required to add them. */
@SdkSuppress(minSdkVersion = 29)
class AuxBarT9SettingsUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun field(instance: Any, name: String): Any? = instance.javaClass.getDeclaredField(name)
        .apply { isAccessible = true }.get(instance)
    private fun call(instance: Any, name: String, vararg args: Any?) = instance.javaClass.declaredMethods
        .single { it.name == name && it.parameterCount == args.size }.apply { isAccessible = true }.invoke(instance, *args)
    private fun tagged(tag: String): View = WindowInspector.getGlobalWindowViews().asSequence()
        .mapNotNull { it.findViewWithTag<View>(tag) }.first()
    private fun root(tag: String) = tagged(tag).rootView
    private fun button(root: View, id: Int) = root.findViewById<View>(id).performClick()
    private fun labels(root: View) = (root as ViewGroup).descendants.filterIsInstance<TextView>().map { it.text.toString() }.toList()
    private fun keyLabels(page: TextKeyboardLayoutEditorActivity): List<Any?> {
        val adapter = requireNotNull(field(page, "auxBarDialogKeysAdapter"))
        return (field(adapter, "keys") as List<*>).map { (it as Map<*, *>)["main"] }
    }

    private fun exercise(configured: Boolean = true, block: (TextKeyboardLayoutEditorActivity, LayoutDataManager) -> Unit) {
        val context = instrumentation.targetContext
        val profile = "aux-t9-ui-${UUID.randomUUID()}"
        val prefs = AppPrefs.getInstance().keyboard.textKeyboardLayoutProfile
        val previous = prefs.getValue()
        val file = requireNotNull(UserConfigFiles.textKeyboardLayoutJson(profile))
        val fixture = LayoutDataManager(context).apply {
            entries["rime"] = mutableListOf(mutableListOf(mutableMapOf("type" to "AlphabetKey", "main" to "a")))
            if (configured) setLayoutAuxBarConfig("rime", AuxBarConfig(AuxBarPosition.Left, 15f, pinLastKey = true,
                t9 = AuxBarT9Config(symbols = listOf("…", ":-)"))))
            setLayoutAuxBarKeys("rime", listOf(mapOf("type" to "AlphabetKey", "main" to "legacy")))
        }.exportCurrentJsonCompact()
        file.parentFile!!.mkdirs(); file.writeText(fixture)
        var activity: TextKeyboardLayoutEditorActivity? = null
        try {
            onMain { prefs.setValue(profile) }
            activity = instrumentation.startActivitySync(Intent(context, TextKeyboardLayoutEditorActivity::class.java)
                .putExtra(TextKeyboardLayoutEditorActivity.EXTRA_INITIAL_LAYOUT, "rime")
                .putExtra(TextKeyboardLayoutEditorActivity.EXTRA_INITIAL_PROFILE, profile)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as TextKeyboardLayoutEditorActivity
            val page = requireNotNull(activity)
            val deadline = SystemClock.elapsedRealtime() + 60_000
            var loaded = false
            while (!loaded && SystemClock.elapsedRealtime() < deadline) {
                onMain { loaded = field(page, "stateLoaded") == true }
                if (!loaded) SystemClock.sleep(50)
            }
            assertTrue("Editor did not load", loaded)
            onMain { block(page, field(page, "dataManager") as LayoutDataManager) }
            assertEquals("UI edits must not implicitly save to disk", fixture, file.readText())
        } finally {
            onMain { activity?.finish(); prefs.setValue(previous) }
            file.delete()
        }
    }

    @Test fun togglingT9RestoresSeparateListsAndStrokeKeepsMergedCountWithHalfSteps() = exercise { page, manager ->
        call(page, "openAuxBarDialog")
        val window = root("aux_bar_t9_switch")
        val toggle = tagged("aux_bar_t9_switch") as MaterialSwitch
        val count = tagged("aux_bar_merged_count") as SettingsSlider
        assertFalse("Old list must not be copied", keyLabels(page).contains("legacy"))
        assertTrue(manager.getLayoutAuxBarT9Config("rime").keys.isEmpty())
        assertEquals(12, count.max)
        for (step in 0..12) {
            count.progress = step
            assertTrue(labels(window).contains("显示${(step + 6) / 2f}项"))
        }
        val filter = tagged("aux_bar_filter_mode") as MaterialSpinner
        filter.setSelection(1)
        filter.onItemSelectedListener!!.onItemSelected(filter, null, 1, 1L)
        assertEquals(View.VISIBLE, count.visibility)
        toggle.isChecked = false
        assertTrue(keyLabels(page).contains("legacy"))
        assertEquals(View.GONE, count.visibility)
        toggle.isChecked = true
        assertFalse(keyLabels(page).contains("legacy"))
        val positions = tagged("aux_bar_position") as MaterialSpinner
        positions.setSelection(3)
        positions.onItemSelectedListener!!.onItemSelected(positions, null, 3, 3L)
        assertFalse(tagged("aux_t9_symbols_button").isEnabled)
        assertTrue(toggle.isChecked)
        button(window, android.R.id.button1)
        assertEquals(listOf("…", ":-)"), manager.getLayoutAuxBarT9Config("rime").symbols)
        assertTrue(manager.getLayoutAuxBarConfig("rime")!!.pinLastKey)
        assertEquals(CandidateFilterMode.STROKE, manager.getLayoutCandidateFilterMode("rime"))
    }

    @Test fun symbolCancelIsCleanAndConfirmSurvivesParentCommitFromAnUnconfiguredBar() = exercise(false) { page, manager ->
        call(page, "openAuxBarDialog")
        val parent = root("aux_bar_t9_switch")
        val positions = tagged("aux_bar_position") as MaterialSpinner
        positions.setSelection(2)
        positions.onItemSelectedListener!!.onItemSelected(positions, null, 2, 2L)
        (tagged("aux_bar_t9_switch") as MaterialSwitch).isChecked = true
        tagged("aux_t9_symbols_button").performClick()
        val symbols = tagged(AuxBarT9SymbolsDialog.SYMBOLS_INPUT_TAG) as EditText
        symbols.setText("not saved")
        button(symbols.rootView, android.R.id.button2)
        assertNull(manager.getLayoutAuxBarConfig("rime"))
        tagged("aux_t9_symbols_button").performClick()
        val edited = tagged(AuxBarT9SymbolsDialog.SYMBOLS_INPUT_TAG) as EditText
        edited.setText(" … \n\n :-) \n")
        button(edited.rootView, android.R.id.button1)
        assertEquals(AuxBarPosition.Right, manager.getLayoutAuxBarConfig("rime")!!.position)
        button(parent, android.R.id.button1)
        assertEquals(listOf("…", ":-)"), manager.getLayoutAuxBarT9Config("rime").symbols)
        assertEquals("legacy", manager.getLayoutAuxBarKeys("rime").single()["main"])
        assertTrue(manager.hasChanges())
    }

    @Test fun addEditDeleteT9ResultAlwaysUsesCapturedRoleRegardlessOfSwitch() = exercise { page, manager ->
        call(page, "openAuxBarDialog")
        val parent = root("aux_bar_t9_switch")
        (tagged("aux_bar_t9_switch") as MaterialSwitch).isChecked = false
        fun save(main: String, index: Int? = null) = Intent()
            .putExtra(KeyEditorActivity.EXTRA_RESULT_ACTION, KeyEditorActivity.RESULT_ACTION_SAVE)
            .putExtra(KeyEditorActivity.EXTRA_RESULT_KEY_DATA, hashMapOf<String, Any?>("type" to "AlphabetKey", "main" to main))
            .apply { index?.let { putExtra(KeyEditorActivity.EXTRA_KEY_INDEX, it) } }
        call(page, "applyAuxBarKeyEditorResult", save("added"), "rime", true)
        call(page, "applyAuxBarKeyEditorResult", save("edited", 0), "rime", true)
        assertEquals("edited", manager.getLayoutAuxBarT9Config("rime").keys.single()["main"])
        assertEquals("legacy", manager.getLayoutAuxBarKeys("rime").single()["main"])
        call(page, "applyAuxBarKeyEditorResult", Intent()
            .putExtra(KeyEditorActivity.EXTRA_RESULT_ACTION, KeyEditorActivity.RESULT_ACTION_DELETE)
            .putExtra(KeyEditorActivity.EXTRA_KEY_INDEX, 0), "rime", true)
        assertTrue(manager.getLayoutAuxBarT9Config("rime").keys.isEmpty())
        button(parent, android.R.id.button1)
        assertEquals(listOf("…", ":-)"), manager.getLayoutAuxBarT9Config("rime").symbols)
        assertEquals("legacy", manager.getLayoutAuxBarKeys("rime").single()["main"])
    }
}
