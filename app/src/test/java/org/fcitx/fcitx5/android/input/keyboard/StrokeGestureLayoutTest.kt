/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.core.view.allViews
import androidx.lifecycle.setViewTreeLifecycleOwner
import java.time.Duration
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.core.FcitxKeyMapping
import org.fcitx.fcitx5.android.core.StrokeActionContext
import org.fcitx.fcitx5.android.core.StrokeActionTarget
import org.fcitx.fcitx5.android.core.StrokeFilterState
import org.fcitx.fcitx5.android.core.StrokeOperation
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.SplitKeyboardStateManager
import org.fcitx.fcitx5.android.data.theme.ThemePreset
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorApplicationShadow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import splitties.dimensions.dp

/** Real BaseKeyboard binding/dispatch; no manually granted strokeStartEnabled flag. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = FcitxApplication::class, shadows = [EditorApplicationShadow::class])
class StrokeGestureLayoutTest {
    private fun tap(code: String) = MacroAction(listOf(MacroStep.Tap(listOf(KeyRef.Fcitx(code)))))
    private fun digit(code: String, letters: String = code) = MacroKey(
        label = code, displayText = letters, tap = tap(code),
        swipeDown = MacroAction(listOf(MacroStep.Text("not-a-stroke"))), swipeDownLabel = "alt"
    )
    private val contextId = StrokeActionContext(11, 4)

    private fun withKeyboard(rows: List<List<KeyDef>>, block: (BaseKeyboard, MutableList<KeyAction>) -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val prefs = AppPrefs.getInstance()
        val split = prefs.keyboard.splitKeyboardEnabled
        val stroke = prefs.keyboard.strokeGestureEnabled
        val vivo = prefs.advanced.vivoKeypressWorkaround
        val popup = prefs.keyboard.popupOnKeyPress
        val hold = prefs.keyboard.longPressDelay
        val oldSplit = split.getValue()
        val oldStroke = stroke.getValue()
        val oldVivo = vivo.getValue()
        val oldPopup = popup.getValue()
        val oldHold = hold.getValue()
        val oldManager = ReflectionHelpers.getStaticField<SplitKeyboardStateManager?>(
            SplitKeyboardStateManager::class.java, "instance")
        try {
            ReflectionHelpers.setStaticField(SplitKeyboardStateManager::class.java, "instance", null)
            SplitKeyboardStateManager.init(RuntimeEnvironment.getApplication())
            split.setValue(false)
            stroke.setValue(true)
            vivo.setValue(false)
            popup.setValue(false)
            hold.setValue(300)
            val keyboard = object : BaseKeyboard(activity.get(), ThemePreset.PixelLight, { rows }) {
                override val supportsStrokeGesture: Boolean get() = true
                override fun currentLayoutSignature() = "stroke-layout-regression"
            }
            val actions = mutableListOf<KeyAction>()
            keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
            try {
                activity.get().setContentView(keyboard)
                keyboard.setViewTreeLifecycleOwner(activity.get())
                keyboard.onAttach()
                keyboard.updateStrokeFilter(StrokeFilterState(available = true, context = contextId), true)
                layout(keyboard)
                block(keyboard, actions)
            } finally {
                keyboard.onDetach()
            }
        } finally {
            activity.get().finish()
            activity.pause().stop().destroy()
            split.setValue(oldSplit)
            stroke.setValue(oldStroke)
            vivo.setValue(oldVivo)
            popup.setValue(oldPopup)
            hold.setValue(oldHold)
            ReflectionHelpers.setStaticField(SplitKeyboardStateManager::class.java, "instance", oldManager)
        }
    }

    private fun layout(keyboard: BaseKeyboard) {
        val width = keyboard.dp(640)
        val height = keyboard.dp(320)
        repeat(3) {
            keyboard.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            keyboard.layout(0, 0, width, height)
        }
    }

    private fun keys(keyboard: BaseKeyboard) = keyboard.allViews.filterIsInstance<KeyView>().toList()
    private fun key(keyboard: BaseKeyboard, label: String) = keys(keyboard).single {
        (it.def as? KeyDef.Appearance.Text)?.displayText == label
    }
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))

    private fun gesture(keyboard: BaseKeyboard, key: KeyView, dyDp: Int, move: Boolean = true) {
        val rect = Rect(0, 0, key.width, key.height)
        keyboard.offsetDescendantRectToMyCoords(key, rect)
        assertTrue("real key must have a hit rectangle", !rect.isEmpty)
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, dy: Int, after: Long) {
            val event = MotionEvent.obtain(down, down + after, action,
                rect.exactCenterX(), rect.exactCenterY() + keyboard.dp(dy), 0)
            try { assertTrue(keyboard.dispatchTouchEvent(event)) } finally { event.recycle() }
        }
        send(MotionEvent.ACTION_DOWN, 0, 0)
        if (move) send(MotionEvent.ACTION_MOVE, dyDp, 20)
        send(MotionEvent.ACTION_UP, dyDp, 40)
    }

    @Test fun mainDigitMacroAndNumPadBindingsWorkWithoutExpandingLetterHandover() {
        val rows = listOf(listOf(digit("2", "ABC"), NumPadKey("KP3", FcitxKeyMapping.FcitxKey_KP_3),
            AlphabetKey("a", "!"), SpaceKey(), BackspaceKey(), ReturnKey()))
        withKeyboard(rows) { keyboard, _ ->
            assertTrue(key(keyboard, "ABC").strokeStartEnabled)
            assertFalse(key(keyboard, "ABC").letterTapHandoverEnabled)
            assertTrue(key(keyboard, "KP3").strokeStartEnabled)
            assertFalse(key(keyboard, "KP3").letterTapHandoverEnabled)
            assertTrue(key(keyboard, "a").strokeStartEnabled)
            assertTrue(key(keyboard, "a").letterTapHandoverEnabled)
            val functionKeys = keys(keyboard) - listOf(key(keyboard, "ABC"), key(keyboard, "KP3"), key(keyboard, "a"))
            assertEquals(3, functionKeys.size)
            assertTrue(functionKeys.none { it.strokeStartEnabled })
        }
    }

    @Test fun fourRowNineKeyMacroStrokeDispatchesOnceWithoutTapOrSwipeLeak() {
        val rows = listOf(
            listOf(digit("2", "ABC"), digit("3", "DEF")),
            listOf(digit("4", "GHI"), digit("5", "JKL")),
            listOf(digit("6", "MNO"), digit("7", "PQRS")),
            listOf(digit("8", "TUV"), digit("9", "WXYZ")))
        withKeyboard(rows) { keyboard, actions ->
            gesture(keyboard, key(keyboard, "ABC"), 100)
            settle()
            assertEquals(listOf(KeyAction.StrokeFilter(
                StrokeActionTarget(contextId, StrokeOperation.VERTICAL))), actions)
            assertTrue(keys(keyboard).none { it.isPressed })
        }
    }

    @Test fun keypadStrokeAlsoUsesTheRealKeyboardDispatchAndShortTapRemainsNumeric() {
        withKeyboard(listOf(listOf(NumPadKey("2", FcitxKeyMapping.FcitxKey_KP_2)))) { keyboard, actions ->
            gesture(keyboard, key(keyboard, "2"), 70)
            settle()
            assertEquals(listOf(KeyAction.StrokeFilter(
                StrokeActionTarget(contextId, StrokeOperation.VERTICAL))), actions)
            actions.clear()
            gesture(keyboard, key(keyboard, "2"), 0, move = false)
            settle()
            assertEquals(listOf(KeyAction.SymAction(
                org.fcitx.fcitx5.android.core.KeySym(FcitxKeyMapping.FcitxKey_KP_2), NumLockState)), actions)
        }
    }

    @Test fun shortNineKeyMacroTapStillEmitsTheOriginalDigitAndNoStroke() {
        withKeyboard(listOf(listOf(digit("2", "ABC")))) { keyboard, actions ->
            gesture(keyboard, key(keyboard, "ABC"), 0, move = false)
            settle()
            val keyEvents = actions.filterIsInstance<KeyAction.FcitxKeyAction>()
            assertEquals(listOf("2", "2"), keyEvents.map { it.act })
            assertEquals(listOf(false, true), keyEvents.map { it.up })
            assertEquals(listOf(KeyAction.MacroConsumedAction), actions.filterNot { it is KeyAction.FcitxKeyAction })
        }
    }

    @Test fun preferenceAndUnavailableCompositionBlockStrokesWithoutBlockingDigitTaps() {
        withKeyboard(listOf(listOf(NumPadKey("2", FcitxKeyMapping.FcitxKey_KP_2)))) { keyboard, actions ->
            for ((enabled, available) in listOf(false to true, true to false)) {
                AppPrefs.getInstance().keyboard.strokeGestureEnabled.setValue(enabled)
                keyboard.updateStrokeFilter(StrokeFilterState(available = available, context = contextId), available)
                actions.clear()
                gesture(keyboard, key(keyboard, "2"), 70)
                settle()
                assertTrue(actions.none { it is KeyAction.StrokeFilter })
                actions.clear()
                gesture(keyboard, key(keyboard, "2"), 0, move = false)
                settle()
                assertEquals(1, actions.filterIsInstance<KeyAction.SymAction>().size)
                assertTrue(actions.none { it is KeyAction.StrokeFilter })
            }
        }
    }

    @Test fun compositionOverrideAndLayoutRebindCannotKeepOldDigitEligibility() {
        val input = digit("2", "ABC").apply { composeOverride = SpaceKey() }
        withKeyboard(listOf(listOf(input))) { keyboard, _ ->
            fun onlyKey() = keys(keyboard).single()
            assertTrue(onlyKey().strokeStartEnabled)
            assertFalse(onlyKey().letterTapHandoverEnabled)
            keyboard.onCompositionStateChanged(true)
            layout(keyboard)
            assertFalse(onlyKey().strokeStartEnabled)
            keyboard.refreshStyle()
            layout(keyboard)
            assertFalse(onlyKey().strokeStartEnabled)
            keyboard.onCompositionStateChanged(false)
            layout(keyboard)
            assertTrue(onlyKey().strokeStartEnabled)
            assertFalse(onlyKey().letterTapHandoverEnabled)
            keyboard.refreshStyle()
            layout(keyboard)
            assertTrue(onlyKey().strokeStartEnabled)
        }
    }
}
