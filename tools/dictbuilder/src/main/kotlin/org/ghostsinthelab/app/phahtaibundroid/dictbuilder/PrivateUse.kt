package org.ghostsinthelab.app.phahtaibundroid.dictbuilder

import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Boundary
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Romanization
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.Syllable

/**
 * Replaces private-use characters in [hanlo] with the romanization of the syllable they stand for
 * (`放` + U+E04B, `pang3-sak4` → `放sak`). The sources use such codes for characters Unicode lacked;
 * without the font they were made for, nobody can read them. Returns `null` if the text doesn't
 * line up with its [reading], one syllable per Han character.
 */
internal fun romanizePrivateUse(hanlo: String, reading: List<Syllable>, system: RomanSystem): String? {
    if (hanlo.codePoints().noneMatch(::isPrivateUse)) return hanlo
    val out = StringBuilder()
    var next = 0
    var i = 0
    fun appendRoman(text: String) {
        if (out.isNotEmpty() && isRoman(out.codePointBefore(out.length))) out.append('-')
        out.append(text)
    }
    while (i < hanlo.length) {
        val c = hanlo.codePointAt(i)
        when {
            isPrivateUse(c) -> {
                val syllable = reading.getOrNull(next++) ?: return null
                appendRoman(Romanization.render(syllable.copy(boundary = Boundary.HYPHEN, capitalized = false), system))
                i += Character.charCount(c)
            }
            Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN -> {
                next++
                out.appendCodePoint(c)
                i += Character.charCount(c)
            }
            isRoman(c) -> {
                var end = i
                while (end < hanlo.length && (isRoman(hanlo.codePointAt(end)) || hanlo[end] == '-')) end++
                val word = hanlo.substring(i, end)
                next += Romanization.parseWord(word.trim('-'))?.size ?: return null
                appendRoman(word)
                i = end
            }
            c == ' '.code || c == '-'.code -> {
                out.appendCodePoint(c)
                i++
            }
            else -> return null
        }
    }
    return out.toString().takeIf { next == reading.size }
}

private fun isPrivateUse(c: Int) = Character.getType(c) == Character.PRIVATE_USE.toInt()

private fun isRoman(c: Int) = Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN ||
    Character.getType(c) == Character.NON_SPACING_MARK.toInt()
