#!/bin/sh
# Shows where the input engine spends time and allocates memory, as Markdown tables.
#
# Usage: scripts/profile.sh [RECORDING]     (default: build/profile.jfr)
# RECORDING can be opened in JDK Mission Control or IntelliJ IDEA for the full picture.
set -eu
cd "$(dirname "$0")/.."
recording=${1:-build/profile.jfr}
mkdir -p "$(dirname "$recording")"
./gradlew -q :tools:dictbuilder:installDist
java -Xms512m -Xmx512m -XX:+UseSerialGC -cp "tools/dictbuilder/build/install/dictbuilder/lib/*" \
    org.ghostsinthelab.app.phahtaibundroid.dictbuilder.Profile data/lexicon.tsv "$recording"
