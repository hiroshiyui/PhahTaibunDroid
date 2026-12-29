#!/bin/sh
# Downloads the datasets compiled into the app lexicon by
#   ./gradlew :tools:dictbuilder:buildLexicon
# Only permissively licensed datasets are fetched (see NOTICE).
set -eu
cd "$(dirname "$0")/.."
mkdir -p data/sources

# Pinned, so that everyone builds the same lexicon. To update: change the commit and checksums,
# rebuild, and check the result (see .claude/skills/dictionary-maintenance).
commit=b33c6a1fcc2d11a2962e76b6055d528d11677c3b
base=https://raw.githubusercontent.com/ChhoeTaigi/ChhoeTaigiDatabase/$commit/ChhoeTaigiDatabase

# fetch NAME SHA256: replaces data/sources/NAME.csv only if the download is the expected file.
fetch() {
    echo "fetching $1.csv"
    curl -fsSL -o "data/sources/$1.csv.part" "$base/$1.csv"
    if ! echo "$2  data/sources/$1.csv.part" | sha256sum -c - >/dev/null; then
        rm -f "data/sources/$1.csv.part"
        echo "$1.csv: unexpected content (checksum mismatch)" >&2
        exit 1
    fi
    mv "data/sources/$1.csv.part" "data/sources/$1.csv"
}
fetch ChhoeTaigi_TaihoaSoanntengTuichiautian e557d5f3b3b7fb902b3c8e72f2c3ff2da4140cffa5c8af8a5ac869e8d67e8bd2
fetch ChhoeTaigi_iTaigiHoataiTuichiautian eec28ed3fec522b72a70257c6d6d454f4f710d0ad6d63a07994a6354a4f0d3b4


# iCorpus 臺華平行新聞語料庫 is deliberately not fetched: the 漢字臺羅版 edition is labelled
# CC BY 4.0, but the corpus it is built from is CC BY-NC-SA 4.0 (中央研究院資訊所), which is
# not compatible with this project. tools/dictbuilder still uses a corpus in data/sources/icorpus/
# (hanji.txt + tailo.txt, line-aligned) if one is present, for local experiments only: never
# commit assets built with it.
