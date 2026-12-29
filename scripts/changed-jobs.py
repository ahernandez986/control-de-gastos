"""Says which CI jobs a change can break: python3 -I scripts/changed-jobs.py BASE HEAD

Prints one line per area, such as backend=true. A release that only changes the version and the
changelog breaks none. Any doubt is an error, and then the workflows run everything.
"""
import json
import re
import subprocess
import sys

# A path that ends in / is a folder. The files outside backend/ and mobile/ are the ones that
# their tests read; scripts/changed-jobs.test.py fails if one is missing here.
AREAS = {
    "backend": [
        "backend/", "api/", "docker-compose.yml", ".env.example", ".gitleaks.toml",
        "docs/aviso-de-privacidad.md", "mobile/src/session/session.ts", "mobile/src/capture/useCaptureToken.ts", "scripts/smoke-test.sh", ".github/workflows/backend.yml",
    ],
    "app": ["mobile/", "api/", "docs/aviso-de-privacidad.md", ".github/workflows/mobile.yml"],
    "client": [
        "api/", "mobile/src/api/generated/", "scripts/check-api-client.sh", ".github/workflows/api.yml",
    ],
}
# These decide what runs, so they run everything.
ALWAYS = [".github/workflows/changes.yml", "scripts/changed-jobs.py"]

MANIFEST = ".release-please-manifest.json"
CONFIG = "release-please-config.json"
MARKER = "x-release-please-version"
SEMVER = r"\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?"


def matches(path, patterns):
    return any(path.startswith(pattern) if pattern.endswith("/") else path == pattern for pattern in patterns)


def git(*arguments):
    # Without replacing line endings or wrong characters, which could hide a change.
    return subprocess.run(["git", *arguments], check=True, capture_output=True).stdout.decode("utf-8")


def changed_files(base, head):
    """The path of every changed file, and whether its content is the only thing that changed."""
    fields = git("diff", "--raw", "--no-renames", "-z", base, head).split("\0")
    changes = {}
    for status, path in zip(fields[0::2], fields[1::2]):
        old_mode, new_mode, _, _, letter = status.lstrip(":").split(" ")
        changes[path] = letter == "M" and old_mode == new_mode
    return changes


def without_repeated_keys(pairs):
    if len({key for key, _ in pairs}) != len(pairs):
        raise ValueError("a JSON object repeats a key")
    return dict(pairs)


def read_json(text):
    return json.loads(text, object_pairs_hook=without_repeated_keys)


def with_version(document, path, version):
    """Sets one of the two forms used in the config: $.a.b and $.a[''].b."""
    names = [name or quoted for name, quoted in re.findall(r"\.([A-Za-z0-9_-]+)|\['([^']*)'\]", path[1:])]
    target = document
    for name in names[:-1]:
        target = target[name]
    if names[-1] not in target:
        raise KeyError(path)
    target[names[-1]] = version


def with_marked_version(text, old, new):
    """Changes the version only in the lines that release-please updates."""
    return "".join(
        line.replace(old, new, 1) if MARKER in line else line for line in text.splitlines(keepends=True))


def is_only_a_release(base, head, changes):
    """Proves it with the content: neither the branch nor the author says anything here."""
    if MANIFEST not in changes:
        return False
    targets = {}
    for extra in json.loads(git("show", f"{base}:{CONFIG}"))["packages"]["."]["extra-files"]:
        targets.setdefault(extra["path"], []).append(extra)
    if not set(changes) <= {MANIFEST, "CHANGELOG.md", "version.txt", *targets} or not all(changes.values()):
        return False

    def content(revision, path):
        return git("show", f"{revision}:{path}")

    old_manifest, new_manifest = (read_json(content(revision, MANIFEST)) for revision in (base, head))
    old, new = old_manifest.get("."), new_manifest.get(".")
    if not all(isinstance(version, str) and re.fullmatch(SEMVER, version) for version in (old, new)):
        return False
    if new_manifest != {**old_manifest, ".": new}:
        return False
    for path in changes:
        if path in (MANIFEST, "CHANGELOG.md"):
            continue
        before, after = content(base, path), content(head, path)
        if path == "version.txt":
            same = before.replace(old, new, 1) == after
        elif all(extra["type"] == "json" for extra in targets[path]):
            expected = read_json(before)
            for extra in targets[path]:
                with_version(expected, extra["jsonpath"], new)
            # As text, because Python takes false and 0 as equal.
            same = json.dumps(expected) == json.dumps(read_json(after))
        else:
            same = with_marked_version(before, old, new) == after
        if not same:
            return False
    return True


def jobs(base, head):
    changes = changed_files(base, head)
    if not changes:
        raise ValueError("no file changed")
    if is_only_a_release(base, head, changes):
        return dict.fromkeys(AREAS, False)
    everything = any(matches(path, ALWAYS) for path in changes)
    return {area: everything or any(matches(path, patterns) for path in changes)
            for area, patterns in AREAS.items()}


if __name__ == "__main__":
    # All at once, so that an error never leaves half an answer.
    print("\n".join(f"{area}={str(runs).lower()}" for area, runs in jobs(sys.argv[1], sys.argv[2]).items()))
