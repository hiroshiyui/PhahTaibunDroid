#!/usr/bin/env python3
"""Compares benchmark results (`name<TAB>value` files, one per round) of two versions, as a
Markdown table. Exits with 1 if a figure of the new version is worse by more than its limit.

Used by scripts/compare-performance.sh.
"""
import argparse
import statistics
import sys

# Memory and sizes hardly vary between runs. Times do, a lot on shared CI machines; but other
# work on the machine only ever adds time, so the fastest round is the most reliable one.
TIME_LIMIT = 0.40
MEMORY_LIMIT = 0.10


def read(paths):
    rounds = {}
    for path in paths:
        with open(path, encoding="utf-8") as lines:
            for line in lines:
                name, value = line.rstrip("\n").split("\t")
                rounds.setdefault(name, []).append(float(value))
    return rounds


def compare(old, new):
    """Rows of (name, old, new, relative change, verdict) and whether all is well."""
    def typical(name, values):
        return min(values) if "time" in name else statistics.median(values)

    rows, passed = [], True
    for name, values in new.items():
        after = typical(name, values)
        if name not in old:
            rows.append((name, None, after, None, "new"))
            continue
        before = typical(name, old[name])
        change = after / before - 1 if before else 0.0
        limit = TIME_LIMIT if "time" in name else MEMORY_LIMIT
        verdict = "**worse**" if change > limit else "better" if change < -limit else ""
        passed = passed and change <= limit
        rows.append((name, before, after, change, verdict))
    rows += [(name, typical(name, old[name]), None, None, "removed") for name in old if name not in new]
    return rows, passed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--old", nargs="+", required=True)
    parser.add_argument("--new", nargs="+", required=True)
    args = parser.parse_args()
    rows, passed = compare(read(args.old), read(args.new))

    def number(value):
        return "–" if value is None else f"{value:,.1f}" if value >= 100 else f"{value:.3g}"

    print("| | Before | After | Change | |\n|---|---:|---:|---:|---|")
    for name, before, after, change, verdict in rows:
        percent = "–" if change is None else f"{change:+.0%}"
        print(f"| {name} | {number(before)} | {number(after)} | {percent} | {verdict} |")
    print(f"\nLimits: {TIME_LIMIT:.0%} for times, {MEMORY_LIMIT:.0%} for the rest; of {len(args.new)} rounds, the fastest for times and the median for the rest.")
    sys.exit(0 if passed else 1)


if __name__ == "__main__":
    main()
