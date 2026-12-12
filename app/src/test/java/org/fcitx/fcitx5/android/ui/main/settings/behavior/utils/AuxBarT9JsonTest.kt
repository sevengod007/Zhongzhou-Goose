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

    @Test fun oldT9BackgroundWithoutReferenceKeepsItsJsonShape() {
        for (color in listOf(null, 0, 0xff123456.toInt())) {
            val oldT9 = JsonObject(linkedMapOf(
                "symbols" to JsonArray(listOf(JsonPrimitive("……"))),
                "background_color" to (color?.let(::JsonPrimitive) ?: JsonNull),
                "keys" to JsonArray(emptyList())
            ))
            val loaded = LayoutJsonUtils.readAuxBarT9Config(JsonObject(mapOf("t9" to oldT9)))!!
            assertEquals(AuxBarT9Config(listOf("……"), color, emptyList()), loaded)
            assertNull(loaded.backgroundColorRef)
            assertEquals(oldT9, LayoutJsonUtils.auxBarT9ConfigToJson(loaded))
        }
    }

    @Test fun referencesAndStaticFallbackRoundTripWithoutChangingLegacyKeys() {
        val old = listOf(mapOf<String, Any?>("type" to "SymbolKey", "label" to "legacy"))
        for (ref in listOf("theme:keyBackgroundColor", "system_accent1_500", "theme:missing", "missing_android_color")) {
            for (color in listOf(null, 0, 0xff123456.toInt())) {
                val content = AuxBarT9Config(listOf("……"), color, emptyList(), ref)
                val saved = save(AuxBarConfig(AuxBarPosition.Right, 15f, t9 = content), old)
                val t9 = saved["t9"] as JsonObject
                assertEquals(JsonPrimitive(ref), t9["background_color_ref"])
                assertEquals(color?.let(::JsonPrimitive) ?: JsonNull, t9["background_color"])
                assertEquals(content, LayoutJsonUtils.readAuxBarT9Config(saved))
                assertEquals("legacy", ((saved["keys"] as JsonArray).single() as JsonObject)["label"]!!.jsonPrimitive.content)
            }
        }
    }

    @Test fun missingBlankAndMalformedReferencesNormalizeToNullAndAreOmitted() {
        for (element in listOf(JsonNull, JsonPrimitive(""), JsonPrimitive(" \t\r\n"),
            JsonPrimitive(123), JsonPrimitive(true), JsonArray(emptyList()), JsonObject(emptyMap()))) {
            val t9 = JsonObject(mapOf("background_color" to JsonPrimitive(0), "background_color_ref" to element))
            val loaded = LayoutJsonUtils.readAuxBarT9Config(JsonObject(mapOf("t9" to t9)))!!
            assertNull(loaded.backgroundColorRef)
            assertEquals(0, loaded.backgroundColor)
            assertFalse(LayoutJsonUtils.auxBarT9ConfigToJson(loaded).containsKey("background_color_ref"))
        }
        assertNull(LayoutJsonUtils.readAuxBarT9Config(aux("{\"t9\":{}}"))!!.backgroundColorRef)
        for (ref in listOf(null, "", " \t\r\n")) {
            val saved = LayoutJsonUtils.auxBarT9ConfigToJson(AuxBarT9Config(backgroundColorRef = ref))
            assertFalse(saved.containsKey("background_color_ref"))
        }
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
