#!/usr/bin/env python3
"""Tests setup_mcp.py: the SRG to MCP map keeps the deobfuscated descriptor and every overload."""

import importlib.util
import tempfile
import unittest
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPT = HERE.parent.parent / "loaders" / "1.7.10-forge" / "tools" / "setup_mcp.py"
SPEC = importlib.util.spec_from_file_location("setup_mcp", SCRIPT)
setup_mcp = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(setup_mcp)

# A hand-written deobfuscation text in the userdev jar's format: an obfuscated owner and name, the
# obfuscated descriptor, the SRG owner and name, and the deobfuscated descriptor. The first MD line
# names a class in its descriptor, so its two descriptors differ, and its second MD line shares the
# SRG name with the first while carrying another descriptor, which is one overload pair.
DEOBFUSCATION = """\
FD: aaa/b net/minecraft/pkg/Class/field_1
MD: aaa/c (Lzzz;)V net/minecraft/pkg/Class/func_1 (Lnet/minecraft/pkg/Other;)V
MD: bbb/d (I)V net/minecraft/pkg/Class/func_1 (I)V
"""

FIELDS_CSV = "searge,name,side,desc\nfield_1,someField,0,\n"
METHODS_CSV = "searge,name,side,desc\nfunc_1,doThing,0,\n"

# The map the tool emits: both overloads, each side carrying the deobfuscated descriptor.
SRG_TO_MCP = """\
FD: net/minecraft/pkg/Class/field_1 net/minecraft/pkg/Class/someField
MD: net/minecraft/pkg/Class/func_1 (Lnet/minecraft/pkg/Other;)V net/minecraft/pkg/Class/doThing (Lnet/minecraft/pkg/Other;)V
MD: net/minecraft/pkg/Class/func_1 (I)V net/minecraft/pkg/Class/doThing (I)V
"""

# The map a mod jar is reobfuscated with, which is exactly the one above with its two halves swapped.
MCP_TO_SRG = """\
FD: net/minecraft/pkg/Class/someField net/minecraft/pkg/Class/field_1
MD: net/minecraft/pkg/Class/doThing (Lnet/minecraft/pkg/Other;)V net/minecraft/pkg/Class/func_1 (Lnet/minecraft/pkg/Other;)V
MD: net/minecraft/pkg/Class/doThing (I)V net/minecraft/pkg/Class/func_1 (I)V
"""


class SetupMcpTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.mcp_zip = Path(self.tmp.name) / "mcp_stable.zip"
        with zipfile.ZipFile(self.mcp_zip, "w") as archive:
            archive.writestr("fields.csv", FIELDS_CSV)
            archive.writestr("methods.csv", METHODS_CSV)

    def test_srg_to_mcp_keeps_every_overload_with_the_deobfuscated_descriptor(self):
        srg_to_mcp = setup_mcp.mcp_srg(DEOBFUSCATION.encode(), self.mcp_zip).decode()
        self.assertEqual(srg_to_mcp, SRG_TO_MCP)

    def test_reobf_srg_is_the_exact_inverse(self):
        srg_to_mcp = setup_mcp.mcp_srg(DEOBFUSCATION.encode(), self.mcp_zip)
        self.assertEqual(setup_mcp.reobf_srg(srg_to_mcp).decode(), MCP_TO_SRG)
        # reobf_srg swaps the two halves of a line, so applying it twice gives the map back.
        self.assertEqual(setup_mcp.reobf_srg(setup_mcp.reobf_srg(srg_to_mcp)), srg_to_mcp)


if __name__ == "__main__":
    unittest.main()
