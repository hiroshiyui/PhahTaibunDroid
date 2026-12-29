package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.dictbuilder.WordWeights.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordWeightsTest {
    private val kik = Word("激", "kik4")
    private val tsui = Word("水", "tsui2")

    @Test
    fun manyMeaningsDontMakeAShortWordCommon() {
        val weights = WordWeights()
        repeat(12) { weights.add(kik, "a", 2) }
        weights.add(tsui, "a", 2)
        for (i in 0 until 100) weights.add(Word("水${'甲' + i}", "tsui2-kah4"), "a", 2)
        val weighed = weights.weigh(emptySet())
        assertEquals(2 + 3, weighed[kik]) // one dictionary, log₂ 12
        assertEquals(2 + 5, weighed[tsui]) // one dictionary, half of √100 compounds
    }

    @Test
    fun everyDictionaryCounts() {
        val weights = WordWeights()
        weights.add(tsui, "a", 2)
        weights.add(tsui, "b", 3)
        weights.add(tsui, "b", 1) // an alternative reading there
        assertEquals(2 + 3 + 1, weights.weigh(emptySet())[tsui])
    }

    @Test
    fun longerWordsAddUpTheirListings() {
        val weights = WordWeights()
        val word = Word("歡喜", "huann1-hi2")
        repeat(4) { weights.add(word, "a", 2) }
        assertEquals(8, weights.weigh(emptySet())[word])
    }

    @Test
    fun commonWordsGetABonus() {
        val weights = WordWeights()
        weights.add(kik, "a", 2)
        weights.add(tsui, "a", 2)
        val weighed = weights.weigh(setOf(tsui))
        assertEquals(WordWeights.COMMON_WORD_WEIGHT, weighed.getValue(tsui) - weighed.getValue(kik))
    }

    @Test
    fun swearWordsGetNothingForTheirCompounds() {
        val weights = WordWeights()
        val swearWord = Word("肏", "tshoh4")
        weights.add(swearWord, "a", 2)
        for (i in 0 until 9) weights.add(Word("肏${'甲' + i}", "tshoh4-kah4"), "a", 2)
        assertEquals(2, weights.weigh(emptySet())[swearWord])
    }

    @Test
    fun splitsWordsIntoWrittenSyllables() {
        assertEquals(listOf(Word("台", "tai5"), Word("語", "gi2")), WordWeights.syllablesOf(Word("台語", "Tai5-gi2")))
        assertEquals(listOf(Word("愛", "ai3"), Word("suí", "sui2")), WordWeights.syllablesOf(Word("愛suí", "ai3-sui2")))
        assertEquals(listOf(Word("𠢕", "gau5"), Word("人", "lang5")), WordWeights.syllablesOf(Word("𠢕人", "gau5-lang5")))
        assertEquals(listOf(Word("轉", "tng2"), Word("來", "lai5")), WordWeights.syllablesOf(Word("轉來", "tng2--lai5")))
        assertNull(WordWeights.syllablesOf(Word("阮兜", "gun2")))
        assertTrue(Word("𠢕", "gau5") in WordWeights.syllablesOf(Word("𠢕早", "gau5-tsa2"))!!)
    }
}
