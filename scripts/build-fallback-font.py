#!/usr/bin/env python3
"""Builds app/src/main/res/font/taigi_fallback.ttf: the glyphs of the lexicon's characters outside
the Basic Multilingual Plane, which many Android system fonts lack.

usage: build-fallback-font.py GenYoExt-R.otf PlangothicP1-Regular.ttf

Each character comes from the first font that has it. Get the fonts (SIL OFL 1.1; see NOTICE) from
  https://github.com/ButTaiwan/taigivs/tree/main/ime/fonts
  https://github.com/Fitzgerald-Porthmouth-Koenigsegg/Plangothic_Project/releases
Needs fontTools. Rerun when the lexicon gains such characters. The result has a name of its own, as
the license reserves the originals'.
"""
import sys
from pathlib import Path

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parent.parent
LEXICON = ROOT / "app/src/main/assets/lexicon.tsv"
OUTPUT = ROOT / "app/src/main/res/font/taigi_fallback.ttf"
NAME = "Phah Taibun Fallback"
UNITS_PER_EM = 1000
ASCENT, DESCENT = 880, -120

needed = {ord(c) for line in LEXICON.read_text(encoding="utf-8").splitlines() for c in line if ord(c) > 0xFFFF}
cmap, glyphs, metrics = {}, {".notdef": TTGlyphPen(None).glyph()}, {".notdef": (UNITS_PER_EM, 0)}
for source in sys.argv[1:]:
    font = TTFont(source)
    glyph_set, source_cmap = font.getGlyphSet(), font.getBestCmap()
    scale = UNITS_PER_EM / font["head"].unitsPerEm
    taken = sorted(needed & set(source_cmap))
    needed -= set(taken)
    for code in taken:
        glyph, name = glyph_set[source_cmap[code]], f"u{code:05X}"
        pen = TTGlyphPen(None)
        # Outlines are drawn as quadratic curves, whichever kind the source has.
        glyph.draw(TransformPen(Cu2QuPen(pen, max_err=0.5, reverse_direction="CFF " in font), (scale, 0, 0, scale, 0, 0)))
        cmap[code], glyphs[name] = name, pen.glyph()
        metrics[name] = (round(glyph.width * scale), 0)
    print(f"{Path(source).name}: {len(taken)} characters {''.join(map(chr, taken))}")
if needed:
    sys.exit("no glyphs for " + " ".join(f"U+{c:04X}" for c in sorted(needed)))

builder = FontBuilder(UNITS_PER_EM, isTTF=True)
builder.setupGlyphOrder(list(glyphs))
builder.setupCharacterMap(cmap)
builder.setupGlyf(glyphs)
builder.setupHorizontalMetrics({name: (width, builder.font["glyf"][name].xMin if glyphs[name].numberOfContours else 0)
                                for name, (width, _) in metrics.items()})
builder.setupHorizontalHeader(ascent=ASCENT, descent=DESCENT)
builder.setupNameTable({
    "copyright": "GenYoExt: Copyright But Ko; Plangothic: Copyright (c) 2024 by Fitzgerald P. Köeingsegg",
    "familyName": NAME,
    "styleName": "Regular",
    "uniqueFontIdentifier": NAME,
    "fullName": NAME,
    "version": "Version 1.0",
    "psName": NAME.replace(" ", "") + "-Regular",
    "licenseDescription": "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
    "licenseInfoURL": "https://openfontlicense.org/",
}, mac=False)
builder.setupOS2(sTypoAscender=ASCENT, sTypoDescender=DESCENT, usWinAscent=ASCENT, usWinDescent=-DESCENT)
builder.setupPost(keepGlyphNames=False)
# Fixed dates, so the same input gives the same file.
builder.font["head"].created = builder.font["head"].modified = 0
builder.font.recalcTimestamp = False
OUTPUT.parent.mkdir(parents=True, exist_ok=True)
builder.save(OUTPUT)
print(f"wrote {len(cmap)} characters to {OUTPUT} ({OUTPUT.stat().st_size} bytes)")
