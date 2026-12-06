#!/usr/bin/env python3
"""Write the shields.io endpoint JSON for the repository's Java and grug size (#2346).

Java comes from cloc's ``code`` column, which leaves out blank and comment lines. cloc has no grug
language, so grug is counted here: every line whose first non-space character is not ``#`` and that
is not blank, over every ``.grug`` file.

Both counts read only the files git tracks, so a build output, a fetched snapshot or a decompiled
tree a debug run left in the working directory cannot move a number that the workflow publishes.
cloc's own file count must match the tracked list, so a file it could not read fails the step with
the reason cloc gave instead of publishing an undercount.
"""

import argparse
import json
import subprocess
import tempfile
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]

JAVA_COLOR = "orange"
GRUG_COLOR = "blue"


def tracked_files(root, pattern):
    """Every file git tracks under ``root`` that matches ``pattern``."""
    result = subprocess.run(
        ["git", "ls-files", "-z", "--", pattern],
        cwd=root,
        check=True,
        capture_output=True,
        text=True,
    )
    return [name for name in result.stdout.split("\0") if name]


def grug_lines(text):
    """Count the lines of one grug source that are neither blank nor a comment."""
    return sum(1 for line in text.splitlines() if line.strip() and not line.strip().startswith("#"))


def grug_count(root):
    """Count every tracked grug source under ``root`` the same way."""
    total = 0
    for name in tracked_files(root, "*.grug"):
        total += grug_lines((Path(root) / name).read_text(encoding="utf-8"))
    return total


def java_report(report):
    """Read cloc's Java entry, with its file count and code count, from its JSON report."""
    data = json.loads(report)
    java = data.get("Java")
    if not isinstance(java, dict) or "code" not in java or "nFiles" not in java:
        raise ValueError("the cloc report has no Java file or code count")
    return java


def run_cloc(root, java_files):
    """Run cloc over the tracked Java files under ``root`` and answer its code count."""
    # cloc reads its file list one path per line, relative to its working directory.
    with tempfile.NamedTemporaryFile("w", encoding="utf-8", delete=False) as handle:
        handle.write("\n".join(java_files))
        handle.write("\n")
        listing = handle.name
    try:
        command = [
            "cloc",
            "--json",
            "--quiet",
            # Without this cloc drops a file whose bytes repeat another file's, and this repository
            # keeps a few loader sources identical on purpose.
            "--skip-uniqueness",
            "--include-lang=Java",
            f"--list-file={listing}",
        ]
        result = subprocess.run(command, cwd=root, check=True, capture_output=True, text=True)
    finally:
        Path(listing).unlink(missing_ok=True)
    java = java_report(result.stdout)
    if java["nFiles"] != len(java_files):
        reason = result.stderr.strip()
        raise ValueError(
            f"cloc counted {java['nFiles']} of {len(java_files)} Java files"
            + (f": {reason}" if reason else "")
        )
    return java["code"]


def badge(label, value, color):
    """One shields.io endpoint badge, which is the JSON that badge reads."""
    return {
        "schemaVersion": 1,
        "label": label,
        "message": f"{value:,}",
        "color": color,
    }


def write_badges(out, java_code, grug_code):
    """Write the two badge files into ``out``."""
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    files = {
        "cloc-java.json": badge("cloc Java", java_code, JAVA_COLOR),
        "cloc-grug.json": badge("cloc grug", grug_code, GRUG_COLOR),
    }
    for name, payload in files.items():
        (out / name).write_text(json.dumps(payload) + "\n", encoding="utf-8")


def main(argv=None):
    """Count the two languages and write the badges."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=REPO_ROOT)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(argv)
    java_files = tracked_files(args.repo, "*.java")
    java_code = run_cloc(args.repo, java_files)
    grug_code = grug_count(args.repo)
    write_badges(args.out, java_code, grug_code)
    print(f"cloc Java {java_code:,}; grug {grug_code:,}")


if __name__ == "__main__":
    main()
