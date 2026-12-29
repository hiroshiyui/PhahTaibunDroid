package org.ghostsinthelab.app.phahtaibundroid.ime

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ghostsinthelab.app.phahtaibundroid.core.engine.FrequencyHistory
import org.ghostsinthelab.app.phahtaibundroid.core.engine.HistoryStore
import java.io.File
import java.io.IOException

/**
 * Process-wide word history. The system may destroy the service and start a new one in the same
 * process while a save is still running, so the history must outlive the service.
 */
object HistoryRepository {
    private const val TAG = "HistoryRepository"
    private const val FILE = "history.tsv"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var store: HistoryStore? = null

    @Synchronized
    private fun store(context: Context): HistoryStore =
        store ?: HistoryStore(File(context.applicationContext.filesDir, FILE)).also { store = it }

    fun history(context: Context): FrequencyHistory = store(context).history

    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        try {
            store(context).load()
        } catch (e: IOException) {
            Log.w(TAG, "could not load the word history", e)
        }
    }

    /** Saves in the background, also after the service is gone. */
    fun save(context: Context) {
        val store = store(context)
        if (!store.history.dirty) return
        scope.launch {
            try {
                store.save()
            } catch (e: IOException) {
                Log.w(TAG, "could not save the word history", e)
            }
        }
    }
}
