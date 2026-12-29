package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.engine.CandidateEngine
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import java.io.File
import java.util.Random

/**
 * Shows what a lexicon change does to the suggestions: types established words of the old lexicon
 * without tones and reports where the first candidate changes or the word leaves the top five.
 *   ./gradlew :tools:dictbuilder:compareLexicons -Pold=<old lexicon.tsv> [-Pinputs="limtsui beh"]
 */
object CompareLexicons {
    private const val SAMPLE = 1500
    private const val ESTABLISHED_WEIGHT = 4
    private const val EXAMPLES = 40

    @JvmStatic
    fun main(args: Array<String>) {
        require(args[0].isNotEmpty()) { "which lexicon to compare with? Pass -Pold=<old lexicon.tsv>" }
        val oldFile = File(args[0])
        require(oldFile.isFile) { "${oldFile.absolutePath} not found; -Pold takes an absolute path" }
        val oldEntries = oldFile.inputStream().use(Lexicon::readEntries)
        val newEntries = File(args[1]).inputStream().use(Lexicon::readEntries)
        val old = CandidateEngine(Lexicon(oldEntries))
        val new = CandidateEngine(Lexicon(newEntries))
        println("${oldEntries.size} entries → ${newEntries.size}")

        for (raw in args[2].split(' ').filter { it.isNotEmpty() }) println("$raw: ${old.top(raw)} → ${new.top(raw)}")

        val pool = oldEntries.filter { it.weight >= ESTABLISHED_WEIGHT }
        val random = Random(7) // the same sample every time
        val changed = ArrayList<String>()
        val lost = ArrayList<String>()
        repeat(SAMPLE) {
            val entry = pool[random.nextInt(pool.size)]
            val raw = entry.romanization.lowercase().filter { it in 'a'..'z' }
            val before = old.top(raw)
            val after = new.top(raw)
            if (before.firstOrNull() != after.firstOrNull()) changed += "$raw: $before → $after"
            if (entry.hanlo in before && entry.hanlo !in after) lost += "$raw: ${entry.hanlo} $before → $after"
        }
        println("of $SAMPLE established words: first candidate changed for ${changed.size}, word left the top five for ${lost.size}")
        changed.take(EXAMPLES).forEach { println("  changed  $it") }
        lost.take(EXAMPLES).forEach { println("  lost     $it") }
    }

    private fun CandidateEngine.top(raw: String) = candidates(raw).take(5).map { it.hanlo ?: it.tailo }
}
