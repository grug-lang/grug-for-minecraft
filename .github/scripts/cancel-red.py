#!/usr/bin/env python3
"""Cancel a proof dispatch of build.yml from the job that failed (#1343, #2052).

    cancel-red.py --own-job <job-id> [--run-id <id>] [--repo-slug <owner/repo>]

A dispatch with `base` or `mods` is a proof: one red leg already decides the answer, and the legs
that go green after it cost most of a red dispatch's runner minutes. The workflow runs this as the
last step of every job whose failure should cancel, under `if: failure()` and only for such a
dispatch whose ref is not `main`, so the cancel comes from the runner that failed and holds no
runner of its own. A job that the cancel itself cancels never reaches its `if: failure()` steps, so
a cancelled sibling never triggers a cancel and only a genuine failure does.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import time

# The exemptions of #1343, by job id. A smoke or a layer job is not a test of what a proof changes,
# and a NeoForge smoke hang (#1335) cancelled the #1068 proof 43766892846 before its dedicated legs
# reported. The Windows boot jobs (the `windows` and `windows-installed` jobs, which show as
# `<loader> (Windows)` and `<loader> installed (Windows)`) fetch the Forge userdev and Maven Central
# on a runner that often answers 429 or fails to resolve it (#1385, runs 43929769694 and
# 43918504625), and one such flake discarded the other legs. They stay red in the run when they
# fail, they only do not cancel it; `native-windows` (`adapter.dll (Windows)`) is a compile of this
# repository's code and still cancels.
EXEMPT_JOBS = frozenset({"layer", "smoketest", "smoke", "windows", "windows-installed"})


def cancels(job_id: str) -> bool:
    """Whether a failure of this job cancels the run: every job the exemptions do not name."""
    return job_id not in EXEMPT_JOBS


def cancel(slug: str, run_id: str, attempts: int = 3, delay: float = 5.0) -> bool:
    """Ask the API to cancel the run, retrying a transient answer so a 502 cannot leave it running."""
    for attempt in range(1, attempts + 1):
        try:
            subprocess.run(
                ["gh", "api", "-X", "POST", f"repos/{slug}/actions/runs/{run_id}/cancel"],
                check=True,
                capture_output=True,
                text=True,
            )
            return True
        except subprocess.CalledProcessError as e:
            error = (e.stderr or "").strip()
            code = int(m.group(1)) if (m := re.search(r"HTTP (\d{3})", error)) else 0
            # 404 and 409 say the run has already ended or is ending, which is the expected race
            # with another failing job's step and not an error to retry.
            if code in (404, 409):
                print(f"cancel-red: the run was already ending ({error})")
                return True
            print(f"cancel-red: attempt {attempt} of {attempts} did not cancel the run: {error}")
            if attempt < attempts:
                time.sleep(delay)
    return False


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--own-job", required=True, help="the job id whose step failed")
    ap.add_argument("--run-id", default=os.environ.get("GITHUB_RUN_ID", ""))
    ap.add_argument(
        "--repo-slug",
        default=os.environ.get("GITHUB_REPOSITORY", "grug-lang/grug-for-minecraft"),
    )
    args = ap.parse_args()
    if not cancels(args.own_job):
        print(f"cancel-red: '{args.own_job}' is exempt, so this run is left to finish")
        return 0
    print(f"cancel-red: '{args.own_job}' failed, so this proof dispatch is cancelled")
    if not cancel(args.repo_slug, args.run_id):
        print("cancel-red: the run is still not cancelled")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
