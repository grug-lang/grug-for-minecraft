#!/usr/bin/env python3
"""Tests .github/scripts/mixin-sources.py: a config that names a mixin whose source is gone.

A deleted mixin whose name stays in a config costs a loader boot: the game applies the config and
raises MixinApplyError, which is what pull request #2077 hit on a1.1.2_01-ornithe before the
universal jar job, the only other check of this, had run (#2077).
"""

import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("mixin_sources", HERE / "mixin-sources.py")
mixin_sources = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(mixin_sources)

ROOT = HERE.parent.parent
PACKAGE = "net.grug.minecraft.ornithe.mixin"
CONFIG = "shared/ornithe/src/main/resources/grug.mixins.json"


class MixinSourcesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = Path(self.tmp.name)
        self.sources = self.repo / "shared/ornithe/src/main/java" / PACKAGE.replace(".", "/")
        self.sources.mkdir(parents=True)
        self.config = self.repo / CONFIG

    def write_config(self, data):
        self.config.parent.mkdir(parents=True, exist_ok=True)
        self.config.write_text(json.dumps(dict({"required": True, "package": PACKAGE}, **data)))

    def write_loader_config(self, loader, data):
        config = self.repo / f"loaders/{loader}/src/main/resources/grug.mixins.json"
        config.parent.mkdir(parents=True, exist_ok=True)
        config.write_text(json.dumps(dict({"required": True, "package": PACKAGE}, **data)))
        return config

    def test_a_named_mixin_with_a_source_is_fine(self):
        (self.sources / "Kept.java").write_text("")
        self.write_config({"client": ["Kept"]})
        self.assertEqual(mixin_sources.problems(self.repo), [])

    def test_a_named_mixin_without_a_source_is_reported(self):
        self.write_config({"client": ["Gone"]})
        self.assertEqual(
            mixin_sources.problems(self.repo),
            [f"{CONFIG} names Gone, which has no source file"],
        )

    def test_a_forge_config_lists_its_mixins_under_grug(self):
        (self.sources / "Kept.java").write_text("")
        self.write_config({"grug": {"mixins": ["Gone"], "server": ["Kept"]}})
        self.assertEqual(
            mixin_sources.problems(self.repo),
            [f"{CONFIG} names Gone, which has no source file"],
        )

    def test_a_config_that_does_not_parse_is_reported(self):
        self.config.parent.mkdir(parents=True, exist_ok=True)
        self.config.write_text("{")
        self.assertEqual(len(mixin_sources.problems(self.repo)), 1)

    def test_a_sibling_loaders_source_does_not_satisfy_a_config(self):
        # The a1 jar never compiles the b1.7.3 tree, so a class that exists only there boots the
        # a1 loader into a MixinApplyError even though the name has a source file in the repository.
        sibling = self.repo / "loaders/b1.7.3-ornithe/src/main/java" / PACKAGE.replace(".", "/")
        sibling.mkdir(parents=True)
        (sibling / "Kept.java").write_text("")
        self.write_loader_config("a1.1.2_01-ornithe", {"client": ["Kept"]})
        self.assertEqual(
            mixin_sources.problems(self.repo),
            [
                "loaders/a1.1.2_01-ornithe/src/main/resources/grug.mixins.json names Kept, which"
                " has no source file"
            ],
        )

    def test_a_shared_source_satisfies_a_loader_that_compiles_it(self):
        (self.sources / "Kept.java").write_text("")
        build = self.repo / "loaders/a1.1.2_01-ornithe/build.gradle"
        build.parent.mkdir(parents=True)
        build.write_text(
            "sourceSets {\n"
            "    main {\n"
            "        java {\n"
            "            srcDir '../../shared/ornithe/src/main/java'\n"
            "        }\n"
            "    }\n"
            "}\n"
        )
        self.write_loader_config("a1.1.2_01-ornithe", {"client": ["Kept"]})
        self.assertEqual(mixin_sources.problems(self.repo), [])

    def test_a_shared_source_does_not_satisfy_a_loader_that_does_not_compile_it(self):
        (self.sources / "Kept.java").write_text("")
        self.write_loader_config("1.20.6-forge", {"client": ["Kept"]})
        self.assertEqual(len(mixin_sources.problems(self.repo)), 1)

    def compile_shared_into(self, *loaders):
        for loader in loaders:
            build = self.repo / f"loaders/{loader}/build.gradle"
            build.parent.mkdir(parents=True, exist_ok=True)
            build.write_text("srcDir '../../shared/ornithe/src/main/java'\n")

    def test_a_shared_config_needs_the_class_for_every_loader_that_compiles_it(self):
        # Both Ornithe loaders include the shared config, so a class that only one of them has
        # boots the other into a MixinApplyError.
        self.compile_shared_into("a1.1.2_01-ornithe", "b1.7.3-ornithe")
        own = self.repo / "loaders/a1.1.2_01-ornithe/src/main/java" / PACKAGE.replace(".", "/")
        own.mkdir(parents=True)
        (own / "Kept.java").write_text("")
        self.write_config({"client": ["Kept"]})
        self.assertEqual(
            mixin_sources.problems(self.repo),
            [f"{CONFIG} names Kept, which has no source file"],
        )

    def test_a_shared_source_satisfies_a_shared_config_for_every_loader(self):
        self.compile_shared_into("a1.1.2_01-ornithe", "b1.7.3-ornithe")
        (self.sources / "Kept.java").write_text("")
        self.write_config({"client": ["Kept"]})
        self.assertEqual(mixin_sources.problems(self.repo), [])

    def test_the_committed_tree_has_no_dangling_mixin(self):
        self.assertEqual(mixin_sources.problems(ROOT), [])


if __name__ == "__main__":
    unittest.main()
