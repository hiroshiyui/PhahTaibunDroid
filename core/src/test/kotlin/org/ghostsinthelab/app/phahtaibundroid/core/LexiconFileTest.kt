package org.ghostsinthelab.app.phahtaibundroid.core

import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Bigrams
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.StringWriter

/** The file formats shared by the dictionary builder, which writes them, and the app. */
class LexiconFileTest {
    private fun read(text: String) = Lexicon.readEntries(text.byteInputStream())
    private fun fields(e: LexiconEntry) = listOf(e.hanlo, e.romanization, e.weight, e.hanloPoj)

    @Test
    fun writtenEntriesAreReadBack() {
        val entries = listOf(
            LexiconEntry("台語", null, "Tai5-gi2", 10),
            LexiconEntry("愛suí", "愛súi", "ai3-sui2", 2),
            LexiconEntry("𠢕", null, "gau5", 3), // outside the BMP
            LexiconEntry("轉來", null, "tng2--lai5", 0),
        )
        val text = StringWriter().also { Lexicon.writeEntries(entries, it) }.toString()
        assertEquals(entries.map(::fields), read(text).map(::fields))
    }

    @Test
    fun skipsCommentsAndIncompleteLines() {
        val text = "# comment\n\n台語\tTai5-gi2\n水\ttsui2\t9\r\n大\ttua7\t8\t" // CRLF; empty last field, no newline
        assertEquals(listOf(listOf("水", "tsui2", 9, null), listOf("大", "tua7", 8, null)), read(text).map(::fields))
    }

    @Test
    fun unusableWeightsCountAsOne() {
        for (weight in listOf("", "x", "-5", "1.5", "99999999999")) {
            assertEquals(weight, 1, read("水\ttsui2\t$weight\n").single().weight)
        }
        assertEquals(Int.MAX_VALUE, read("水\ttsui2\t${Int.MAX_VALUE}\n").single().weight)
    }

    @Test
    fun wordPairsThatDoNotResolveAreIgnored() {
        val gua = LexiconEntry("我", null, "gua2", 8)
        val si = LexiconEntry("是", null, "si7", 10)
        val text = """
            # comment
            我	gua2	是	si7	5
            我	gua2	無	bo5	7
            我	gua1	是	si7	9
            我	gua2	是
            是	si7	我	gua2	many
        """.trimIndent()
        val pairs = Bigrams.read(text.byteInputStream(), listOf(gua, si))
        assertEquals(1, pairs.size)
        assertEquals(5, pairs.count(gua, si))
        assertEquals(0, pairs.count(si, gua))
    }
}
