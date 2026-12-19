"""PreToolUse guard for the project's subagents.

Usage, with the hook input as JSON on stdin:
  agent_guard.py edit <scope>...   allow Edit and Write only inside the scopes
  agent_guard.py issues            allow Bash only for a few `gh issue` commands

A scope ending in "/" covers a directory. Any other scope is a glob on the
path relative to the project. Exit code 2 blocks the call.
"""

import fnmatch
import json
import os
import re
import shlex
import sys
from pathlib import Path

# Allowed options by subcommand. Options that read files or reach another
# repository, including --search with "repo:", are left out on purpose.
VALUE_OPTIONS = {
    "create": {"--title", "-t", "--body", "-b", "--label", "-l", "--milestone", "-m", "--project", "-p"},
    "edit": {"--title", "-t", "--body", "-b", "--add-label", "--remove-label", "--milestone", "-m", "--add-project"},
    "list": {"--state", "-s", "--limit", "-L", "--label", "-l", "--milestone", "-m", "--json"},
    "view": {"--json"},
    "comment": {"--body", "-b"},
}
SWITCHES = {"view": {"--comments", "-c"}}
NEEDS_ISSUE_NUMBER = {"edit", "view", "comment"}
# Operators, comments, globs and expansions that Bash acts on outside quotes.
UNQUOTED_SPECIALS = set(";&|<>()\n\r#{}*?[]~!")


def edit_allowed(path, scopes, root, cwd):
    root = Path(root).resolve()
    target = (Path(cwd) / path).resolve()
    if not target.is_relative_to(root):
        return False
    relative = target.relative_to(root).as_posix()
    return any(
        relative.startswith(scope) if scope.endswith("/") else fnmatch.fnmatchcase(relative, scope)
        for scope in scopes
    )


def has_unquoted_special(command):
    quote = None
    for char in command:
        if quote:
            if char == quote:
                quote = None
        elif char in "'\"":
            quote = char
        elif char in UNQUOTED_SPECIALS:
            return True
    return False


def issue_command_allowed(command):
    # Expansion also happens inside double quotes, so reject it everywhere.
    if any(char in command for char in "$`\\") or has_unquoted_special(command):
        return False
    try:
        words = shlex.split(command)
    except ValueError:
        return False
    if len(words) < 3 or words[:2] != ["gh", "issue"] or words[2] not in VALUE_OPTIONS:
        return False
    subcommand, rest, numbers = words[2], iter(words[3:]), 0
    for word in rest:
        option, has_value, _ = word.partition("=")
        if option.startswith("--") and has_value and option in VALUE_OPTIONS[subcommand]:
            continue
        if word in VALUE_OPTIONS[subcommand]:
            if next(rest, None) is None:
                return False
        elif word in SWITCHES.get(subcommand, ()):
            continue
        elif re.fullmatch(r"[0-9]+", word):
            numbers += 1
        else:
            return False
    return numbers == (1 if subcommand in NEEDS_ISSUE_NUMBER else 0)


def main(argv):
    data = json.load(sys.stdin)
    tool_input = data["tool_input"]
    mode, scopes = argv[0], argv[1:]
    if mode == "edit":
        root = os.environ["CLAUDE_PROJECT_DIR"]
        allowed = edit_allowed(tool_input["file_path"], scopes, root, data.get("cwd", root))
        reason = "this agent may only edit: " + ", ".join(scopes)
    elif mode == "issues":
        allowed = issue_command_allowed(tool_input["command"])
        reason = "this agent may only run plain `gh issue` create, edit, list, view or comment"
    else:
        raise ValueError(f"unknown mode: {mode}")
    if not allowed:
        print(f"Blocked: {reason}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main(sys.argv[1:]))
    except Exception as error:  # Fail closed: any unexpected input blocks the call.
        print(f"Blocked: guard error ({type(error).__name__})", file=sys.stderr)
        sys.exit(2)
