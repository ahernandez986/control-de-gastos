"""Checks that the release-please configuration matches the repository.

Every file that release-please updates must exist, contain the version it
expects, and agree with the manifest. Run from any folder.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MARKER = "x-release-please-version"
SEMVER = r"\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?"


def json_path(document, path):
    """Supports the two forms used in the config: $.a.b and $.a[''].b."""
    if not path.startswith("$"):
        raise ValueError(f"unsupported JSONPath {path}")
    value = document
    for name, quoted in re.findall(r"\.([A-Za-z0-9_-]+)|\['([^']*)'\]", path[1:]):
        value = value[name if name else quoted]
    return value


def main():
    config = json.loads((ROOT / "release-please-config.json").read_text(encoding="utf-8"))
    manifest = json.loads((ROOT / ".release-please-manifest.json").read_text(encoding="utf-8"))
    errors = []
    if list(config["packages"]) != ["."] or list(manifest) != ["."]:
        errors.append("expected a single package at the root")
    expected = manifest.get(".", "")
    if not re.fullmatch(SEMVER, expected):
        errors.append(f"manifest version {expected!r} is not semantic")

    found = {"version.txt": (ROOT / "version.txt").read_text(encoding="utf-8").strip()}
    for extra in config["packages"]["."]["extra-files"]:
        path = ROOT / extra["path"]
        label = extra["path"]
        if not path.is_file():
            errors.append(f"{label} does not exist")
            continue
        text = path.read_text(encoding="utf-8")
        if extra["type"] == "json":
            label += " " + extra["jsonpath"]
            try:
                found[label] = json_path(json.loads(text), extra["jsonpath"])
            except (KeyError, TypeError):
                errors.append(f"{label} not found")
        elif extra["type"] == "generic":
            marked = [line for line in text.splitlines() if MARKER in line]
            if len(marked) != 1:
                errors.append(f"{label} must have exactly one {MARKER} line, has {len(marked)}")
            for line in marked:
                versions = re.findall(SEMVER, line)
                found[label] = versions[0] if len(versions) == 1 else f"{len(versions)} versions"
        else:
            errors.append(f"{label}: unsupported type {extra['type']}")

    for label, version in found.items():
        if version != expected:
            errors.append(f"{label} has {version!r}, the manifest has {expected!r}")
    for error in errors:
        print(f"Version check: {error}", file=sys.stderr)
    if not errors:
        print(f"Version {expected} matches in {len(found)} places")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
