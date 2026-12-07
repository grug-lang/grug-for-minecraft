#!/usr/bin/env python3
"""Choose the loaders whose ``layer`` job runs, as build.yml's layer matrix (#169).

    layer-selection.py <event> <matrix-json> <dedicated-loaders-json> [<installed-matrix-json>]
                       [<coexistence>]

prints a JSON list. A push, a dispatch and the schedule build the layer of every loader, which the
universal jar assembles, so they answer the whole loader matrix. A pull request assembles no jar,
and the only thing it needs a layer for is the dedicated-server exec data of an Ornithe loader:
combine-coverage.py analyses that loader's server classes from its ``layer-<loader>`` artifact and
refuses exec data without one. So a pull request answers the Ornithe loaders (the ones in
``combine-coverage.ORNITHE_LOADERS``) whose dedicated leg runs, and no other loader: a loader whose
leg did not run uploads no server exec, takes the carried-over data of the base run instead (#1602),
which needs no layer jar, and costs no job. An empty list becomes a skipped job in build.yml.

A pull request whose installed matrix is not empty also answers the whole loader matrix, whatever its
dedicated legs are: the universal jar it runs is checked against every ``loaders/`` directory, so it
needs one layer per loader, and the installed jobs of the captured loaders launch it (#2118).

A pull request the ``coexistence`` trigger selects (#2403) answers 1.20.6-forge's layer as well: that
leg assembles its own one-layer universal jar from core's release jar and this loader's layer, since
``universal_jar.py check`` refuses a jar without a layer for every loader and the leg never runs the
check. It is the only layer that leg can use, and the Ornithe layers its dedicated legs need stay.
"""

from __future__ import annotations

import json
import sys

# The loaders combine-coverage.py analyses from a layer jar (its ORNITHE_LOADERS).
LAYER_SERVER_LOADERS = ("a1.1.2_01-ornithe", "b1.7.3-ornithe")
# The loader the installed-beside-JEI leg installs, whose layer its own jar needs (#2403).
COEXISTENCE_LOADER = "1.20.6-forge"


def select(event: str, matrix: list[str], dedicated: list[str], installed=None, coexistence=False):
    if event != "pull_request":
        return matrix
    # The installed jar is the one a player installs, and universal_jar.py's check refuses it
    # without a layer for every loaders/ directory, so a pull request that runs one builds them all.
    if installed:
        return matrix
    chosen = {loader for loader in matrix if loader in dedicated and loader in LAYER_SERVER_LOADERS}
    if coexistence:
        chosen.add(COEXISTENCE_LOADER)
    return [loader for loader in matrix if loader in chosen]


def main(argv: list[str]) -> int:
    if len(argv) not in (4, 5, 6):
        print(__doc__, file=sys.stderr)
        return 2
    installed = json.loads(argv[4]) if len(argv) >= 5 else []
    coexistence = len(argv) == 6 and argv[5] == "true"
    chosen = select(argv[1], json.loads(argv[2]), json.loads(argv[3]), installed, coexistence)
    print(json.dumps(chosen))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
