package org.ghostsinthelab.app.phahtaibundroid.core

import org.ghostsinthelab.app.phahtaibundroid.core.engine.HistoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class HistoryStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "history.tsv")

    @Test
    fun savedHistoryIsLoadedAgain() {
        HistoryStore(file).run {
            load() // no file yet
            history.record("我", "gua2")
            save()
            assertFalse(history.dirty)
        }
        assertEquals(listOf("history.tsv"), folder.root.list()!!.toList())
        HistoryStore(file).run {
            load()
            assertTrue(history.boost("我", "gua2") > 0)
        }
    }

    @Test
    fun loadingAgainKeepsWhatWasLearnedSince() {
        file.writeText("1\tgua2\t我\n")
        val store = HistoryStore(file).apply { load() }
        repeat(3) { store.history.record("我", "gua2") }
        val learned = store.history.boost("我", "gua2")
        store.load() // a restarted service
        assertEquals(learned, store.history.boost("我", "gua2"))
    }

    @Test
    fun failedSaveIsRetried() {
        val store = HistoryStore(file).apply { load() }
        store.history.record("我", "gua2")
        val obstacle = File(file.path + ".tmp").apply { mkdir() }
        assertThrows(IOException::class.java) { store.save() }
        assertTrue(store.history.dirty)
        obstacle.delete()
        store.save()
        assertTrue(file.readText().contains("我"))
    }

    @Test
    fun historyThatWasNotLoadedIsNotOverwritten() {
        file.writeText("5\tgua2\t我\n")
        val store = HistoryStore(file)
        store.history.record("你", "li2")
        store.save()
        assertEquals("5\tgua2\t我\n", file.readText())
    }
}
