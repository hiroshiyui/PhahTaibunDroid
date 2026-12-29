package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WordListTest {
    @Test
    fun readsWordsAsNumericTailo() {
        val lines = listOf("# comment", "啉水\tlim-tsuí", "", "欲\tbeh", "後日\tāu--li̍t")
        assertEquals(listOf("啉水" to "lim1-tsui2", "欲" to "beh4", "後日" to "au7--lit8"), readWordList(lines))
    }

    @Test
    fun skipsUnusableWords() {
        assertEquals(emptyList<Pair<String, String>>(), readWordList(listOf("啉，水\tlim-tsuí", "啉水\tqqq")))
    }

    @Test
    fun rejectsMalformedLines() {
        assertThrows(IllegalArgumentException::class.java) { readWordList(listOf("啉水 lim-tsuí")) }
    }
}
