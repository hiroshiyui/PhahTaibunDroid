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
 * In-memory index over [LexiconEntry]s, keyed by sequences of fuzzy-collapsed ("loose") syllable
 * bases. Rebuild with [withRules] when the user changes fuzzy settings; parsed entries are reused.
 *
 * @property bigrams Word-pair counts between [entries] (see [Bigrams.read]).
 */
class Lexicon(
    val entries: List<LexiconEntry>,
    val rules: Set<FuzzyRule> = FuzzyRule.DEFAULTS,
    val bigrams: Bigrams = Bigrams.NONE,
) {
    // The index is a few flat arrays rather than a map of lists: with ~86k entries, per-key
    // objects and the garbage made while building them dominated the keyboard's memory.

    /**
     * Distinct loose keys (space-joined loose syllables), sorted by their number of syllables and
     * then alphabetically, so that a search never meets words of another length.
     */
    private val sortedKeys: Array<String>

    /** Entries grouped by key, in [sortedKeys] order, each group most common first. */
    private val ordered: Array<LexiconEntry>
    private val orderedList: List<LexiconEntry>

    /** The entries of `sortedKeys[k]` are `ordered[keyStart[k] until keyStart[k + 1]]`. */
    private val keyStart: IntArray

    /** The keys of `n` syllables are `sortedKeys[countStart[n] until countStart[n + 1]]`. */
    private val countStart: IntArray

    private val syllableSet: Set<String>
    private val sortedSyllables: Array<String>

    /** Canonical syllable bases and their loose forms, for wildcard and near matching. */
    internal val canonicalToLoose: Map<String, String>

    /**
     * Key indices grouped by the first letters of their syllables (`tai gi` → `tg`), most common
     * first. Only abbreviated and wildcard input needs it, so it is built on first use.
     */
    private val byInitials: Map<String, IntArray> by lazy(::buildInitialsIndex)
    private val wildcardCache = ConcurrentHashMap<String, Set<String>>()

    init {
        val syllables = SyllableTable(rules)
        val keys = arrayOfNulls<String>(entries.size)
        val builder = StringBuilder()
        var indexed = 0
        for ((i, entry) in entries.withIndex()) {
            keys[i] = syllables.looseKey(entry.romanization, builder)?.also { indexed++ }
        }
        val counts = IntArray(entries.size) { i -> keys[i]?.let(::syllableCount) ?: 0 }
        // Sort entry indices by syllable count, then by key, then by weight (most common first); stable for equal weights.
        val order = IntArray(indexed)
        var n = 0
        for (i in entries.indices) if (keys[i] != null) order[n++] = i
        mergeSort(order) { a, b ->
            val byCount = counts[a].compareTo(counts[b])
            val byKey = if (byCount != 0) byCount else keys[a]!!.compareTo(keys[b]!!)
            if (byKey != 0) byKey else entries[b].weight.compareTo(entries[a].weight)
        }
        val uniqueKeys = ArrayList<String>()
        val starts = IntArray(indexed + 1)
        ordered = Array(indexed) { entries[order[it]] }
        for ((pos, i) in order.withIndex()) {
            val key = keys[i]!!
            if (uniqueKeys.isEmpty() || uniqueKeys.last() != key) {
                starts[uniqueKeys.size] = pos
                uniqueKeys += key
            }
        }
        starts[uniqueKeys.size] = indexed
        sortedKeys = uniqueKeys.toTypedArray()
        keyStart = starts.copyOf(sortedKeys.size + 1)
        orderedList = ordered.asList()
        countStart = IntArray((sortedKeys.lastOrNull()?.let(::syllableCount) ?: 0) + 2)
        for (key in sortedKeys) countStart[syllableCount(key) + 1]++
        for (n in 1 until countStart.size) countStart[n] += countStart[n - 1]
        canonicalToLoose = syllables.canonicalToLoose()
        syllableSet = canonicalToLoose.values.toHashSet()
        sortedSyllables = syllableSet.toTypedArray().also { it.sort() }
    }

    /** The entries of the key at index [k] of [sortedKeys]. */
    private fun group(k: Int): List<LexiconEntry> = orderedList.subList(keyStart[k], keyStart[k + 1])

    /** Where the keys of [count] syllables start in [sortedKeys]; those of `count + 1` follow them. */
    private fun startOf(count: Int): Int = countStart[count.coerceAtMost(countStart.lastIndex)]

    private fun buildInitialsIndex(): Map<String, IntArray> {
        // Keys by their most common entry's weight, most common first; ties keep key order.
        val byWeight = IntArray(sortedKeys.size) { it }
        mergeSort(byWeight) { a, b -> ordered[keyStart[b]].weight.compareTo(ordered[keyStart[a]].weight) }
        val grouped = HashMap<String, IntList>()
        val initials = StringBuilder()
        for (k in byWeight) {
            val key = sortedKeys[k]
            initials.setLength(0)
            initials.append(key[0])
            for (i in 1 until key.length) if (key[i - 1] == ' ') initials.append(key[i])
            grouped.getOrPut(initials.toString()) { IntList() }.add(k)
        }
        return grouped.mapValuesTo(HashMap(grouped.size)) { it.value.toArray() }
    }

    fun withRules(rules: Set<FuzzyRule>): Lexicon = if (rules == this.rules) this else Lexicon(entries, rules, bigrams)

    fun loosen(base: String): String = FuzzyRule.loosen(base, rules)

    /** Whether [looseBase] is a syllable occurring in the lexicon. */
    fun isSyllable(looseBase: String): Boolean = looseBase in syllableSet

    /** Whether some syllable in the lexicon starts with [loosePrefix]. */
    fun hasSyllablePrefix(loosePrefix: String): Boolean {
        val i = lowerBound(sortedSyllables, loosePrefix)
        return i < sortedSyllables.size && sortedSyllables[i].startsWith(loosePrefix)
    }

    /** Entries whose loose syllable sequence equals [looseBases], most common first. */
    fun lookup(looseBases: List<String>): List<LexiconEntry> {
        val count = looseBases.size
        val k = sortedKeys.binarySearch(looseBases.joinToString(KEY_SEPARATOR), startOf(count), startOf(count + 1))
        return if (k >= 0) group(k) else emptyList()
    }

    /**
     * Entries whose loose sequence starts with [completeBases] followed by a syllable starting
     * with [partial], the last one. Used to complete the syllable being typed.
     */
    fun lookupPrefix(completeBases: List<String>, partial: String, limit: Int): List<LexiconEntry> {
        val prefix = (completeBases + partial).joinToString(KEY_SEPARATOR)
        val count = completeBases.size + 1
        val end = startOf(count + 1)
        val found = ArrayList<LexiconEntry>()
        var k = lowerBound(sortedKeys, prefix, startOf(count), end)
        while (k < end && sortedKeys[k].startsWith(prefix)) found += group(k++)
        found.sortByDescending { it.weight }
        return if (found.size > limit) found.subList(0, limit) else found
    }

    /**
     * Entries whose syllables are each one of the variants in [options], costing at most [maxCost]
     * together, as groups of entries (most common first) with their total cost. If [lastIsPrefix],
     * the last syllable only has to start with its variant. Entries matching at no cost are left
     * out: [lookup] and [lookupPrefix] find those. The search narrows a range of the sorted keys
     * syllable by syllable, so variant combinations that start no word are dropped early.
     */
    fun lookupVariants(
        options: List<List<SpellingVariant>>,
        maxCost: Int,
        lastIsPrefix: Boolean = false,
    ): List<Pair<List<LexiconEntry>, Int>> {
        val found = ArrayList<Pair<List<LexiconEntry>, Int>>()
        fun search(depth: Int, prefix: String, from: Int, to: Int, cost: Int) {
            for (variant in options[depth]) {
                val total = cost + variant.cost
                if (total > maxCost) continue
                val key = prefix + variant.loose
                if (depth < options.lastIndex) {
                    // Keys continuing with a separator sort between `key ` and `key!`.
                    val start = lowerBound(sortedKeys, "$key ", from, to)
                    val end = lowerBound(sortedKeys, "$key!", start, to)
                    if (start < end) search(depth + 1, "$key ", start, end, total)
                } else if (total > 0) {
                    var k = lowerBound(sortedKeys, key, from, to)
                    var scanned = 0
                    while (k < to && scanned++ < VARIANT_SCAN_LIMIT && sortedKeys[k].startsWith(key)) {
                        if (lastIsPrefix || sortedKeys[k].length == key.length) found += group(k) to total
                        if (!lastIsPrefix) break
                        k++
                    }
                }
            }
        }
        if (options.isNotEmpty()) search(0, "", startOf(options.size), startOf(options.size + 1), 0)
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
     * common first. Candidate keys come from the initials index, so a query costs a scan over
     * the words sharing those first letters (bounded by a scan limit), not over the lexicon.
     */
    fun lookupMatching(patterns: List<SyllablePattern>, limit: Int): List<LexiconEntry> {
        if (patterns.isEmpty() || patterns.any { it.initials.isEmpty() }) return emptyList()
        var combos = listOf("")
        for (p in patterns) {
            combos = combos.flatMap { prefix -> p.initials.map { prefix + it } }
            if (combos.size > MAX_INITIALS_COMBOS) return emptyList()
        }
        val found = ArrayList<LexiconEntry>()
        var scanned = 0
        for (combo in combos) {
            val keys = byInitials[combo] ?: continue
            var matched = 0
            for (k in keys) {
                if (matched >= limit || scanned >= MATCH_SCAN_LIMIT) break
                scanned++
                val syllables = sortedKeys[k].split(KEY_SEPARATOR)
                if (patterns.indices.all { patterns[it].matches(syllables[it]) }) {
                    found += group(k)
                    matched++
                }
            }
        }
        found.sortByDescending { it.weight }
        return if (found.size > limit) found.subList(0, limit) else found
    }

    companion object {
        private const val KEY_SEPARATOR = " "
        private const val VARIANT_SCAN_LIMIT = 200
        private const val MATCH_SCAN_LIMIT = 30_000
        private const val MAX_INITIALS_COMBOS = 512
        private const val WILDCARD_CACHE_SIZE = 256

        private fun syllableCount(key: String): Int = key.count { it == ' ' } + 1

        /**
         * Reads the compiled lexicon format: UTF-8 TSV lines of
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
         * The compiled lexicon is already canonical, so this avoids full parsing at load time.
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

        private fun lowerBound(array: Array<String>, key: String, from: Int = 0, to: Int = array.size): Int {
            var lo = from
            var hi = to
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (array[mid] < key) lo = mid + 1 else hi = mid
            }
            return lo
        }
    }
}
