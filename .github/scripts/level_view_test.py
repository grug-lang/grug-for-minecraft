#!/usr/bin/env python3
"""Every loader whose joined client takes captures levels its player's walk bob (#3216).

A joined client's player has walked, so its view bob decays from a small nonzero amount that draws a
texel edge a pixel apart from one capture to the next, while a client-only run, which the goldens
come from, bobs by exactly zero. Only the multiplayer job launches a joined client and the flip is
intermittent, so the loader sources are read instead.
"""

import re
import unittest
from pathlib import Path

LOADERS = Path(__file__).resolve().parent.parent.parent / "loaders"

# The current and previous bob of each game version, under that loader's mappings.
BOB_FIELDS = {
    "1.2.5-forge": ("cameraYaw", "prevCameraYaw"),
    "1.20.6-forge": ("bob", "oBob"),
    "1.7.10-forge": ("cameraYaw", "prevCameraYaw"),
    "a1.1.2_01-ornithe": ("bob", "lastBob"),
    "b1.7.3-ornithe": ("bob", "lastBob"),
    "b1.7.3-stationapi": ("stepBobbingAmount", "prevStepBobbingAmount"),
}


class LevelViewTest(unittest.TestCase):
    def test_the_level_tick_tail_zeroes_the_walk_bob(self):
        for loader, fields in BOB_FIELDS.items():
            with self.subTest(loader=loader):
                bodies = []
                for source in sorted((LOADERS / loader / "src").rglob("*.java")):
                    bodies += re.findall(
                        r"GrugTestPlayerPin\.levelsTilt\(.*?\n    \}\n",
                        source.read_text(),
                        re.DOTALL,
                    )
                self.assertEqual(1, len(bodies), "one method levels the held player's view")
                for field in fields:
                    self.assertRegex(bodies[0], rf"\bplayer\.{field} = 0\.0F;")


if __name__ == "__main__":
    unittest.main()
