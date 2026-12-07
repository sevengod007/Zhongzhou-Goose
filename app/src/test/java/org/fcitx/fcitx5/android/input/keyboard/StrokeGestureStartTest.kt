/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.view.KeyEvent
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.KeyState
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.core.KeySym
import org.junit.Assert.*
import org.junit.Test

/** Source-level regression cases for layout-independent stroke starts; no engine required. */
class StrokeGestureStartTest {
    private fun tap(key: KeyRef) = MacroAction(listOf(MacroStep.Tap(listOf(key))))

    @Test fun virtualLetterAndDigitActionsCanStartWithoutChangingLetterHandover() {
        for (code in listOf("a", "Z", "0", "1", "2", "9")) {
            val action = KeyAction.FcitxKeyAction(code)
            assertTrue(code, action.canStartStrokeGesture())
            assertEquals(code, code.single().isLetter(), action.isSingleVirtualLetterTap())
        }
    }

    @Test fun ordinaryAndKeypadDigitMacrosDoNotBecomeLetterHandoverKeys() {
        for (digit in '0'..'9') {
            for (code in listOf(digit.toString(), "KP_$digit")) {
                val action = tap(KeyRef.Fcitx(code))
                assertTrue(code, action.canStartStrokeGesture())
                assertFalse(code, action.isSingleVirtualLetterTap())
            }
        }
        assertTrue(tap(KeyRef.Fcitx("A")).isSingleVirtualLetterTap())
    }

    @Test fun symbolActionsIncludeNumPadKeyAndUnmodifiedLetterKeys() {
        for (digit in 0..9) {
            val keypad = KeyAction.SymAction(KeySym(FcitxKeyMapping.FcitxKey_KP_0 + digit), NumLockState)
            assertTrue(keypad.canStartStrokeGesture())
            assertFalse(keypad.isSingleVirtualLetterTap())
            assertTrue(KeyAction.SymAction(KeySym('0'.code + digit)).canStartStrokeGesture())
        }
        assertTrue(KeyAction.SymAction(KeySym('a'.code)).canStartStrokeGesture())
    }

    @Test fun androidSingleTapMacrosIncludeDigitsLettersAndKeypadButNotFunctionKeys() {
        for (code in listOf(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_0,
            KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_0, KeyEvent.KEYCODE_NUMPAD_9)) {
            assertTrue(code.toString(), tap(KeyRef.Android(code)).canStartStrokeGesture())
        }
        for (code in listOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_NUMPAD_ADD, KeyEvent.KEYCODE_UNKNOWN)) {
            assertFalse(code.toString(), tap(KeyRef.Android(code)).canStartStrokeGesture())
        }
    }

    @Test fun releaseAndModifiedVirtualActionsCannotStart() {
        assertFalse(KeyAction.FcitxKeyAction("2", up = true).canStartStrokeGesture())
        assertFalse(KeyAction.SymAction(KeySym(FcitxKeyMapping.FcitxKey_KP_2), NumLockState, up = true).canStartStrokeGesture())
        val masks = listOf(KeyStates.Empty, KeyStates(KeyState.NumLock),
            KeyStates(KeyState.Virtual, KeyState.Shift), KeyStates(KeyState.Virtual, KeyState.Ctrl),
            KeyStates(KeyState.Virtual, KeyState.Alt), KeyStates(KeyState.Virtual, KeyState.Repeat))
        for (states in masks) {
            assertFalse(KeyAction.FcitxKeyAction("2", states = states).canStartStrokeGesture())
            assertFalse(KeyAction.SymAction(KeySym(FcitxKeyMapping.FcitxKey_KP_2), states).canStartStrokeGesture())
        }
        assertTrue(KeyAction.FcitxKeyAction("KP_2", states = NumLockState).canStartStrokeGesture())
        for (code in listOf("Control+2", "Shift+2", "CTRL_2")) {
            assertFalse(code, tap(KeyRef.Fcitx(code)).canStartStrokeGesture())
            assertFalse(code, KeyAction.FcitxKeyAction(code).canStartStrokeGesture())
        }
    }

    @Test fun namedSpaceEditingAndNavigationActionsKeepTheirOwnGestures() {
        for (code in listOf("space", "BackSpace", "Return", "Tab", "Escape", "Left", "Up",
            "Shift_L", "Control_L", "KP_Enter", "KP_Add", "apostrophe", "comma", "exclam")) {
            assertFalse(code, tap(KeyRef.Fcitx(code)).canStartStrokeGesture())
            assertFalse(code, KeyAction.FcitxKeyAction(code).canStartStrokeGesture())
        }
        for (sym in listOf(FcitxKeyMapping.FcitxKey_space, FcitxKeyMapping.FcitxKey_BackSpace,
            FcitxKeyMapping.FcitxKey_Return, FcitxKeyMapping.FcitxKey_KP_Add)) {
            assertFalse(KeyAction.SymAction(KeySym(sym)).canStartStrokeGesture())
        }
    }

    @Test fun onlyOneInputTapInAMacroMayStart() {
        val one = MacroStep.Tap(listOf(KeyRef.Fcitx("2")))
        for (action in listOf(MacroAction(emptyList()), MacroAction(listOf(one, one)),
            tap(KeyRef.Fcitx("")), MacroAction(listOf(MacroStep.Tap(emptyList()))),
            MacroAction(listOf(MacroStep.Tap(listOf(KeyRef.Fcitx("2"), KeyRef.Fcitx("3"))))),
            MacroAction(listOf(MacroStep.Down(listOf(KeyRef.Fcitx("2"))))),
            MacroAction(listOf(MacroStep.Up(listOf(KeyRef.Fcitx("2"))))),
            MacroAction(listOf(MacroStep.Shortcut(listOf(KeyRef.Fcitx("Ctrl_L")), KeyRef.Fcitx("2")))),
            MacroAction(listOf(MacroStep.Edit("copy"))),
            MacroAction(listOf(MacroStep.LayerSwitch(KeyAction.LayerSwitchMode.TO, "rime:nine"))))) {
            assertFalse(action.toString(), action.canStartStrokeGesture())
        }
    }

    @Test fun singleCommittedInputCharactersWorkButTextAndEmptyMacrosDoNot() {
        val supplementaryLetter = String(Character.toChars(0x10400))
        for (text in listOf("a", "Z", "2", "0", "9", supplementaryLetter)) {
            assertTrue(text, KeyAction.CommitAction(text).canStartStrokeGesture())
            assertTrue(text, MacroAction(listOf(MacroStep.Text(text))).canStartStrokeGesture())
        }
        for (text in listOf("", " ", "\t", "\n", "abc", "12", "!", ".", "㇐", "😀", "\uD800")) {
            assertFalse(text, KeyAction.CommitAction(text).canStartStrokeGesture())
            assertFalse(text, MacroAction(listOf(MacroStep.Text(text))).canStartStrokeGesture())
        }
    }

    @Test fun nonInputActionsCannotStart() {
        val actions = listOf(KeyAction.LayoutSwitchAction("Number"),
            KeyAction.LayerSwitchAction(KeyAction.LayerSwitchMode.BACK, ""),
            StickyModifierAction(StickyModifier.Ctrl), KeyAction.LangSwitchAction,
            KeyAction.MoveSelectionAction(), KeyAction.DeleteSelectionAction(),
            KeyAction.SpaceLongPressAction, KeyAction.CapsAction(false),
            KeyAction.AuxBarTrigger(null), KeyAction.PickerSwitchAction())
        assertTrue(actions.none { it.canStartStrokeGesture() })
    }
}
