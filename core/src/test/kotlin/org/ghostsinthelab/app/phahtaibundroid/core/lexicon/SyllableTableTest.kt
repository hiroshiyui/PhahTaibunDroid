package org.ghostsinthelab.app.phahtaibundroid.core.lexicon

import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyllableTableTest {
    private val builder = StringBuilder()

    @Test
    fun buildsLooseKeys() {
        val table = SyllableTable(emptySet())
        assertEquals("tai gi", table.looseKey("Tai5-gi2", builder))
        assertEquals("tng lai", table.looseKey("tng2--lai5", builder))
        assertEquals("tai", table.looseKey("tai5", builder)) // nothing left over in the builder
        assertNull(table.looseKey("tai5·gi2", builder))
        assertNull(table.looseKey("", builder))
    }

    /** The bundled lexicon fits the initial table, but a larger one must not lose syllables. */
    @Test
    fun growingKeepsEverySyllable() {
        val rules = FuzzyRule.DEFAULTS
        val table = SyllableTable(rules)
        val letters = 'a'..'z'
        val syllables = letters.flatMap { a -> letters.flatMap { b -> letters.map { c -> "$a$b$c" } } } + "abcdefghijklmnop"
        val expected = syllables.associateWith { FuzzyRule.loosen(it, rules) }
        repeat(2) { // inserted, then found again
            for ((syllable, loose) in expected) assertEquals(loose, table.looseKey(syllable, builder))
        }
        assertEquals(expected, table.canonicalToLoose())
    }
}
