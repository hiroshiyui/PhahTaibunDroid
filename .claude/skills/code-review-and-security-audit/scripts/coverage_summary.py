#!/usr/bin/env python3
"""Prints covered/total lines and branches per file from JaCoCo XML reports, and what is missed."""
import sys
import xml.etree.ElementTree as ET


def ranges(numbers):
    """[3, 4, 5, 9] -> "3-5 9"."""
    found = []
    for n in numbers:
        if found and found[-1][1] == n - 1:
            found[-1][1] = n
        else:
            found.append([n, n])
    return " ".join(str(a) if a == b else f"{a}-{b}" for a, b in found)


def counts(node):
    found = {}
    for c in node.findall("counter"):
        covered = int(c.get("covered"))
        found[c.get("type")] = (covered, covered + int(c.get("missed")))
    return found


def ratio(count):
    return f"{count[0]}/{count[1]} ({100 * count[0] // count[1]}%)" if count else "-"


for path in sys.argv[1:]:
    root = ET.parse(path).getroot()
    total = counts(root)
    print(f"\n{root.get('name')}: lines {ratio(total.get('LINE'))}, branches {ratio(total.get('BRANCH'))}")
    for source in root.iter("sourcefile"):
        c = counts(source)
        if "LINE" not in c:
            continue
        lines = [(int(l.get("nr")), int(l.get("ci")), int(l.get("mb"))) for l in source.findall("line")]
        missed = ranges([nr for nr, covered, _ in lines if covered == 0])
        partial = ranges([nr for nr, covered, branches in lines if covered and branches])
        print(f"  {source.get('name'):34} lines {ratio(c['LINE']):15} branches {ratio(c.get('BRANCH')):15}"
              + (f" missed: {missed}" if missed else "") + (f" partial: {partial}" if partial else ""))
