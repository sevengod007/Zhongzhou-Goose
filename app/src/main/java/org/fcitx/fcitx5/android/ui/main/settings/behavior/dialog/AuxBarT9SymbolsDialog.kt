/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior.dialog

import android.app.Dialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.keyboard.AuxBarConfig
import org.fcitx.fcitx5.android.input.keyboard.AuxBarT9Config
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorUi
import org.fcitx.fcitx5.android.ui.main.settings.theme.ThemeColorEditorActivity
import splitties.dimensions.dp

/** Private draft, including when the existing color editor Activity temporarily covers the dialog. */
internal class AuxBarT9SymbolsDialog : DialogFragment() {
    private var symbolsText = ""
    private var backgroundColor: Int? = null
    private var backgroundColorRef: String? = null
    private var symbolsInput: TextInputEditText? = null
    private var colorRows: LinearLayout? = null
    private val colorEditor = registerForActivityResult(ThemeColorEditorActivity.Contract()) { result ->
        if (result?.fieldName == COLOR_FIELD) {
            backgroundColor = result.color
            backgroundColorRef = null
            renderColorRow()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val draft = savedInstanceState ?: requireArguments()
        symbolsText = draft.getString(SYMBOLS_TEXT).orEmpty()
        backgroundColor = if (draft.containsKey(BACKGROUND_COLOR)) draft.getInt(BACKGROUND_COLOR) else null
        backgroundColorRef = draft.getString(BACKGROUND_REF)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SYMBOLS_TEXT, symbolsInput?.text?.toString() ?: symbolsText)
        backgroundColor?.let { outState.putInt(BACKGROUND_COLOR, it) } ?: outState.remove(BACKGROUND_COLOR)
        outState.putString(BACKGROUND_REF, backgroundColorRef)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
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
            setText(symbolsText)
            contentDescription = context.getString(R.string.text_keyboard_layout_aux_bar_t9_symbols_title)
        }
        symbolsInput = symbols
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
        val rows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(12), context.dp(4), context.dp(12), context.dp(4))
        }
        colorRows = rows
        renderColorRow()
        content.addView(EditorUi.card(context, rows), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = context.dp(12)
        })
        content.addView(TextView(context).apply {
            setText(R.string.text_keyboard_layout_aux_bar_t9_background)
            textSize = 13f
            setPadding(0, context.dp(6), 0, 0)
        })
        return MaterialAlertDialogBuilder(context)
            .setTitle(R.string.text_keyboard_layout_aux_bar_t9_symbols_title)
            .setView(ScrollView(context).apply { addView(content) })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val result = Bundle(requireArguments()).apply {
                    putStringArrayList(SYMBOLS, ArrayList(AuxBarT9Config.parseSymbols(symbols.text?.toString().orEmpty())))
                    remove(BACKGROUND_COLOR)
                    backgroundColor?.let { putInt(BACKGROUND_COLOR, it) }
                    putString(BACKGROUND_REF, backgroundColorRef)
                }
                parentFragmentManager.setFragmentResult(RESULT_KEY, result)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
    }

    private fun renderColorRow() {
        val rows = colorRows ?: return
        val context = requireContext()
        val themeBackground = requireArguments().getInt(THEME_BACKGROUND)
        rows.removeAllViews()
        rows.addView(KeyColorEditor.createRow(context,
            R.string.text_keyboard_layout_key_background_color, backgroundColor, backgroundColorRef,
            themeBackground, onClick = {
                KeyColorEditor.showOptions(context,
                    R.string.text_keyboard_layout_key_background_color, COLOR_FIELD,
                    backgroundColor, backgroundColorRef, themeBackground,
                    launchColor = { colorEditor.launch(it) },
                    onChange = { color, ref ->
                        backgroundColor = color
                        backgroundColorRef = ref
                        renderColorRow()
                    })
            }).apply { tag = BACKGROUND_BUTTON_TAG }, LinearLayout.LayoutParams(-1, -2))
    }

    override fun onDestroyView() {
        symbolsText = symbolsInput?.text?.toString() ?: symbolsText
        symbolsInput = null
        colorRows = null
        super.onDestroyView()
    }

    companion object {
        const val SYMBOLS_INPUT_TAG = "aux_t9_symbols_input"
        const val BACKGROUND_BUTTON_TAG = "aux_t9_background_button"
        const val RESULT_KEY = "aux_t9_symbols_result"
        const val ENTRY = "entry"
        const val PROFILE = "profile"
        const val SYMBOLS = "symbols"
        const val BACKGROUND_COLOR = "background_color"
        const val BACKGROUND_REF = "background_color_ref"
        const val BAR_DRAFT = "bar_draft"
        private const val TAG = "aux_t9_symbols_dialog"
        private const val SYMBOLS_TEXT = "symbols_text"
        private const val THEME_BACKGROUND = "theme_background"
        private const val COLOR_FIELD = "aux_t9_background"

        fun show(
            activity: FragmentActivity,
            config: AuxBarT9Config,
            themeBackground: Int,
            entry: String,
            profile: String,
            barConfig: AuxBarConfig? = null
        ): AlertDialog {
            val manager = activity.supportFragmentManager
            val existing = manager.findFragmentByTag(TAG) as? AuxBarT9SymbolsDialog
            if (existing != null) return existing.requireDialog() as AlertDialog
            val fragment = AuxBarT9SymbolsDialog().apply {
                arguments = Bundle().apply {
                    putString(ENTRY, entry)
                    putString(PROFILE, profile)
                    putString(SYMBOLS_TEXT, config.symbols.joinToString("\n"))
                    config.backgroundColor?.let { putInt(BACKGROUND_COLOR, it) }
                    putString(BACKGROUND_REF, config.backgroundColorRef)
                    putInt(THEME_BACKGROUND, themeBackground)
                    barConfig?.let { bar -> putBundle(BAR_DRAFT, Bundle().apply {
                        putString("position", bar.position.name)
                        putFloat("size", bar.sizePercent)
                        putFloat("count", bar.tabVisibleCount)
                        putBoolean("pin", bar.pinLastKey)
                        putString("filter", bar.filterMode.value)
                    }) }
                }
            }
            fragment.showNow(manager, TAG)
            return fragment.requireDialog() as AlertDialog
        }
    }
}
