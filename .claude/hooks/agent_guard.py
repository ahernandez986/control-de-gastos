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

ISSUE_COMMANDS = {"create", "edit", "list", "view", "comment"}
# These could publish a local file or reach another repository.
DENIED_ISSUE_FLAGS = ("-F", "--body-file", "-R", "--repo", "-T", "--template")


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


def has_unquoted_operator(command):
    quote = None
    for char in command:
        if quote:
            if char == quote:
                quote = None
        elif char in "'\"":
            quote = char
        elif char in ";&|<>()\n\r":
            return True
    return False


def issue_command_allowed(command):
    # Expansion also happens inside double quotes, so reject it everywhere.
    if any(char in command for char in "$`\\") or has_unquoted_operator(command):
        return False
    try:
        words = shlex.split(command)
    except ValueError:
        return False
    if len(words) < 3 or words[:2] != ["gh", "issue"] or words[2] not in ISSUE_COMMANDS:
        return False
    for word in words[3:]:
        if word.split("=", 1)[0] in DENIED_ISSUE_FLAGS:
            return False
        # Short flags with more text attached can hide a denied one, as in -wF.
        if re.match(r"-[A-Za-z].", word):
            return False
        # A URL argument can also point to another repository.
        if word.startswith(("http://", "https://")):
            return False
    return True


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
