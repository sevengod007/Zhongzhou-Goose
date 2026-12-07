/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.view.KeyEvent
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.Key
import org.fcitx.fcitx5.android.core.KeyCodec
import org.fcitx.fcitx5.android.core.KeyStates

/**
 * Stroke starts describe input keys, not a layout name or its displayed label.
 * Nine-key layouts commonly use digit macros or NumPadKey instead of letter actions.
 * Keep this separate from isSingleVirtualLetterTap: digits must not gain letter handover.
 * The keyboard-level preference, composition availability and hold guards still apply.
 */
internal fun KeyAction.canStartStrokeGesture(): Boolean = when (this) {
    is KeyAction.FcitxKeyAction -> !up && states.isPlainStrokeInput() && act.isStrokeInputCode()
    is KeyAction.SymAction -> !up && states.isPlainStrokeInput() && isStrokeInputSym(sym.sym)
    is KeyAction.CommitAction -> text.isStrokeInputText()
    is MacroAction -> when (val step = steps.singleOrNull()) {
        is MacroStep.Tap -> when (val key = step.keys.singleOrNull()) {
            is KeyRef.Fcitx -> key.code.isStrokeInputCode()
            is KeyRef.Android -> key.code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
                key.code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
                key.code in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9
            null -> false
        }
        is MacroStep.Text -> step.text.isStrokeInputText()
        else -> false
    }
    else -> false
}

private fun KeyStates.isPlainStrokeInput(): Boolean = this == KeyStates.Virtual || this == NumLockState

private fun String.isStrokeInputCode(): Boolean {
    val key = Key.parse(this)
    return key.states == 0 && isStrokeInputSym(key.sym)
}

private fun isStrokeInputSym(sym: Int): Boolean =
    sym in FcitxKeyMapping.FcitxKey_KP_0..FcitxKeyMapping.FcitxKey_KP_9 ||
        Character.isLetterOrDigit(KeyCodec.toUnicode(sym))

private fun String.isStrokeInputText(): Boolean =
    isNotEmpty() && codePointCount(0, length) == 1 && Character.isLetterOrDigit(codePointAt(0))
