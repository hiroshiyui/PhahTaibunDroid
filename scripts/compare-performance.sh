#!/bin/sh
# Compares the input engine's speed and memory use with an earlier version's, both measured here
# and now, in turns. Fails if something got clearly worse (limits: scripts/compare_performance.py).
#
# Usage: scripts/compare-performance.sh [BASE_COMMIT]     (default: HEAD)
# Measures the working tree, so by default it shows what uncommitted changes do.
set -eu
cd "$(dirname "$0")/.."

base=$(git rev-parse --verify "${1:-HEAD}^{commit}")
rounds=5
main=org.ghostsinthelab.app.phahtaibundroid.dictbuilder.Benchmark
work=$(mktemp -d)
cleanup() {
    git worktree remove --force "$work/base" 2>/dev/null || true
    rm -rf "$work"
}
trap cleanup EXIT

git worktree add --quiet --detach "$work/base" "$base"
if [ ! -f "$work/base/tools/dictbuilder/src/main/kotlin/$(echo $main | tr . /).kt" ]; then
    echo "No comparison: $base has no benchmark yet."
    exit 0
fi
[ ! -f local.properties ] || cp local.properties "$work/base/"

./gradlew -q :tools:dictbuilder:installDist
(cd "$work/base" && ./gradlew -q :tools:dictbuilder:installDist)
cp -r tools/dictbuilder/build/install/dictbuilder/lib "$work/new-lib"
cp -r "$work/base/tools/dictbuilder/build/install/dictbuilder/lib" "$work/old-lib"
cp data/lexicon.tsv "$work/new.tsv"
cp "$work/base/data/lexicon.tsv" "$work/old.tsv"

for round in $(seq $rounds); do
    for version in old new; do
        # Fixed heap and collector, so that they don't depend on the machine.
        java -Xms512m -Xmx512m -XX:+UseSerialGC -cp "$work/$version-lib/*" $main "$work/$version.tsv" > "$work/$version.$round"
    done
done
python3 scripts/compare_performance.py --old "$work"/old.[0-9]* --new "$work"/new.[0-9]*
