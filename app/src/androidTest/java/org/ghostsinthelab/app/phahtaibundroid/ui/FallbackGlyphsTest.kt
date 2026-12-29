package org.ghostsinthelab.app.phahtaibundroid.ui

import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ghostsinthelab.app.phahtaibundroid.R
import org.ghostsinthelab.app.phahtaibundroid.core.lexicon.LexiconData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FallbackGlyphsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** No candidate may show as a box (tofu), whichever fonts the device has. */
    @Test
    fun everyLexiconCharacterCanBeDrawn() {
        val system = Paint()
        val fallback = Paint().apply { typeface = context.resources.getFont(R.font.taigi_fallback) }
        val characters = context.assets.open("lexicon.bin").use(LexiconData::read).entries
            .flatMapTo(HashSet()) { entry -> (entry.hanlo + entry.hanloPoj.orEmpty()).codePoints().toArray().asList() }
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            .map { String(Character.toChars(it)) }
        val missing = characters.filter { text ->
            val drawable = if (withFallbackGlyphs(text).spanStyles.isEmpty()) system else fallback
            !drawable.hasGlyph(text)
        }
        assertTrue("No glyphs for $missing", missing.isEmpty())
        // The fallback font has all supplementary characters, for devices whose fonts have fewer.
        assertEquals(emptyList<String>(), characters.filter { it.length == 2 && !fallback.hasGlyph(it) })
    }
}
