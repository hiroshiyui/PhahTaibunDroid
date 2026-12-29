package org.ghostsinthelab.app.phahtaibundroid.core.engine

import java.io.File
import java.io.IOException
import java.io.StringWriter

/**
 * Keeps a [FrequencyHistory] in [file]. Use one instance per file, for as long as the process
 * lives: a second one would load an older state and overwrite what the first one learned.
 */
class HistoryStore(private val file: File) {
    val history = FrequencyHistory()
    private var loaded = false

    /** Loads the saved history once; later calls do nothing. */
    @Synchronized
    @Throws(IOException::class)
    fun load() {
        if (loaded) return
        if (file.exists()) file.reader().use(history::load)
        loaded = true
    }

    /**
     * Saves the history if it has changed. A history that could not be loaded is never saved, as
     * that would replace the user's file with a nearly empty one. If saving fails, the changes
     * stay pending for the next attempt.
     */
    @Synchronized
    @Throws(IOException::class)
    fun save() {
        if (!loaded || !history.dirty) return
        // Written in memory first, so typing never waits for the disk.
        val text = StringWriter()
        val revision = history.save(text)
        val temporary = File(file.path + ".tmp")
        temporary.writeText(text.toString())
        if (!temporary.renameTo(file)) throw IOException("could not replace ${file.name}")
        history.markSaved(revision)
    }
}
