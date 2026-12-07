/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.fcitx.fcitx5.android.core.StrokeFilterState
import org.fcitx.fcitx5.android.ui.main.settings.behavior.utils.LayoutJsonUtils
import org.junit.Assert.*
import org.junit.Test

class CandidateFilterSourceTest {
    private fun obj(raw: String) = Json.parseToJsonElement(raw) as JsonObject

    @Test fun metadataOnlyChildOverridesEvenWhenAuxBarIsNullAndRowsAreInherited() {
        val layout = obj("""{"default":[],"__meta__":{"candidate_filter_mode":"pinyin"},
            "schema":{"__meta__":{"candidate_filter_mode":"stroke","aux_bar":null}}}""")
        val owner = candidateFilterOwnerOf(layout, listOf("schema"))
        assertSame(layout["schema"], owner)
        assertEquals(CandidateFilterMode.STROKE, candidateFilterModeOf(owner, layout))
        assertEquals(LayoutJsonUtils.resolveCandidateFilterMode(layout, listOf("schema")),
            candidateFilterModeOf(owner, layout))
    }

    @Test fun missingInheritsButExplicitNullUnknownOrPinyinStopsInheritance() {
        val parent = obj("""{"__meta__":{"candidate_filter_mode":"stroke"}}""")
        assertEquals(CandidateFilterMode.STROKE, candidateFilterModeOf(obj("{}"), parent))
        listOf("null", "\"unknown\"", "\"pinyin\"", "{}").forEach { value ->
            val child = obj("""{"__meta__":{"candidate_filter_mode":$value}}""")
            assertEquals(CandidateFilterMode.PINYIN, candidateFilterModeOf(child, parent))
        }
    }

    @Test fun firstExistingChildWinsAndSplitRowsCannotOverrideMode() {
        val layout = obj("""{"default":[],"first":{},
            "later":{"__meta__":{"candidate_filter_mode":"pinyin"}},
            "__variant__:split":{"default":[],"__meta__":{"candidate_filter_mode":"pinyin"}},
            "__meta__":{"candidate_filter_mode":"stroke"}}""")
        val owner = candidateFilterOwnerOf(layout, listOf("first", "later"))
        assertSame(layout["first"], owner)
        assertEquals(CandidateFilterMode.STROKE, candidateFilterModeOf(owner, layout))
        assertEquals(CandidateFilterMode.STROKE, candidateFilterModeOf(candidateFilterOwnerOf(layout, emptyList()), layout))
    }

    @Test fun zeroMatchPanelKeepsUndoRegardlessOfSourceMode() {
        assertTrue(keepExpandedStrokeFilter(CandidateFilterMode.PINYIN, StrokeFilterState(sequence = "zz", available = false)))
        assertTrue(keepExpandedStrokeFilter(CandidateFilterMode.STROKE, StrokeFilterState(available = true)))
        assertFalse(keepExpandedStrokeFilter(CandidateFilterMode.PINYIN, StrokeFilterState(available = true)))
        assertFalse(keepExpandedStrokeFilter(CandidateFilterMode.STROKE, StrokeFilterState()))
    }
}
