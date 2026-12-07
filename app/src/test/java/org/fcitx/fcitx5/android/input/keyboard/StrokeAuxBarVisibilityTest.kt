/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.AuxBarAction
import org.fcitx.fcitx5.android.core.StrokeFilterState
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.SplitKeyboardStateManager
import org.fcitx.fcitx5.android.data.theme.ThemePreset
import org.fcitx.fcitx5.android.ui.main.settings.behavior.editor.EditorApplicationShadow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = FcitxApplication::class, shadows = [EditorApplicationShadow::class])
class StrokeAuxBarVisibilityTest {
    private val positions = listOf(AuxBarPosition.Left, AuxBarPosition.Right, AuxBarPosition.Top, AuxBarPosition.Bottom)
    private val syllables = listOf(AuxBarAction(1, "ni"), AuxBarAction(2, "hao"))
    private val pinned = listOf(AuxBarAction(3, "首字笔画"))
    private val tabs = syllables + AuxBarAction(0, "", isSeparator = true) + pinned

    private class Layout(position: AuxBarPosition, mode: CandidateFilterMode) {
        var config = AuxBarConfig(position, 15f, pinLastKey = true, filterMode = mode)
        var keys = listOf(AlphabetKey("x", "!"), AlphabetKey("y", "?"))
        val rows = List(4) { listOf(AlphabetKey("q", "!")) }
    }

    // Real BaseKeyboard, preferences and adapters, but no activity, IME service or native engine.
    private fun withKeyboard(
        position: AuxBarPosition,
        mode: CandidateFilterMode = CandidateFilterMode.STROKE,
        block: (BaseKeyboard, Layout) -> Unit
    ) {
        val context = RuntimeEnvironment.getApplication()
        val splitEnabled = AppPrefs.getInstance().keyboard.splitKeyboardEnabled
        val previousSplitEnabled = splitEnabled.getValue()
        val previousManager = ReflectionHelpers.getStaticField<SplitKeyboardStateManager?>(
            SplitKeyboardStateManager::class.java, "instance"
        )
        try {
            ReflectionHelpers.setStaticField(SplitKeyboardStateManager::class.java, "instance", null)
            SplitKeyboardStateManager.init(context)
            splitEnabled.setValue(false)
            val layout = Layout(position, mode)
            val keyboard = object : BaseKeyboard(context, ThemePreset.PixelLight,
                { layout.rows }, { layout.config }, { layout.keys }) {
                override fun currentLayoutSignature() = "stroke-aux-visibility"
            }
            try {
                block(keyboard, layout)
            } finally {
                keyboard.onDetach()
            }
        } finally {
            splitEnabled.setValue(previousSplitEnabled)
            ReflectionHelpers.setStaticField(SplitKeyboardStateManager::class.java, "instance", previousManager)
        }
    }

    private fun bar(keyboard: BaseKeyboard): StrokeFilterBar? = ReflectionHelpers.getField(keyboard, "strokeBar")
    private fun recycler(keyboard: BaseKeyboard): RecyclerView = ReflectionHelpers.getField(keyboard, "auxBarScrollableRv")
    private fun pinnedRecycler(keyboard: BaseKeyboard): RecyclerView = ReflectionHelpers.getField(keyboard, "auxBarPinnedRv")
    private fun customContainer(keyboard: BaseKeyboard): LinearLayout? = ReflectionHelpers.getField(keyboard, "auxBarScrollableContainer")
    private fun lastKeyHolder(keyboard: BaseKeyboard): LinearLayout? = ReflectionHelpers.getField(keyboard, "auxBarLastKeyHolder")

    // isShown would be false for this deliberately unattached tree. Respect every ancestor's visibility.
    private fun visibleViews(root: View): List<View> = if (root.visibility != View.VISIBLE) emptyList() else buildList {
        add(root)
        if (root is ViewGroup) for (index in 0 until root.childCount) addAll(visibleViews(root.getChildAt(index)))
    }

    @Suppress("UNCHECKED_CAST")
    private fun boundItems(rv: RecyclerView): List<View> {
        val adapter = requireNotNull(rv.adapter) as RecyclerView.Adapter<RecyclerView.ViewHolder>
        return (0 until adapter.itemCount).map { index ->
            val holder = adapter.createViewHolder(rv, adapter.getItemViewType(index))
            adapter.bindViewHolder(holder, index)
            holder.itemView
        }
    }

    private fun assertStrokeHidden(keyboard: BaseKeyboard) {
        assertFalse("${keyboard.auxBarPosition()}: stroke gate", keyboard.showsStrokeControls)
        bar(keyboard)?.let { assertEquals(View.GONE, it.visibility) }
    }

    private fun assertNoLastKey(keyboard: BaseKeyboard) {
        lastKeyHolder(keyboard)?.let {
            assertEquals(View.GONE, it.visibility)
            assertEquals(0, it.childCount)
        }
    }

    private fun assertFallback(keyboard: BaseKeyboard, layout: Layout) {
        assertStrokeHidden(keyboard)
        assertNoLastKey(keyboard)
        assertEquals(0, pinnedRecycler(keyboard).adapter!!.itemCount)
        val tabAdapter = ReflectionHelpers.getField<AuxBarAdapter>(keyboard, "auxBarScrollableAdapter")
        assertEquals("stale syllables must not replace idle keys", 0, tabAdapter.itemCount)
        val container = customContainer(keyboard)
        val items = if (container != null) {
            assertEquals(View.GONE, recycler(keyboard).visibility)
            assertEquals(View.VISIBLE, container.visibility)
            (0 until container.childCount).map { container.getChildAt(it) }
        } else {
            val rv = recycler(keyboard)
            assertEquals(View.VISIBLE, rv.visibility)
            assertSame(ReflectionHelpers.getField<AuxBarKeyAdapter>(keyboard, "auxBarKeyAdapter"), rv.adapter)
            boundItems(rv)
        }
        val keys = items.map { item -> visibleViews(item).filterIsInstance<KeyView>().single() }
        assertEquals(layout.keys.map { (it.appearance as KeyDef.Appearance.Text).displayText },
            keys.map { (it.def as KeyDef.Appearance.Text).displayText })
        val actions = mutableListOf<KeyAction>()
        keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
        keys.forEach { assertTrue(it.isEnabled); assertTrue(it.performClick()) }
        assertEquals("configured keys must retain their actual actions", layout.keys.map { it.character },
            actions.map { (it as KeyAction.FcitxKeyAction).act })
    }

    private fun assertFiveStrokeItems(keyboard: BaseKeyboard, enabled: Boolean) {
        assertTrue("${keyboard.auxBarPosition()}: real preedit must keep stroke items", keyboard.showsStrokeControls)
        val controls = requireNotNull(bar(keyboard))
        assertEquals(View.VISIBLE, controls.visibility)
        assertEquals(View.GONE, recycler(keyboard).visibility)
        assertEquals(View.GONE, pinnedRecycler(keyboard).visibility)
        customContainer(keyboard)?.let { assertEquals(View.GONE, it.visibility) }
        assertNoLastKey(keyboard)
        val root = ReflectionHelpers.getField<ViewGroup>(keyboard, "auxBarInnerContainer")
        val visible = visibleViews(root)
        assertTrue(visible.contains(controls))
        val clickable = visible.filter { it.isClickable }
        val descriptions = listOf(R.string.stroke_filter_horizontal, R.string.stroke_filter_vertical,
            R.string.stroke_filter_left_falling, R.string.stroke_filter_dot, R.string.stroke_filter_turn)
            .map { keyboard.context.getString(it) }
        assertEquals("only the five stroke actions, never undo/clear/pinLastKey", descriptions,
            clickable.map { it.contentDescription?.toString() })
        clickable.forEach { assertEquals(enabled, it.isEnabled) }
        assertEquals("no old first-stroke or sequence/status heading", 5,
            visible.filterIsInstance<TextView>().count { it.text.isNotEmpty() })
    }

    private fun assertPinyinTabs(keyboard: BaseKeyboard, layout: Layout) {
        assertStrokeHidden(keyboard)
        val rv = recycler(keyboard)
        assertEquals(View.VISIBLE, rv.visibility)
        assertTrue(rv.adapter is AuxBarAdapter)
        fun labels(recycler: RecyclerView) = boundItems(recycler).flatMap { item ->
            visibleViews(item).filterIsInstance<TextView>().map { it.text.toString() }
        }
        assertEquals(syllables.map { it.text }, labels(rv))
        assertEquals(View.VISIBLE, pinnedRecycler(keyboard).visibility)
        assertEquals(pinned.map { it.text }, labels(pinnedRecycler(keyboard)))
        customContainer(keyboard)?.let { assertEquals(View.GONE, it.visibility) }
        lastKeyHolder(keyboard)?.let { holder ->
            assertEquals(View.VISIBLE, holder.visibility)
            val key = visibleViews(holder).filterIsInstance<KeyView>().single()
            assertEquals((layout.keys.last().appearance as KeyDef.Appearance.Text).displayText,
                (key.def as KeyDef.Appearance.Text).displayText)
        }
        assertTrue("pinLastKey configuration must survive stroke filtering", layout.config.pinLastKey)
    }

    @Test fun idleStartEndAndRestartRefreshOnPreeditOnlyChangesAtEveryPosition() {
        positions.forEach { position ->
            withKeyboard(position) { keyboard, layout ->
                assertFallback(keyboard, layout)
                // Equal to the initial state: only the required hasPreedit argument changes.
                val state = StrokeFilterState()
                assertEquals(state, keyboard.strokeFilterState)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = false)
                keyboard.updateStrokeFilter(state, hasPreedit = false)
                assertFallback(keyboard, layout)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = false)
                keyboard.refreshStyle() // Exercises reloadLayout while the preedit is still present.
                assertFiveStrokeItems(keyboard, enabled = false)
                keyboard.updateStrokeFilter(state.copy(available = true), hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateStrokeFilter(state.copy(available = true), hasPreedit = false)
                assertFallback(keyboard, layout)
                assertTrue(layout.config.pinLastKey)
            }
        }
    }

    @Test fun candidateOnlyComposingCannotKeepResidualStrokeControlsVisible() {
        for (position in positions) for (mode in CandidateFilterMode.entries) {
            withKeyboard(position, mode) { keyboard, layout ->
                val residual = StrokeFilterState(sequence = "h", available = true)
                keyboard.onCompositionStateChanged(true)
                keyboard.updateStrokeFilter(residual, hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = true)
                // Candidates may keep BaseKeyboard.composing true after both preedits are empty.
                keyboard.updateStrokeFilter(residual, hasPreedit = false)
                assertTrue(ReflectionHelpers.getField<Boolean>(keyboard, "composing"))
                assertFallback(keyboard, layout)
                keyboard.refreshStyle()
                assertFallback(keyboard, layout)
                keyboard.onCompositionStateChanged(false)
                assertFallback(keyboard, layout)
            }
        }
    }

    @Test fun zeroMatchAndEmptyTabsDoNotHideFiveItemsWhileRealPreeditRemains() {
        for (position in positions) for (mode in CandidateFilterMode.entries) {
            withKeyboard(position, mode) { keyboard, _ ->
                keyboard.onCompositionStateChanged(true)
                keyboard.updateStrokeFilter(StrokeFilterState(sequence = "zz", available = false), hasPreedit = true)
                keyboard.updateAuxBarActions(emptyList())
                assertFiveStrokeItems(keyboard, enabled = false)
                // Neither the broad composition flag nor an empty tab list is the preedit gate.
                keyboard.onCompositionStateChanged(false)
                keyboard.refreshStyle()
                assertFiveStrokeItems(keyboard, enabled = false)
            }
        }
    }

    @Test fun strokeModeRejectsCachedSyllablesAndReloadRestoresCurrentConfiguredKeys() {
        positions.forEach { position ->
            withKeyboard(position, CandidateFilterMode.PINYIN) { keyboard, layout ->
                val state = StrokeFilterState(available = true)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                keyboard.updateAuxBarActions(tabs)
                assertPinyinTabs(keyboard, layout)
                // A layout switch leaves lastAuxBarActions populated with real pinyin tabs.
                layout.config = layout.config.copy(filterMode = CandidateFilterMode.STROKE)
                keyboard.refreshStyle()
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateStrokeFilter(state, hasPreedit = false)
                assertFallback(keyboard, layout)
                keyboard.updateAuxBarActions(tabs) // A late old-tab callback cannot defeat the gate.
                assertFallback(keyboard, layout)
                layout.keys = listOf(AlphabetKey("z", "!"))
                keyboard.refreshStyle()
                assertFallback(keyboard, layout)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateAuxBarActions(tabs)
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateStrokeFilter(state, hasPreedit = false)
                assertFallback(keyboard, layout)
            }
        }
    }

    @Test fun pinyinKeepsSyllablesAndPinLastKeyExceptDuringAnActiveStrokeGesture() {
        positions.forEach { position ->
            withKeyboard(position, CandidateFilterMode.PINYIN) { keyboard, layout ->
                assertFallback(keyboard, layout)
                val state = StrokeFilterState(available = true)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                keyboard.updateAuxBarActions(tabs)
                assertPinyinTabs(keyboard, layout)
                keyboard.updateStrokeFilter(state.copy(available = false), hasPreedit = true)
                assertPinyinTabs(keyboard, layout)
                keyboard.refreshStyle()
                assertPinyinTabs(keyboard, layout)
                val gesture = state.copy(sequence = "h")
                keyboard.updateStrokeFilter(gesture, hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.refreshStyle()
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                assertPinyinTabs(keyboard, layout)
                // Ending a gesture restores fallback keys once the host clears syllables.
                keyboard.updateStrokeFilter(gesture, hasPreedit = true)
                keyboard.updateAuxBarActions(emptyList())
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateStrokeFilter(gesture, hasPreedit = false)
                assertFallback(keyboard, layout)
                keyboard.updateStrokeFilter(gesture, hasPreedit = true)
                assertFiveStrokeItems(keyboard, enabled = true)
                keyboard.updateStrokeFilter(state, hasPreedit = true)
                assertFallback(keyboard, layout)
            }
        }
    }

    @Test fun abovePreeditClearsHostOnIdleEndAndReloadWithoutInstallingALocalBar() {
        withKeyboard(AuxBarPosition.AbovePreedit, CandidateFilterMode.PINYIN) { keyboard, layout ->
            val updates = mutableListOf<Pair<List<AuxBarAction>, List<AuxBarAction>>>()
            keyboard.auxBarListener = { scrollable, pinned -> updates += scrollable to pinned }
            val empty = emptyList<AuxBarAction>() to emptyList<AuxBarAction>()
            val state = StrokeFilterState(sequence = "h", available = true)
            fun expectHostCleared(change: () -> Unit) {
                updates.clear()
                change()
                assertTrue("AbovePreedit must tell its host to clear old content", updates.isNotEmpty())
                assertEquals(empty, updates.last())
                assertStrokeHidden(keyboard)
                assertNull("AbovePreedit is rendered by the host, not BaseKeyboard", bar(keyboard))
            }
            expectHostCleared { keyboard.updateAuxBarActions(emptyList()) }
            // Existing pinyin forwarding is unchanged, including its separate pinned actions.
            keyboard.updateStrokeFilter(StrokeFilterState(available = true), hasPreedit = true)
            keyboard.updateAuxBarActions(tabs)
            assertEquals(syllables to pinned, updates.last())
            assertFalse(keyboard.showsStrokeControls)
            layout.config = layout.config.copy(filterMode = CandidateFilterMode.STROKE)
            keyboard.refreshStyle()
            keyboard.updateStrokeFilter(state, hasPreedit = true)
            assertTrue(keyboard.showsStrokeControls)
            assertNull(bar(keyboard))
            // Leave stale tabs cached and only toggle hasPreedit on an identical state.
            expectHostCleared { keyboard.updateStrokeFilter(state, hasPreedit = false) }
            expectHostCleared { keyboard.updateAuxBarActions(tabs) }
            expectHostCleared { keyboard.refreshStyle() }
            keyboard.updateStrokeFilter(state, hasPreedit = true)
            assertTrue(keyboard.showsStrokeControls)
            assertNull(bar(keyboard))
            expectHostCleared { keyboard.updateStrokeFilter(state, hasPreedit = false) }

            layout.config = layout.config.copy(filterMode = CandidateFilterMode.PINYIN)
            keyboard.updateAuxBarActions(emptyList())
            keyboard.updateStrokeFilter(state, hasPreedit = true)
            assertTrue(keyboard.showsStrokeControls)
            expectHostCleared { keyboard.updateStrokeFilter(state, hasPreedit = false) }
        }
    }
}
