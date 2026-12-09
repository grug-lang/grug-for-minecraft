#!/usr/bin/env python3
"""Print the pids a failed game leg should dump, from ``jcmd -l`` on stdin.

    jcmd -l | jvm-pids.py

A red leg that leaves no stack of the process that went quiet cannot be diagnosed, so a failing
run of run-multiplayer.sh and run-loader.sh dumps every JVM of the leg before it kills the games
(#3143).

``jcmd -l`` names each JVM by its main class, which is why it is the source rather than ``pgrep -f``.
A pattern handed to ``pgrep -f`` is itself part of the ``pgrep`` command line, so ``timeout 10 pgrep
-f <pattern>`` matches its own wrapper and dumps a pid that is not a JVM, which is what
run-multiplayer.sh did for every failing leg (#3143). A pattern naming the server's main class
(``KnotServer``) also never matched the joined client's (``KnotClient``), and the joined client is
the process that goes quiet on a dedicated leg (#3138).

Gradle's own JVMs are left out: the daemon, the wrapper, the launcher and the worker outlive or
surround the game, and their stacks are noise in the file a reader looks at to find the game.
"""

from __future__ import annotations

import sys

# The main class or jar name `jcmd -l` prints for a JVM that is Gradle's own.
GRADLE = (
    "JCmd",
    "GradleDaemon",
    "GradleMain",
    "GradleWrapperMain",
    "GradleWorkerMain",
    "gradle-launcher",
    "gradle-wrapper",
)


def pids(listing: str) -> list[str]:
    """The pids in a ``jcmd -l`` listing, in the order it gives them."""
    found = []
    for line in listing.splitlines():
        fields = line.split()
        # A pid and the main class or jar that JVM runs; jcmd prints both or neither.
        if len(fields) < 2 or not fields[0].isdigit():
            continue
        # Only the main class or jar says which JVM this is. The rest of the line is that JVM's own
        # arguments, and a game launched through Gradle carries Gradle's cache paths on its command
        # line, so scanning the whole line skipped the game itself (#3143).
        if any(name in fields[1] for name in GRADLE):
            continue
        found.append(fields[0])
    return found


def main() -> int:
    for pid in pids(sys.stdin.read()):
        print(pid)
    return 0


if __name__ == "__main__":
    sys.exit(main())
