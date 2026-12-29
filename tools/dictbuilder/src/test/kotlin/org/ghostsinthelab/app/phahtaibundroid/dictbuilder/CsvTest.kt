package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CsvTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun read(text: String) = Csv.read(folder.newFile().apply { writeText(text) })

    @Test
    fun readsPlainAndQuotedFields() {
        assertEquals(listOf(listOf("a", "b"), listOf("水", "")), read("a,b\r\n\"水\",\"\"\r\n"))
    }

    @Test
    fun quotedFieldsMayHoldCommasQuotesAndNewlines() {
        assertEquals(listOf(listOf("a,b", "say \"hi\"", "one\ntwo"), listOf("next")), read("\"a,b\",\"say \"\"hi\"\"\",\"one\ntwo\"\nnext\n"))
    }

    @Test
    fun lastRowNeedsNoNewline() {
        assertEquals(listOf(listOf("a", "b"), listOf("c", "")), read("a,b\nc,"))
        assertEquals(emptyList<List<String>>(), read(""))
    }
}
