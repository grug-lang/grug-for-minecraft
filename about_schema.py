#!/usr/bin/env python3
import json
import sys
from pathlib import Path

import jsonschema

# The loaders/ directory names mapped to the Minecraft version each is for, so a recreation entry
# cannot pin a loader and a Minecraft version that disagree. Every loader directory belongs here.
LOADER_MINECRAFT = {
    "1.12.2-forge": "1.12.2",
    "1.2.5-forge": "1.2.5",
    "1.7.10-forge": "1.7.10",
    "1.20.6-forge": "1.20.6",
    "a1.1.2_01-ornithe": "a1.1.2_01",
    "b1.7.3-ornithe": "b1.7.3",
    "b1.7.3-stationapi": "b1.7.3",
}

# The Java versions the loaders are tested on, so a recreation entry cannot quietly name another.
JAVA_VERSIONS = ("8", "17", "21")

# The fields that belong to the build a port recreates. The first derived_from entry is that build
# and the only one that may carry them; later entries are its own sources.
RECREATION_FIELDS = ("artifacts", "runtime", "install", "deviations", "platform_differences")

# The values of about.json's done key, in the order about_schema.json's enum lists them. Any value
# outside this tuple is the schema's to refuse, so done_errors stays silent about it.
DONE_VALUES = ("logic", "all")


def runtime_errors(
    runtime: dict, path: str = "/derived_from/0/runtime", loaders_dir: Path | None = None
) -> list:
    """The runtime rules that need the repository, not only the recreation entry.

    The loader has to be a real ``loaders/`` directory, and its Minecraft and Java versions have to
    be ones that loader actually targets, so a recreation entry cannot point at a runtime that
    cannot exist. ``path`` is the runtime object's json path, so the errors read as the file's.
    """
    errors = []
    if loaders_dir is None:
        loaders_dir = Path(__file__).resolve().parent / "loaders"

    loader = runtime.get("loader")
    if isinstance(loader, str):
        if not (loaders_dir / loader).is_dir():
            errors.append(
                (
                    f"{path}/loader",
                    f"{loader!r} is not a directory under {loaders_dir.name}/;"
                    " runtime.loader must name the loader directory the reference runs on.",
                )
            )
        elif loader not in LOADER_MINECRAFT:
            errors.append(
                (
                    f"{path}/loader",
                    f"{loader!r} has no Minecraft version in LOADER_MINECRAFT;"
                    " add the loader to that table so minecraft can be checked.",
                )
            )
        else:
            minecraft = runtime.get("minecraft")
            expected = LOADER_MINECRAFT[loader]
            if isinstance(minecraft, str) and minecraft != expected:
                errors.append(
                    (
                        f"{path}/minecraft",
                        f"minecraft is {minecraft!r} but loader {loader!r} is for {expected!r}.",
                    )
                )

    java = runtime.get("java")
    if isinstance(java, str) and java not in JAVA_VERSIONS:
        errors.append(
            (
                f"{path}/java",
                f"java is {java!r} but must be one of {', '.join(JAVA_VERSIONS)}.",
            )
        )

    return errors


def loaders_errors(about: dict, loaders_dir: Path | None = None) -> list:
    """The rules for the top-level loader set that jsonschema cannot express, as (path, message).

    An absent field means every loader, so a mod that runs everywhere says nothing. A declared set
    has to name real ``loaders/`` directories, since a name nothing can run selects no job, and has
    to contain the runtime's loader, since a port runs at least where its reference runs. The schema
    itself refuses an empty list and a non-string entry, so those are not repeated here.
    """
    errors = []
    if loaders_dir is None:
        loaders_dir = Path(__file__).resolve().parent / "loaders"

    declared = about.get("loaders")
    if not isinstance(declared, list):
        return errors

    for index, loader in enumerate(declared):
        if not isinstance(loader, str):
            continue
        if not (loaders_dir / loader).is_dir():
            errors.append(
                (
                    f"/loaders/{index}",
                    f"{loader!r} is not a directory under {loaders_dir.name}/; every declared"
                    " loader must name a loader directory, or no job can run it.",
                )
            )
        elif loader not in LOADER_MINECRAFT:
            errors.append(
                (
                    f"/loaders/{index}",
                    f"{loader!r} has no Minecraft version in LOADER_MINECRAFT;"
                    " add the loader to that table so the declared set is one the loaders know.",
                )
            )

    derived_from = about.get("derived_from")
    if isinstance(derived_from, list) and derived_from and isinstance(derived_from[0], dict):
        runtime = derived_from[0].get("runtime")
        loader = runtime.get("loader") if isinstance(runtime, dict) else None
        if isinstance(loader, str) and (loaders_dir / loader).is_dir() and loader not in declared:
            errors.append(
                (
                    "/loaders",
                    f"{loader!r}, the loader derived_from/0/runtime runs the reference on, is not in"
                    " the declared set; a port runs at least on the loader its reference runs on.",
                )
            )

    return errors


def done_errors(about: dict) -> list:
    """The done claim's rule that jsonschema cannot express, as (path, message).

    ``about_schema.json``'s enum already refuses every value but the two in ``DONE_VALUES``, so
    anything else returns here without a message rather than repeating that refusal, and never
    reaches the deviation check. A mod cannot claim either value while a deviation lists a gap,
    because that deviation is itself the statement that the mod is not finished. A platform
    difference is not a gap the port can close: the platform forbids reproducing the reference's
    behaviour, so it is allowed beside ``done`` and the list may stay after the port is finished.
    Only the first derived_from entry is read: a later entry that carries ``deviations`` (or any
    other recreation field) is already ``recreation_errors``' error, and one mistake reads better
    as one message.
    """
    done = about.get("done")
    if not isinstance(done, str) or done not in DONE_VALUES:
        return []

    derived_from = about.get("derived_from")
    if not isinstance(derived_from, list) or not derived_from:
        return []
    entry = derived_from[0]
    if isinstance(entry, dict) and entry.get("deviations"):
        return [
            (
                "/done",
                f"done is {done} while derived_from/0/deviations lists a gap; a deviation is a gap"
                " that is still open, so the deviations key goes first.",
            )
        ]
    return []


def recreation_errors(derived_from) -> list:
    """The recreation rules jsonschema cannot express, over the derived_from array.

    The first entry is the build this port recreates, and the only one that may carry the recreation
    fields; later entries are that build's own sources. Returns (json_path, message) pairs, matching
    how the schema errors are reported.
    """
    errors = []
    if not isinstance(derived_from, list):
        return errors

    for index, entry in enumerate(derived_from):
        if index == 0 or not isinstance(entry, dict):
            continue
        for field in RECREATION_FIELDS:
            if field in entry:
                errors.append(
                    (
                        f"/derived_from/{index}/{field}",
                        "only the first derived_from entry may carry the recreation fields;"
                        " later entries are that build's own sources.",
                    )
                )

    if not derived_from or not isinstance(derived_from[0], dict):
        return errors

    entry = derived_from[0]
    path = "/derived_from/0"

    artifacts = entry.get("artifacts")
    if not isinstance(artifacts, list):
        artifacts = []

    artifact_names = {}
    for index, artifact in enumerate(artifacts):
        if not isinstance(artifact, dict):
            continue

        name = artifact.get("name")
        if not isinstance(name, str):
            continue
        if name in artifact_names:
            errors.append(
                (
                    f"{path}/artifacts/{index}/name",
                    f"artifact names must be unique; {name!r} is already used by"
                    f" {path}/artifacts/{artifact_names[name]}/name.",
                )
            )
        else:
            artifact_names[name] = index

    install = entry.get("install")
    files = install.get("files") if isinstance(install, dict) else None
    if isinstance(files, list):
        for name in files:
            if name not in artifact_names:
                errors.append(
                    (
                        f"{path}/install/files",
                        f"{name!r} is not the name of any artifact;"
                        " every install file must name an artifact.",
                    )
                )

    runtime = entry.get("runtime")
    if isinstance(runtime, dict):
        errors.extend(runtime_errors(runtime))

    return errors


def mod_directory_errors(about_path: Path) -> list:
    """The rule for the directory a mod sits in, which jsonschema cannot see, as messages.

    A binding's saved name is ``key.grug.<mod>.<id>``, composed from the mod directory's name and
    the key id, so a dot in either lets two bindings compose one name and share one ``options.txt``
    line. The key id is a field the schema's pattern already refuses a dot in; the directory is not
    a field, so the walk over ``mods/`` checks it here, before anything composes a name.
    """
    name = about_path.parent.name
    if "." not in name:
        return []
    return [
        f"the mod directory name {name!r} contains a dot; a binding's saved name is"
        " key.grug.<mod>.<id>, so a dot in the mod directory name or the key id lets two"
        " bindings compose one saved name."
    ]


def declaration_errors(about: dict) -> list:
    """The rules for the declared key bindings and configuration options jsonschema cannot express.

    A declaration is read by the host at run time, so a duplicate is refused here rather than
    answered as the first or the last: two options with one key would make the config file ambiguous,
    and two bindings with one id would deliver every press to both. A number option's default has to
    be inside its declared range, and only a number option may declare a range at all.
    """
    errors = []

    keys = about.get("keys")
    if isinstance(keys, list):
        seen = {}
        for index, binding in enumerate(keys):
            if not isinstance(binding, dict):
                continue
            declared = binding.get("id")
            if not isinstance(declared, str):
                continue
            if declared in seen:
                errors.append(
                    (
                        f"/keys/{index}/id",
                        f"binding ids must be unique; {declared!r} is already used by"
                        f" /keys/{seen[declared]}/id.",
                    )
                )
            else:
                seen[declared] = index

    options = about.get("config")
    if isinstance(options, list):
        seen = {}
        for index, option in enumerate(options):
            if not isinstance(option, dict):
                continue
            declared = option.get("key")
            if not isinstance(declared, str):
                continue
            path = f"/config/{index}"
            if declared in seen:
                errors.append(
                    (
                        f"{path}/key",
                        f"option keys must be unique; {declared!r} is already used by"
                        f" /config/{seen[declared]}/key.",
                    )
                )
                continue
            seen[declared] = index

            if option.get("type") != "number":
                for field in ("min", "max"):
                    if field in option:
                        errors.append(
                            (
                                f"{path}/{field}",
                                f"only a number option may declare {field!r}.",
                            )
                        )
                continue

            lowest = option.get("min")
            highest = option.get("max")
            if (
                isinstance(lowest, (int, float))
                and isinstance(highest, (int, float))
                and lowest > highest
            ):
                errors.append((f"{path}/min", f"min {lowest!r} is above max {highest!r}."))
            fallback = option.get("default")
            if not isinstance(fallback, (int, float)):
                continue
            if isinstance(lowest, (int, float)) and fallback < lowest:
                errors.append(
                    (
                        f"{path}/default",
                        f"the default {fallback!r} is below min {lowest!r}.",
                    )
                )
            if isinstance(highest, (int, float)) and fallback > highest:
                errors.append(
                    (
                        f"{path}/default",
                        f"the default {fallback!r} is above max {highest!r}.",
                    )
                )

    return errors


def main() -> int:
    repo_root = Path(__file__).resolve().parent
    schema_path = repo_root / "about_schema.json"
    mods_dir = repo_root / "mods"

    if not schema_path.is_file():
        print(f"Error: Schema file not found at {schema_path}", file=sys.stderr)
        return 1

    try:
        with open(schema_path, "r", encoding="utf-8") as f:
            schema = json.load(f)
    except Exception as e:
        print(f"Error reading schema file {schema_path}: {e}", file=sys.stderr)
        return 1

    validator_cls = jsonschema.validators.validator_for(schema)
    validator_cls.check_schema(schema)
    validator = validator_cls(schema)

    about_files = sorted(mods_dir.rglob("about.json"))
    if not about_files:
        print(f"Warning: No about.json files found under {mods_dir}", file=sys.stderr)
        return 0

    has_error = False
    for file_path in about_files:
        rel_path = file_path.relative_to(repo_root)
        try:
            with open(file_path, "r", encoding="utf-8") as f:
                data = json.load(f)
        except Exception as e:
            print(f"FAILED: {rel_path}\n  JSON Decode Error: {e}\n", file=sys.stderr)
            has_error = True
            continue

        errors = list(validator.iter_errors(data))
        directory_problems = [
            (rel_path.parent.as_posix(), message) for message in mod_directory_errors(file_path)
        ]
        recreation_problems = recreation_errors(data.get("derived_from"))
        loaders_problems = loaders_errors(data)
        done_problems = done_errors(data)
        declaration_problems = declaration_errors(data)
        if (
            errors
            or directory_problems
            or recreation_problems
            or loaders_problems
            or done_problems
            or declaration_problems
        ):
            has_error = True
            print(f"FAILED: {rel_path}", file=sys.stderr)
            for err in errors:
                json_path = "/" + "/".join(str(p) for p in err.path) if err.path else "/"
                print(f"  - At '{json_path}': {err.message}", file=sys.stderr)
            for json_path, message in (
                directory_problems + recreation_problems + loaders_problems + done_problems
            ):
                print(f"  - At '{json_path}': {message}", file=sys.stderr)
            for json_path, message in declaration_problems:
                print(f"  - At '{json_path}': {message}", file=sys.stderr)
            print("", file=sys.stderr)
        else:
            print(f"PASSED: {rel_path}")

    if has_error:
        print(
            "Validation failed: one or more about.json files do not conform to schema.",
            file=sys.stderr,
        )
        return 1

    print("All about.json files validated successfully.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
