#!/usr/bin/env python3
"""Tests the lineage entry's schema and the recreation rules jsonschema cannot express.

The recreation fields are what make a port diffable against the real mod it recreates, so a mistake
in them is a mistake in every recreation mod. They live on the first derived_from entry, the build
the port recreates; later entries are that build's own sources and may not carry them. The rule that
matters most here is the one the schema delegates to about_schema.py: only the first lineage entry
may carry the recreation fields.
"""

import json
import os
import sys
import tempfile
import unittest
from pathlib import Path

import jsonschema

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import about_schema

ROOT = Path(__file__).resolve().parent


def base_entry() -> dict:
    """A minimal lineage entry that recreates its reference."""
    return {
        "name": "Reference",
        "repository": {"url": "https://example.com/reference"},
        "revision": "0" * 40,
        "licenses": [{"name": "MIT", "url": "https://example.com/reference-license"}],
        "artifacts": [
            {
                "name": "reference.jar",
                "url": "https://example.com/reference.jar",
                "sha256": "a" * 64,
                "size": 10,
            }
        ],
        "runtime": {
            "minecraft": "b1.7.3",
            "loader": "b1.7.3-stationapi",
            "loader_version": "1.0.0",
            "java": "17",
        },
        "install": {"type": "mods_folder", "files": ["reference.jar"]},
    }


def base_mod() -> dict:
    """A minimal mod whose first lineage entry recreates its reference."""
    return {
        "name": "Test",
        "version": "1.0.0",
        "game_version": "b1.7.3",
        "authors": ["someone"],
        "repository": {"url": "https://example.com/mod"},
        "licenses": [{"name": "MIT", "url": "https://example.com/license"}],
        "derived_from": [base_entry()],
    }


class SchemaCase(unittest.TestCase):
    """The schema, plus the rules about_schema.py enforces over the parsed file."""

    @classmethod
    def setUpClass(cls):
        schema = json.loads((ROOT / "about_schema.json").read_text(encoding="utf-8"))
        validator_cls = jsonschema.validators.validator_for(schema)
        validator_cls.check_schema(schema)
        cls.validator = validator_cls(schema)

    def errors(self, data: dict, loaders_dir=None) -> list:
        messages = [error.message for error in self.validator.iter_errors(data)]
        messages += [
            message for _, message in about_schema.recreation_errors(data.get("derived_from"))
        ]
        messages += [
            message for _, message in about_schema.loaders_errors(data, loaders_dir=loaders_dir)
        ]
        messages += [message for _, message in about_schema.done_errors(data)]
        messages += [message for _, message in about_schema.declaration_errors(data)]
        return messages

    def assertValid(self, data: dict):
        self.assertEqual([], self.errors(data))

    def assertInvalid(self, data: dict, fragment: str):
        errors = self.errors(data)
        self.assertTrue(
            any(fragment in message for message in errors),
            f"expected {fragment!r} in {errors!r}",
        )


class RecreationSchemaTest(SchemaCase):
    def mod_with(self, entry: dict) -> dict:
        mod = base_mod()
        mod["derived_from"] = [entry]
        return mod

    def test_a_minimal_recreation_is_valid(self):
        self.assertValid(base_mod())

    def test_recreation_fields_are_optional(self):
        # A lineage entry that records where a port came from does not have to recreate it.
        mod = base_mod()
        for field in about_schema.RECREATION_FIELDS:
            mod["derived_from"][0].pop(field, None)
        self.assertValid(mod)

    def test_a_partial_recreation_is_rejected(self):
        entry = base_entry()
        del entry["runtime"]
        self.assertInvalid(self.mod_with(entry), "'runtime' is a required property")

    def test_a_revision_is_optional(self):
        entry = base_entry()
        del entry["revision"]
        self.assertValid(self.mod_with(entry))

    def test_only_the_first_entry_may_carry_recreation_fields(self):
        # Later entries are the first entry's own sources, so a recreation field on one of them is a
        # mistake about what the array records.
        mod = base_mod()
        mod["derived_from"].append(
            {
                "name": "Original",
                "repository": {"url": "https://example.com/original"},
                "licenses": [{"name": "MIT", "url": "https://example.com/original-license"}],
                "artifacts": base_entry()["artifacts"],
            }
        )
        self.assertEqual(
            ["/derived_from/1/artifacts"],
            [path for path, _ in about_schema.recreation_errors(mod["derived_from"])],
        )
        self.assertInvalid(mod, "only the first derived_from entry")

    def test_a_recreation_entry_needs_artifacts(self):
        entry = base_entry()
        del entry["artifacts"]
        self.assertInvalid(self.mod_with(entry), "'artifacts' is a required property")

    def test_a_recreation_with_a_deviation_is_valid(self):
        entry = base_entry()
        entry["deviations"] = [{"what": "x", "why": "y", "tracking_issue": 1}]
        self.assertValid(self.mod_with(entry))

    def test_a_finished_port_has_no_deviations_key(self):
        # An empty list is refused rather than read as finished, so there is one way to say it.
        entry = base_entry()
        entry["deviations"] = []
        self.assertInvalid(self.mod_with(entry), "should be non-empty")

    def test_a_deviation_without_a_tracking_issue_is_rejected(self):
        entry = base_entry()
        entry["deviations"] = [{"what": "x", "why": "y"}]
        self.assertInvalid(self.mod_with(entry), "'tracking_issue' is a required property")

    def test_a_deviation_whose_tracking_issue_is_not_an_integer_is_rejected(self):
        entry = base_entry()
        entry["deviations"] = [{"what": "x", "why": "y", "tracking_issue": "#1"}]
        self.assertInvalid(self.mod_with(entry), "is not of type 'integer'")

    def test_a_deviation_whose_tracking_issue_is_zero_is_rejected(self):
        entry = base_entry()
        entry["deviations"] = [{"what": "x", "why": "y", "tracking_issue": 0}]
        self.assertInvalid(self.mod_with(entry), "less than the minimum of 1")

    def platform_difference(self) -> dict:
        return {
            "rule": "mod-errors-are-contained",
            "what": "x",
            "why": "y",
            "tracking_issue": 1,
        }

    def test_a_recreation_with_a_platform_difference_is_valid(self):
        entry = base_entry()
        entry["platform_differences"] = [self.platform_difference()]
        self.assertValid(self.mod_with(entry))

    def test_a_platform_difference_rule_is_one_of_the_vocabulary(self):
        entry = base_entry()
        difference = self.platform_difference()
        difference["rule"] = "mod-can-do-anything"
        entry["platform_differences"] = [difference]
        self.assertInvalid(self.mod_with(entry), "is not one of")

    def test_a_platform_difference_needs_every_member(self):
        for member in ("rule", "what", "why", "tracking_issue"):
            with self.subTest(member=member):
                entry = base_entry()
                difference = self.platform_difference()
                del difference[member]
                entry["platform_differences"] = [difference]
                self.assertInvalid(self.mod_with(entry), f"'{member}' is a required property")

    def test_an_empty_platform_difference_list_is_rejected(self):
        entry = base_entry()
        entry["platform_differences"] = []
        self.assertInvalid(self.mod_with(entry), "should be non-empty")

    def test_only_the_first_entry_may_carry_platform_differences(self):
        mod = base_mod()
        mod["derived_from"].append(
            {
                "name": "Original",
                "repository": {"url": "https://example.com/original"},
                "licenses": [{"name": "MIT", "url": "https://example.com/original-license"}],
                "platform_differences": [self.platform_difference()],
            }
        )
        self.assertEqual(
            ["/derived_from/1/platform_differences"],
            [path for path, _ in about_schema.recreation_errors(mod["derived_from"])],
        )
        self.assertInvalid(mod, "only the first derived_from entry")

    def test_duplicate_artifact_names_are_rejected(self):
        entry = base_entry()
        entry["artifacts"].append(
            {
                "name": "reference.jar",
                "url": "https://example.com/other.jar",
                "sha256": "b" * 64,
                "size": 20,
            }
        )
        self.assertInvalid(self.mod_with(entry), "unique")

    def test_an_install_file_must_name_an_artifact(self):
        entry = base_entry()
        entry["install"]["files"] = ["missing.jar"]
        self.assertInvalid(self.mod_with(entry), "not the name of any artifact")

    def test_an_unknown_install_type_is_rejected(self):
        entry = base_entry()
        entry["install"] = {"type": "magic", "files": ["reference.jar"]}
        self.assertInvalid(self.mod_with(entry), "is not one of")

    def test_a_mods_folder_install_needs_files(self):
        entry = base_entry()
        entry["install"] = {"type": "mods_folder"}
        self.assertInvalid(self.mod_with(entry), "'files' is a required property")

    def test_a_launcher_profile_install_needs_config(self):
        entry = base_entry()
        entry["install"] = {"type": "launcher_profile"}
        self.assertInvalid(self.mod_with(entry), "'config' is a required property")

    def test_a_launcher_profile_install_with_config_is_valid(self):
        entry = base_entry()
        entry["install"] = {"type": "launcher_profile", "config": {"name": "Reference"}}
        self.assertValid(self.mod_with(entry))

    def test_a_malformed_sha256_is_rejected(self):
        entry = base_entry()
        entry["artifacts"][0]["sha256"] = "not-a-hash"
        self.assertInvalid(self.mod_with(entry), "does not match")

    def test_a_runtime_loader_must_be_a_loader_directory(self):
        entry = base_entry()
        entry["runtime"]["loader"] = "no-such-loader"
        self.assertInvalid(self.mod_with(entry), "is not a directory under loaders/")

    def test_a_runtime_minecraft_must_match_its_loader(self):
        entry = base_entry()
        entry["runtime"]["minecraft"] = "1.20.6"
        self.assertInvalid(self.mod_with(entry), "is for 'b1.7.3'")

    def test_every_known_loader_accepts_its_minecraft_version(self):
        for loader, minecraft in about_schema.LOADER_MINECRAFT.items():
            entry = base_entry()
            entry["runtime"]["loader"] = loader
            entry["runtime"]["minecraft"] = minecraft
            self.assertValid(self.mod_with(entry))

    def test_every_known_loader_rejects_another_minecraft_version(self):
        for loader in about_schema.LOADER_MINECRAFT:
            entry = base_entry()
            entry["runtime"]["loader"] = loader
            entry["runtime"]["minecraft"] = "0.0.0"
            self.assertInvalid(self.mod_with(entry), "is for")

    def test_a_runtime_java_must_be_supported(self):
        entry = base_entry()
        entry["runtime"]["java"] = "12"
        self.assertInvalid(self.mod_with(entry), "must be one of 8, 17, 21")

    def test_each_supported_java_version_is_valid(self):
        for java in ("8", "17", "21"):
            entry = base_entry()
            entry["runtime"]["java"] = java
            self.assertValid(self.mod_with(entry))

    def test_a_capture_is_rejected(self):
        # The test drives the capture: its tick branches decide when, the camera it sets up decides
        # from where, and the screenshot call decides what. A capture block would be metadata
        # nothing reads.
        entry = base_entry()
        entry["capture"] = {"width": 1280, "height": 720, "ticks": 20}
        self.assertInvalid(self.mod_with(entry), "Additional properties are not allowed")

    def test_an_unknown_recreation_property_is_rejected(self):
        entry = base_entry()
        entry["bogus"] = 1
        self.assertInvalid(self.mod_with(entry), "Additional properties are not allowed")


class LoadersTest(SchemaCase):
    """The top-level loader set: which loaders a mod's tests run on (#910)."""

    def test_a_declared_set_is_valid(self):
        # The reference's own loader has to be in it, but the other loaders are the port's choice.
        mod = base_mod()
        mod["loaders"] = ["b1.7.3-stationapi", "1.20.6-forge"]
        self.assertValid(mod)

    def test_an_absent_set_is_valid_and_means_every_loader(self):
        mod = base_mod()
        mod.pop("loaders", None)
        self.assertValid(mod)

    def test_a_mod_without_a_recreation_entry_may_declare_a_set(self):
        # coverage and examplemod recreate nothing, and a port that runs on a subset of the loaders
        # says so the same way whether or not it has a reference.
        mod = base_mod()
        del mod["derived_from"]
        mod["loaders"] = ["a1.1.2_01-ornithe", "b1.7.3-ornithe"]
        self.assertValid(mod)

    def test_a_declared_loader_must_be_a_loader_directory(self):
        mod = base_mod()
        mod["loaders"] = ["b1.7.3-stationapi", "no-such-loader"]
        self.assertInvalid(mod, "is not a directory under loaders/")

    def test_the_error_names_the_entry_that_is_wrong(self):
        mod = base_mod()
        mod["loaders"] = ["b1.7.3-stationapi", "no-such-loader"]
        paths = [
            path
            for path, message in about_schema.loaders_errors(mod)
            if "no-such-loader" in message
        ]
        self.assertEqual(["/loaders/1"], paths)

    def test_a_declared_loader_needs_a_minecraft_version(self):
        # Every directory under loaders/ is in LOADER_MINECRAFT today; a loader added without its
        # table row is what this refuses, so the case is driven with a directory of its own.
        with tempfile.TemporaryDirectory() as loaders_dir:
            Path(loaders_dir, "fake-loader").mkdir()
            mod = base_mod()
            mod["loaders"] = ["b1.7.3-stationapi", "fake-loader"]
            errors = self.errors(mod, loaders_dir=Path(loaders_dir))
        self.assertTrue(
            any("has no Minecraft version in LOADER_MINECRAFT" in error for error in errors), errors
        )

    def test_the_runtime_loader_must_be_in_the_declared_set(self):
        mod = base_mod()
        mod["loaders"] = ["1.20.6-forge"]
        self.assertInvalid(mod, "is not in the declared set")

    def test_an_empty_set_is_rejected(self):
        # An empty list would read as supporting no loader, which is what absence already says the
        # opposite of, so there is one way to say each.
        mod = base_mod()
        mod["loaders"] = []
        self.assertInvalid(mod, "should be non-empty")

    def test_a_repeated_loader_is_rejected(self):
        mod = base_mod()
        mod["loaders"] = ["b1.7.3-stationapi", "b1.7.3-stationapi"]
        self.assertInvalid(mod, "non-unique")

    def test_a_non_string_loader_is_rejected(self):
        mod = base_mod()
        mod["loaders"] = ["b1.7.3-stationapi", 1]
        self.assertInvalid(mod, "is not of type 'string'")


class DeclarationsTest(SchemaCase):
    """The key bindings and configuration options a mod declares (#1255)."""

    def mod_with_option(self, option: dict) -> dict:
        mod = base_mod()
        mod["config"] = [option]
        return mod

    def mod_with_binding(self, binding: dict) -> dict:
        mod = base_mod()
        mod["keys"] = [binding]
        return mod

    def test_a_mod_may_declare_a_binding_and_a_config(self):
        mod = base_mod()
        mod["keys"] = [{"id": "toggle", "name": "Toggle SafeSquares", "default_key": "L"}]
        mod["config"] = [
            {
                "key": "enabled",
                "type": "boolean",
                "title": "Enabled",
                "description": "On.",
                "default": True,
            },
            {
                "key": "render_distance",
                "type": "number",
                "title": "Render distance",
                "description": "Blocks.",
                "default": 16,
                "min": 1,
                "max": 32,
            },
            {
                "key": "sky_color",
                "type": "color",
                "title": "Colour",
                "description": "Hex.",
                "default": "#DDDD00",
            },
        ]
        self.assertValid(mod)

    def test_a_mod_that_declares_neither_declares_nothing(self):
        mod = base_mod()
        mod.pop("keys", None)
        mod.pop("config", None)
        self.assertValid(mod)

    def test_an_empty_declaration_list_is_rejected(self):
        mod = base_mod()
        mod["keys"] = []
        self.assertInvalid(mod, "should be non-empty")

    def test_a_binding_default_key_is_one_letter_or_digit(self):
        for good in ("L", "l", "7"):
            self.assertValid(
                self.mod_with_binding({"id": "toggle", "name": "Toggle", "default_key": good})
            )
        for bad in ("F5", "", "space"):
            self.assertInvalid(
                self.mod_with_binding({"id": "toggle", "name": "Toggle", "default_key": bad}),
                "does not match",
            )

    def test_a_binding_needs_an_id_and_a_name(self):
        self.assertInvalid(
            self.mod_with_binding({"name": "Toggle", "default_key": "L"}),
            "'id' is a required property",
        )
        self.assertInvalid(
            self.mod_with_binding({"id": "toggle", "default_key": "L"}),
            "'name' is a required property",
        )

    def test_a_binding_may_have_no_default_key(self):
        # A reference that leaves a binding unbound has no key to declare; the game's unbound key
        # is registered instead, so the Controls screen lists it for the player to bind.
        self.assertValid(self.mod_with_binding({"id": "toggle", "name": "Toggle"}))

    def test_duplicate_binding_ids_are_rejected(self):
        mod = base_mod()
        mod["keys"] = [
            {"id": "toggle", "name": "Toggle", "default_key": "L"},
            {"id": "toggle", "name": "Again", "default_key": "K"},
        ]
        self.assertInvalid(mod, "binding ids must be unique")

    def test_a_binding_id_with_a_dot_is_refused_by_the_schema(self):
        # A binding's saved name is key.grug.<mod>.<id>, so a dot in the id would let two bindings
        # compose one name. The schema's own id pattern is what refuses it, so this pins that the
        # recreation and declaration rules do not need a second check for it.
        self.assertInvalid(
            self.mod_with_binding({"id": "a.b", "name": "Toggle"}),
            "does not match '^[a-z][a-z0-9_]*$'",
        )

    def test_an_option_default_must_match_its_type(self):
        option = {
            "key": "enabled",
            "type": "boolean",
            "title": "Enabled",
            "description": "On.",
            "default": 1,
        }
        self.assertInvalid(self.mod_with_option(option), "is not of type 'boolean'")
        option = {
            "key": "radius",
            "type": "number",
            "title": "Radius",
            "description": "Blocks.",
            "default": "16",
        }
        self.assertInvalid(self.mod_with_option(option), "is not of type 'number'")

    def test_a_colour_default_is_hex(self):
        option = {
            "key": "sky",
            "type": "color",
            "title": "Sky",
            "description": "Hex.",
            "default": "yellow",
        }
        self.assertInvalid(self.mod_with_option(option), "does not match")
        for good in ("#DDDD00", "#88DDDD00", "DDDD00"):
            option["default"] = good
            self.assertValid(self.mod_with_option(option))

    def test_an_unknown_option_type_is_rejected(self):
        option = {"key": "x", "type": "choice", "title": "X", "description": "X.", "default": 1}
        self.assertInvalid(self.mod_with_option(option), "is not one of")

    def test_duplicate_option_keys_are_rejected(self):
        mod = base_mod()
        mod["config"] = [
            {
                "key": "enabled",
                "type": "boolean",
                "title": "A",
                "description": "A.",
                "default": True,
            },
            {
                "key": "enabled",
                "type": "boolean",
                "title": "B",
                "description": "B.",
                "default": False,
            },
        ]
        self.assertInvalid(mod, "option keys must be unique")

    def test_a_range_belongs_to_a_number_option(self):
        option = {
            "key": "label",
            "type": "color",
            "title": "Label",
            "description": "Hex.",
            "default": "#FFFFFF",
            "min": 0,
        }
        self.assertInvalid(self.mod_with_option(option), "only a number option may declare")

    def test_a_number_default_is_inside_its_range(self):
        option = {
            "key": "radius",
            "type": "number",
            "title": "Radius",
            "description": "Blocks.",
            "default": 40,
            "min": 1,
            "max": 32,
        }
        self.assertInvalid(self.mod_with_option(option), "is above max")
        option["default"] = 0
        self.assertInvalid(self.mod_with_option(option), "is below min")

    def test_a_range_with_min_above_max_is_rejected(self):
        option = {
            "key": "radius",
            "type": "number",
            "title": "Radius",
            "description": "Blocks.",
            "default": 5,
            "min": 9,
            "max": 2,
        }
        self.assertInvalid(self.mod_with_option(option), "is above max")

    def test_an_unknown_option_property_is_rejected(self):
        option = {
            "key": "radius",
            "type": "number",
            "title": "Radius",
            "description": "Blocks.",
            "default": 1,
            "step": 2,
        }
        self.assertInvalid(self.mod_with_option(option), "Additional properties are not allowed")


class UnsafeModeRequestTest(SchemaCase):
    """The request a mod makes in its about.json to run in unsafe mode (#334)."""

    def test_a_mod_that_does_not_ask_does_not_request_unsafe_mode(self):
        # Absent means false, which is the only mode a mod gets without the player's grant.
        self.assertNotIn("requests_unsafe_mode", base_mod())
        self.assertValid(base_mod())

    def test_a_mod_may_request_unsafe_mode(self):
        mod = base_mod()
        mod["requests_unsafe_mode"] = True
        self.assertValid(mod)

    def test_a_mod_may_say_it_does_not_request_unsafe_mode(self):
        mod = base_mod()
        mod["requests_unsafe_mode"] = False
        self.assertValid(mod)

    def test_a_request_that_is_not_a_boolean_is_rejected(self):
        # As a string, a request would also read as true in a language that coerces it, which is
        # exactly the kind of request the schema has to refuse.
        mod = base_mod()
        mod["requests_unsafe_mode"] = "true"
        self.assertInvalid(mod, "is not of type 'boolean'")

    def test_an_unknown_request_value_is_rejected(self):
        # A number is not a boolean either, however true it looks in a boolean context.
        mod = base_mod()
        mod["requests_unsafe_mode"] = 1
        self.assertInvalid(mod, "is not of type 'boolean'")


class DoneSchemaTest(SchemaCase):
    """The done claim: the schema's enum, and about_schema.py's deviation rule over it."""

    def deviation(self) -> list:
        return [{"what": "x", "why": "y", "tracking_issue": 1}]

    def test_logic_is_a_valid_claim(self):
        mod = base_mod()
        mod["done"] = "logic"
        self.assertValid(mod)

    def test_all_is_a_valid_claim(self):
        mod = base_mod()
        mod["done"] = "all"
        self.assertValid(mod)

    def test_a_mod_without_a_lineage_entry_may_claim_either_value(self):
        # The repository's own mod has no reference to have checked, so the deviation rule is moot.
        # The empty array is the other shape of the same state, and it must not be indexed.
        for lineage in (None, []):
            for value in about_schema.DONE_VALUES:
                with self.subTest(lineage=lineage, value=value):
                    mod = base_mod()
                    if lineage is None:
                        del mod["derived_from"]
                    else:
                        mod["derived_from"] = lineage
                    mod["done"] = value
                    self.assertValid(mod)

    def test_leaving_done_out_is_the_truthful_state_even_with_a_deviation(self):
        # Absence says not finished, which is exactly what a listed deviation says, so the two agree
        # and only a claim would contradict the list.
        mod = base_mod()
        mod["derived_from"][0]["deviations"] = self.deviation()
        self.assertValid(mod)

    def test_each_value_is_refused_while_the_first_entry_lists_a_deviation(self):
        for value in about_schema.DONE_VALUES:
            with self.subTest(value=value):
                mod = base_mod()
                mod["derived_from"][0]["deviations"] = self.deviation()
                mod["done"] = value
                self.assertInvalid(mod, f"done is {value} while derived_from/0/deviations")

    def test_a_platform_difference_allows_a_done_claim(self):
        # A behaviour the platform forbids any mod to reproduce is not a gap the port can close, so
        # it is allowed beside done and the list may stay after the port is finished.
        for value in about_schema.DONE_VALUES:
            with self.subTest(value=value):
                mod = base_mod()
                mod["derived_from"][0]["platform_differences"] = [
                    {
                        "rule": "mod-errors-are-contained",
                        "what": "x",
                        "why": "y",
                        "tracking_issue": 1,
                    }
                ]
                mod["done"] = value
                self.assertValid(mod)

    def test_a_platform_difference_and_a_deviation_still_refuse_done(self):
        # The deviation is still a gap the port can close, so the platform difference beside it does
        # not make the claim true.
        for value in about_schema.DONE_VALUES:
            with self.subTest(value=value):
                mod = base_mod()
                mod["derived_from"][0]["platform_differences"] = [
                    {
                        "rule": "mod-errors-are-contained",
                        "what": "x",
                        "why": "y",
                        "tracking_issue": 1,
                    }
                ]
                mod["derived_from"][0]["deviations"] = self.deviation()
                mod["done"] = value
                self.assertInvalid(mod, f"done is {value} while derived_from/0/deviations")

    def test_a_deviation_on_a_later_entry_is_only_the_recreation_error(self):
        # A later entry may not carry recreation fields at all, which recreation_errors says;
        # done_errors reading only the first entry is what keeps that one mistake to one message.
        mod = base_mod()
        later = base_entry()
        later["deviations"] = self.deviation()
        mod["derived_from"].append(later)
        mod["done"] = "all"
        errors = self.errors(mod)
        self.assertTrue(
            any("only the first derived_from entry may carry" in message for message in errors),
            errors,
        )
        self.assertEqual([], [message for message in errors if "done is" in message], errors)

    def test_a_value_the_enum_does_not_list_is_refused_by_the_schema_alone(self):
        # true, a number and null are not strings, and "done" is a string the enum has no room for.
        # None of them is a claim, so done_errors must add nothing to the schema's own refusal; the
        # deviation is there so that a value wrongly read as a claim would show up as a /done
        # message rather than pass by having nothing to conflict with.
        for value in (True, 1, "done", None):
            with self.subTest(value=value):
                mod = base_mod()
                mod["derived_from"][0]["deviations"] = self.deviation()
                mod["done"] = value
                errors = self.errors(mod)
                self.assertTrue(
                    any("is not one of" in message for message in errors),
                    f"expected an enum refusal in {errors!r}",
                )
                offenders = [message for message in errors if "done is" in message]
                self.assertEqual([], offenders, errors)

    def test_a_misspelled_key_is_refused(self):
        mod = base_mod()
        mod["Done"] = "all"
        self.assertInvalid(mod, "Additional properties are not allowed")


class ModDirectoryTest(SchemaCase):
    """The mod directory's name, which is not a field in about.json (#1870).

    A binding is saved as key.grug.<mod>.<id>, so a dot in either part lets two bindings compose one
    saved name and share one options.txt line. The schema refuses a dotted key id already; the
    directory name is only known from the walk over mods/, so it is checked there.
    """

    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)

    def about(self, mod: str) -> Path:
        about = Path(self.directory.name) / "mods" / mod / "about.json"
        about.parent.mkdir(parents=True)
        about.write_text(json.dumps(base_mod()), encoding="utf-8")
        return about

    def test_a_mod_directory_with_a_dot_is_rejected(self):
        self.assertEqual(
            [
                "the mod directory name 'a.b' contains a dot; a binding's saved name is"
                " key.grug.<mod>.<id>, so a dot in the mod directory name or the key id lets two"
                " bindings compose one saved name."
            ],
            about_schema.mod_directory_errors(self.about("a.b")),
        )

    def test_a_mod_directory_without_a_dot_is_accepted(self):
        about = self.about("safesquares")
        self.assertEqual([], about_schema.mod_directory_errors(about))
        self.assertValid(json.loads(about.read_text(encoding="utf-8")))


if __name__ == "__main__":
    unittest.main()
