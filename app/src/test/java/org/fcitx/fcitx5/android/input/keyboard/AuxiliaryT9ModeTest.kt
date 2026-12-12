/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.AuxBarAction
import org.fcitx.fcitx5.android.core.CandidateTabActionContext
import org.fcitx.fcitx5.android.core.CandidateTabActionTarget
import org.fcitx.fcitx5.android.core.StrokeActionContext
import org.fcitx.fcitx5.android.core.StrokeActionTarget
import org.fcitx.fcitx5.android.core.StrokeFilterState
import org.fcitx.fcitx5.android.core.StrokeOperation
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.SplitKeyboardStateManager
import org.fcitx.fcitx5.android.data.theme.ThemeManager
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
import java.time.Duration

/** Real activity/ViewRoot/RecyclerView regressions; no replacement Android or adapter stubs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = FcitxApplication::class, shadows = [EditorApplicationShadow::class])
class AuxiliaryT9ModeTest {
    private val sides = listOf(AuxBarPosition.Left, AuxBarPosition.Right)
    private val keyCounts = listOf(0, 1, 4, 5, 9)

    private fun customKeys(count: Int, longPress: Boolean = false): List<KeyDef> =
        List(count) { index ->
            val text = ('a'.code + index).toChar().toString()
            val base = AlphabetKey(text, "!", popup = emptyArray())
            if (!longPress) base else KeyDef(base.appearance, setOf(
                KeyDef.Behavior.Press(KeyAction.FcitxKeyAction(text)),
                KeyDef.Behavior.LongPress(KeyAction.FcitxKeyAction("hold-$index"))
            ))
        }

    private fun withKeyboard(
        position: AuxBarPosition,
        keys: List<KeyDef>,
        pin: Boolean = true,
        visibleCount: Float = 6.5f,
        filterMode: CandidateFilterMode = CandidateFilterMode.PINYIN,
        block: (BaseKeyboard) -> Unit
    ) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val split = AppPrefs.getInstance().keyboard.splitKeyboardEnabled
        val oldSplit = split.getValue()
        val oldManager = ReflectionHelpers.getStaticField<SplitKeyboardStateManager?>(
            SplitKeyboardStateManager::class.java, "instance"
        )
        val border = ThemeManager.prefs.keyBorder
        val stroke = ThemeManager.prefs.keyBorderStroke
        val oldBorder = border.getValue()
        val oldStroke = stroke.getValue()
        try {
            ReflectionHelpers.setStaticField(SplitKeyboardStateManager::class.java, "instance", null)
            SplitKeyboardStateManager.init(RuntimeEnvironment.getApplication())
            split.setValue(false)
            // A visible border makes per-item backgrounds observable in the legacy control.
            border.setValue(true)
            stroke.setValue(false)
            val rows = List(4) { listOf(AlphabetKey("q", "!", popup = emptyArray())) }
            val keyboard = object : BaseKeyboard(activity.get(), ThemePreset.PixelLight,
                { rows }, { AuxBarConfig(position, 15f, visibleCount, pin, filterMode) }, { keys }) {
                override fun currentLayoutSignature() = "auxiliary-t9-mode-regression"
            }
            val host = FrameLayout(activity.get())
            host.addView(keyboard, FrameLayout.LayoutParams(500, 400))
            activity.get().setContentView(host)
            keyboard.setViewTreeLifecycleOwner(activity.get())
            try {
                layout(keyboard)
                block(keyboard)
            } finally {
                keyboard.onDetach()
            }
        } finally {
            border.setValue(oldBorder)
            stroke.setValue(oldStroke)
            split.setValue(oldSplit)
            ReflectionHelpers.setStaticField(SplitKeyboardStateManager::class.java, "instance", oldManager)
            activity.get().finish()
            activity.pause().stop().destroy()
        }
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()
    private fun tick(millis: Long) =
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun layout(keyboard: BaseKeyboard, height: Int = 400, width: Int = 500) {
        // Use ViewRootImpl's real layout requests: repeated manual layout with the same
        // bounds can leave RecyclerView adapter updates pending behind View's cache.
        keyboard.layoutParams = FrameLayout.LayoutParams(width, height)
        settle()
        assertEquals(width, keyboard.width)
        assertEquals(height, keyboard.height)
        val rv = recycler(keyboard)
        if (rv.visibility == View.VISIBLE) {
            assertFalse("RecyclerView must finish adapter/layout work", rv.hasPendingAdapterUpdates())
        }
    }

    private fun recycler(keyboard: BaseKeyboard): RecyclerView =
        ReflectionHelpers.getField(keyboard, "auxBarScrollableRv")
    private fun holder(keyboard: BaseKeyboard): LinearLayout =
        ReflectionHelpers.getField(keyboard, "auxBarLastKeyHolder")
    private fun legacy(keyboard: BaseKeyboard): LinearLayout =
        ReflectionHelpers.getField(keyboard, "auxBarScrollableContainer")

    private fun keysIn(view: View): List<KeyView> = when (view) {
        is KeyView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { keysIn(view.getChildAt(it)) }
        else -> emptyList()
    }
    private fun fixedKey(keyboard: BaseKeyboard): KeyView = keysIn(holder(keyboard)).single()
    private fun appearance(key: KeyView): View = ReflectionHelpers.getField(key, "appearanceView")
    private fun rectIn(keyboard: BaseKeyboard, view: View): Rect =
        Rect(0, 0, view.width, view.height).also { keyboard.offsetDescendantRectToMyCoords(view, it) }

    private fun edgeDecoration(rv: RecyclerView): RecyclerView.ItemDecoration =
        (0 until rv.itemDecorationCount).map(rv::getItemDecorationAt)
            .filter { it.javaClass.simpleName == "EdgeScrollBarDecoration" }.single()

    private fun visibleItems(rv: RecyclerView): List<View> =
        (0 until rv.childCount).map(rv::getChildAt).filter {
            it.bottom > rv.paddingTop && it.top < rv.height - rv.paddingBottom
        }.sortedBy { it.top }

    private fun reveal(keyboard: BaseKeyboard, index: Int): View {
        val rv = recycler(keyboard)
        rv.stopScroll()
        (rv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(index, 0)
        settle()
        return requireNotNull(rv.findViewHolderForAdapterPosition(index)) {
            "Adapter position $index must be reachable in the actual RecyclerView"
        }.itemView.also {
            assertTrue(it.width > 0 && it.height > 0)
            assertTrue(it.top >= rv.paddingTop && it.bottom <= rv.height - rv.paddingBottom)
        }
    }

    private fun touch(keyboard: BaseKeyboard, down: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        try { assertTrue("Keyboard must dispatch the real touch stream", keyboard.dispatchTouchEvent(event)) }
        finally { event.recycle() }
    }

    private fun tap(keyboard: BaseKeyboard, view: View) {
        val hit = rectIn(keyboard, view)
        assertFalse(hit.isEmpty)
        val down = SystemClock.uptimeMillis()
        touch(keyboard, down, MotionEvent.ACTION_DOWN, hit.exactCenterX(), hit.exactCenterY())
        tick(20)
        touch(keyboard, down, MotionEvent.ACTION_UP, hit.exactCenterX(), hit.exactCenterY())
        settle()
    }

    private fun tabs(keyboard: BaseKeyboard, count: Int) {
        keyboard.updateAuxBarActions((1..count).map { AuxBarAction(it, "tab$it") })
        settle()
    }

    private fun assertKey(key: KeyView, def: KeyDef, originalIndex: Int) {
        assertSame("Keep the original definition, not a truncated/reindexed key", def.appearance, key.def)
        assertEquals("text/aux/${originalIndex + 1}", key.themeKeyAddress)
    }

    @Test fun originalSwitchResourceNowSaysT9Mode() {
        assertEquals("T9模式", RuntimeEnvironment.getApplication().getString(
            R.string.text_keyboard_layout_aux_bar_pin_last_key))
    }

    @Test fun idleOnBothSidesKeepsEveryKeyAndShowsAtMostFourPlusTheActualLastKey() {
        for (side in sides) for (count in keyCounts) {
            val custom = customKeys(count)
            withKeyboard(side, custom) { keyboard ->
                val rv = recycler(keyboard)
                val fixed = holder(keyboard)
                assertEquals(View.GONE, legacy(keyboard).visibility)
                assertTrue(rv.adapter is AuxBarKeyAdapter)
                assertEquals((count - 1).coerceAtLeast(0), rv.adapter!!.itemCount)
                edgeDecoration(rv)
                if (count == 0) {
                    assertEquals(View.GONE, fixed.visibility)
                    assertEquals(0, fixed.childCount)
                    assertTrue(visibleItems(rv).isEmpty())
                } else {
                    assertEquals(View.VISIBLE, fixed.visibility)
                    assertEquals(1, fixed.childCount)
                    val expectedFixedHeight = if (count <= 4) (400 / count).coerceAtMost(200) else 100
                    assertEquals(expectedFixedHeight, fixed.height)
                    assertEquals(keyboard.height, rectIn(keyboard, fixed).bottom)
                    assertKey(fixedKey(keyboard), custom.last(), count - 1)
                    val bounds = rectIn(keyboard, fixedKey(keyboard))
                    assertTrue(if (side == AuxBarPosition.Left) bounds.centerX() < keyboard.width / 2
                        else bounds.centerX() > keyboard.width / 2)
                    val actions = mutableListOf<KeyAction>()
                    keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
                    tap(keyboard, fixedKey(keyboard))
                    assertEquals(listOf(('a'.code + count - 1).toChar().toString()),
                        actions.map { (it as KeyAction.FcitxKeyAction).act })
                }
                if (count > 1) {
                    assertEquals(View.VISIBLE, rv.visibility)
                    assertTrue(rectIn(keyboard, rv).bottom <= rectIn(keyboard, fixed).top)
                    val visible = visibleItems(rv)
                    assertEquals("$side: $count keys must mean up to 4 merged + 1 fixed",
                        (count - 1).coerceAtMost(4), visible.size)
                    assertEquals(rv.paddingTop, visible.first().top)
                    assertEquals(rv.height - rv.paddingBottom, visible.last().bottom)
                    visible.zipWithNext { a, b -> assertEquals("No item gaps in the merged area", a.bottom, b.top) }
                    assertEquals(count > 5, rv.canScrollVertically(1))
                    if (count >= 5) visible.forEach { assertEquals(rv.height / 4, it.height) }
                }
            }
        }
    }

    @Test fun scrollingNineKeysRetainsAllOriginalIndicesActionsAndAnUnmovingNinthKey() {
        for (side in sides) {
            val custom = customKeys(9)
            withKeyboard(side, custom) { keyboard ->
                val rv = recycler(keyboard)
                assertEquals(8, rv.adapter!!.itemCount) // Not rows.size - 1, and not take(4).
                val fixedItem = holder(keyboard).getChildAt(0)
                val fixedBounds = rectIn(keyboard, fixedKey(keyboard))
                val actions = mutableListOf<KeyAction>()
                val sources = mutableListOf<KeyActionListener.Source>()
                keyboard.keyActionListener = KeyActionListener { action, source ->
                    actions += action
                    sources += source
                }
                repeat(8) { index ->
                    val item = reveal(keyboard, index)
                    val key = keysIn(item).single()
                    assertKey(key, custom[index], index)
                    assertTrue(rectIn(keyboard, key).bottom <= fixedBounds.top)
                    tap(keyboard, key)
                    assertSame(fixedItem, holder(keyboard).getChildAt(0))
                    assertEquals(fixedBounds, rectIn(keyboard, fixedKey(keyboard)))
                }
                assertTrue("The lower half must be reached by the RecyclerView", rv.computeVerticalScrollOffset() > 0)
                tap(keyboard, fixedKey(keyboard))
                assertEquals(('a'..'i').map(Char::toString),
                    actions.map { (it as KeyAction.FcitxKeyAction).act })
                assertTrue(sources.all { it == KeyActionListener.Source.Keyboard })
            }
        }
    }

    @Test fun idleAndSyllablesShareOneContinuousSurfaceRecyclerAndEdgeScrollbar() {
        for (side in sides) withKeyboard(side, customKeys(9)) { keyboard ->
            val rv = recycler(keyboard)
            val decoration = edgeDecoration(rv)
            assertNotNull("The merged area needs one persistent shared surface", rv.background)
            visibleItems(rv).forEach { item ->
                assertNull("An idle item may not draw an independent key surface", item.background)
                assertNull(appearance(keysIn(item).single()).background)
            }
            assertNotNull("The last key remains independent", appearance(fixedKey(keyboard)).background)
            tabs(keyboard, 12)
            assertSame(rv, recycler(keyboard))
            assertSame(decoration, edgeDecoration(rv))
            assertTrue(rv.adapter is AuxBarAdapter)
            assertEquals(12, rv.adapter!!.itemCount)
            assertNotNull(rv.background)
            visibleItems(rv).forEach { assertNull("Tabs use the same merged surface", it.background) }
            tabs(keyboard, 0)
            assertSame(rv, recycler(keyboard))
            assertSame(decoration, edgeDecoration(rv))
            assertTrue(rv.adapter is AuxBarKeyAdapter)
            assertEquals(8, rv.adapter!!.itemCount)
            assertNotNull(rv.background)
            visibleItems(rv).forEach { assertNull(appearance(keysIn(it).single()).background) }
            assertEquals(View.GONE, legacy(keyboard).visibility)
        }
    }

    @Test fun fullWordAndPostSeparatorActionsKeepTheirOriginalTargetsInsideTheMergedList() {
        for (side in sides) withKeyboard(side, customKeys(9)) { keyboard ->
            val context = CandidateTabActionContext(71, 9)
            val fullWord = AuxBarAction(-1, "全字", tabTarget = CandidateTabActionTarget(context, -1))
            val first = AuxBarAction(4, "ni", tabTarget = CandidateTabActionTarget(context, 4))
            val tail = AuxBarAction(-2, "n", tabTarget = CandidateTabActionTarget(context, -2))
            val calls = mutableListOf<KeyAction>()
            keyboard.keyActionListener = KeyActionListener { action, _ -> calls += action }
            keyboard.updateAuxBarActions(listOf(fullWord, first, AuxBarAction(0, "", isSeparator = true), tail))
            settle()
            val rv = recycler(keyboard)
            assertTrue(rv.adapter is AuxBarAdapter)
            assertEquals("No engine action may disappear at the separator", 3, rv.adapter!!.itemCount)
            for (index in 0..2) {
                val item = reveal(keyboard, index)
                assertEquals(listOf("全字", "ni", "n")[index],
                    (item.tag as org.fcitx.fcitx5.android.input.AutoScaleTextView).text.toString())
                tap(keyboard, item)
            }
            assertEquals(listOf(fullWord.tabTarget, first.tabTarget, tail.tabTarget),
                calls.map { (it as KeyAction.AuxBarTrigger).target })
            assertEquals("text/aux/9", fixedKey(keyboard).themeKeyAddress)
        }
    }

    @Test fun fiveStrokeCategoriesKeepTheirOperationsAndTheActualNinthShortcutInT9Mode() {
        val operations = listOf(StrokeOperation.HORIZONTAL, StrokeOperation.VERTICAL,
            StrokeOperation.LEFT_FALLING, StrokeOperation.DOT, StrokeOperation.TURN)
        val glyphs = listOf("㇐", "㇑", "㇓", "㇔", "㇖")
        for (side in sides) {
            val custom = customKeys(9)
            withKeyboard(side, custom, filterMode = CandidateFilterMode.STROKE) { keyboard ->
                val rv = recycler(keyboard)
                val decoration = edgeDecoration(rv)
                val fixedItem = holder(keyboard).getChildAt(0)
                val fixedBounds = rectIn(keyboard, fixedItem)
                val calls = mutableListOf<KeyAction>()
                keyboard.keyActionListener = KeyActionListener { action, _ -> calls += action }
                val context = StrokeActionContext(72, 3)
                keyboard.updateStrokeFilter(StrokeFilterState(available = true, context = context), hasPreedit = true)
                settle()
                assertSame(rv, recycler(keyboard))
                assertSame(decoration, edgeDecoration(rv))
                assertTrue(rv.adapter is AuxBarAdapter)
                assertEquals(5, rv.adapter!!.itemCount)
                assertSame(fixedItem, holder(keyboard).getChildAt(0))
                assertEquals(fixedBounds, rectIn(keyboard, fixedItem))
                repeat(5) { index ->
                    val item = requireNotNull(rv.findViewHolderForAdapterPosition(index)).itemView
                    assertEquals(glyphs[index],
                        (item.tag as org.fcitx.fcitx5.android.input.AutoScaleTextView).text.toString())
                    assertEquals(rv.height / 5, item.height)
                    assertNull(item.background)
                    assertTrue(rectIn(keyboard, item).bottom <= fixedBounds.top)
                    tap(keyboard, item)
                }
                assertEquals(operations.map { StrokeActionTarget(context, it) },
                    calls.map { (it as KeyAction.StrokeFilter).target })
                calls.clear()
                keyboard.updateStrokeFilter(StrokeFilterState(available = false, context = context), hasPreedit = true)
                settle()
                repeat(5) { index ->
                    val item = requireNotNull(rv.findViewHolderForAdapterPosition(index)).itemView
                    assertFalse(item.isEnabled)
                    item.performClick()
                }
                assertTrue(calls.isEmpty())
                keyboard.updateStrokeFilter(StrokeFilterState(available = true, context = context), hasPreedit = false)
                settle()
                assertTrue(rv.adapter is AuxBarKeyAdapter)
                assertEquals(8, rv.adapter!!.itemCount)
                assertSame(fixedItem, holder(keyboard).getChildAt(0))
                assertEquals(fixedBounds, rectIn(keyboard, fixedItem))
                assertKey(fixedKey(keyboard), custom.last(), 8)
                tap(keyboard, fixedKey(keyboard))
                assertEquals(listOf("i"), calls.map { (it as KeyAction.FcitxKeyAction).act })
            }
        }
    }

    @Test fun fourOrFewerKeysKeepCustomRowHeightRatiosAndTheFixedHeightAcrossModes() {
        for (side in sides) {
            val custom = customKeys(4).onEachIndexed { index, key -> key.rowHeightPercent = (index + 1) * 10f }
            withKeyboard(side, custom) { keyboard ->
                val fixedItem = holder(keyboard).getChildAt(0)
                for (height in listOf(400, 240, 600)) {
                    layout(keyboard, height)
                    assertEquals(height * 40 / 100, holder(keyboard).height)
                    val rv = recycler(keyboard)
                    assertEquals(listOf(height / 10, height / 5, height * 3 / 10),
                        visibleItems(rv).map { it.height })
                    val fixedBounds = rectIn(keyboard, fixedKey(keyboard))
                    tabs(keyboard, 8)
                    assertSame(fixedItem, holder(keyboard).getChildAt(0))
                    assertEquals(fixedBounds, rectIn(keyboard, fixedKey(keyboard)))
                    tabs(keyboard, 0)
                    assertSame(fixedItem, holder(keyboard).getChildAt(0))
                    assertEquals(fixedBounds, rectIn(keyboard, fixedKey(keyboard)))
                }
            }
        }
    }

    @Test fun singleAndOversizedLastKeysLeaveUsableMergedAndSyllableViewports() {
        for (side in sides) for (count in listOf(1, 2)) {
            val custom = customKeys(count).also { it.last().rowHeightPercent = 90f }
            withKeyboard(side, custom) { keyboard ->
                for (height in listOf(400, 120)) {
                    layout(keyboard, height)
                    val fixed = holder(keyboard)
                    assertEquals("The separate key cannot consume the whole bar", height / 2, fixed.height)
                    if (count == 2) {
                        assertEquals(height / 2, recycler(keyboard).height)
                        assertEquals(height / 2, visibleItems(recycler(keyboard)).single().height)
                    }
                    val bounds = rectIn(keyboard, fixed)
                    tabs(keyboard, 1)
                    assertEquals(height / 2, recycler(keyboard).height)
                    assertEquals(bounds, rectIn(keyboard, fixed))
                    tabs(keyboard, 0)
                    assertEquals(bounds, rectIn(keyboard, fixed))
                }
            }
        }
    }

    @Test fun tabsStillUseConfiguredVisibleCountInsteadOfTheFourIdleSlots() {
        for (side in sides) for (visibleCount in listOf(3f, 6.5f, 9f)) {
            withKeyboard(side, customKeys(9), visibleCount = visibleCount) { keyboard ->
                val rv = recycler(keyboard)
                val fixed = holder(keyboard).getChildAt(0)
                val fixedBounds = rectIn(keyboard, fixed)
                for (count in listOf(12, 1, 3, 12, 1)) {
                    tabs(keyboard, count)
                    assertTrue(rv.adapter is AuxBarAdapter)
                    assertEquals(count, rv.adapter!!.itemCount)
                    assertEquals(0, rv.computeVerticalScrollOffset())
                    val itemHeight = (rv.height / visibleCount).toInt().coerceAtLeast(1)
                    val first = requireNotNull(rv.findViewHolderForAdapterPosition(0)).itemView
                    assertEquals(0, first.top)
                    assertEquals(itemHeight, first.height)
                    visibleItems(rv).forEach { assertEquals(itemHeight, it.height) }
                    assertSame(fixed, holder(keyboard).getChildAt(0))
                    assertEquals(fixedBounds, rectIn(keyboard, fixed))
                    if (count == 1) {
                        assertTrue("Sparse syllables must not stretch to fill the bar", first.bottom < rv.height)
                        assertFalse(rv.canScrollVertically(1))
                    } else if (count == 12) {
                        rv.scrollBy(0, rv.height)
                        settle()
                        assertTrue(rv.computeVerticalScrollOffset() > 0)
                    }
                }
            }
        }
    }

    @Test fun rapidTabsAndIdleSwitchesReuseTheActualFixedKeyEvenDuringAPress() {
        for (side in sides) for (count in keyCounts) {
            val custom = customKeys(count)
            withKeyboard(side, custom) { keyboard ->
                val rv = recycler(keyboard)
                val decoration = edgeDecoration(rv)
                val fixed = holder(keyboard)
                val originalItem = if (count == 0) null else fixed.getChildAt(0)
                val originalKey = if (count == 0) null else fixedKey(keyboard)
                val originalBounds = rectIn(keyboard, fixed)
                val actions = mutableListOf<KeyAction>()
                keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
                val down = SystemClock.uptimeMillis()
                if (originalKey != null) {
                    val hit = rectIn(keyboard, originalKey)
                    touch(keyboard, down, MotionEvent.ACTION_DOWN, hit.exactCenterX(), hit.exactCenterY())
                    assertTrue(originalKey.isPressed)
                }
                repeat(3) { iteration ->
                    // Deliberately queue transitions without layout/Looper work in between.
                    keyboard.updateAuxBarActions(listOf(AuxBarAction(iteration + 1, "tab")))
                    keyboard.updateAuxBarActions(emptyList())
                    keyboard.updateAuxBarActions(List(12) { AuxBarAction(it + 100, "next$it") })
                    settle()
                    assertSame(rv, recycler(keyboard))
                    assertSame(decoration, edgeDecoration(rv))
                    assertTrue(rv.adapter is AuxBarAdapter)
                    assertEquals(View.GONE, legacy(keyboard).visibility)
                    assertEquals(if (count == 0) View.GONE else View.VISIBLE, fixed.visibility)
                    if (originalKey != null) {
                        assertSame(originalItem, fixed.getChildAt(0))
                        assertSame(originalKey, fixedKey(keyboard))
                        assertEquals(originalBounds, rectIn(keyboard, fixed))
                        assertTrue("A state update may not cancel the independent held key", originalKey.isPressed)
                    }
                    tabs(keyboard, 0)
                    assertTrue(rv.adapter is AuxBarKeyAdapter)
                    assertEquals((count - 1).coerceAtLeast(0), rv.adapter!!.itemCount)
                    if (originalKey != null) {
                        assertSame(originalItem, fixed.getChildAt(0))
                        assertEquals(originalBounds, rectIn(keyboard, fixed))
                        assertTrue(originalKey.isPressed)
                    }
                }
                if (originalKey != null) {
                    val hit = rectIn(keyboard, originalKey)
                    touch(keyboard, down, MotionEvent.ACTION_UP, hit.exactCenterX(), hit.exactCenterY())
                    assertFalse(originalKey.isPressed)
                    assertEquals(listOf(('a'.code + count - 1).toChar().toString()),
                        actions.map { (it as KeyAction.FcitxKeyAction).act })
                } else assertTrue(actions.isEmpty())
            }
        }
    }

    @Test fun resizingWithoutNewActionsUpdatesBothAdaptersAfterLayoutAndKeepsTheFixedInstance() {
        for (side in sides) withKeyboard(side, customKeys(9)) { keyboard ->
            val rv = recycler(keyboard)
            val decoration = edgeDecoration(rv)
            val keyAdapter = requireNotNull(rv.adapter)
            val fixedItem = holder(keyboard).getChildAt(0)
            for (showTabs in listOf(false, true, false)) {
                tabs(keyboard, if (showTabs) 12 else 0)
                val adapter = requireNotNull(rv.adapter)
                val notifications = mutableListOf<Boolean>()
                val observer = object : RecyclerView.AdapterDataObserver() {
                    override fun onChanged() { notifications += rv.isInLayout }
                    override fun onItemRangeChanged(start: Int, count: Int) { notifications += rv.isInLayout }
                }
                adapter.registerAdapterDataObserver(observer)
                try {
                    for ((width, height) in listOf(500 to 600, 320 to 240, 620 to 400)) {
                        layout(keyboard, height, width) // No updateAuxBarActions at resize time.
                        assertSame(rv, recycler(keyboard))
                        assertSame(adapter, rv.adapter)
                        assertSame(decoration, edgeDecoration(rv))
                        assertSame(fixedItem, holder(keyboard).getChildAt(0))
                        assertEquals(height / 4, holder(keyboard).height)
                        assertEquals(height, rectIn(keyboard, holder(keyboard)).bottom)
                        assertEquals(height * 3 / 4, rv.height)
                        assertFalse("No adapter mutation inside View.layout()", notifications.any { it })
                        val expected = if (showTabs) (rv.height / 6.5f).toInt() else rv.height / 4
                        visibleItems(rv).forEach { assertEquals(expected, it.height) }
                        assertEquals(if (showTabs) 12 else 8, adapter.itemCount)
                        val last = reveal(keyboard, adapter.itemCount - 1)
                        assertTrue(rectIn(keyboard, last).bottom <= rectIn(keyboard, holder(keyboard)).top)
                    }
                } finally { adapter.unregisterAdapterDataObserver(observer) }
                if (!showTabs) assertSame(keyAdapter, rv.adapter)
            }
        }
    }

    @Test fun draggingMergedKeysScrollsWithoutTapSwipeOrDelayedLongPressActions() {
        val delay = AppPrefs.getInstance().keyboard.longPressDelay
        val oldDelay = delay.getValue()
        delay.setValue(300)
        try {
            for (side in sides) for (hasLongPress in listOf(false, true)) {
                withKeyboard(side, customKeys(9, longPress = hasLongPress)) { keyboard ->
                    val rv = recycler(keyboard)
                    reveal(keyboard, 0)
                    val startItem = requireNotNull(rv.findViewHolderForAdapterPosition(2)).itemView
                    val startKey = keysIn(startItem).single()
                    val start = rectIn(keyboard, startKey)
                    val fixed = holder(keyboard).getChildAt(0)
                    val fixedBounds = rectIn(keyboard, fixed)
                    val actions = mutableListOf<KeyAction>()
                    keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
                    val down = SystemClock.uptimeMillis()
                    val x = start.exactCenterX()
                    val from = start.exactCenterY()
                    val distance = rv.height / 2f
                    touch(keyboard, down, MotionEvent.ACTION_DOWN, x, from)
                    assertTrue(startKey.isPressed)
                    repeat(5) { step ->
                        tick(16)
                        touch(keyboard, down, MotionEvent.ACTION_MOVE, x, from - distance * (step + 1) / 5f)
                    }
                    tick(400) // Pending long press must have been cancelled by RV interception.
                    touch(keyboard, down, MotionEvent.ACTION_UP, x, from - distance)
                    rv.stopScroll()
                    tick(400)
                    assertTrue("A drag on the key itself must scroll the shared list", rv.computeVerticalScrollOffset() > 0)
                    assertTrue("A scroll may not type a key, its swipe alternative, or hold action", actions.isEmpty())
                    assertFalse(startKey.isPressed)
                    assertSame(fixed, holder(keyboard).getChildAt(0))
                    assertEquals(fixedBounds, rectIn(keyboard, fixed))
                    // Recycling/cancellation must not poison the next genuine tap.
                    val lastMerged = keysIn(reveal(keyboard, 7)).single()
                    tap(keyboard, lastMerged)
                    assertEquals(listOf("h"), actions.map { (it as KeyAction.FcitxKeyAction).act })
                }
            }
        } finally { delay.setValue(oldDelay) }
    }

    @Test fun cancelAndAdapterReplacementCancelRealPendingLongPressButDoNotBreakNextHold() {
        val delay = AppPrefs.getInstance().keyboard.longPressDelay
        val oldDelay = delay.getValue()
        delay.setValue(300)
        try {
            for (side in sides) withKeyboard(side, customKeys(9, longPress = true)) { keyboard ->
                val actions = mutableListOf<KeyAction>()
                keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
                for (replaceAdapter in listOf(false, true)) {
                    tabs(keyboard, 0)
                    val pressed = keysIn(reveal(keyboard, 0)).single()
                    assertTrue(pressed.longPressEnabled)
                    val hit = rectIn(keyboard, pressed)
                    val down = SystemClock.uptimeMillis()
                    touch(keyboard, down, MotionEvent.ACTION_DOWN, hit.exactCenterX(), hit.exactCenterY())
                    tick(100)
                    if (replaceAdapter) {
                        tabs(keyboard, 12) // Old idle holders must leave the real RecyclerView.
                        touch(keyboard, down, MotionEvent.ACTION_CANCEL, hit.exactCenterX(), hit.exactCenterY())
                    } else {
                        touch(keyboard, down, MotionEvent.ACTION_CANCEL, hit.exactCenterX(), hit.exactCenterY())
                    }
                    tick(500)
                    assertFalse(pressed.isPressed)
                    assertTrue("A cancelled/detached key may not deliver a pending hold or click", actions.isEmpty())
                    tabs(keyboard, 0)
                }
                val key = keysIn(reveal(keyboard, 0)).single()
                val hit = rectIn(keyboard, key)
                val down = SystemClock.uptimeMillis()
                touch(keyboard, down, MotionEvent.ACTION_DOWN, hit.exactCenterX(), hit.exactCenterY())
                tick(350)
                assertEquals(listOf("hold-0"), actions.map { (it as KeyAction.FcitxKeyAction).act })
                touch(keyboard, down, MotionEvent.ACTION_UP, hit.exactCenterX(), hit.exactCenterY())
                tick(100)
                assertEquals("A real hold fires once and never adds a tap on release", 1, actions.size)
            }
        } finally { delay.setValue(oldDelay) }
    }

    @Test fun denseViewportRemaindersNeverExposeAPartialFifthIdleKey() {
        for (side in sides) withKeyboard(side, customKeys(9)) { keyboard ->
            val rv = recycler(keyboard)
            for (height in listOf(401, 403, 407, 499)) {
                layout(keyboard, height)
                for (first in listOf(0, 4)) {
                    reveal(keyboard, first)
                    val items = visibleItems(rv)
                    assertEquals("Exactly four slots, not four plus a rounding sliver", 4, items.size)
                    assertEquals(rv.height, items.sumOf { it.height })
                    assertEquals(0, items.first().top)
                    assertEquals(rv.height, items.last().bottom)
                }
            }
        }
    }

    @Test fun composeRecreatedMergedKeyKeepsOneRegistrationAndStillAllowsListDragging() {
        for (side in sides) {
            val custom = customKeys(9).toMutableList()
            custom[0].composeOverride = KeyDef(
                KeyDef.Appearance.Image(R.drawable.ic_baseline_backspace_24),
                setOf(KeyDef.Behavior.Press(KeyAction.FcitxKeyAction("composed")))
            )
            withKeyboard(side, custom) { keyboard ->
                val rv = recycler(keyboard)
                val original = keysIn(reveal(keyboard, 0)).single()
                val calls = mutableListOf<KeyAction>()
                keyboard.keyActionListener = KeyActionListener { action, _ -> calls += action }
                repeat(3) {
                    keyboard.onCompositionStateChanged(true)
                    settle()
                    val composed = keysIn(reveal(keyboard, 0)).single()
                    assertNotSame(original, composed)
                    assertTrue(composed is ImageKeyView)
                    assertTrue(composed.usesSharedAuxBarBackground)
                    assertNull(appearance(composed).background)
                    assertEquals(1, ReflectionHelpers.getField<List<*>>(keyboard, "composeAwareKeys").size)
                    tap(keyboard, composed)
                    assertEquals(listOf("composed"), calls.map { (it as KeyAction.FcitxKeyAction).act })
                    calls.clear()
                    val hit = rectIn(keyboard, composed)
                    val down = SystemClock.uptimeMillis()
                    touch(keyboard, down, MotionEvent.ACTION_DOWN, hit.exactCenterX(), hit.exactCenterY())
                    repeat(5) { step ->
                        tick(16)
                        touch(keyboard, down, MotionEvent.ACTION_MOVE, hit.exactCenterX(),
                            hit.exactCenterY() - rv.height * (step + 1) / 10f)
                    }
                    touch(keyboard, down, MotionEvent.ACTION_UP, hit.exactCenterX(), hit.exactCenterY() - rv.height / 2f)
                    rv.stopScroll()
                    settle()
                    assertTrue(rv.computeVerticalScrollOffset() > 0)
                    assertTrue("Recreated keys must not turn a list drag into a key action", calls.isEmpty())
                    keyboard.onCompositionStateChanged(false)
                    settle()
                    val restored = keysIn(reveal(keyboard, 0)).single()
                    assertTrue(restored is TextKeyView)
                    assertTrue(restored.usesSharedAuxBarBackground)
                    assertNull(appearance(restored).background)
                    assertEquals(1, ReflectionHelpers.getField<List<*>>(keyboard, "composeAwareKeys").size)
                }
            }
        }
    }

    @Test fun groupedCancellationDoesNotDeliverAnOrdinaryUpOrPendingLongPress() {
        for (side in sides) withKeyboard(side, customKeys(9, longPress = true)) { keyboard ->
            val key = keysIn(reveal(keyboard, 0)).single()
            val calls = mutableListOf<KeyAction>()
            val gestures = mutableListOf<CustomGestureView.GestureType>()
            keyboard.keyActionListener = KeyActionListener { action, _ -> calls += action }
            key.onGestureListener = CustomGestureView.OnGestureListener { _, event -> gestures += event.type; false }
            // Simulate an in-place preference/compose rebind restoring these flags.
            key.swipeEnabled = true
            key.holdSwipeEnabled = true
            val hit = rectIn(keyboard, key)
            val down = SystemClock.uptimeMillis()
            touch(keyboard, down, MotionEvent.ACTION_DOWN, hit.exactCenterX(), hit.exactCenterY())
            assertFalse(key.swipeEnabled)
            assertFalse(key.holdSwipeEnabled)
            touch(keyboard, down, MotionEvent.ACTION_CANCEL, hit.exactCenterX(), hit.exactCenterY())
            tick(1000)
            assertEquals(listOf(CustomGestureView.GestureType.Down), gestures)
            assertTrue(calls.isEmpty())
            assertFalse(key.isPressed)
        }
    }

    @Test fun disabledT9StrictlyKeepsLegacyIndependentKeysTruncationAndUnpinnedTabs() {
        for (side in sides) for (count in keyCounts) {
            val custom = customKeys(count)
            withKeyboard(side, custom, pin = false) { keyboard ->
                val rv = recycler(keyboard)
                val container = legacy(keyboard)
                val fixed = holder(keyboard)
                assertEquals(View.VISIBLE, container.visibility)
                assertEquals(View.GONE, rv.visibility)
                assertEquals(View.GONE, fixed.visibility)
                assertEquals(0, fixed.childCount)
                assertEquals(count.coerceAtMost(4), container.childCount)
                assertNull("Legacy idle must not acquire the merged T9 surface", container.background)
                val actions = mutableListOf<KeyAction>()
                keyboard.keyActionListener = KeyActionListener { action, _ -> actions += action }
                repeat(container.childCount) { index ->
                    val key = keysIn(container.getChildAt(index)).single()
                    assertKey(key, custom[index], index)
                    assertNotNull("Legacy idle keys keep individual backgrounds", appearance(key).background)
                    tap(keyboard, key)
                }
                assertEquals(('a' until ('a'.code + count.coerceAtMost(4)).toChar()).map(Char::toString),
                    actions.map { (it as KeyAction.FcitxKeyAction).act })
                tabs(keyboard, 12)
                assertEquals(View.GONE, container.visibility)
                assertEquals(View.VISIBLE, rv.visibility)
                assertTrue(rv.adapter is AuxBarAdapter)
                assertEquals(12, rv.adapter!!.itemCount)
                assertEquals(View.GONE, fixed.visibility)
                assertEquals(0, fixed.childCount)
                assertEquals(keyboard.height, rv.height)
                assertNull("Legacy syllables must not get a merged T9 background", rv.background)
                visibleItems(rv).forEach { item ->
                    assertNotNull("Legacy syllables keep independent backgrounds", item.background)
                    assertEquals((rv.height / 6.5f).toInt(), item.height)
                }
                tabs(keyboard, 0)
                assertEquals(View.VISIBLE, container.visibility)
                assertEquals(View.GONE, rv.visibility)
                assertEquals(View.GONE, fixed.visibility)
                assertEquals(count.coerceAtMost(4), container.childCount)
            }
        }
    }

    @Test fun disabledT9StillUsesLegacyCustomRowHeightsAndNeverShowsAnIndependentLastKey() {
        for (side in sides) {
            val custom = customKeys(4).onEachIndexed { index, key -> key.rowHeightPercent = (index + 1) * 10f }
            withKeyboard(side, custom, pin = false) { keyboard ->
                for (height in listOf(400, 240, 600)) {
                    layout(keyboard, height)
                    val container = legacy(keyboard)
                    assertEquals(listOf(height / 10, height / 5, height * 3 / 10, height * 2 / 5),
                        (0 until container.childCount).map { container.getChildAt(it).height })
                    assertEquals(View.GONE, holder(keyboard).visibility)
                    tabs(keyboard, 3)
                    assertEquals(height, recycler(keyboard).height)
                    assertEquals(View.GONE, holder(keyboard).visibility)
                    tabs(keyboard, 0)
                }
            }
        }
    }
}
