# Project agents

The owner is the Tech Lead. The main session hands out work, commits and posts reviews; agents cannot start other agents.

| Agent | May edit | Commands |
|---|---|---|
| `cto`, `product` | `docs/` | `gh issue` only |
| `designer` | `mobile/src/theme/`, `docs/design/` | None |
| `backend` | `backend/` | Yes |
| `mobile` | `mobile/` | Yes |
| `qa` | Tests and `load-tests/` | Yes |
| `security` | Nothing | None |

`.claude/hooks/agent_guard.py` enforces these limits on the edit tools and on `gh issue`. It requires Python 3.

**Known limit:** `backend`, `mobile` and `qa` need a shell to run tests, and a shell can write anywhere. Their folder limits are a guard against mistakes, not a security boundary. Review the diff of every pull request.

Run the tests with `python3 .claude/hooks/test_agent_guard.py`.
