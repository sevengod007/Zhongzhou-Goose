/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior.dialog

import android.app.Activity
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.core.view.descendants
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.keyboard.AuxBarT9Config
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorApplicationShadow
import org.fcitx.fcitx5.android.ui.main.settings.theme.AlphaPreviewSlider
import org.fcitx.fcitx5.android.ui.main.settings.theme.EffectColorPickerView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 28], application = FcitxApplication::class, shadows = [EditorApplicationShadow::class])
class AuxBarT9SymbolsDialogTest {
    private fun exercise(block: (Activity) -> Unit) {
        val page = Robolectric.buildActivity(Activity::class.java)
        page.get().setTheme(R.style.Theme_FcitxSettings_Base_Light)
        page.setup()
        try { block(page.get()) } finally {
            ShadowDialog.getShownDialogs().forEach { it.dismiss() }
            page.pause().stop().destroy()
        }
    }
    private fun input(dialog: AlertDialog) = (dialog.window!!.decorView as ViewGroup)
        .descendants.filterIsInstance<EditText>().single()
    private fun background(dialog: AlertDialog) = dialog.window!!.decorView
        .findViewWithTag<android.view.View>(AuxBarT9SymbolsDialog.BACKGROUND_BUTTON_TAG)

    @Test fun confirmationTrimsBlankLinesAndPreservesMultiCharacterSymbolsAndKeys() = exercise { activity ->
        val key = mapOf<String, Any?>("type" to "BackspaceKey", "tap" to mapOf("text" to "old"))
        val original = AuxBarT9Config(keys = listOf(key))
        var saved: AuxBarT9Config? = null
        val dialog = AuxBarT9SymbolsDialog.show(activity, original, 0xff121212.toInt()) { saved = it }
        input(dialog).setText("  …  \n\n  :-) \n   \n中文\n")
        assertNull(saved)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(listOf("…", ":-)", "中文"), saved!!.symbols)
        assertEquals(listOf(key), saved!!.keys)
        assertNull(saved!!.backgroundColor)
        assertEquals(AuxBarT9Config.DEFAULT_SYMBOLS, original.symbols)
    }

    @Test fun cancelAfterEditingSymbolsOrConfirmingNestedColorDoesNotPublishDraft() = exercise { activity ->
        val original = AuxBarT9Config(backgroundColor = 0x40123456)
        var calls = 0
        val dialog = AuxBarT9SymbolsDialog.show(activity, original, 0xff121212.toInt()) { calls++ }
        input(dialog).setText("not committed")
        background(dialog).performClick()
        val color = ShadowDialog.getLatestDialog() as AlertDialog
        color.getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        assertEquals(0, calls)
        assertEquals(0x40123456, original.backgroundColor)
    }

    @Test fun realPickerRetainsAlphaAndThemeResetIsOnlyCommittedBySymbolConfirmation() = exercise { activity ->
        var saved: AuxBarT9Config? = null
        val original = AuxBarT9Config(backgroundColor = 0x40123456)
        val dialog = AuxBarT9SymbolsDialog.show(activity, original, 0xff121212.toInt()) { saved = it }
        background(dialog).performClick()
        val color = ShadowDialog.getLatestDialog() as AlertDialog
        val descendants = (color.window!!.decorView as ViewGroup).descendants.toList()
        val picker = descendants.filterIsInstance<EffectColorPickerView>().single()
        assertEquals(0x40123456, picker.color)
        assertEquals(1, descendants.filterIsInstance<AlphaPreviewSlider>().size)
        color.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertNull(saved)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(0x40123456, saved!!.backgroundColor)

        val reset = AuxBarT9SymbolsDialog.show(activity, saved!!, 0xff121212.toInt()) { saved = it }
        background(reset).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
        assertEquals(0x40123456, saved!!.backgroundColor)
        reset.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertNull(saved!!.backgroundColor)
    }

    @Test fun blankOnlyInputIsAnExplicitEmptySymbolListAndNestedCancelKeepsColor() = exercise { activity ->
        var saved: AuxBarT9Config? = null
        val dialog = AuxBarT9SymbolsDialog.show(activity, AuxBarT9Config(backgroundColor = 0x00123456),
            0xff121212.toInt()) { saved = it }
        input(dialog).setText("\n \n\t")
        background(dialog).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertTrue(saved!!.symbols.isEmpty())
        assertEquals(0x00123456, saved!!.backgroundColor)
    }
}
