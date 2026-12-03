#!/usr/bin/env python3
"""Tests the launch command launcher.sh builds, against a fake portablemc.

#2114: a1.1.2_01 and b1.7.3 installed games drew the first-person arm from a blank white texture
where the development client drew the game's own char.png. The client asks the skin service for
http://www.minecraft.net/skin/<name>.png, which has been dead for years, and falls back to char.png
when the request fails. PortableMC's legacy proxy fix, on by default for alpha, beta and releases up
to 1.5, answers that request through betacraft.uk with a placeholder skin instead, so the installed
game drew the placeholder. The launch must refuse the proxy, which keeps it on the same fallback as
the development client the golden was accepted from.
"""

import os
import subprocess
import tempfile
import unittest
from pathlib import Path

LAUNCHER = Path(__file__).resolve().parent / "launcher.sh"


class LauncherTest(unittest.TestCase):
    def start(self, **env):
        with tempfile.TemporaryDirectory() as tmp:
            cache = Path(tmp) / "cache"
            bin_dir = cache / "portablemc-5.0.6" / "bin"
            bin_dir.mkdir(parents=True)
            fake = bin_dir / "portablemc"
            fake.write_text('#!/usr/bin/env bash\nprintf "%s\\n" "$@"\n')
            fake.chmod(0o755)
            game = Path(tmp) / "game"
            game.mkdir()
            environment = {
                "PATH": os.environ["PATH"],
                "GRUG_PRODUCTION_CACHE": str(cache),
                "GAME_DIR": str(game),
                **env,
            }
            result = subprocess.run(
                ["bash", "-c", 'source "$1"; start', "bash", str(LAUNCHER)],
                env=environment,
                capture_output=True,
                text=True,
            )
            self.assertEqual(result.returncode, 0, result.stderr)
            return result.stdout.splitlines()

    def test_the_launch_refuses_portablemcs_legacy_skin_proxy(self):
        args = self.start()
        self.assertIn("--no-fix-legacy-proxy", args)
        # PortableMC takes this option on its `start` subcommand only, so a launch that put it
        # before `start` would be refused by the real launcher and never reach the game.
        self.assertLess(args.index("start"), args.index("--no-fix-legacy-proxy"))

    def test_the_launch_signs_in_with_the_username_the_caller_chose(self):
        args = self.start(GRUG_LAUNCH_USERNAME="Dev")
        self.assertEqual(args[args.index("-u") + 1], "Dev")


if __name__ == "__main__":
    unittest.main()
