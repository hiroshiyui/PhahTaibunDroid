package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconData
import java.io.File

/** Packs `lexicon.tsv` into the binary form the app loads; run by the app's build. */
object PackLexicon {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 2) { "usage: PackLexicon <lexicon.tsv> <lexicon.bin>" }
        val entries = File(args[0]).inputStream().use(Lexicon::readEntries)
        require(entries.isNotEmpty()) { "${args[0]} has no words" }
        val output = File(args[1])
        output.parentFile.mkdirs()
        output.outputStream().use(LexiconData.of(entries)::write)
    }
}
