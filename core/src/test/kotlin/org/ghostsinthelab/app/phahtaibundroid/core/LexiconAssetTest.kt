package org.ghostsinthelab.app.phahtaibundroid.core

import org.ghostsinthelab.app.phahtaibundroid.core.engine.CandidateEngine
import org.ghostsinthelab.app.phahtaibundroid.core.engine.OutputMode
import org.ghostsinthelab.app.phahtaibundroid.core.engine.Composer
import org.ghostsinthelab.app.phahtaibundroid.core.engine.FrequencyHistory
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Bigrams
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Romanization
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Syllable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Sanity checks against the real compiled lexicon, which the app ships in packed form. */
class LexiconAssetTest {
    companion object {
        private lateinit var engine: CandidateEngine
        private lateinit var bigrams: Bigrams

        @BeforeClass
        @JvmStatic
        fun load() {
            val file = File("../data/lexicon.tsv")
            assumeTrue("lexicon asset not built", file.isFile)
            val start = System.nanoTime()
            val entries = file.inputStream().use(Lexicon::readEntries)
            val bigramFile = File("../app/src/main/assets/bigrams.tsv")
            bigrams = if (bigramFile.isFile) bigramFile.inputStream().use { Bigrams.read(it, entries) } else Bigrams.NONE
            val lexicon = Lexicon(entries, bigrams = bigrams)
            println("loaded ${lexicon.entries.size} entries and ${bigrams.size} word pairs in ${(System.nanoTime() - start) / 1_000_000} ms")
            engine = CandidateEngine(lexicon)
        }
    }

    private fun assertTopContains(raw: String, expected: String, within: Int = 5) {
        val top = engine.candidates(raw).take(within).map { it.hanlo ?: it.tailo }
        assertTrue("$raw → $top, expected $expected", expected in top)
    }

    /** Whatever is tapped, in either output and system, is what gets written. */
    @Test
    fun everyCandidateWritesWhatItShows() {
        val inputs = listOf("s", "tg", "s?ah", "taigi", "Taigi", "tai5gi2", "tâi-gí", "tai", "tng--lai", "am-gong--e",
            "limtsui", "dageho", "kmasia", "ho2 bo5", "guasiutaioanlang", "tsiah8pa", "ah", "hoo", "o͘", "xyz")
        var checked = 0
        for (mode in OutputMode.entries) for (system in RomanSystem.entries) for (raw in inputs) {
            fun composer() = Composer(engine, system, mode).apply { raw.forEach(::type) }
            val shown = composer().displayCandidates().map { it.text }
            assertEquals("$raw: shown twice", shown.distinct(), shown)
            for (text in shown) {
                val composer = composer()
                val committed = composer.select(text)
                if (committed != null) {
                    assertEquals("$raw, $mode, $system", text, committed)
                } else {
                    val preview = composer.preview()
                    assertTrue("$raw, $mode, $system: $text wrote $preview", preview.startsWith(text) && composer.rawInput.length < raw.length)
                }
                checked++
            }
        }
        assertTrue("only $checked candidates", checked > 1000)
    }

    @Test
    fun commonWords() {
        assertTopContains("taigi", "台語")
        assertTopContains("tai5gi2", "台語")
        assertTopContains("lihó", "你好")
        assertTopContains("liho", "你好")
        assertTopContains("chhit-tho", "𨑨迌")
        assertTopContains("tshittho", "𨑨迌")
        assertTopContains("kamsia", "感謝")
        assertTopContains("sinsenn", "先生")
        assertTopContains("sinsi", "先生") // nasal omitted
    }

    @Test
    fun pinyinHabits() {
        val loose = CandidateEngine(engine.lexicon.withRules(FuzzyRule.DEFAULTS + FuzzyRule.ENTERING_TONE + FuzzyRule.VOICING))
        val top = loose.candidates("dageho").take(3).map { it.hanlo ?: it.tailo }
        assertTrue("dageho → $top", "逐家好" in top)
        assertTopContains("dakkeho", "逐家好")
    }

    @Test
    fun nasalCodaMergers() {
        val mn = CandidateEngine(engine.lexicon.withRules(FuzzyRule.DEFAULTS + FuzzyRule.CODA_M_N))
        assertTrue("kansia", "感謝" in mn.candidates("kansia").take(3).map { it.hanlo })
        val nng = CandidateEngine(engine.lexicon.withRules(FuzzyRule.DEFAULTS + FuzzyRule.CODA_N_NG))
        assertTrue("singbun", "新聞" in nng.candidates("singbun").take(5).map { it.hanlo })
    }

    @Test
    fun exactRomanization() {
        fun roman(raw: String) = Composer(engine, mode = OutputMode.ROMAN).apply { raw.forEach(::type) }.displayCandidates().first().text
        assertEquals("tài-gī", roman("tai3gi7"))
        assertEquals("phuēnn", roman("phoenn7"))
        assertEquals("sī-loo-kuânn", roman("si7-loo1-kuann5"))
        assertEquals("tâi-gí--ê", roman("tai5-gi2--e5"))
        // Typed separators win over the dictionary's word breaks, but a plain `-` keeps its `--`.
        assertEquals("lí hó", roman("liho"))
        assertEquals("lí-hó", roman("li-ho"))
        assertEquals("tńg--lâi", roman("tng-lai"))
    }

    @Test
    fun prefersConsonantOnsetsAmongEqualSegmentations() {
        val best = engine.segment("lihokamsia").first().map { it.base }
        assertTrue("got $best", best == listOf("li", "ho", "kam", "sia"))
    }

    @Test
    fun neutralToneEntries() {
        for (raw in listOf("tnglai", "tng2lai5", "amgonge")) {
            val top = engine.candidates(raw).take(3).map { it.tailo }
            assertTrue("$raw → $top", top.any { "--" in it })
        }
        assertTrue(engine.candidates("tng--khi").first().tailo == "tńg--khì")
    }

    @Test
    fun abbreviatedInput() {
        assertTopContains("tg", "台語")
        assertTopContains("tgi", "台語", within = 1)
        assertTopContains("lh", "你好")
        assertTopContains("kms", "感謝", within = 12)
        assertTopContains("ks", "見笑")
    }

    /** However many longer words start with the same letter, they don't crowd out the short ones. */
    @Test
    fun firstLettersFindTheirCommonWords() {
        val lexicon = engine.lexicon
        for (letter in listOf("a", "b", "g", "h", "k", "l", "p", "s", "t")) {
            val expected = lexicon.entries
                .filter { it.romanization.none { c -> c == '-' || c == ' ' } && lexicon.loosen(it.syllables().single().base).startsWith(letter) }
                .maxOf { it.weight }
            assertEquals(letter, expected, lexicon.lookupPrefix(emptyList(), letter, 1).single().weight)
        }
    }

    @Test
    fun firstLettersOfferEverydayWords() {
        for ((raw, word) in listOf(
            "s" to "是", "k" to "去", "l" to "人", "g" to "我", "b" to "無", "i" to "伊", "h" to "好",
            "u" to "有", "ts" to "食", "ch" to "食", "t" to "著",
        )) assertEquals(raw, word, engine.candidates(raw).first().hanlo)
        // Words with many translations in the dictionaries, but not that common.
        for ((raw, rare) in listOf("k" to "激", "p" to "盤", "s" to "煞", "ts" to "chhoah")) {
            val shown = engine.candidates(raw).take(5).map { it.hanlo }
            assertTrue("$raw → $shown", rare !in shown)
        }
        // Every one-syllable word used to rank by its number of meanings.
        for ((raw, word) in listOf("khi" to "去", "siunn" to "想", "liam" to "念", "bang" to "網", "ue" to "話", "tiann" to "定")) {
            assertEquals(raw, word, engine.candidates(raw).first().hanlo)
        }
        assertTopContains("li", "你", within = 1)
        assertTopContains("khah", "較")
        assertTopContains("ti", "佇")
        assertTopContains("beh", "欲")
    }

    @Test
    fun wildcardInput() {
        assertTopContains("s?ah", "煞")
        assertTopContains("tai-?", "臺灣")
        assertTopContains("?-gi", "台語", within = 12)
    }

    @Test
    fun patternInputIsFast() {
        for (raw in listOf("tg", "kms", "lhkms", "tgkslhtgkslh", "s?ah", "tai-?", "?-?", "?ah", "gua?iutaioan?anggongbekongtaigi")) {
            val start = System.nanoTime()
            repeat(10) { engine.candidates(raw) }
            val perCall = (System.nanoTime() - start) / 10 / 1_000_000
            println("$raw: $perCall ms per lookup → ${engine.candidates(raw).take(5).map { it.hanlo ?: it.tailo }}")
            assertTrue("$raw too slow: $perCall ms", perCall < 200)
        }
    }

    @Test
    fun everySyllableSurvivesRenderingInBothSystems() {
        val syllables = engine.lexicon.entries.flatMap { it.syllables() }.map { Syllable(it.base, it.withImplicitTone().tone) }.toSet()
        assertTrue("${syllables.size}", syllables.size > 2000)
        for (system in RomanSystem.entries) {
            val changed = syllables.mapNotNull { syllable ->
                val text = Romanization.render(syllable, system)
                val parsed = Romanization.parseSyllable(text)?.withImplicitTone()
                "$syllable → $text → $parsed".takeIf { parsed?.base != syllable.base || parsed.tone != syllable.tone }
            }
            assertEquals("$system", emptyList<String>(), changed)
        }
    }

    @Test
    fun wordPairsResolveAgainstTheLexicon() {
        // Every pair in the asset names words in lexicon.tsv (regenerate both together).
        val lines = File("../app/src/main/assets/bigrams.tsv").readLines().count { it.isNotEmpty() && it[0] != '#' }
        assertEquals(lines, bigrams.size)
    }

    @Test
    fun commonWordsStayFirst() {
        for ((raw, word) in listOf("taigi" to "台語", "liho" to "你好", "kamsia" to "感謝", "sinbun" to "新聞")) {
            assertEquals(raw, word, engine.candidates(raw).first().hanlo)
        }
    }

    @Test
    fun longInputConvertsAsPhrases() {
        fun top(raw: String) = engine.candidates(raw).first().let { it.hanlo to it.consumed }
        assertEquals("我是台灣人" to 15, top("guasitaioanlang"))
        assertEquals("最近天氣真好" to 21, top("tsuekinthinnkhitsinho"))
        val long = "guasitaioanlanggongbekongtaigi"
        val first = engine.candidates(long).first()
        assertEquals(long.length, first.consumed)
        assertTrue(first.hanlo, first.hanlo!!.startsWith("我是台灣人"))
        assertEquals(
            listOf("gua", "si", "tai", "uan", "lang", "gong", "be", "kong", "tai", "gi"),
            engine.segment(long).first().map { it.base },
        )
    }

    @Test
    fun longInputIsFast() {
        val start = System.nanoTime()
        repeat(20) { engine.candidates("guasiutaioanlanggongbekongtaigi") }
        val perCall = (System.nanoTime() - start) / 20 / 1_000_000
        println("long input: $perCall ms per lookup")
        assertTrue("too slow: $perCall ms", perCall < 200)
    }

    @Test
    fun nearSpellings() {
        assertTopContains("dageho", "逐家好", within = 1)
        assertTopContains("kansia", "感謝")
        assertTopContains("haksen", "學生")
        assertTopContains("tensi", "電視")
        assertTopContains("yinwui", "因為", within = 1)
        assertTopContains("kmasia", "感謝", within = 1)
        assertTopContains("tagi", "台語")
        assertTopContains("kamsa", "感謝") // missing letter
        assertTopContains("kamisa", "感謝")
        assertEquals("我", engine.candidates("gua").first().hanlo)
    }

    @Test
    fun misspelledLongInputIsFast() {
        for (raw in listOf("guasiutaiwnalanggongbekongtaigi", "tsuekintinkhitsinho")) {
            engine.candidates(raw)
            val start = System.nanoTime()
            repeat(10) { engine.candidates(raw) }
            val perCall = (System.nanoTime() - start) / 10 / 1_000_000
            println("$raw: $perCall ms per lookup")
            assertTrue("$raw too slow: $perCall ms", perCall < 200)
        }
    }

    @Test
    fun writtenFormsHaveNoPrivateUseCharacters() {
        // No font draws these, and they would be committed into the user's text.
        val bad = engine.lexicon.entries.filter { entry ->
            (entry.hanlo + entry.hanloPoj.orEmpty()).codePoints().anyMatch { Character.getType(it) == Character.PRIVATE_USE.toInt() }
        }
        assertTrue("$bad", bad.isEmpty())
        assertTopContains("pangsak", "放sak")
    }

    @Test
    fun wordsWrittenInHanCharacters() {
        // Missing from the ChhoeTaigi datasets, which write e.g. lim水; imported from Wiktionary.
        assertTopContains("limtsui", "啉水")
        assertTopContains("limchui", "啉水")
        assertTopContains("lim", "啉")
        assertTopContains("ti7", "佇")
        assertTopContains("beh", "欲")
        assertTopContains("toui", "佗位")
    }

    @Test
    fun favouriteWordsDontDisplaceExactMatches() {
        val history = FrequencyHistory().apply { repeat(20) { record("台語", "Tai5-gi2") } }
        val learned = CandidateEngine(engine.lexicon, history)
        for (raw in listOf("thaiko", "tiagi", "taiko")) {
            assertEquals(raw, engine.candidates(raw).first().hanlo, learned.candidates(raw).first().hanlo)
        }
    }
}
