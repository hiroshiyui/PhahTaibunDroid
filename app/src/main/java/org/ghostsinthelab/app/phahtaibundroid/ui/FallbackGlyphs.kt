package org.ghostsinthelab.app.phahtaibundroid.ui

import android.graphics.Paint
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import org.ghostsinthelab.app.phahtaibundroid.R

/** Glyphs for the lexicon's rarest characters (see `scripts/build-fallback-font.py`). */
private val FallbackFont = FontFamily(Font(R.font.taigi_fallback))

private val systemPaint = Paint()

/**
 * [text] with our fallback font on characters the device's fonts can't draw, such as 𠢕 or 𥍉 on
 * many devices, which would show as boxes. All of them are outside the Basic Multilingual Plane.
 */
fun withFallbackGlyphs(text: String): AnnotatedString {
    if (text.none(Char::isHighSurrogate)) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var i = 0
        while (i < text.length) {
            val end = i + Character.charCount(text.codePointAt(i))
            if (end - i == 2 && !systemPaint.hasGlyph(text.substring(i, end))) {
                addStyle(SpanStyle(fontFamily = FallbackFont), i, end)
            }
            i = end
        }
    }
}
