package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.engine.CandidateEngine
import org.ghostsinthelab.app.phahtaibundroid.core.engine.Composer
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconData
import java.io.ByteArrayOutputStream
import java.io.File

/** What [Benchmark] and [Profile] measure: loading [lexicon], and typing some typical input. */
internal class Workload(lexicon: File) {
    /** The dictionary as the app has it. */
    val file: ByteArray = ByteArrayOutputStream().also { out ->
        LexiconData.of(lexicon.inputStream().use(Lexicon::readEntries)).write(out)
    }.toByteArray()

    fun load() = CandidateEngine(Lexicon(LexiconData.read(file.inputStream())))

    private val composer by lazy { Composer(load()) }

    /** Types [words] letter by letter and does everything the keyboard does for a key, except drawing. */
    fun type(words: List<String>) = words.forEach { word ->
        composer.reset()
        word.forEach {
            composer.type(it)
            composer.preview()
            composer.displayCandidates()
        }
    }

    /** Types all [INPUTS] and returns the number of keys. */
    fun typeEverything(): Int = INPUTS.values.sumOf { words ->
        type(words)
        words.sumOf { it.length }
    }

    companion object {
        val INPUTS = mapOf(
            // Exact, tolerant, and long unseparated input.
            "words" to listOf(
                "taigi", "limtsui", "dageho", "guasiutaioanlang", "kamsia", "kmasia", "tsiahpng", "guabehkhitshiah", "lihoboe", "kongbekong",
            ),
            "first letters" to listOf("t", "k", "s"),
            "patterns" to listOf("tg", "lhkms", "s?ah", "tai-?"),
        )
    }
}
