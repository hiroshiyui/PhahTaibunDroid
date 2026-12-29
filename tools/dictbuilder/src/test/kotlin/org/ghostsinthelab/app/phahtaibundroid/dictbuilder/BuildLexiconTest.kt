package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The whole build, from small source files in the formats of the real ones to the two assets. */
class BuildLexiconTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val taihoa get() = File(folder.root, "ChhoeTaigi_TaihoaSoanntengTuichiautian.csv")
    private val iTaigi get() = File(folder.root, "ChhoeTaigi_iTaigiHoataiTuichiautian.csv")
    private val wiktionary get() = File(folder.root, "wiktionary.tsv")
    private val common get() = File(folder.root, "common.tsv")
    private val lexicon get() = File(folder.root, "assets/lexicon.tsv")
    private val bigrams get() = File(folder.root, "assets/bigrams.tsv")

    private fun build() = main(arrayOf(folder.root.path, wiktionary.path, common.path, lexicon.path, bigrams.path))

    /** Hàn-lô and numeric reading → weight and POJ form. */
    private fun entries() = lexicon.inputStream().use(Lexicon::readEntries)
        .associate { "${it.hanlo} ${it.romanization}" to (it.weight to it.hanloPoj) }

    @Before
    fun writeSources() {
        taihoa.writeText(
            """
            "HanLoTaibunPoj","KipUnicode","KipUnicodeOthers","KipInput","HanLoTaibunKip","HoaBun"
            "台語","Tâi-gí","Tâi-gú","","台語","臺語"
            "揹/偝[背負]","phāinn/āinn","","","揹/偝[背負]","背"
            "食飯，好無？","tsia̍h-pn̄g hó--bô","","","食飯，好無？","an example, not a word"
            "水","qqq","","tsui2","水","水"
            "愛súi","ài-suí","","","愛suí","愛漂亮"
            "字","qqq","","qqq","字","no usable reading"
            """.trimIndent().let { "\uFEFF$it\n" },
        )
        iTaigi.writeText(
            """
            "KipUnicode","KipInput","HanLoTaibunPoj","HanLoTaibunKip","HoaBun"
            "Tâi-gí","Tai5-gi2","台語","台語","two
            lines"
            """.trimIndent(),
        )
        wiktionary.writeText("# comment\n台語\tTâi-gí\n啉水\tlim-tsuí\n")
        common.writeText("# comment\n")
    }

    @Test
    fun combinesTheSources() {
        build()
        assertEquals(
            mapOf(
                "台語 Tai5-gi2" to (5 to null), // both dictionaries; Wiktionary adds nothing to known words
                "台語 Tai5-gu2" to (1 to null), // alternative reading
                "揹 phainn7" to (2 to null), // n-th written form with the n-th reading
                "偝 ainn7" to (2 to null),
                "水 tsui2" to (2 + 1 to null), // numeric column where the other is unusable; part of 啉水
                "愛suí ai3-sui2" to (2 to "愛súi"),
                "啉水 lim1-tsui2" to (2 to null),
            ),
            entries(),
        )
    }

    @Test
    fun commonWordsMustBeInTheDictionaries() {
        common.writeText("水\ttsuí\n")
        build()
        assertEquals(2 + 1 + WordWeights.COMMON_WORD_WEIGHT, entries().getValue("水 tsui2").first)

        common.writeText("水\ttsúi-á\n") // a typo would otherwise go unnoticed
        assertThrows(IllegalArgumentException::class.java) { build() }
    }

    @Test
    fun assetsCreditTheirSources() {
        build()
        val credits = lexicon.readLines().filter { it.startsWith("# Source: ") }
        for (credit in listOf("CC BY-SA 4.0", "CC0", "Wiktionary")) assertTrue("$credit in $credits", credits.any { credit in it })
        // No corpus, so no word pairs and no credit for one.
        assertTrue(bigrams.readLines().all { it.startsWith("#") && "iCorpus" !in it })
    }

    @Test
    fun packedLexiconHasTheSameWords() {
        build()
        val packed = File(folder.root, "new/lexicon.bin")
        PackLexicon.main(arrayOf(lexicon.path, packed.path))
        val words = packed.inputStream().use(LexiconData::read).entries
        assertEquals(entries(), words.associate { "${it.hanlo} ${it.romanization}" to (it.weight to it.hanloPoj) })

        lexicon.writeText("# no words\n")
        assertThrows(IllegalArgumentException::class.java) { PackLexicon.main(arrayOf(lexicon.path, packed.path)) }
    }

    @Test
    fun buildIsReproducible() {
        build()
        val first = lexicon.readText()
        build()
        assertEquals(first, lexicon.readText())
    }

    @Test
    fun missingSourceStopsTheBuild() {
        iTaigi.delete()
        assertThrows(IllegalArgumentException::class.java) { build() }
        assertTrue(!lexicon.exists())
    }
}
