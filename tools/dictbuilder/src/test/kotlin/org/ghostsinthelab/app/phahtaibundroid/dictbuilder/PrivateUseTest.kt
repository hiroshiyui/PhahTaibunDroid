package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Romanization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrivateUseTest {
    private fun convert(hanlo: String, reading: String, system: RomanSystem = RomanSystem.TAILO) =
        romanizePrivateUse(hanlo, Romanization.parseWord(reading)!!, system)

    @Test
    fun replacesPrivateUseCharactersWithTheirSyllable() {
        assertEquals("放sak", convert("放\uE04B", "pang3-sak4"))
        assertEquals("軟sô-sô", convert("軟\uE0C0\uE0C0", "nng2-so5-so5"))
        assertEquals("石phuè", convert("石\uE07B", "tsioh8-phue3"))
        assertEquals("石phòe", convert("石\uE07B", "tsioh8-phue3", RomanSystem.POJ))
        assertEquals("癩ko", convert("癩\uDBBF\uDDE7", "thai2-ko1")) // supplementary private use
        assertEquals("𠢕人", convert("𠢕人", "gau5-lang5"))
    }

    @Test
    fun rejectsTextThatDoesNotLineUp() {
        assertNull(convert("p\uE067h", "pngh8"))
        assertNull(convert("板|廿\uF6D4", "pan2-la5-iu5"))
        assertNull(convert("放\uE04B", "pang3"))
    }
}
