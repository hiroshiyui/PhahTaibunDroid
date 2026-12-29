package org.ghostsinthelab.app.phahtaibundroid.ime

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Bigrams
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconData
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule

/**
 * Process-wide lexicon. Loading and indexing the ~93k words and their word-pair counts takes a noticeable
 * moment, so it is done once, off the main thread, and the index is rebuilt only when the fuzzy
 * rules change.
 */
object LexiconRepository {
    private const val TAG = "LexiconRepository"
    private const val ASSET = "lexicon.bin"
    private const val BIGRAM_ASSET = "bigrams.tsv"
    private val mutex = Mutex()
    private var current: Lexicon? = null

    suspend fun get(context: Context, rules: Set<FuzzyRule>): Lexicon = mutex.withLock {
        current?.takeIf { it.rules == rules }?.let { return it }
        withContext(Dispatchers.Default) {
            val start = SystemClock.elapsedRealtime()
            val loaded = current ?: run {
                val assets = context.applicationContext.assets
                val data = assets.open(ASSET).use(LexiconData::read)
                val bigrams = assets.open(BIGRAM_ASSET).use { Bigrams.read(it, data.entries) }
                Lexicon(data, rules, bigrams)
            }
            loaded.withRules(rules).also {
                Log.i(TAG, "lexicon ready: ${it.entries.size} entries in ${SystemClock.elapsedRealtime() - start} ms")
            }
        }.also { current = it }
    }
}
