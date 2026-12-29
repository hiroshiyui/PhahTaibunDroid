package org.ghostsinthelab.app.phahtaibundroid.core.engine

import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconEntry
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.SpellingVariant
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Romanization
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Syllable
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds words spelled *nearly* like the input, for spellings the enabled [FuzzyRule]s don't cover.
 * Unlike those rules, which make spellings equal, every deviation here has a cost, so near matches
 * rank below exact ones. A syllable may deviate by one of:
 *
 * - a fuzzy rule the user has not enabled (`kan` for `kam`, `pang` for `phang`);
 * - a Mandarin-style rime (`ten` for `tian`, `tieng` for `ting`);
 * - a typing slip: a missing, extra, neighbouring or swapped letter (`kma` for `kam`).
 *
 * If not [enabled] (the user wants strict spelling), it finds nothing.
 */
internal class SpellingTolerance(private val lexicon: Lexicon, val enabled: Boolean = true) {

    class NearWord(val entry: LexiconEntry, val cost: Int)

    private val cache = ConcurrentHashMap<String, List<SpellingVariant>>()

    /** For each rule not enabled: collapsed form → the loose syllables that collapse to it. */
    private val byDisabledRule: List<Pair<Set<FuzzyRule>, Map<String, Set<String>>>> =
        (if (enabled) FuzzyRule.entries - lexicon.rules else emptyList()).map { rule ->
            val rules = lexicon.rules + rule
            val groups = HashMap<String, MutableSet<String>>()
            for ((canonical, loose) in lexicon.canonicalToLoose) {
                groups.getOrPut(FuzzyRule.loosen(canonical, rules)) { HashSet() } += loose
            }
            rules to groups
        }

    /** Whether [text], which is no syllable, is a plausible slip for one. */
    fun isMisspelling(text: String): Boolean =
        enabled && text.length >= MIN_MISSPELLED_LENGTH && text.all { it in 'a'..'z' } && text.any { it in VOWELS } &&
            variants(text, Romanization.canonicalBase(Romanization.respellPinyinInitial(text))).isNotEmpty()

    /**
     * Words of at least two syllables spelled nearly like [input], cheapest first; of one syllable
     * only if it is misspelled, as every correct syllable has too many neighbours to be useful.
     * Empty if the user typed every tone: someone who does that knows the spelling.
     */
    fun lookup(input: List<InputSyllable>, limit: Int): List<NearWord> {
        if (!applies(input)) return emptyList()
        val options = input.map { syllable ->
            val own = SpellingVariant(syllable.loose, 0)
            when (syllable.kind) {
                InputSyllable.Kind.COMPLETE -> listOf(own) + variants(syllable)
                InputSyllable.Kind.MISSPELLED -> variants(syllable)
                else -> listOf(own)
            }
        }
        val lastIsPrefix = input.last().kind == InputSyllable.Kind.PARTIAL
        return lexicon.lookupVariants(options, MAX_WORD_COST, lastIsPrefix)
            .flatMap { (entries, cost) -> entries.take(limit).map { NearWord(it, cost) } }
            .sortedByDescending { PhraseFinder.weightScore(it.entry.weight) - it.cost }
            .take(limit)
    }

    private fun applies(input: List<InputSyllable>): Boolean {
        if (!enabled || input.isEmpty() || input.size > MAX_WORD_SYLLABLES) return false
        val misspelled = input.any { it.kind == InputSyllable.Kind.MISSPELLED }
        if (input.size < 2 && !misspelled) return false
        val spelled = input.withIndex().all { (i, s) ->
            s.kind == InputSyllable.Kind.COMPLETE || s.kind == InputSyllable.Kind.MISSPELLED ||
                (s.kind == InputSyllable.Kind.PARTIAL && i == input.lastIndex)
        }
        return spelled && (misspelled || input.any { it.tone == Syllable.TONE_UNSPECIFIED })
    }

    private fun variants(syllable: InputSyllable): List<SpellingVariant> {
        val typed = syllable.raw.lowercase()
        // Input with tone marks or special letters is corrected from its ASCII spelling.
        return if (typed.all { it in 'a'..'z' }) {
            variants(typed, Romanization.canonicalBase(Romanization.respellPinyinInitial(typed)))
        } else {
            variants(syllable.base, syllable.base)
        }
    }

    private fun variants(typed: String, base: String): List<SpellingVariant> = cache[typed] ?: run {
        val costs = HashMap<String, Int>()
        fun offer(loose: String, cost: Int) {
            if (cost < (costs[loose] ?: Int.MAX_VALUE)) costs[loose] = cost
        }
        for ((rules, groups) in byDisabledRule) {
            groups[FuzzyRule.loosen(base, rules)]?.forEach { offer(it, RULE_COST) }
        }
        for ((rime, respelled) in MANDARIN_RIMES) {
            if (base.endsWith(rime)) offerSpelling(base.dropLast(rime.length) + respelled, RULE_COST, ::offer)
        }
        for (slip in slips(typed)) offerSpelling(slip, SLIP_COST, ::offer)
        costs.remove(lexicon.loosen(base))
        val found = costs.map { (loose, cost) -> SpellingVariant(loose, cost) }.sortedBy { it.cost }
        if (cache.size >= CACHE_SIZE) cache.clear()
        cache[typed] = found
        found
    }

    private inline fun offerSpelling(spelling: String, cost: Int, offer: (String, Int) -> Unit) {
        val canonical = Romanization.canonicalBase(Romanization.respellPinyinInitial(spelling))
        lexicon.canonicalToLoose[canonical]?.let { offer(it, cost) }
    }

    /** Spellings one typing slip away from [typed]. */
    private fun slips(typed: String): Set<String> {
        val found = HashSet<String>()
        for (i in typed.indices) {
            val before = typed.substring(0, i)
            val after = typed.substring(i + 1)
            if (typed.length > 2) found += before + after
            if (after.isNotEmpty()) found += before + after[0] + typed[i] + after.substring(1)
            for (c in NEIGHBOURS[typed[i]].orEmpty()) found += before + c + after
        }
        for (i in 0..typed.length) for (c in INSERTED) {
            found += typed.substring(0, i) + c + typed.substring(i)
        }
        return found
    }

    companion object {
        /** Costs are on the scale of [PhraseFinder.SCALE]: about e⁻⁴ and e⁻⁶·⁵ odds. */
        const val RULE_COST = 120
        const val SLIP_COST = 200

        /** Two rule deviations, or a slip and a rule deviation, but never two slips. */
        private const val MAX_WORD_COST = RULE_COST + SLIP_COST
        private const val MAX_WORD_SYLLABLES = 6
        private const val MIN_MISSPELLED_LENGTH = 3
        private const val CACHE_SIZE = 512
        private const val VOWELS = "aeiou"

        /** Letters of POJ and Tâi-lô spellings, for restoring a missing one. */
        private const val INSERTED = "aeioubghjklmnpst"

        /** Rimes as Mandarin speakers may write them → Tâi-lô. None is valid in POJ or Tâi-lô. */
        private val MANDARIN_RIMES = listOf(
            "ien" to "ian", "en" to "ian", "iet" to "iat", "et" to "iat",
            "ieng" to "ing", "iek" to "ik", "uei" to "ui", "uen" to "un", "ioo" to "iu",
        )

        /** Adjacent QWERTY keys. */
        private val NEIGHBOURS: Map<Char, String> = run {
            val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
            val map = HashMap<Char, String>()
            for ((r, row) in rows.withIndex()) for ((i, c) in row.withIndex()) {
                val near = StringBuilder()
                row.getOrNull(i - 1)?.let(near::append)
                row.getOrNull(i + 1)?.let(near::append)
                rows.getOrNull(r - 1)?.let { up -> listOf(i, i + 1).forEach { up.getOrNull(it)?.let(near::append) } }
                rows.getOrNull(r + 1)?.let { down -> listOf(i - 1, i).forEach { down.getOrNull(it)?.let(near::append) } }
                map[c] = near.toString()
            }
            map
        }
    }
}
