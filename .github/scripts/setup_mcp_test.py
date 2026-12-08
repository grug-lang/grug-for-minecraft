#!/usr/bin/env python3
"""Tests setup_mcp.py: the SRG to MCP map keeps the deobfuscated descriptor and every overload,
and a download retries a short body instead of failing the job."""

import importlib.util
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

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


class FakeResponse:
    """The context manager urlopen returns, serving one body once.

    A host can answer 200 with a body shorter than the artifact, an error page or a truncated
    transfer, which no exception marks. That is the answer the Forge maven gave a dedicated leg on
    2026-12-08 (#3086).
    """

    def __init__(self, body: bytes) -> None:
        self.body = body
        self.served = False

    def read(self, size: int = -1) -> bytes:
        if self.served:
            return b""
        self.served = True
        return self.body

    def __enter__(self) -> "FakeResponse":
        return self

    def __exit__(self, *exc: object) -> None:
        return None


class DownloadTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.destination = Path(self.tmp.name) / "artifact.jar"

    def test_a_short_body_is_retried_like_a_refusal(self):
        responses = [FakeResponse(b"x" * 3), FakeResponse(b"y" * 12)]
        opener = mock.patch.object(setup_mcp.urllib.request, "urlopen", side_effect=responses)
        with opener as urlopen, mock.patch.object(setup_mcp.time, "sleep"):
            setup_mcp.download("https://example.invalid/a.jar", self.destination, minimum=10)
        self.assertEqual(urlopen.call_count, 2)
        self.assertEqual(self.destination.read_bytes(), b"y" * 12)
        self.assertFalse(self.destination.with_suffix(".jar.part").exists())

    def test_only_short_bodies_fail_after_every_attempt(self):
        responses = [FakeResponse(b"x" * 3) for _ in range(setup_mcp.DOWNLOAD_ATTEMPTS)]
        opener = mock.patch.object(setup_mcp.urllib.request, "urlopen", side_effect=responses)
        with opener as urlopen, mock.patch.object(setup_mcp.time, "sleep"):
            with self.assertRaises(SystemExit) as raised:
                setup_mcp.download("https://example.invalid/a.jar", self.destination, minimum=10)
        self.assertEqual(urlopen.call_count, setup_mcp.DOWNLOAD_ATTEMPTS)
        self.assertIn("which is too small to be the artifact", str(raised.exception))
        self.assertFalse(self.destination.exists())
        self.assertFalse(self.destination.with_suffix(".jar.part").exists())


if __name__ == "__main__":
    unittest.main()
