package org.ghostsinthelab.app.phahtaibundroid.core.lexicon

import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Romanization
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Syllable
import java.io.InputStream
import java.io.Writer
import java.util.concurrent.ConcurrentHashMap

/**
 * One dictionary word.
 *
 * @property hanlo Hàn-lô (漢羅) written form; any romanized parts are spelled in Tâi-lô.
 * @property hanloPoj The same form with romanized parts in POJ, or `null` if identical to [hanlo].
 * @property romanization Numeric Tâi-lô with boundaries, e.g. `Tai5-gi2`, `am-gong7--e5`.
 * @property weight Ranking weight (higher is more common).
 */
class LexiconEntry(
    val hanlo: String,
    val hanloPoj: String?,
    val romanization: String,
    val weight: Int,
) {
    /** Parsed on demand: only the handful of entries that become candidates need it. */
    fun syllables(): List<Syllable> = Romanization.parseWord(romanization).orEmpty()

    /** Entries are made anew whenever they are looked up, so they are compared by content. */
    override fun equals(other: Any?) = other is LexiconEntry && romanization == other.romanization && hanlo == other.hanlo
    override fun hashCode() = 31 * hanlo.hashCode() + romanization.hashCode()

    override fun toString() = "$hanlo($romanization)"
}

/**
 * Constraint on one syllable of a [Lexicon.lookupMatching] query.
 *
 * @property initials Letters the matching loose syllables may start with (their first letter).
 * @property matches Whether a loose syllable satisfies the constraint.
 */
class SyllablePattern(val initials: String, val matches: (String) -> Boolean)

/** A loose syllable that may have been meant by a typed one, and how unlikely that is (0 = as typed). */
class SpellingVariant(val loose: String, val cost: Int)

/**
 * Index over the words in [data] by sequences of fuzzy-collapsed ("loose") syllable bases. Rebuild
 * with [withRules] when the user changes fuzzy settings; the data is shared.
 *
 * @property bigrams Word-pair counts between [entries] (see [Bigrams.read]).
 */
class Lexicon(
    private val data: LexiconData,
    val rules: Set<FuzzyRule> = FuzzyRule.DEFAULTS,
    val bigrams: Bigrams = Bigrams.NONE,
) {
    constructor(entries: List<LexiconEntry>, rules: Set<FuzzyRule> = FuzzyRule.DEFAULTS, bigrams: Bigrams = Bigrams.NONE) :
        this(LexiconData.of(entries), rules, bigrams)

    val entries: List<LexiconEntry> get() = data.entries

    /** The sum of all words' weights. */
    val totalWeight: Long

    // The index consists of numbers only: with ~93k words, an object or string for each of them
    // dominated the keyboard's memory.

    /** The distinct loose syllables, sorted. "Loose ids" are indices in this array. */
    private val looseSyllables: Array<String>

    /** The loose id of each of [data]'s syllable readings. */
    private val looseIds: ShortArray

    /**
     * The words (as numbers in [data]) sorted by their number of syllables, then by their loose
     * syllables, then most common first. Words with the same loose syllables are a "group".
     */
    private val order: IntArray

    /** The words of `n` syllables are `order[countStart[n] until countStart[n + 1]]`. */
    private val countStart: IntArray

    /** Canonical syllable bases and their loose forms, for wildcard and near matching. */
    internal val canonicalToLoose: Map<String, String>

    /**
     * Where the groups start in [order], by the first letters of their syllables (`tai gi` → `tg`),
     * most common first. Only abbreviated and wildcard input needs it, so it is built on first use.
     */
    private val byInitials: Map<String, IntArray> by lazy(::buildInitialsIndex)
    private val wildcardCache = ConcurrentHashMap<String, Set<String>>()

    init {
        val bases = data.readings.map { reading -> reading.trimEnd { it.isDigit() }.lowercase() }
        canonicalToLoose = bases.toHashSet().associateWithTo(HashMap()) { FuzzyRule.loosen(it, rules) }
        looseSyllables = canonicalToLoose.values.toHashSet().toTypedArray().also { it.sort() }
        looseIds = ShortArray(bases.size) { looseSyllables.binarySearch(canonicalToLoose.getValue(bases[it])).toShort() }

        val starts = IntArray(data.size)
        countStart = IntArray((0 until data.size).maxOfOrNull(data::syllableCount)?.plus(2) ?: 1)
        var weight = 0L
        for (word in starts.indices) {
            val count = data.syllableCount(word)
            if (word > 0) starts[word] = starts[word - 1] + data.syllableCount(word - 1)
            countStart[count + 1]++
            weight += data.weight(word)
        }
        for (n in 1 until countStart.size) countStart[n] += countStart[n - 1]
        totalWeight = weight
        order = IntArray(data.size) { it }
        mergeSort(order) { a, b -> // stable, so equal weights keep their order
            val count = data.syllableCount(a)
            var result = count.compareTo(data.syllableCount(b))
            var i = 0
            while (result == 0 && i < count) {
                result = looseIdAt(starts[a] + i).compareTo(looseIdAt(starts[b] + i))
                i++
            }
            if (result != 0) result else data.weight(b).compareTo(data.weight(a))
        }
    }

    private fun looseIdAt(code: Int): Int = looseIds[data.readingAt(code)].toInt()

    /** Where the words of [count] syllables start in [order]; those of `count + 1` follow them. */
    private fun startOf(count: Int): Int = countStart[count.coerceAtMost(countStart.lastIndex)]

    /** The words `order[from until to]`, made when asked for. */
    private fun words(from: Int, to: Int): List<LexiconEntry> = List(to - from) { data.entry(order[from + it]) }

    /** The [limit] most common of the words at [positions] in [order], in that order if equal. */
    private fun mostCommon(positions: IntArray, limit: Int): List<LexiconEntry> {
        mergeSort(positions) { a, b -> data.weight(order[b]).compareTo(data.weight(order[a])) }
        return List(minOf(limit, positions.size)) { data.entry(order[positions[it]]) }
    }

    /** The first position in [from] until [to] whose first [n] loose ids are not before [ids]. */
    private fun lowerBound(ids: IntArray, n: Int, from: Int, to: Int): Int {
        var lo = from
        var hi = to
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val start = data.codeStart(order[mid])
            var result = 0
            var i = 0
            while (result == 0 && i < n) {
                result = looseIdAt(start + i).compareTo(ids[i])
                i++
            }
            if (result < 0) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** End of the group starting at [position]. */
    private fun groupEnd(position: Int): Int {
        val count = data.syllableCount(order[position])
        val start = data.codeStart(order[position])
        val limit = startOf(count + 1)
        var end = position + 1
        while (end < limit) {
            val other = data.codeStart(order[end])
            if ((0 until count).any { looseIdAt(start + it) != looseIdAt(other + it) }) break
            end++
        }
        return end
    }

    /** The loose id of [loose], or a negative number if no word has it. */
    private fun looseId(loose: String): Int = looseSyllables.binarySearch(loose)

    /** The loose ids of the syllables starting with [prefix]. */
    private fun looseIdsFrom(prefix: String): IntRange {
        val first = looseSyllables.binarySearch(prefix).let { if (it >= 0) it else -it - 1 }
        var end = first
        while (end < looseSyllables.size && looseSyllables[end].startsWith(prefix)) end++
        return first until end
    }

    private fun buildInitialsIndex(): Map<String, IntArray> {
        val starts = IntList()
        var position = 0
        while (position < order.size) {
            starts.add(position)
            position = groupEnd(position)
        }
        // Groups by their most common word's weight, most common first; ties keep their order.
        val byWeight = starts.toArray()
        mergeSort(byWeight) { a, b -> data.weight(order[b]).compareTo(data.weight(order[a])) }
        val grouped = HashMap<String, IntList>()
        for (group in byWeight) {
            val start = data.codeStart(order[group])
            val initials = String(CharArray(data.syllableCount(order[group])) { looseSyllables[looseIdAt(start + it)][0] })
            grouped.getOrPut(initials) { IntList() }.add(group)
        }
        return grouped.mapValuesTo(HashMap(grouped.size)) { it.value.toArray() }
    }

    fun withRules(rules: Set<FuzzyRule>): Lexicon = if (rules == this.rules) this else Lexicon(data, rules, bigrams)

    fun loosen(base: String): String = FuzzyRule.loosen(base, rules)

    /** Whether [looseBase] is a syllable occurring in the lexicon. */
    fun isSyllable(looseBase: String): Boolean = looseId(looseBase) >= 0

    /** Whether some syllable in the lexicon starts with [loosePrefix]. */
    fun hasSyllablePrefix(loosePrefix: String): Boolean = !looseIdsFrom(loosePrefix).isEmpty()

    /** Entries whose loose syllable sequence equals [looseBases], most common first. */
    fun lookup(looseBases: List<String>): List<LexiconEntry> {
        val count = looseBases.size
        if (count == 0) return emptyList()
        val ids = IntArray(count) { looseId(looseBases[it]) }
        if (ids.any { it < 0 }) return emptyList()
        val from = lowerBound(ids, count, startOf(count), startOf(count + 1))
        ids[count - 1]++
        return words(from, lowerBound(ids, count, from, startOf(count + 1)))
    }

    /**
     * Entries whose loose sequence starts with [completeBases] followed by a syllable starting
     * with [partial], the last one. Used to complete the syllable being typed.
     */
    fun lookupPrefix(completeBases: List<String>, partial: String, limit: Int): List<LexiconEntry> {
        val count = completeBases.size + 1
        val ids = IntArray(count) { if (it < count - 1) looseId(completeBases[it]) else 0 }
        if (ids.any { it < 0 }) return emptyList()
        val last = looseIdsFrom(partial)
        ids[count - 1] = last.first
        val from = lowerBound(ids, count, startOf(count), startOf(count + 1))
        ids[count - 1] = last.last + 1
        val to = lowerBound(ids, count, from, startOf(count + 1))
        return mostCommon(IntArray(to - from) { from + it }, limit)
    }

    /**
     * Entries whose syllables are each one of the variants in [options], costing at most [maxCost]
     * together, as groups of entries (most common first) with their total cost. If [lastIsPrefix],
     * the last syllable only has to start with its variant. Entries matching at no cost are left
     * out: [lookup] and [lookupPrefix] find those. The search narrows a range of the sorted words
     * syllable by syllable, so variant combinations that start no word are dropped early.
     */
    fun lookupVariants(
        options: List<List<SpellingVariant>>,
        maxCost: Int,
        lastIsPrefix: Boolean = false,
    ): List<Pair<List<LexiconEntry>, Int>> {
        val found = ArrayList<Pair<List<LexiconEntry>, Int>>()
        val ids = IntArray(options.size)
        fun search(depth: Int, from: Int, to: Int, cost: Int) {
            for (variant in options[depth]) {
                val total = cost + variant.cost
                if (total > maxCost) continue
                val last = depth == options.lastIndex
                if (last && total == 0) continue
                val range = if (last && lastIsPrefix) looseIdsFrom(variant.loose) else looseId(variant.loose).let { it..it }
                if (range.isEmpty() || range.first < 0) continue
                ids[depth] = range.first
                val start = lowerBound(ids, depth + 1, from, to)
                ids[depth] = range.last + 1
                val end = lowerBound(ids, depth + 1, start, to)
                if (!last) {
                    ids[depth] = range.first
                    if (start < end) search(depth + 1, start, end, total)
                    continue
                }
                var group = start
                var scanned = 0
                while (group < end && scanned++ < VARIANT_SCAN_LIMIT) {
                    val next = groupEnd(group)
                    found += words(group, next) to total
                    group = next
                }
            }
        }
        if (options.isNotEmpty()) search(0, startOf(options.size), startOf(options.size + 1), 0)
        return found
    }

    /**
     * Loose syllables that [glob] matches, where [glob] is a regular expression over lowercase
     * letters tried against both the canonical and the loose form of every known syllable.
     */
    fun syllablesMatching(glob: Regex): Set<String> = wildcardCache[glob.pattern] ?: run {
        val found = canonicalToLoose.entries
            .filter { (canonical, loose) -> glob.matches(canonical) || glob.matches(loose) }
            .mapTo(HashSet()) { it.value }
        if (wildcardCache.size > WILDCARD_CACHE_SIZE) wildcardCache.clear()
        wildcardCache[glob.pattern] = found
        found
    }

    /**
     * Entries with exactly as many syllables as [patterns], each matching its pattern, most
     * common first. Candidate groups come from the initials index, so a query costs a scan over
     * the words sharing those first letters (bounded by a scan limit), not over the lexicon.
     */
    fun lookupMatching(patterns: List<SyllablePattern>, limit: Int): List<LexiconEntry> {
        if (patterns.isEmpty() || patterns.any { it.initials.isEmpty() }) return emptyList()
        var combos = listOf("")
        for (p in patterns) {
            combos = combos.flatMap { prefix -> p.initials.map { prefix + it } }
            if (combos.size > MAX_INITIALS_COMBOS) return emptyList()
        }
        val found = IntList()
        var scanned = 0
        for (combo in combos) {
            val groups = byInitials[combo] ?: continue
            var matched = 0
            for (group in groups) {
                if (matched >= limit || scanned >= MATCH_SCAN_LIMIT) break
                scanned++
                val start = data.codeStart(order[group])
                if (patterns.indices.all { patterns[it].matches(looseSyllables[looseIdAt(start + it)]) }) {
                    for (position in group until groupEnd(group)) found.add(position)
                    matched++
                }
            }
        }
        return mostCommon(found.toArray(), limit)
    }

    companion object {
        private const val VARIANT_SCAN_LIMIT = 200
        private const val MATCH_SCAN_LIMIT = 30_000
        private const val MAX_INITIALS_COMBOS = 512
        private const val WILDCARD_CACHE_SIZE = 256

        /**
         * Reads the text form of the lexicon (`data/lexicon.tsv`): UTF-8 TSV lines of
         * `hanlo<TAB>numeric-tailo<TAB>weight[<TAB>hanlo-poj]`; `#` starts a comment line.
         * Fields are decoded straight from the file's bytes, without per-line strings or lists.
         */
        fun readEntries(input: InputStream): List<LexiconEntry> {
            val bytes = input.readBytes()
            val entries = ArrayList<LexiconEntry>(100_000)
            val fieldStart = IntArray(4)
            val fieldEnd = IntArray(4)
            var lineStart = 0
            while (lineStart < bytes.size) {
                var lineEnd = lineStart
                while (lineEnd < bytes.size && bytes[lineEnd] != NEWLINE) lineEnd++
                var end = lineEnd
                if (end > lineStart && bytes[end - 1] == CARRIAGE_RETURN) end--
                if (end > lineStart && bytes[lineStart] != COMMENT) {
                    var fields = 0
                    var start = lineStart
                    for (i in lineStart..end) {
                        if (i == end || bytes[i] == TAB) {
                            if (fields < 4) {
                                fieldStart[fields] = start
                                fieldEnd[fields] = i
                            }
                            fields++
                            start = i + 1
                        }
                    }
                    if (fields >= 3) {
                        fun text(f: Int) = String(bytes, fieldStart[f], fieldEnd[f] - fieldStart[f], Charsets.UTF_8)
                        val poj = if (fields >= 4 && fieldEnd[3] > fieldStart[3]) text(3) else null
                        entries += LexiconEntry(text(0), poj, text(1), parseWeight(bytes, fieldStart[2], fieldEnd[2]))
                    }
                }
                lineStart = lineEnd + 1
            }
            return entries
        }

        private const val NEWLINE = '\n'.code.toByte()
        private const val CARRIAGE_RETURN = '\r'.code.toByte()
        private const val TAB = '\t'.code.toByte()
        private const val COMMENT = '#'.code.toByte()

        /** A non-negative decimal weight, or 1 if the field isn't one. */
        private fun parseWeight(bytes: ByteArray, start: Int, end: Int): Int {
            if (start == end) return 1
            var value = 0
            for (i in start until end) {
                val digit = bytes[i] - '0'.code.toByte()
                if (digit !in 0..9 || value > (Int.MAX_VALUE - digit) / 10) return 1
                value = value * 10 + digit
            }
            return value
        }

        fun writeEntries(entries: List<LexiconEntry>, out: Writer) {
            for (e in entries) {
                out.append(e.hanlo).append('\t').append(e.romanization).append('\t').append(e.weight.toString())
                if (e.hanloPoj != null) out.append('\t').append(e.hanloPoj)
                out.append('\n')
            }
        }

        /**
         * Fast path for compiled numeric romanization: canonical bases without tones or case.
         */
        internal fun baseSequence(numeric: String): List<String>? {
            val bases = ArrayList<String>(4)
            val sb = StringBuilder()
            fun flush() {
                if (sb.isNotEmpty()) bases += sb.toString()
                sb.setLength(0)
            }
            for (c in numeric) {
                when (c) {
                    in 'a'..'z' -> sb.append(c)
                    in 'A'..'Z' -> sb.append(c.lowercaseChar())
                    in '0'..'9' -> Unit
                    '-', ' ' -> flush()
                    else -> return null
                }
            }
            flush()
            return bases.ifEmpty { null }
        }
    }
}
