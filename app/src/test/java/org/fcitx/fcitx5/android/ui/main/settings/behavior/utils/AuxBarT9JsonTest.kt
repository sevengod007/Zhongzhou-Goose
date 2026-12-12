/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior.utils

import kotlinx.serialization.json.*
import org.fcitx.fcitx5.android.input.keyboard.*
import org.junit.Assert.*
import org.junit.Test

class AuxBarT9JsonTest {
    private fun aux(text: String) = Json.parseToJsonElement(text) as JsonObject
    private val rows = mapOf("rime" to listOf(listOf(mapOf<String, Any?>("type" to "AlphabetKey", "main" to "Q"))))
    private fun save(config: AuxBarConfig, old: List<Map<String, Any?>> = emptyList()): JsonObject {
        val root = LayoutJsonUtils.convertToSaveJson(rows, layoutAuxBarConfigs = mapOf("rime" to config),
            layoutAuxBarKeys = mapOf("rime" to old))
        return ((root["rime"] as JsonObject)["__meta__"] as JsonObject)["aux_bar"] as JsonObject
    }

    @Test fun legacyExportDoesNotAcquireT9FieldsOrMigrateItsKeys() {
        val old = listOf(mapOf<String, Any?>("type" to "SymbolKey", "label" to "legacy"))
        val saved = save(AuxBarConfig(AuxBarPosition.Left, 15f), old)
        assertEquals(setOf("position", "size_percent", "keys"), saved.keys)
        assertNull(LayoutJsonUtils.readAuxBarT9Config(saved))
        assertEquals("legacy", ((saved["keys"] as JsonArray).single() as JsonObject)["label"]!!.jsonPrimitive.content)
    }

    @Test fun disabledT9RoundTripsExplicitEmptyListsAndTransparentZero() {
        val config = AuxBarConfig(AuxBarPosition.Left, 15f,
            t9 = AuxBarT9Config(emptyList(), 0, emptyList()))
        val saved = save(config)
        assertFalse(saved.containsKey("pin_last_key"))
        val t9 = saved["t9"] as JsonObject
        assertEquals(JsonArray(emptyList()), t9["symbols"])
        assertEquals(JsonArray(emptyList()), t9["keys"])
        assertEquals(JsonPrimitive(0), t9["background_color"])
        assertEquals(config.t9, LayoutJsonUtils.readAuxBarT9Config(saved))
    }

    @Test fun themeBackgroundMultiCharacterSymbolsAndNestedActionsRoundTrip() {
        val content = AuxBarT9Config(listOf("……", "ab", "……"), keys = listOf(mapOf(
            "type" to "MacroKey", "label" to "paste", "tap" to mapOf("macro" to listOf(mapOf("type" to "text", "text" to "full text")))
        )))
        val old = listOf(mapOf<String, Any?>("label" to "old"))
        val saved = save(AuxBarConfig(AuxBarPosition.Right, 15f, pinLastKey = true, t9 = content), old)
        assertEquals(JsonNull, (saved["t9"] as JsonObject)["background_color"])
        assertEquals(content, LayoutJsonUtils.readAuxBarT9Config(saved))
        assertEquals("old", ((saved["keys"] as JsonArray).single() as JsonObject)["label"]!!.jsonPrimitive.content)
    }

    @Test fun missingMalformedAndMixedFieldsAreSafeAndExplicitEmptiesStayEmpty() {
        for (text in listOf("{}", "{\"t9\":null}", "{\"t9\":5}", "{\"t9\":[]}")) {
            assertNull(LayoutJsonUtils.readAuxBarT9Config(aux(text)))
        }
        assertEquals(AuxBarT9Config(), LayoutJsonUtils.readAuxBarT9Config(aux("""{"t9":{"symbols":{},"background_color":[],"keys":false,"unknown":true}}""")))
        val mixed = LayoutJsonUtils.readAuxBarT9Config(aux("""{"t9":{"symbols":["  ……  ",null,2,true," ","ab","……"],"background_color":"0","keys":[null,4,[],{"type":"ReturnKey"}]}}"""))!!
        assertEquals(listOf("……", "ab", "……"), mixed.symbols)
        assertNull(mixed.backgroundColor)
        assertEquals(listOf(mapOf("type" to "ReturnKey")), mixed.keys)
        assertTrue(LayoutJsonUtils.readAuxBarT9Config(aux("""{"t9":{"symbols":[],"keys":[]}}"""))!!.symbols.isEmpty())
    }
}
