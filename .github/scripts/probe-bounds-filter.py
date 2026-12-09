#!/usr/bin/env python3
"""Narrow a probe dispatch to the one loader its question reads (#3098's bounds-pass test).

    probe-bounds-filter.py <selection.out> >> "$GITHUB_OUTPUT"

A throwaway branch's build.yml disables every job the question does not read. This keeps the same
discover/grug-rs/build chain for the a1.1.2_01-ornithe leg alone, so the dispatch spends three jobs
instead of a full run. It is never committed to main.
"""
import json
import sys


def main():
    if len(sys.argv) != 2:
        print("usage: probe-bounds-filter.py <selection.out>", file=sys.stderr)
        return 2
    for line in open(sys.argv[1]):
        key, sep, value = line.rstrip("\n").partition("=")
        if sep and key in ("build", "installed"):
            rows = [r for r in json.loads(value) if r["dir"] == "a1.1.2_01-ornithe"]
            value = json.dumps(rows)
        print(f"{key}={value}")
    return 0


if __name__ == "__main__":
    sys.exit(main())