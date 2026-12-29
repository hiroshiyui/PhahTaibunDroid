package org.ghostsinthelab.app.phahtaibundroid.core.lexicon

import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.junit.Assert.assertEquals
import org.junit.Test

/** Searches in the index, which groups the words by their number of syllables. */
class LexiconTest {
    private val lexicon = Lexicon(
        listOf("a1", "tai5", "tai5-gi2", "tai5-gi2-bun5", "tai5-uan5", "ta3", "tua7-lang5", "gi2").mapIndexed { i, numeric ->
            LexiconEntry(numeric, null, numeric, i + 1)
        } + LexiconEntry("tai7", null, "tai7", 20),
        rules = emptySet<FuzzyRule>(),
    )

    private fun List<LexiconEntry>.names() = map { it.romanization }

    @Test
    fun exactLookupFindsOnlyWordsOfThatLength() {
        assertEquals(listOf("tai7", "tai5"), lexicon.lookup(listOf("tai")).names()) // most common first
        assertEquals(listOf("tai5-gi2"), lexicon.lookup(listOf("tai", "gi")).names())
        assertEquals(listOf("tai5-gi2-bun5"), lexicon.lookup(listOf("tai", "gi", "bun")).names())
        assertEquals(emptyList<String>(), lexicon.lookup(listOf("bun")).names())
    }

    @Test
    fun prefixLookupCompletesTheLastSyllable() {
        assertEquals(listOf("tai7", "ta3", "tai5"), lexicon.lookupPrefix(emptyList(), "ta", 10).names())
        assertEquals(listOf("tai7"), lexicon.lookupPrefix(emptyList(), "ta", 1).names())
        assertEquals(listOf("tai5-gi2"), lexicon.lookupPrefix(listOf("tai"), "g", 10).names())
        assertEquals(listOf("tai5-uan5", "tai5-gi2"), lexicon.lookupPrefix(listOf("tai"), "", 10).names())
    }

    @Test
    fun variantLookupStaysWithinTheLength() {
        val tai = listOf(SpellingVariant("dai", 0), SpellingVariant("tai", 1))
        fun find(vararg options: List<SpellingVariant>, prefix: Boolean = false) =
            lexicon.lookupVariants(options.toList(), 2, prefix).flatMap { it.first }.names()
        assertEquals(listOf("tai7", "tai5"), find(tai))
        assertEquals(listOf("tai5-gi2"), find(tai, listOf(SpellingVariant("gi", 0))))
        assertEquals(listOf("tai5-gi2"), find(tai, listOf(SpellingVariant("g", 0)), prefix = true))
        assertEquals(emptyList<String>(), find(tai, listOf(SpellingVariant("g", 0))))
    }

    @Test
    fun wordsLongerThanAnyInTheLexiconAreNotFound() {
        val long = List(9) { "tai" }
        assertEquals(emptyList<String>(), lexicon.lookup(long).names())
        assertEquals(emptyList<String>(), lexicon.lookupPrefix(long, "t", 10).names())
        val variants = lexicon.lookupVariants(long.map { listOf(SpellingVariant(it, 1)) }, 100)
        assertEquals(0, variants.size)
    }

    @Test
    fun emptyLexiconFindsNothing() {
        val empty = Lexicon(emptyList())
        assertEquals(emptyList<String>(), empty.lookup(listOf("tai")).names())
        assertEquals(emptyList<String>(), empty.lookupPrefix(emptyList(), "t", 10).names())
    }
}
