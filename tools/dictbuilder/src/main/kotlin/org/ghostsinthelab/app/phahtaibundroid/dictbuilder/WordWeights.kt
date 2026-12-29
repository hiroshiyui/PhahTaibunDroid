package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Collects the weights of the words in the dictionaries.
 *
 * The dictionaries translate Mandarin words, so a word is listed once per translation. For words of
 * several syllables that says something about how useful they are. For one syllable it mostly
 * counts meanings: 激 has twelve, 我 one. Those words are weighted by the number of dictionaries
 * instead, and by how many longer words they are part of (水 a thousand, 激 a hundred).
 */
internal class WordWeights {
    data class Word(val hanlo: String, val numeric: String)

    private class Listings {
        var count = 0
        var total = 0

        /** The highest weight in each dictionary listing the word. */
        val bySource = HashMap<String, Int>()
    }

    private val words = LinkedHashMap<Word, Listings>()

    operator fun contains(word: Word) = word in words

    fun add(word: Word, source: String, weight: Int) {
        val listings = words.getOrPut(word) { Listings() }
        listings.count++
        listings.total += weight
        listings.bySource.merge(source, weight, ::maxOf)
    }

    /** The words in the order they were added, with their weights; [common] words get a bonus. */
    fun weigh(common: Set<Word>): Map<Word, Int> {
        val compounds = compoundCounts()
        return words.mapValues { (word, listings) ->
            if (!isOneSyllable(word.numeric)) return@mapValues listings.total
            listings.bySource.values.sum() + log2(listings.count.toDouble()).toInt() +
                (if (word.hanlo in SWEAR_WORDS) 0 else compoundBonus(compounds[word.lowercase()] ?: 0)) +
                if (word in common) COMMON_WORD_WEIGHT else 0
        }
    }

    /** How many longer words each written syllable is part of. */
    private fun compoundCounts(): Map<Word, Int> {
        val counts = HashMap<Word, Int>()
        for (word in words.keys) {
            if (isOneSyllable(word.numeric)) continue
            syllablesOf(word)?.toSet()?.forEach { counts.merge(it, 1, Int::plus) }
        }
        return counts
    }

    companion object {
        /**
         * Somewhat less than the most productive words get for their compounds. Larger bonuses
         * would let chains of short words outrank a longer word spelled a little differently
         * (`dageho`: 凋 + 牙 + 好 before 逐家好).
         */
        const val COMMON_WORD_WEIGHT = 12

        private fun compoundBonus(compounds: Int) = (sqrt(compounds.toDouble()) / 2).roundToInt()

        /** Their compounds are mostly longer curses. They can be typed, but are not suggested early. */
        private val SWEAR_WORDS = setOf("肏", "姦", "屄", "膣")

        private val WRITTEN_SYLLABLE = Regex("""[\p{IsLatin}\p{M}ⁿ]+|[^\s-]""")

        private fun isOneSyllable(numeric: String) = numeric.none { it == '-' || it == ' ' }

        private fun Word.lowercase() = Word(hanlo.lowercase(), numeric.lowercase())

        /** [word]'s written syllables with their readings, or `null` if they don't line up. */
        internal fun syllablesOf(word: Word): List<Word>? {
            val written = WRITTEN_SYLLABLE.findAll(word.hanlo).map { it.value }.toList()
            val readings = word.numeric.split('-', ' ').filter { it.isNotEmpty() }
            if (written.size != readings.size) return null
            return written.zip(readings) { hanlo, numeric -> Word(hanlo, numeric).lowercase() }
        }
    }
}
