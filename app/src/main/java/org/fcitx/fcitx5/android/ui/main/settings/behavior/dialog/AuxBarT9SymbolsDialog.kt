/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior.dialog

import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.keyboard.AuxBarT9Config
import org.fcitx.fcitx5.android.ui.main.settings.theme.EffectColorPickerView
import splitties.dimensions.dp

/** Edits a private draft; neither typing nor either Cancel button can mutate layout data. */
internal object AuxBarT9SymbolsDialog {
    const val SYMBOLS_INPUT_TAG = "aux_t9_symbols_input"
    const val BACKGROUND_BUTTON_TAG = "aux_t9_background_button"

    fun show(
        context: Context,
        config: AuxBarT9Config,
        themeBackground: Int,
        onConfirm: (AuxBarT9Config) -> Unit
    ): AlertDialog {
        var backgroundColor = config.backgroundColor
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(8), context.dp(16), context.dp(8))
        }
        content.addView(TextView(context).apply {
            setText(R.string.text_keyboard_layout_aux_bar_t9_symbols_hint)
        })
        val symbols = TextInputEditText(context).apply {
            tag = SYMBOLS_INPUT_TAG
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP or Gravity.START
            minLines = 5
            maxLines = 10
            setHorizontallyScrolling(false)
            setText(config.symbols.joinToString("\n"))
            contentDescription = context.getString(R.string.text_keyboard_layout_aux_bar_t9_symbols_title)
        }
        content.addView(TextInputLayout(context).apply {
            hint = context.getString(R.string.text_keyboard_layout_aux_bar_t9_symbols_title)
            addView(
                symbols,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        })
        val background = MaterialButton(context).apply {
            tag = BACKGROUND_BUTTON_TAG
            isAllCaps = false
        }
        fun updateBackgroundLabel() {
            val value = backgroundColor?.let { "#%08X".format(it) }
                ?: context.getString(R.string.text_keyboard_layout_aux_bar_t9_background_theme)
            background.text = context.getString(R.string.text_keyboard_layout_aux_bar_t9_background_value, value)
        }
        updateBackgroundLabel()
        background.setOnClickListener {
            // Reuse the settings HSV + alpha picker, not a numeric-only color field.
            val picker = EffectColorPickerView(context, backgroundColor ?: themeBackground)
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.text_keyboard_layout_aux_bar_t9_background)
                .setView(ScrollView(context).apply { addView(picker) })
                .setNeutralButton(R.string.text_keyboard_layout_aux_bar_t9_background_theme) { _, _ ->
                    backgroundColor = null
                    updateBackgroundLabel()
                }
                .setPositiveButton(R.string.text_keyboard_layout_aux_bar_t9_background_confirm) { _, _ ->
                    backgroundColor = picker.color
                    updateBackgroundLabel()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        content.addView(background, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return MaterialAlertDialogBuilder(context)
            .setTitle(R.string.text_keyboard_layout_aux_bar_t9_symbols_title)
            .setView(ScrollView(context).apply { addView(content) })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                onConfirm(config.copy(symbols = AuxBarT9Config.parseSymbols(symbols.text?.toString().orEmpty()),
                    backgroundColor = backgroundColor))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
