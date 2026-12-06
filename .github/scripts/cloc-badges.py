#!/usr/bin/env python3
"""Write the shields.io endpoint JSON for the repository's Java and grug size (#2346).

Java comes from cloc's ``code`` column, which leaves out blank and comment lines. cloc has no grug
language, so grug is counted here: every line whose first non-space character is not ``#`` and that
is not blank, over every ``.grug`` file.
"""

import argparse
import json
import subprocess
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]

# Directories that hold build output, a local run, the fetched 1.2.5 snapshot or a store, so neither
# counter may read them.
SKIP_DIRS = ("build", "run", "mcp125", "node_modules", "__pycache__", ".gradle", ".git")

JAVA_COLOR = "orange"
GRUG_COLOR = "blue"


def grug_lines(text):
    """Count the lines of one grug source that are neither blank nor a comment."""
    return sum(1 for line in text.splitlines() if line.strip() and not line.strip().startswith("#"))


def grug_count(root):
    """Count every grug source under ``root`` the same way."""
    root = Path(root).resolve()
    total = 0
    for path in sorted(root.rglob("*.grug")):
        if set(SKIP_DIRS).intersection(path.relative_to(root).parts):
            continue
        total += grug_lines(path.read_text(encoding="utf-8"))
    return total


def java_code_lines(report):
    """Read cloc's ``code`` count for Java from its JSON report."""
    data = json.loads(report)
    java = data.get("Java")
    if not isinstance(java, dict) or "code" not in java:
        raise ValueError("the cloc report has no Java code count")
    return java["code"]


def run_cloc(root):
    """Run cloc over ``root`` and answer its Java code count."""
    command = [
        "cloc",
        "--json",
        "--quiet",
        # Without this cloc drops a file whose bytes repeat another file's, and this repository
        # keeps a few loader sources identical on purpose.
        "--skip-uniqueness",
        "--include-lang=Java",
        "--exclude-dir=" + ",".join(SKIP_DIRS),
        ".",
    ]
    result = subprocess.run(command, cwd=root, check=True, capture_output=True, text=True)
    return java_code_lines(result.stdout)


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
    java_code = run_cloc(args.repo)
    grug_code = grug_count(args.repo)
    write_badges(args.out, java_code, grug_code)
    print(f"cloc Java {java_code:,}; grug {grug_code:,}")


if __name__ == "__main__":
    main()
