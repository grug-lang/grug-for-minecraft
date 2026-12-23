#!/usr/bin/env python3
"""Tests .github/smoketest/fetch-commit.sh: a full clone stays full, a shallow one stays shallow (#3163)."""

import subprocess
import tempfile
import unittest
from pathlib import Path

SMOKETEST = Path(__file__).resolve().parent.parent / "smoketest"
SCRIPT = SMOKETEST / "fetch-commit.sh"


def git(path: Path, *args: str) -> str:
    """One git command in path, which must succeed, as its stdout."""
    done = subprocess.run(
        ["git", "-C", str(path), *args], capture_output=True, check=True, text=True
    )
    return done.stdout.strip()


class FetchCommitTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.origin = self.root / "origin"
        subprocess.run(["git", "init", "-q", "-b", "main", str(self.origin)], check=True)
        git(self.origin, "config", "user.email", "t@example.com")
        git(self.origin, "config", "user.name", "t")
        git(self.origin, "config", "commit.gpgsign", "false")
        self.commit("first")

    def commit(self, message: str) -> str:
        git(self.origin, "commit", "-q", "--allow-empty", "-m", message)
        return git(self.origin, "rev-parse", "HEAD")

    def clone(self, *args: str) -> Path:
        """A clone made before origin gains two more commits."""
        path = self.root / "clone"
        subprocess.run(["git", "clone", "-q", *args, self.origin.as_uri(), str(path)], check=True)
        return path

    def fetch(self, clone: Path) -> str:
        """Fetch the second of two new commits and return it."""
        self.commit("second")
        sha = self.commit("third")
        subprocess.run([str(SCRIPT), str(clone), sha], check=True)
        return sha

    def test_a_full_clone_stays_full(self):
        clone = self.clone()
        sha = self.fetch(clone)
        self.assertEqual(git(clone, "rev-parse", "--is-shallow-repository"), "false")
        self.assertEqual(git(clone, "rev-list", "--count", sha), "3")

    def test_a_shallow_clone_fetches_one_commit(self):
        clone = self.clone("--depth=1")
        sha = self.fetch(clone)
        self.assertEqual(git(clone, "rev-list", "--count", sha), "1")

    def test_the_smoketest_fetches_only_through_the_script(self):
        text = (SMOKETEST / "run.sh").read_text()
        self.assertNotRegex(text, r"git\b[^\n]*\bfetch\b")


if __name__ == "__main__":
    unittest.main()
