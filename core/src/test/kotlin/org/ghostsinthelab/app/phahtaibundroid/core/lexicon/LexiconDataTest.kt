package org.ghostsinthelab.app.phahtaibundroid.core.lexicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class LexiconDataTest {
    private val entries = listOf(
        LexiconEntry("台語", null, "Tai5-gi2", 10),
        LexiconEntry("愛suí", "愛súi", "ai3-sui2", 2),
        LexiconEntry("𠢕", null, "gau5", 0),
        LexiconEntry("轉來", null, "tng2--lai5", 300), // needs two bytes
        LexiconEntry("食飽 bē", "食飽 bōe", "tsiah8-pa2 be7", 5),
        LexiconEntry("無調", null, "bo-tiau", 1),
    )

    private fun fields(e: LexiconEntry) = listOf(e.hanlo, e.hanloPoj, e.romanization, e.weight)
    private fun bytes(data: LexiconData) = ByteArrayOutputStream().also(data::write).toByteArray()
    private fun read(bytes: ByteArray) = LexiconData.read(bytes.inputStream())

    @Test
    fun wordsSurvivePackingAndWriting() {
        for (data in listOf(LexiconData.of(entries), read(bytes(LexiconData.of(entries))))) {
            assertEquals(entries.map(::fields), data.entries.map(::fields))
        }
        assertEquals(0, read(bytes(LexiconData.of(emptyList()))).size)
    }

    @Test
    fun everyWordOfTheRealLexiconSurvives() {
        val real = File("../data/lexicon.tsv").inputStream().use(Lexicon::readEntries)
        val data = read(bytes(LexiconData.of(real)))
        assertEquals(real.size, data.size)
        for ((i, entry) in data.entries.withIndex()) assertEquals(fields(real[i]), fields(entry))
    }

    @Test
    fun weightsUseAsManyBytesAsTheyNeed() {
        for (weight in listOf(0, 255, 256, 65_535, 65_536, Int.MAX_VALUE)) {
            assertEquals(weight, read(bytes(LexiconData.of(listOf(LexiconEntry("水", null, "tsui2", weight))))).weight(0))
        }
    }

    @Test
    fun damagedFilesAreRejected() {
        val good = bytes(LexiconData.of(entries))
        val damaged = mapOf(
            "empty" to ByteArray(0),
            "text" to "台語\tTai5-gi2\t10\n".repeat(5).toByteArray(),
            "other version" to good.copyOf().also { it[4] = 99 },
            "longer" to good + 0,
        ) + (1 until good.size).associate { "first $it bytes" to good.copyOf(it) }
        for ((what, bytes) in damaged) assertThrows(what, IOException::class.java) { read(bytes) }
        // Counts that don't fit the rest of the file, in any byte of the header.
        for (i in 5 until 26) {
            assertThrows("byte $i", IOException::class.java) { read(good.copyOf().also { it[i] = (it[i] + 1).toByte() }) }
        }
    }

    @Test
    fun wordsThatDoNotFitTheFormatAreRejected() {
        for (entry in listOf(
            LexiconEntry("水", null, "tsuí", 1),
            LexiconEntry("水", null, "", 1),
            LexiconEntry("台語", null, "tai5gi2", 1),
            LexiconEntry("水".repeat(100), null, "tsui2", 1),
            LexiconEntry("水", null, "tsui2", -1),
        )) assertThrows("$entry", IllegalArgumentException::class.java) { LexiconData.of(listOf(entry)) }
    }
}
