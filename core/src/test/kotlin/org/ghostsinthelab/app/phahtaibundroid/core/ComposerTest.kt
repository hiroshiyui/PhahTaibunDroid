package org.ghostsinthelab.app.phahtaibundroid.core

import org.ghostsinthelab.app.phahtaibundroid.core.engine.CandidateEngine
import org.ghostsinthelab.app.phahtaibundroid.core.engine.Composer
import org.ghostsinthelab.app.phahtaibundroid.core.engine.FrequencyHistory
import org.ghostsinthelab.app.phahtaibundroid.core.engine.OutputMode
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.Lexicon
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ComposerTest {
    private val gua = LexiconEntry("我", null, "gua2", 8)
    private val si = LexiconEntry("是", null, "si7", 10)
    private val entries = listOf(
        gua, si,
        LexiconEntry("台語", null, "Tai5-gi2", 10),
        LexiconEntry("台", null, "tai5", 5),
        LexiconEntry("感謝", null, "kam2-sia7", 7),
        LexiconEntry("轉來", null, "tng2--lai5", 2),
        LexiconEntry("ah", null, "ah4", 3),
    )
    private val engine = CandidateEngine(Lexicon(entries))

    private fun Composer.typeAll(raw: String) = raw.forEach(::type)
    private fun Composer.choose(hanlo: String) = select(candidates.indexOfFirst { it.hanlo == hanlo })

    @Test
    fun lateTapChoosesTheWordThatWasShownOrNothing() {
        val composer = Composer(engine)
        composer.typeAll("tai")
        assertEquals("台", composer.displayCandidates().first().text)
        composer.typeAll("gi") // now 台語 is first
        assertEquals("台語", composer.displayCandidates().first().text)
        assertNull(composer.select("台"))
        assertEquals("台gi", composer.preview())
        // A second tap on the same place, before the screen shows what is left to convert.
        assertNull(composer.select("台"))
        assertEquals("台gi", composer.preview())
        composer.reset()
        assertNull(composer.select("台"))
        assertFalse(composer.isComposing)
    }

    @Test
    fun enterCommitsWhatIsShown() {
        val composer = Composer(engine)
        composer.typeAll("guataigi")
        assertNull(composer.choose("我"))
        assertEquals("我tai-gi", composer.preview())
        assertEquals("我tai-gi", composer.commitPreview())
        assertFalse(composer.isComposing)
        assertEquals("", composer.preview())
    }

    @Test
    fun unconvertedWordIsNoContextForTheNext() {
        val history = FrequencyHistory()
        val composer = Composer(engine, history = history)
        composer.typeAll("guatai")
        composer.choose("我")
        assertEquals("我tai", composer.commitPreview()) // the next word follows tai, not 我
        composer.typeAll("si")
        composer.choose("是")
        assertEquals(0, history.pairBoost(gua, si))
    }

    @Test
    fun deletingCommittedTextEndsItsContext() {
        val history = FrequencyHistory()
        val composer = Composer(engine, history = history)
        composer.typeAll("gua")
        composer.choose("我")
        assertFalse(composer.backspace()) // nothing composed: the editor deletes 我
        composer.typeAll("si")
        composer.choose("是")
        assertEquals(0, history.pairBoost(gua, si))
    }

    @Test
    fun selectingAMissingCandidateChangesNothing() {
        // The list may have changed between showing it and the tap.
        val composer = Composer(engine)
        composer.typeAll("taigi")
        assertNull(composer.select(composer.candidates.size))
        assertNull(composer.select(-1))
        assertEquals("taigi", composer.rawInput)
    }

    @Test
    fun replacingTheEngineKeepsTheComposition() {
        val composer = Composer(engine)
        composer.typeAll("guataigi")
        composer.choose("我")
        composer.engine = CandidateEngine(Lexicon(listOf(LexiconEntry("代誌", null, "tai7-gi2", 1))))
        composer.refresh()
        assertEquals("我代誌", composer.commitFirst())
    }

    /**
     * Whatever is typed, chosen and deleted, candidates cover a real part of the input, and the
     * space bar ends the composition. The seed is fixed, so a failure is reproducible.
     */
    @Test
    fun arbitraryInputKeepsTheCompositionConsistent() {
        val random = Random(20)
        val keys = "aeiouaeioutkpsghlnmbjcdzqxwyrvfTA123570-?"
        repeat(3000) {
            val composer = Composer(engine, mode = OutputMode.entries[random.nextInt(2)])
            val log = StringBuilder()
            repeat(1 + random.nextInt(12)) {
                val key = keys[random.nextInt(keys.length)]
                log.append(key)
                composer.type(key)
                if (random.nextInt(10) == 0) {
                    log.append('<')
                    assertTrue("$log", composer.backspace())
                }
                if (random.nextInt(8) == 0 && composer.candidates.isNotEmpty()) {
                    val index = random.nextInt(composer.candidates.size)
                    log.append("[$index]")
                    composer.select(index)
                }
                for (c in composer.candidates) assertTrue("$log", c.consumed in 1..composer.rawInput.length)
                assertEquals("$log", composer.isComposing, composer.preview().isNotEmpty())
            }
            var steps = composer.rawInput.length + 1
            while (composer.isComposing) {
                composer.commitFirst()
                assertTrue("$log does not end", --steps >= 0)
            }
        }
    }
}
