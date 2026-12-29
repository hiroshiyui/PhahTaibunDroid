package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Bigrams
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconEntry
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Romanization
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Syllable
import java.io.File
import java.text.Normalizer

/**
 * A ChhoeTaigi dataset (https://github.com/ChhoeTaigi/ChhoeTaigiDatabase) to include.
 * Only permissively licensed datasets are used, since the result ships inside the APK.
 */
private class Source(val file: String, val label: String, val license: String, val weight: Int)

private val SOURCES = listOf(
    Source("ChhoeTaigi_TaihoaSoanntengTuichiautian.csv", "台文華文線頂辭典 (Tēⁿ Liông-úi, Iûⁿ Ún-giân et al.)", "CC BY-SA 4.0", 2),
    Source("ChhoeTaigi_iTaigiHoataiTuichiautian.csv", "iTaigi 華台對照典", "CC0", 3),
)

/** Hàn-lô containing these is an explanation or example sentence, not a word. */
private val REJECTED_HANLO = Regex("[，。；：、？！,.;:?!「」『』〔〕…]")
private val ANNOTATION = Regex("\\[[^]]*]|\\([^)]*\\)|（[^）]*）")

/**
 * Words the datasets above lack, in Wiktionary and confirmed by the Ministry of Education's
 * dictionary (see scripts/import-wiktionary-words.py). Weighted like a word in one dictionary.
 */
private const val WIKTIONARY_LABEL = "Wiktionary contributors, https://en.wiktionary.org/, CC BY-SA 4.0"
private const val WIKTIONARY_WEIGHT = 2

private class Stats {
    var rows = 0
    var added = 0
    var skippedHanlo = 0
    var skippedRoman = 0
}

/** The word-frequency corpus, in `<sources-dir>/icorpus/`; optional (see [CorpusCounter]). */
private const val CORPUS_LABEL = "iCorpus 臺華平行新聞語料庫 漢字臺羅版 (薛丞宏), CC BY 4.0"

/** Corpus words missing from the dictionaries are added if they occur at least this often. */
private const val NEW_WORD_MIN_COUNT = 3
private const val NEW_WORD_MAX_SYLLABLES = 4
private const val NEW_WORD_COHESION = 0.5

/** Word pairs seen fewer times than this are dropped to keep the asset small. */
private const val BIGRAM_MIN_COUNT = 2

fun main(args: Array<String>) {
    require(args.size == 5) { "usage: dictbuilder <sources-dir> <wiktionary-words.tsv> <common-words.tsv> <lexicon.tsv> <bigrams.tsv>" }
    val sourcesDir = File(args[0])
    val wiktionary = File(args[1])
    val commonWords = File(args[2])
    val output = File(args[3])
    val bigramOutput = File(args[4])

    val weights = WordWeights()
    val pojHanlo = HashMap<WordWeights.Word, String>()

    for (source in SOURCES) {
        val file = File(sourcesDir, source.file)
        require(file.isFile) { "missing $file — run scripts/fetch-lexicon-sources.sh" }
        val stats = Stats()
        val rows = Csv.read(file)
        val header = rows.first().map { it.trim('﻿') }
        fun List<String>.col(name: String) = header.indexOf(name).let { if (it >= 0) getOrNull(it).orEmpty().trim() else "" }

        for (row in rows.drop(1)) {
            stats.rows++
            val hanloForms = cleanHanlo(row.col("HanLoTaibunKip"))
            val hanloPojForms = cleanHanlo(row.col("HanLoTaibunPoj"))
            if (hanloForms.isEmpty()) {
                stats.skippedHanlo++
                continue
            }
            val readings = buildList {
                row.col("KipUnicode").split('/').forEach { add(it to source.weight) }
                row.col("KipUnicodeOthers").split('/', '、').forEach { add(it to 1) }
            }.filter { it.first.isNotBlank() }

            var any = false
            var garbled = 0
            for ((readingIndex, reading) in readings.withIndex()) {
                val (text, weight) = reading
                // Fall back to the numeric column, which is occasionally cleaner than the Unicode one.
                val syllables = Romanization.parseWord(text)
                    ?: (if (readingIndex == 0) Romanization.parseWord(row.col("KipInput").substringBefore('/')) else null)
                    ?: continue
                val numeric = toNumeric(syllables)
                // Pair the n-th reading with the n-th written form where the source lists several.
                val i = if (hanloForms.size == readings.size) readingIndex else 0
                val hanlo = romanizePrivateUse(hanloForms[i], syllables, RomanSystem.TAILO)
                if (hanlo == null) {
                    garbled++
                    continue
                }
                val key = WordWeights.Word(hanlo, numeric)
                weights.add(key, source.file, weight)
                (hanloPojForms.getOrNull(i) ?: hanloForms[i])
                    .let { romanizePrivateUse(it, syllables, RomanSystem.POJ) }?.takeIf { it != key.hanlo }?.let { pojHanlo[key] = it }
                any = true
            }
            when {
                any -> stats.added++
                garbled > 0 -> stats.skippedHanlo++
                else -> stats.skippedRoman++
            }
        }
        println("${source.file}: ${stats.rows} rows, ${stats.added} used, " +
            "${stats.skippedHanlo} without usable Hàn-lô, ${stats.skippedRoman} with unparseable romanization")
    }

    val words = readWordList(wiktionary.readLines())
    var added = 0
    for ((hanlo, numeric) in words) {
        val word = WordWeights.Word(hanlo, numeric)
        if (word in weights) continue
        weights.add(word, wiktionary.name, WIKTIONARY_WEIGHT)
        added++
    }
    println("${wiktionary.name}: ${words.size} usable words, $added added")

    val common = readWordList(commonWords.readLines()).map { (hanlo, numeric) -> WordWeights.Word(hanlo, numeric) }
    val unknown = common.filter { it !in weights }
    require(unknown.isEmpty()) { "$commonWords: not in the dictionaries: $unknown" }

    val dictEntries = weights.weigh(common.toSet()).map { (k, w) -> LexiconEntry(k.hanlo, pojHanlo[k], k.numeric, w) }

    val hanji = File(sourcesDir, "icorpus/hanji.txt")
    val tailo = File(sourcesDir, "icorpus/tailo.txt")
    val (entries, bigrams) = if (hanji.isFile && tailo.isFile) {
        applyCorpus(dictEntries, readAlignedCorpus(hanji, tailo))
    } else {
        println("warning: $hanji not found — building without corpus frequencies or bigrams")
        dictEntries to emptyList()
    }
    val sorted = entries.sortedWith(compareBy({ it.romanization.lowercase() }, { -it.weight }, { it.hanlo }))
    val corpusUsed = bigrams.isNotEmpty()

    output.parentFile.mkdirs()
    output.bufferedWriter(Charsets.UTF_8).use { out ->
        out.append("# Phah Taibun Droid lexicon — generated by tools/dictbuilder; do not edit.\n")
        out.append("# Format: hanlo<TAB>numeric-tailo<TAB>weight[<TAB>hanlo-poj]\n")
        for (s in SOURCES) out.append("# Source: ${s.label} via ChhoeTaigi, ${s.license}\n")
        out.append("# Source: $WIKTIONARY_LABEL\n")
        if (corpusUsed) out.append("# Weights and corpus words: $CORPUS_LABEL\n")
        Lexicon.writeEntries(sorted, out)
    }
    println("wrote ${sorted.size} entries to $output (${output.length() / 1024} KiB)")

    bigramOutput.bufferedWriter(Charsets.UTF_8).use { out ->
        out.append("# Phah Taibun Droid word-pair counts — generated by tools/dictbuilder; do not edit.\n")
        out.append("# Format: hanlo1<TAB>numeric1<TAB>hanlo2<TAB>numeric2<TAB>count (words as in lexicon.tsv)\n")
        if (corpusUsed) out.append("# Source: $CORPUS_LABEL\n")
        Bigrams.write(bigrams, out)
    }
    println("wrote ${bigrams.size} word pairs to $bigramOutput (${bigramOutput.length() / 1024} KiB)")
}

/** Reads `word<TAB>Tâi-lô` lines into (Hàn-lô, numeric Tâi-lô) pairs, skipping unusable ones. */
internal fun readWordList(lines: List<String>): List<Pair<String, String>> = lines
    .filter { it.isNotBlank() && !it.startsWith("#") }
    .mapNotNull { line ->
        val (word, reading) = line.split('\t').also { require(it.size == 2) { "bad line: $line" } }
        val hanlo = cleanHanlo(word).singleOrNull() ?: return@mapNotNull null
        val syllables = Romanization.parseWord(reading) ?: return@mapNotNull null
        hanlo to toNumeric(syllables)
    }

/**
 * Re-weights [dictEntries] by corpus frequency, adds frequent corpus words the dictionaries
 * lack, and returns the entries with the pruned word-pair counts between them.
 */
internal fun applyCorpus(
    dictEntries: List<LexiconEntry>,
    sentences: List<Sentence>,
    log: (String) -> Unit = ::println,
): Pair<List<LexiconEntry>, List<Bigrams.Pair>> {
    val first = CorpusCounter(dictEntries).count(sentences)
    val newWords = newCorpusWords(dictEntries, first.unknown, sentences)
    val all = dictEntries + newWords
    val result = CorpusCounter(all).count(sentences)
    val matched = result.exactTokens + result.splitTokens
    log("corpus: ${sentences.size} sentences, ${result.tokens} tokens, ${result.wordTokens} words; " +
        "matched $matched (${percent(matched, result.wordTokens)}): ${result.exactTokens} whole, " +
        "${result.splitTokens} split into entries; ${newWords.size} corpus words added " +
        "(before adding: ${percent(first.exactTokens + first.splitTokens, first.wordTokens)} matched, " +
        "${percent(first.exactTokens, first.wordTokens)} whole)")

    val entries = all.mapIndexed { i, e ->
        val n = result.unigrams[i]
        if (n == 0) e else LexiconEntry(e.hanlo, e.hanloPoj, e.romanization, e.weight + Bigrams.CORPUS_WEIGHT * n)
    }
    log("corpus: ${result.unigrams.count { it > 0 }} entries seen; ${result.bigrams.size} distinct word pairs, " +
        "${result.bigrams.values.count { it >= BIGRAM_MIN_COUNT }} seen at least $BIGRAM_MIN_COUNT times")
    val pairs = result.bigrams.entries
        .filter { it.value >= BIGRAM_MIN_COUNT }
        .map { (key, n) -> Bigrams.Pair(entries[(key ushr 32).toInt()], entries[key.toInt()], n) }
        .sortedWith(compareBy({ it.first.romanization }, { it.first.hanlo }, { it.second.romanization }, { it.second.hanlo }))
    return entries to pairs
}

/**
 * Frequent corpus words the dictionaries lack, written in Han characters one per syllable (e.g.
 * 佇, 佮, 這馬). The corpus often attaches particles to words (臺灣的, 十五號); such a candidate
 * is dropped if it splits into other words (dictionary or candidate) and occurs less than
 * [NEW_WORD_COHESION] times as often as its rarest part does on its own, so 臺灣的 (臺灣 + 的)
 * is dropped while 這馬 (這 + 馬, more common than 這 alone in the corpus) is kept.
 */
private fun newCorpusWords(
    dictEntries: List<LexiconEntry>,
    unknown: Map<Pair<String, String>, Int>,
    sentences: List<Sentence>,
): List<LexiconEntry> {
    val candidates = unknown.entries
        .filter { (word, n) -> n >= NEW_WORD_MIN_COUNT && isHanWord(word.first, word.second) }
        .map { (word, _) -> LexiconEntry(word.first, null, word.second, 0) }
        .sortedWith(compareBy({ it.romanization }, { it.hanlo }))
    val all = dictEntries + candidates
    val counter = CorpusCounter(all)
    val counts = counter.count(sentences).unigrams
    return candidates.filterIndexed { i, word ->
        val parts = counter.split(word.hanlo, word.romanization.split('-')) ?: return@filterIndexed true
        counts[dictEntries.size + i] >= NEW_WORD_COHESION * parts.minOf { counts[it] }
    }
}

private fun percent(part: Int, whole: Int) = "%.1f%%".format(100.0 * part / maxOf(1, whole))

/** A word written in Han characters, one per syllable, short enough to be a word not a phrase. */
private fun isHanWord(hanlo: String, reading: String): Boolean {
    val chars = hanlo.codePoints().toArray()
    val syllables = reading.count { it == '-' } + 1
    return chars.size == syllables && syllables <= NEW_WORD_MAX_SYLLABLES &&
        chars.all { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
}

/** Splits `揹/偝[背負]` into `[揹, 偝]`; returns empty if the text isn't a usable word. */
private fun cleanHanlo(raw: String): List<String> {
    val cleaned = Normalizer.normalize(ANNOTATION.replace(raw, ""), Normalizer.Form.NFC)
    if (REJECTED_HANLO.containsMatchIn(cleaned)) return emptyList()
    return cleaned.split('/').map { it.trim() }.filter { it.isNotEmpty() && '\t' !in it }
}

/** Numeric Tâi-lô with implicit tones filled in, keeping capitalization and boundaries. */
private fun toNumeric(syllables: List<Syllable>): String = buildString {
    for ((i, s) in syllables.withIndex()) {
        if (i > 0) append(s.boundary.text)
        append(s.withImplicitTone().toNumeric())
    }
}
