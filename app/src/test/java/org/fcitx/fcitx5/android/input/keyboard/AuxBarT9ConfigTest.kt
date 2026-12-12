/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.input.keyboard

import org.junit.Assert.*
import org.junit.Test

class AuxBarT9ConfigTest {
    @Test fun defaultsAreIndependentAndThemeColored() {
        assertEquals(listOf("，", "。", "？", "！", "、", "；", "：", "……", "——", "“”", "（）"),
            AuxBarT9Config.DEFAULT_SYMBOLS)
        assertEquals(AuxBarT9Config.DEFAULT_SYMBOLS, AuxBarT9Config().symbols)
        assertNull(AuxBarT9Config().backgroundColor)
        assertTrue(AuxBarT9Config().keys.isEmpty())
        assertNull(AuxBarConfig(AuxBarPosition.Left, 15f).t9)
    }

    @Test fun symbolLinesKeepWholeStringsOrderAndDuplicates() {
        assertEquals(listOf("……", "ab cd", "……", "（）"),
            AuxBarT9Config.parseSymbols("  ……  \r\n\n ab cd \r……\n （） \n \t"))
        assertTrue(AuxBarT9Config.parseSymbols(" \n\t\r\n").isEmpty())
    }

    @Test fun explicitEmptyListsAndTransparentColorAreNotDefaults() {
        val config = AuxBarT9Config(emptyList(), 0, emptyList())
        assertTrue(config.symbols.isEmpty())
        assertEquals(0, config.backgroundColor)
        assertTrue(config.keys.isEmpty())
        assertEquals(config, config.immutableCopy())
    }

    @Test fun immutableCopyDetachesAndFreezesNestedMacroData() {
        val step = mutableMapOf<String, Any?>("type" to "text", "text" to "original")
        val steps = mutableListOf(step)
        val key = mutableMapOf<String, Any?>("label" to "copy", "tap" to mutableMapOf("macro" to steps))
        val symbols = mutableListOf("……")
        val source = AuxBarT9Config(symbols, 0, mutableListOf(key))
        val snapshot = source.immutableCopy()
        symbols.clear()
        step["text"] = "changed"
        key.clear()
        assertEquals(listOf("……"), snapshot.symbols)
        assertEquals("copy", snapshot.keys.single()["label"])
        val savedStep = ((snapshot.keys.single()["tap"] as Map<*, *>)["macro"] as List<*>).single() as Map<*, *>
        assertEquals("original", savedStep["text"])
        assertThrows(UnsupportedOperationException::class.java) {
            (savedStep as MutableMap<*, *>).clear()
        }
    }
}
