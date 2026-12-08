#!/usr/bin/env python3
"""Prepare the 1.7.10 development jars this loader compiles against (#2438).

    tools/setup_mcp.py --out mcp1710 --minecraft 1.7.10 --forge 10.13.4.1448 --mcp 12-1.7.10

1.7.10 predates the ForgeGradle that runs on modern Gradle, so the loader uses the same route as
the 1.2.5 loader: talk to MCP directly and keep every version pinned.

The game's jar is obfuscated with Notch's names and Forge's universal jar is distributed in that
same namespace with SRG member names, while a mod is written against MCP names. So the pipeline is:

  1. download the client and server jars, the Forge installer and userdev jars, mcp_stable and
     SpecialSource;
  2. decompress the userdev jar's deobfuscation data into an obfuscated -> SRG mapping;
  3. build the SRG -> MCP mapping from mcp_stable's fields.csv and methods.csv;
  4. remap the client jar and the universal jar in two passes, obfuscated -> SRG -> MCP;
  5. write minecraft-dev.jar and forge-dev.jar, which compileJava puts on its classpath;
  6. write their class hierarchy, which the layer's reobfuscation climbs to rename an inherited
     member.

Two passes are required: SpecialSource resolves a member mapping by the owner it sees in the jar,
so a class rename and a member rename in one pass leave the members at their SRG names.

The hierarchy is the second pass's other half. A mod's bytecode names a member with the class the
compiler saw, and that is often a subclass: `EntityPlayer.posX` is declared on `Entity`, so the
mapping only holds `Entity/posX`, and a remap that looks the owner up alone leaves the reference at
its MCP name, which the game then fails to find. `inheritance.txt` lists every class's superclass
and interfaces, and SpecialSource climbs it before giving up on a member.

Everything is cached in --out, so a later build only re-downloads a file that is missing or too
small, and Gradle skips the whole task while its declared inputs and outputs are unchanged.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import io
import lzma
import struct
import subprocess
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

# The client jar of 1.7.10 as Mojang serves it, with the SHA-1 its version file names, so a
# corrupted download fails here instead of as a strange compile error.
CLIENT_URL = (
    "https://launcher.mojang.com/v1/objects/e80d9b3bf5085002218d4be59e668bac718abbc6/client.jar"
)
CLIENT_SHA1 = "e80d9b3bf5085002218d4be59e668bac718abbc6"
# The 1.7.10 dedicated server jar, from the same version file. The client and server jars share one
# obfuscation, so the layer needs no second remapping: FML's runtime deobfuscator renames both.
SERVER_URL = (
    "https://launcher.mojang.com/v1/objects/952438ac4e01b4d115c5fc38f891710c4941df29/server.jar"
)
SERVER_SHA1 = "952438ac4e01b4d115c5fc38f891710c4941df29"
FORGE_MAVEN = "https://maven.minecraftforge.net"
# Maven Central's mirror, which the Gradle build already asks before Central for the groups it
# knows (#1453): a 429 from Central on a shared runner IP failed one installed run (#2438).
SPECIAL_SOURCE_URL = (
    "https://maven-central.storage-download.googleapis.com/maven2/"
    "net/md-5/SpecialSource/1.11.4/SpecialSource-1.11.4-shaded.jar"
)
# A shared runner IP draws 429s and transient 5xx from every artifact host, and the installed leg's
# launch has only one chance at this download, so a transient refusal is retried rather than failing
# the job. A permanent answer (404, a bad checksum) still fails at once.
DOWNLOAD_ATTEMPTS = 4
RETRYABLE_STATUS = {429, 500, 502, 503, 504}


def log(message: str) -> None:
    print(f"==> {message}", flush=True)


def download(url: str, destination: Path, minimum: int, sha1: str | None = None) -> Path:
    """Fetch url into destination unless a plausible copy is already there.

    A partial or HTML error page is smaller than every artifact this downloads, so the size check
    is what turns a broken download into a clear error rather than a zip error later. A host can
    answer 200 with such a body, which no exception marks, so a short body is retried like a
    refusal rather than failing the job: one 64 KB answer from the Forge maven cost a whole
    dedicated leg on 2026-12-08 (#3086).
    """
    if destination.exists() and destination.stat().st_size >= minimum:
        if sha1 is None or sha1_of(destination) == sha1:
            return destination
    destination.parent.mkdir(parents=True, exist_ok=True)
    log(f"Downloading {url}")
    partial = destination.with_suffix(destination.suffix + ".part")
    request = urllib.request.Request(url, headers={"User-Agent": "grug-loader-build/1.0"})
    for attempt in range(1, DOWNLOAD_ATTEMPTS + 1):
        try:
            with (
                urllib.request.urlopen(request, timeout=120) as response,
                partial.open("wb") as out,
            ):
                while True:
                    chunk = response.read(1 << 20)
                    if not chunk:
                        break
                    out.write(chunk)
        except urllib.error.HTTPError as error:
            if error.code not in RETRYABLE_STATUS or attempt == DOWNLOAD_ATTEMPTS:
                raise SystemExit(f"{url} answered {error.code}: {error.reason}") from error
            reason = f"HTTP {error.code}"
        except (urllib.error.URLError, TimeoutError, ConnectionError) as error:
            if attempt == DOWNLOAD_ATTEMPTS:
                raise SystemExit(f"{url} could not be read: {error}") from error
            reason = str(error)
        else:
            size = partial.stat().st_size
            if size >= minimum:
                break
            if attempt == DOWNLOAD_ATTEMPTS:
                partial.unlink(missing_ok=True)
                raise SystemExit(
                    f"{url} returned {size} bytes, which is too small to be the artifact"
                )
            reason = f"a {size} byte body"
        partial.unlink(missing_ok=True)
        delay = 5 * attempt
        log(
            f"{url} failed ({reason}); retrying in {delay}s (attempt {attempt} of {DOWNLOAD_ATTEMPTS})"
        )
        time.sleep(delay)
    if sha1 is not None and sha1_of(partial) != sha1:
        partial.unlink()
        raise SystemExit(f"{url} does not have the expected SHA-1")
    partial.replace(destination)
    return destination


def sha1_of(path: Path) -> str:
    digest = hashlib.sha1()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def deobfuscation_srg(userdev: Path) -> bytes:
    """The obfuscated -> SRG mapping the userdev jar carries."""
    with zipfile.ZipFile(userdev) as archive:
        names = [
            name for name in archive.namelist() if name.endswith("deobfuscation_data-1.7.10.lzma")
        ]
        if len(names) != 1:
            raise SystemExit(f"{userdev.name} holds {len(names)} deobfuscation data files, not one")
        return lzma.decompress(archive.read(names[0]), format=lzma.FORMAT_ALONE)


def mcp_srg(deobfuscation: bytes, mcp_zip: Path) -> bytes:
    """The SRG -> MCP mapping, from mcp_stable's fields.csv and methods.csv.

    The mapping is a rename of the members only: 1.7.10's SRG class names are already the MCP ones.
    """
    with zipfile.ZipFile(mcp_zip) as archive:
        names = set(archive.namelist())
        fields = read_csv(archive.read("fields.csv"), names, "fields.csv")
        methods = read_csv(archive.read("methods.csv"), names, "methods.csv")
    out = io.StringIO()
    seen = set()
    for line in deobfuscation.decode("utf-8").splitlines():
        parts = line.split(" ")
        if parts[0] == "FD:" and len(parts) == 3:
            _, _, destination = parts
            owner, name = destination.rsplit("/", 1)
            renamed = fields.get(name)
            if renamed is None:
                continue
            key = ("F", owner, name, renamed)
            if key in seen:
                continue
            seen.add(key)
            out.write(f"FD: {owner}/{name} {owner}/{renamed}\n")
        elif parts[0] == "MD:" and len(parts) == 5:
            # The deobfuscated descriptor is the one both sides carry: the obfuscated one names
            # classes by their Notch names, which nothing on the MCP side resolves. reobf_srg then
            # inverts it correctly, since the map's two descriptors are equal.
            destination = parts[3]
            descriptor = parts[4]
            owner, name = destination.rsplit("/", 1)
            renamed = methods.get(name)
            if renamed is None:
                continue
            # methods.csv gives an SRG name one MCP name however many descriptors it carries, so the
            # descriptor is part of the key or every overload beyond the first is dropped.
            key = ("M", owner, name, descriptor, renamed)
            if key in seen:
                continue
            seen.add(key)
            out.write(f"MD: {owner}/{name} {descriptor} {owner}/{renamed} {descriptor}\n")
    return out.getvalue().encode()


def reobf_srg(mcp: bytes) -> bytes:
    """The MCP -> SRG mapping a mod jar is reobfuscated with.

    A mod compiled against the dev jars names members the way a player's MCP workspace does, and FML
    loads a jar that names them the way ForgeGradle's reobf task leaves them, which is SRG. So this
    is the mapping above, inverted: the descriptor disambiguates two SRG names that share an MCP
    one, so only a member with an identical signature can collide, which is the same member.
    """
    out = io.StringIO()
    for line in mcp.decode("utf-8").splitlines():
        parts = line.split(" ")
        if parts[0] == "FD:" and len(parts) == 3:
            out.write(f"FD: {parts[2]} {parts[1]}\n")
        elif parts[0] == "MD:" and len(parts) == 5:
            out.write(f"MD: {parts[3]} {parts[2]} {parts[1]} {parts[4]}\n")
        else:
            raise SystemExit(f"the SRG to MCP mapping has an unexpected line: {line}")
    return out.getvalue().encode()


def write_inheritance(jars: list[Path], destination: Path) -> set[str]:
    """Write the class hierarchy SpecialSource climbs to rename an inherited member.

    `InheritanceMap` reads one `child parent ...` line per class, and a member reference whose owner
    is a subclass is mapped through the class that declares it. Both dev jars are read: Forge's
    classes extend Minecraft's, and a mod may name a member on either. The names are also returned,
    because the reobfuscation's mapping needs an identity entry for each of them.
    """
    lines: list[str] = []
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            for name in archive.namelist():
                if not name.endswith(".class"):
                    continue
                child, parents = class_parents(archive.read(name))
                if parents:
                    lines.append(" ".join([child, *parents]))
    lines.sort()
    destination.write_text("\n".join(lines) + "\n")
    return {name for line in lines for name in line.split()}


def class_parents(data: bytes) -> tuple[str, list[str]]:
    """A class file's binary name and the binary names of its superclass and interfaces."""
    magic, _minor, _major, pool_count = struct.unpack_from(">IHHH", data)
    if magic != 0xCAFEBABE:
        raise SystemExit("a dev jar holds something that is not a class file")
    utf8: dict[int, str] = {}
    class_names: dict[int, int] = {}
    offset = 10
    index = 1
    while index < pool_count:
        tag = data[offset]
        offset += 1
        if tag == 1:
            (length,) = struct.unpack_from(">H", data, offset)
            offset += 2
            utf8[index] = data[offset : offset + length].decode("utf-8", "replace")
            offset += length
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            offset += 4
        elif tag == 7:
            (class_names[index],) = struct.unpack_from(">H", data, offset)
            offset += 2
        elif tag in (8, 16, 19, 20):
            offset += 2
        elif tag == 15:
            offset += 3
        elif tag in (5, 6):
            offset += 8
            index += 1
        else:
            raise SystemExit(f"a class file has constant pool tag {tag}")
        index += 1
    offset += 2
    (this_class,) = struct.unpack_from(">H", data, offset)
    offset += 2
    (super_class,) = struct.unpack_from(">H", data, offset)
    offset += 2
    (interface_count,) = struct.unpack_from(">H", data, offset)
    offset += 2
    parents = []
    if super_class:
        parents.append(utf8[class_names[super_class]])
    for position in range(interface_count):
        (interface,) = struct.unpack_from(">H", data, offset + 2 * position)
        parents.append(utf8[class_names[interface]])
    return utf8[class_names[this_class]], parents


def read_csv(data: bytes, names: set[str], name: str) -> dict[str, str]:
    if name not in names:
        raise SystemExit(f"the MCP archive has no {name}")
    rows = csv.reader(io.StringIO(data.decode("utf-8")))
    header = next(rows)
    try:
        srg = header.index("searge")
        named = header.index("name")
    except ValueError as error:
        raise SystemExit(f"{name} does not have the searge and name columns") from error
    mapping = {}
    for row in rows:
        if len(row) > max(srg, named) and row[named]:
            mapping[row[srg]] = row[named]
    return mapping


def remap(java: str, special_source: Path, mapping: Path, source: Path, destination: Path) -> None:
    log(f"Remapping {source.name} to {destination.name}")
    subprocess.run(
        [
            java,
            "-jar",
            str(special_source),
            "--in-jar",
            str(source),
            "--out-jar",
            str(destination),
            "--srg-in",
            str(mapping),
        ],
        check=True,
    )


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--minecraft", default="1.7.10")
    parser.add_argument("--forge", default="10.13.4.1448")
    parser.add_argument("--mcp", default="12-1.7.10")
    parser.add_argument("--java", default="java")
    args = parser.parse_args(argv)

    out = args.out.resolve()
    downloads = out / "downloads"
    out.mkdir(parents=True, exist_ok=True)

    versioned = f"{args.minecraft}-{args.forge}-{args.minecraft}"
    forge_base = f"{FORGE_MAVEN}/net/minecraftforge/forge/{versioned}/forge-{versioned}"
    client = download(
        CLIENT_URL, downloads / f"client-{args.minecraft}.jar", 4_000_000, CLIENT_SHA1
    )
    download(SERVER_URL, downloads / f"server-{args.minecraft}.jar", 8_000_000, SERVER_SHA1)
    installer = download(
        f"{forge_base}-installer.jar", downloads / f"forge-{versioned}-installer.jar", 2_000_000
    )
    userdev = download(
        f"{forge_base}-userdev.jar", downloads / f"forge-{versioned}-userdev.jar", 1_000_000
    )
    mcp_zip = download(
        f"{FORGE_MAVEN}/de/oceanlabs/mcp/mcp_stable/{args.mcp}/mcp_stable-{args.mcp}.zip",
        downloads / f"mcp_stable-{args.mcp}.zip",
        100_000,
    )
    special_source = download(
        SPECIAL_SOURCE_URL, downloads / "SpecialSource-1.11.4-shaded.jar", 1_000_000
    )

    universal = downloads / f"forge-{versioned}-universal.jar"
    with zipfile.ZipFile(installer) as archive:
        universal_names = [name for name in archive.namelist() if name.endswith("-universal.jar")]
        if len(universal_names) != 1:
            raise SystemExit(
                f"{installer.name} holds {len(universal_names)} universal jars, not one"
            )
        universal.write_bytes(archive.read(universal_names[0]))

    deobfuscation = deobfuscation_srg(userdev)
    srg_file = out / "obfuscated-to-srg.srg"
    srg_file.write_bytes(deobfuscation)
    mcp_file = out / "srg-to-mcp.srg"
    mcp_file.write_bytes(mcp_srg(deobfuscation, mcp_zip))
    reobf_file = out / "mcp-to-srg.srg"
    reobf_file.write_bytes(reobf_srg(mcp_file.read_bytes()))
    log(
        f"{len(deobfuscation.splitlines())} obfuscated-to-SRG lines, {len(mcp_file.read_text().splitlines())} SRG-to-MCP lines"
    )

    remap(args.java, special_source, srg_file, client, out / "minecraft-srg.jar")
    remap(args.java, special_source, mcp_file, out / "minecraft-srg.jar", out / "minecraft-dev.jar")
    remap(args.java, special_source, srg_file, universal, out / "forge-srg.jar")
    remap(args.java, special_source, mcp_file, out / "forge-srg.jar", out / "forge-dev.jar")

    for jar, member in (
        (out / "minecraft-dev.jar", "net/minecraft/block/Block.class"),
        (out / "forge-dev.jar", "cpw/mods/fml/common/Mod.class"),
    ):
        with zipfile.ZipFile(jar) as archive:
            if member not in archive.namelist():
                raise SystemExit(
                    f"{jar.name} has no {member}, so the remap did not produce a dev jar"
                )
    # The intermediate jars are not needed once the dev jars exist, and two more 6 MB jars in each
    # restored build cache entry is waste.
    for intermediate in ("minecraft-srg.jar", "forge-srg.jar"):
        (out / intermediate).unlink(missing_ok=True)
    inheritance_names = write_inheritance(
        [out / "minecraft-dev.jar", out / "forge-dev.jar"], out / "inheritance.txt"
    )
    # The game's classes keep their MCP names, but SpecialSource's --read-inheritance maps every name
    # in that file through the mapping before it stores it, so the mapping needs an identity entry
    # for each one. An identity rename changes nothing the mod jar is remapped with.
    with reobf_file.open("ab") as mapping:
        for name in sorted(inheritance_names):
            mapping.write(f"CL: {name} {name}\n".encode())
    log("Wrote minecraft-dev.jar, forge-dev.jar and inheritance.txt")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
