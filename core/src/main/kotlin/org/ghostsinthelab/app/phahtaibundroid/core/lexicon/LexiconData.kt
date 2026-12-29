package org.ghostsinthelab.app.phahtaibundroid.core.lexicon

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * The words of a lexicon in a compact binary form, which is both the file format of the app's
 * asset and the form they are kept in in memory: [LexiconEntry] objects are only made for the
 * words asked for.
 *
 * About four thousand distinct syllable readings (`Tai5`, `gi2`) make up all words, so a word's
 * romanization is a list of 16-bit codes: 14 bits for the reading, 2 for the separator before it.
 *
 * The file, with big-endian numbers:
 * ```
 * magic "PTLX", format version (1 byte), bytes per weight (1 byte)
 * numbers of readings, words, codes, bytes of written forms, POJ forms (4 bytes each)
 * readings   each: length (1 byte), ASCII letters and an optional tone digit
 * syllables  per word: how many codes (1 byte)
 * lengths    per word: bytes of its written form (1 byte)
 * weights    per word
 * codes      of all words (2 bytes each)
 * written    forms of all words, UTF-8
 * POJ forms  each: word number (4 bytes), length (1 byte), UTF-8; in word order
 * ```
 */
class LexiconData private constructor(private val bytes: ByteArray) {
    /** The number of words. */
    val size: Int

    /** The distinct syllable readings; codes refer to them by index (see [readingAt]). */
    internal val readings: Array<String>

    private val weightBytes: Int
    private val syllables: Int
    private val lengths: Int
    private val weights: Int
    private val codes: Int
    private val written: Int

    /** For every [STRIDE]th word, the number of codes and of written bytes before it. */
    private val codesBefore: IntArray
    private val writtenBefore: IntArray

    private val pojWords: IntArray
    private val pojForms: Array<String>

    init {
        if (bytes.size < HEADER || !bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) throw IOException("not a lexicon file")
        if (bytes[MAGIC.size].toInt() != VERSION) throw IOException("lexicon format ${bytes[MAGIC.size]}, expected $VERSION")
        try {
            weightBytes = bytes[MAGIC.size + 1].toInt()
            var at = MAGIC.size + 2
            fun next(): Int = number(at, 4).also { at += 4 }
            val readingCount = next()
            size = next()
            val codeCount = next()
            val writtenLength = next()
            val pojCount = next()
            fun text(): String {
                val length = byte(at)
                return String(bytes, at + 1, length, Charsets.UTF_8).also { at += 1 + length }
            }
            readings = Array(readingCount) { text() }
            syllables = at
            lengths = syllables + size
            weights = lengths + size
            codes = weights + size * weightBytes
            written = codes + 2 * codeCount
            at = written + writtenLength
            pojWords = IntArray(pojCount)
            pojForms = Array(pojCount) { i ->
                pojWords[i] = next()
                text()
            }
            if (at != bytes.size) throw IOException("lexicon file has ${bytes.size} bytes, expected $at")

            codesBefore = IntArray(size / STRIDE + 1)
            writtenBefore = IntArray(size / STRIDE + 1)
            var codesSoFar = 0
            var writtenSoFar = 0
            for (i in 0 until size) {
                if (i % STRIDE == 0) {
                    codesBefore[i / STRIDE] = codesSoFar
                    writtenBefore[i / STRIDE] = writtenSoFar
                }
                codesSoFar += syllableCount(i)
                writtenSoFar += byte(lengths + i)
            }
            if (codesSoFar != codeCount || writtenSoFar != writtenLength) throw IOException("damaged lexicon file")
        } catch (e: IndexOutOfBoundsException) {
            throw IOException("truncated lexicon file", e)
        } catch (e: NegativeArraySizeException) {
            throw IOException("damaged lexicon file", e)
        }
    }

    private fun byte(at: Int): Int = bytes[at].toInt() and 0xff

    private fun number(at: Int, length: Int): Int {
        var value = 0
        for (i in at until at + length) value = (value shl 8) or byte(i)
        return value
    }

    fun weight(word: Int): Int = number(weights + word * weightBytes, weightBytes)

    internal fun syllableCount(word: Int): Int = byte(syllables + word)

    /** Where [word]'s codes start, for [readingAt]. */
    internal fun codeStart(word: Int): Int = before(word, codesBefore, syllables)

    /** Index in [readings] of the syllable at [code], counted over all words. */
    internal fun readingAt(code: Int): Int = number(codes + 2 * code, 2) and READING_MASK

    private fun before(word: Int, known: IntArray, sizes: Int): Int {
        var sum = known[word / STRIDE]
        for (i in word - word % STRIDE until word) sum += byte(sizes + i)
        return sum
    }

    fun entry(word: Int): LexiconEntry {
        val start = written + before(word, writtenBefore, lengths)
        val poj = pojWords.binarySearch(word)
        return LexiconEntry(
            hanlo = String(bytes, start, byte(lengths + word), Charsets.UTF_8),
            hanloPoj = if (poj >= 0) pojForms[poj] else null,
            romanization = romanization(word),
            weight = weight(word),
        )
    }

    private fun romanization(word: Int): String {
        val first = codeStart(word)
        val count = syllableCount(word)
        if (count == 1) return readings[readingAt(first)]
        return buildString {
            for (i in first until first + count) {
                val code = number(codes + 2 * i, 2)
                append(SEPARATORS[code ushr READING_BITS]).append(readings[code and READING_MASK])
            }
        }
    }

    /** All words, made one by one when asked for. */
    val entries: List<LexiconEntry> = object : AbstractList<LexiconEntry>(), RandomAccess {
        override val size get() = this@LexiconData.size
        override fun get(index: Int): LexiconEntry {
            if (index !in indices) throw IndexOutOfBoundsException("$index of $size")
            return entry(index)
        }
    }

    fun write(out: OutputStream) = out.write(bytes)

    companion object {
        private val MAGIC = "PTLX".toByteArray(Charsets.US_ASCII)
        private const val VERSION = 1
        private const val HEADER = 4 + 2 + 5 * 4
        private const val STRIDE = 16
        private const val READING_BITS = 14
        private const val READING_MASK = (1 shl READING_BITS) - 1

        /** What stands before a syllable, by the upper two bits of its code. */
        private val SEPARATORS = arrayOf("", "-", "--", " ")
        private val SYLLABLE = Regex("(--|[- ]|^)([A-Za-z]+[0-9]?)")

        /** Reads a file made by [write]; throws an [IOException] if it is anything else. */
        @Throws(IOException::class)
        fun read(input: InputStream): LexiconData = LexiconData(input.readBytes())

        /** Packs [entries]; throws an [IllegalArgumentException] if one doesn't fit the format. */
        fun of(entries: List<LexiconEntry>): LexiconData {
            val readings = LinkedHashMap<String, Int>()
            val codes = ArrayList<Int>()
            val written = ByteArrayOutputStream()
            val syllables = ByteArray(entries.size)
            val lengths = ByteArray(entries.size)
            for ((i, entry) in entries.withIndex()) {
                var end = 0
                var count = 0
                for (match in SYLLABLE.findAll(entry.romanization)) {
                    require(match.range.first == end) { "unusable romanization: $entry" }
                    end = match.range.last + 1
                    val (separator, reading) = match.destructured
                    codes += (SEPARATORS.indexOf(separator) shl READING_BITS) or readings.getOrPut(reading) { readings.size }
                    count++
                }
                require(count in 1..255 && end == entry.romanization.length) { "unusable romanization: $entry" }
                syllables[i] = count.toByte()
                lengths[i] = shortText(entry.hanlo).also(written::write).size.toByte()
                require(entry.weight >= 0) { "negative weight: $entry" }
            }
            require(readings.size <= READING_MASK + 1) { "too many syllable readings: ${readings.size}" }
            val weightBytes = (4 - Integer.numberOfLeadingZeros(entries.maxOfOrNull { it.weight } ?: 0) / 8).coerceAtLeast(1)
            val poj = entries.withIndex().filter { it.value.hanloPoj != null }

            val file = ByteArrayOutputStream()
            DataOutputStream(file).run {
                write(MAGIC)
                writeByte(VERSION)
                writeByte(weightBytes)
                for (count in listOf(readings.size, entries.size, codes.size, written.size(), poj.size)) writeInt(count)
                for (reading in readings.keys) shortText(reading).let { writeByte(it.size); write(it) }
                write(syllables)
                write(lengths)
                for (e in entries) for (b in weightBytes - 1 downTo 0) writeByte(e.weight ushr (8 * b))
                codes.forEach(::writeShort)
                written.writeTo(this)
                for ((i, e) in poj) {
                    writeInt(i)
                    shortText(e.hanloPoj!!).let { writeByte(it.size); write(it) }
                }
            }
            return LexiconData(file.toByteArray())
        }

        private fun shortText(text: String): ByteArray =
            text.toByteArray(Charsets.UTF_8).also { require(it.size <= 255) { "too long: $text" } }
    }
}
