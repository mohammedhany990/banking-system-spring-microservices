#!/usr/bin/env bash
# Every migration file's checksum, as it was first released.
#
# Flyway validates the checksum of a migration it has already applied, and a changed one stops
# every database that ran it: "Migration checksum mismatch", then the service shuts down. That
# happened once here - a migration was corrected in place, which reads like a repair and is really
# an outage for every installation that already applied it. This turns that mistake into a red
# build instead.
#
# Usage: bash db/migration-checksums.sh            (verify; what CI runs)
#        bash db/migration-checksums.sh --write    (record the files as they are now)
set -euo pipefail
cd "$(dirname "$0")/.."

list() {
    find . -path ./frontend -prune -o -path './*/src/main/resources/db/migration/V*.sql' -print \
        | sort
}

if [ "${1:-}" = "--write" ]; then
    list | xargs sha256sum > db/migration-checksums.txt
    echo "recorded $(wc -l < db/migration-checksums.txt) migrations"
    exit 0
fi

failures=0

# A released migration that changed is the mistake this file exists for.
if ! sha256sum --quiet -c db/migration-checksums.txt; then
    echo "FAIL a migration that was already released has changed"
    echo "     a new file at the next free version is the fix, never an edit of an applied one"
    failures=$((failures + 1))
fi

# A migration nobody recorded is one nothing is guarding, so it is refused too.
missing=$(comm -23 <(list) <(cut -c67- db/migration-checksums.txt | sort))
if [ -n "$missing" ]; then
    echo "FAIL these migrations are not in db/migration-checksums.txt:"
    echo "$missing"
    failures=$((failures + 1))
fi

# Two files with one version stop the service outright: Flyway refuses to start with "Found more than
# one migration with version 7" and the service never registers, which no compile can see. It cost a
# seven-minute e2e wait to find once; this makes it a red check in seconds.
duplicates=$(list | sed -E 's|^(.*)/V([0-9]+)__.*|\1 V\2|' | sort | uniq -d)
if [ -n "$duplicates" ]; then
    echo "FAIL two migrations share a version, so Flyway will not start that service:"
    echo "$duplicates" | sed 's/^/     /'
    failures=$((failures + 1))
fi

[ "$failures" -eq 0 ] && echo "ok   every released migration is unchanged, and every migration is recorded"
exit "$failures"
