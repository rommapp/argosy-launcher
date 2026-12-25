#!/usr/bin/env python3
"""Check emulators.jsonc and save-rules.jsonc without building the app.

Usage: python3 scripts/check-save-rules.py [--root PATH]

Prints one line per problem and exits 1 when there is any.
"""

import argparse
import json
import re
import sys
from pathlib import Path

ASSETS = Path("app/src/main/assets")
SCHEMA = Path("docs/save-rules.schema.json")
SAVE_FIELDS = ("saves", "platformSaves", "states")
IDS_WITHOUT_EMULATOR = {"retroarch", "retroarch_64", "retroarch_32", "lime3ds"}
TOKEN = re.compile(r"\{[A-Za-z]+\}")
TOKENS = {"{extStorage}", "{anyStorage}", "{package}", "{core}"}
JSONC_PART = re.compile(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/|,(?=(?:\s|//[^\n]*|/\*.*?\*/)*[}\]])', re.S)


def read_jsonc(path):
    def blank(match):
        part = match.group(0)
        return part if part.startswith('"') else re.sub(r"[^\n]", " ", part)

    return json.loads(JSONC_PART.sub(blank, path.read_text(encoding="utf-8")), object_pairs_hook=unique_keys)


def unique_keys(pairs):
    seen = {}
    for key, value in pairs:
        if key in seen:
            raise ValueError(f'"{key}" appears twice in the same object')
        seen[key] = value
    return seen


JSON_TYPES = {
    "object": dict,
    "array": list,
    "string": str,
    "boolean": bool,
    "integer": int,
}


def schema_problems(value, rule, schema, where):
    if "$ref" in rule:
        name = rule["$ref"].rsplit("/", 1)[1]
        yield from schema_problems(value, schema["$defs"][name], schema, where)
    kind = rule.get("type")
    if kind and (not isinstance(value, JSON_TYPES[kind]) or (kind == "integer" and isinstance(value, bool))):
        yield f"{where}: expected {kind}"
        return
    if "enum" in rule and value not in rule["enum"]:
        yield f'{where}: "{value}" is not one of {", ".join(rule["enum"])}'
    if "pattern" in rule and isinstance(value, str) and not re.search(rule["pattern"], value):
        yield f'{where}: "{value}" is not in the expected form'
    if "minLength" in rule and isinstance(value, str) and len(value) < rule["minLength"]:
        yield f"{where}: is empty"
    if "minimum" in rule and isinstance(value, int) and value < rule["minimum"]:
        yield f"{where}: is below {rule['minimum']}"
    if isinstance(value, list):
        if len(value) < rule.get("minItems", 0):
            yield f"{where}: is empty"
        for index, item in enumerate(value):
            yield from schema_problems(item, rule.get("items", {}), schema, f"{where}[{index}]")
    if isinstance(value, dict):
        yield from object_problems(value, rule, schema, where)


def object_problems(value, rule, schema, where):
    properties = rule.get("properties", {})
    extra = rule.get("additionalProperties", {})
    if len(value) < rule.get("minProperties", 0):
        yield f"{where}: is empty"
    for name in rule.get("required", []):
        if name not in value:
            yield f'{where}: "{name}" is missing'
    for name, item in value.items():
        inner = f"{where}.{name}"
        name_rule = rule.get("propertyNames")
        if name_rule and not re.search(name_rule["pattern"], name):
            yield f"{inner}: is not a valid id"
        if name in properties:
            yield from schema_problems(item, properties[name], schema, inner)
        elif extra is False:
            yield f"{inner}: unknown field"
        else:
            yield from schema_problems(item, extra, schema, inner)


def path_problems(emulator_id, entry):
    blocks = [("saves", entry.get("saves", {})), ("states", entry.get("states", {}))]
    blocks += [(f"platformSaves.{slug}", block) for slug, block in entry.get("platformSaves", {}).items()]
    for field, block in blocks:
        paths = block.get("defaultPaths", [])
        where = f"emulators.{emulator_id}.{field}"
        for path in paths:
            for token in sorted(set(TOKEN.findall(path)) - TOKENS):
                yield f'{where}: unknown token {token} in "{path}"'
            if "{core}" in path and not emulator_id.startswith("retroarch"):
                yield f'{where}: {{core}} works only for RetroArch, in "{path}"'
            if path.startswith("/data/data/") and field != "states" and not block.get("requiresRoot"):
                if not emulator_id.startswith("retroarch") and block.get("handler") != "xbox_udata":
                    yield f'{where}: "{path}" needs "requiresRoot": true'
        for path in sorted({path for path in paths if paths.count(path) > 1}):
            yield f'{where}: "{path}" is listed twice'


def cross_problems(emulators, rules):
    entries = emulators["emulators"]
    ids = {entry["id"] for entry in entries}
    for entry in entries + emulators["families"]:
        name = entry.get("id") or entry.get("baseId")
        for field in SAVE_FIELDS:
            if field in entry:
                yield f'emulators.jsonc: "{name}" has "{field}". Put it in save-rules.jsonc'
    for emulator_id, entry in rules["emulators"].items():
        if emulator_id not in ids | IDS_WITHOUT_EMULATOR:
            yield f"save-rules.jsonc: emulators.{emulator_id}: no emulator in emulators.jsonc has this id"
        if "platforms" in entry and emulator_id in ids:
            yield f'save-rules.jsonc: emulators.{emulator_id}: "platforms" belongs in emulators.jsonc'
        if emulator_id in ids:
            own = platforms_of(emulator_id, entries)
            for slug in entry.get("platformSaves", {}):
                if slug not in own:
                    where = f"save-rules.jsonc: emulators.{emulator_id}.platformSaves.{slug}"
                    yield f"{where}: the emulator does not support this platform"
        for problem in path_problems(emulator_id, entry):
            yield f"save-rules.jsonc: {problem}"
    known = {"none"} | set(rules["layouts"]) | {"flycast_standalone", "mgba_standalone", "pizzaboysc_standalone"}
    for emulator_id, entry in rules["emulators"].items():
        for block in [entry.get("saves", {}), *entry.get("platformSaves", {}).values()]:
            layout = block.get("layout")
            if layout and layout not in known:
                yield f'save-rules.jsonc: emulators.{emulator_id}: layout "{layout}" is not in "layouts"'


def platforms_of(emulator_id, entries):
    by_id = {entry["id"]: entry for entry in entries}
    entry, seen = by_id.get(emulator_id), set()
    while entry and "platforms" not in entry and entry["id"] not in seen:
        seen.add(entry["id"])
        entry = by_id.get(entry.get("extends"))
    return set(entry.get("platforms", [])) if entry else set()


def problems(root):
    files = {}
    for name in ("emulators.jsonc", "save-rules.jsonc"):
        try:
            files[name] = read_jsonc(root / ASSETS / name)
        except ValueError as error:
            yield f"{name}: {error}"
    if len(files) < 2:
        return
    schema = json.loads((root / SCHEMA).read_text(encoding="utf-8"))
    found = [f"save-rules.jsonc: {line}" for line in schema_problems(files["save-rules.jsonc"], schema, schema, "file")]
    yield from found
    if not found:
        yield from cross_problems(files["emulators.jsonc"], files["save-rules.jsonc"])


def main():
    parser = argparse.ArgumentParser(description="Check emulators.jsonc and save-rules.jsonc.")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    found = list(problems(parser.parse_args().root))
    for line in found:
        print(line)
    print(f"{len(found)} problem(s) found." if found else "emulators.jsonc and save-rules.jsonc are fine.")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
