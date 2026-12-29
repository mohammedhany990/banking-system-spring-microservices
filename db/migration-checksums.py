#!/usr/bin/env python3
"""Fails when a migration that has already been applied is edited in place.

Flyway records a checksum of every migration it applies and refuses to start when the file on
disk no longer matches it, which stops the whole service against every database that ran the old
bytes. The file is therefore frozen from the moment it ships, and this script is what keeps it
frozen: db/migration-checksums.txt holds the checksum of every migration as it was released, and
this compares the tree against it.

Flyway's own algorithm, so a mismatch here is the mismatch the service would refuse to start on:
CRC32 over the bytes of each line without its terminator, the first line without a byte-order mark.

    python3 db/migration-checksums.py           verify, exit 1 on any difference
    python3 db/migration-checksums.py --write   record the current tree as the released state
"""

import glob
import os
import re
import sys
import zlib

BASELINE = "db/migration-checksums.txt"


def checksum(path):
    raw = open(path, "rb").read().decode("utf-8")
    if raw.startswith("\ufeff"):
        raw = raw[1:]
    lines = re.split(r"\r\n|\r|\n", raw)
    if lines and lines[-1] == "":
        lines = lines[:-1]
    crc = 0
    for line in lines:
        crc = zlib.crc32(line.encode("utf-8"), crc)
    return crc - (1 << 32) if crc >= (1 << 31) else crc


def migrations():
    found = sorted(glob.glob("*/src/main/resources/db/migration/V*.sql"))
    return {path: checksum(path) for path in found}


def read_baseline():
    if not os.path.exists(BASELINE):
        return {}
    recorded = {}
    for line in open(BASELINE).read().splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        path, value = line.rsplit(" ", 1)
        recorded[path] = int(value)
    return recorded


def write_baseline(current):
    with open(BASELINE, "w") as out:
        out.write("# The checksum of every migration as it was released. A migration is frozen once\n")
        out.write("# it has been applied anywhere: editing it changes this number, and Flyway refuses\n")
        out.write("# to start against every database that ran the old bytes. Add new migrations below\n")
        out.write("# with `python3 db/migration-checksums.py --write`; never edit a line by hand.\n")
        for path in sorted(current):
            out.write("%s %d\n" % (path, current[path]))
    print("recorded %d migrations in %s" % (len(current), BASELINE))


def main():
    current = migrations()
    if "--write" in sys.argv:
        write_baseline(current)
        return
    recorded = read_baseline()
    if not recorded:
        sys.exit("FAIL %s is missing; run python3 db/migration-checksums.py --write" % BASELINE)

    failures = 0
    for path, value in sorted(recorded.items()):
        if path not in current:
            print("FAIL %s was applied and has been deleted" % path)
            failures += 1
        elif current[path] != value:
            print("FAIL %s was edited after it shipped: recorded %d, on disk %d" % (path, value, current[path]))
            failures += 1
    for path in sorted(current):
        if path not in recorded:
            print("FAIL %s is not in %s: record it deliberately with --write" % (path, BASELINE))
            failures += 1

    if failures:
        sys.exit("%d migration checksum failures" % failures)
    print("ok   %d migrations still carry the bytes they were released with" % len(current))


if __name__ == "__main__":
    main()
