"""Tests of scripts/changed-jobs.py, with small repositories that it creates."""
import importlib.util
import json
import os
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCRIPT = ROOT / "scripts" / "changed-jobs.py"
spec = importlib.util.spec_from_file_location("changed_jobs", SCRIPT)
changed_jobs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(changed_jobs)

NOTHING = {"backend": False, "app": False, "client": False}
EVERYTHING = {"backend": True, "app": True, "client": True}
POM = """<project>
	<version>0.1.0</version><!-- x-release-please-version -->
	<other>0.1.0</other>
</project>
"""


class Repository(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(folder.name)
        self.git("init", "-q", "-b", "main")
        self.write("release-please-config.json", (ROOT / "release-please-config.json").read_text("utf-8"))
        self.write(".release-please-manifest.json", '{".":"0.1.0"}\n')
        self.write("version.txt", "0.1.0\n")
        self.write("CHANGELOG.md", "# Changelog\n")
        self.write("README.md", "Hello\n")
        self.write("backend/pom.xml", POM)
        self.write("mobile/app.json", json.dumps({"expo": {"version": "0.1.0", "name": "x", "debug": False}}))
        self.write("mobile/package.json", json.dumps({"version": "0.1.0", "dependencies": {"a": "0.1.0"}}))
        self.write("mobile/package-lock.json",
                   json.dumps({"version": "0.1.0", "packages": {"": {"version": "0.1.0"}, "a": {"version": "0.1.0"}}}))
        self.commit()

    def git(self, *arguments):
        subprocess.run(["git", "-c", "user.name=x", "-c", "user.email=x@example.com", "-c", "commit.gpgsign=false",
                        "-c", "core.hooksPath=/dev/null", *arguments], check=True)

    def write(self, path, text):
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        Path(path).write_text(text, "utf-8")

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "x")

    def jobs(self):
        self.commit()
        return changed_jobs.jobs("HEAD^1", "HEAD")

    def release(self):
        self.write(".release-please-manifest.json", '{".":"0.2.0"}\n')
        self.write("version.txt", "0.2.0\n")
        self.write("CHANGELOG.md", "# Changelog\n\n## 0.2.0\n")
        self.write("backend/pom.xml", POM.replace("0.1.0", "0.2.0", 1))
        self.write("mobile/app.json", json.dumps({"expo": {"version": "0.2.0", "name": "x", "debug": False}}))
        self.write("mobile/package.json", json.dumps({"version": "0.2.0", "dependencies": {"a": "0.1.0"}}))
        self.write("mobile/package-lock.json",
                   json.dumps({"version": "0.2.0", "packages": {"": {"version": "0.2.0"}, "a": {"version": "0.1.0"}}}))


class Areas(Repository):

    def test_each_file_runs_the_jobs_that_it_can_break(self):
        for path, areas in {
            "docs/ai-team.md": [],
            "README.md": [],
            "scripts/check-version.py": [],
            ".github/workflows/codeql.yml": [],
            "backend/src/A.java": ["backend"],
            "backend/Dockerfile": ["backend"],
            "docker-compose.yml": ["backend"],
            ".gitleaks.toml": ["backend"],
            ".env.example": ["backend"],
            "scripts/smoke-test.sh": ["backend"],
            ".github/workflows/backend.yml": ["backend"],
            "mobile/src/app.tsx": ["app"],
            "mobile/src/session/session.ts": ["app", "backend"],
            ".github/workflows/mobile.yml": ["app"],
            "docs/aviso-de-privacidad.md": ["app", "backend"],
            "api/openapi.yaml": ["app", "backend", "client"],
            "mobile/src/api/generated/types.gen.ts": ["app", "client"],
            "scripts/check-api-client.sh": ["client"],
            ".github/workflows/api.yml": ["client"],
            ".github/workflows/changes.yml": ["app", "backend", "client"],
            "scripts/changed-jobs.py": ["app", "backend", "client"],
            # Not the folder backend/.
            "backend-notes.md": [],
        }.items():
            with self.subTest(path):
                self.write(path, f"changed {path}")
                self.assertEqual(sorted(area for area, runs in self.jobs().items() if runs), areas)

    def test_a_moved_or_deleted_file_counts_where_it_was(self):
        self.git("mv", "backend/pom.xml", "pom.xml")
        self.assertTrue(self.jobs()["backend"])
        self.git("rm", "-q", "mobile/app.json")
        self.assertTrue(self.jobs()["app"])

    def test_a_strange_name_counts(self):
        self.write("backend/ñ \"x\"\n.java", "x")
        self.assertTrue(self.jobs()["backend"])

    def test_no_change_and_unknown_commits_are_errors(self):
        with self.assertRaises(ValueError):
            changed_jobs.jobs("HEAD", "HEAD")
        result = subprocess.run(["python3", "-I", SCRIPT, "unknown", "HEAD"], capture_output=True)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(result.stdout, b"")


class Releases(Repository):

    def test_a_release_runs_nothing(self):
        self.release()
        self.assertEqual(self.jobs(), NOTHING)

    def test_a_release_with_anything_else_runs_its_jobs(self):
        for name, path, before, after, area in [
            ("a dependency of the backend", "backend/pom.xml", "<other>0.1.0", "<other>0.2.0", "backend"),
            ("something next to the version", "backend/pom.xml", "</version>", "</version><x/>", "backend"),
            ("another version in the backend", "backend/pom.xml", "0.2.0", "0.3.0", "backend"),
            ("a dependency of the app", "mobile/package.json", '"a": "0.1.0"', '"a": "0.2.0"', "app"),
            ("a locked dependency", "mobile/package-lock.json", '"a": {"version": "0.1.0"', '"a": {"version": "0.2.0"', "app"),
            ("a repeated key", "mobile/package.json", '{"version"', '{"scripts": {}, "scripts": {}, "version"', "app"),
            ("the configuration of the app", "mobile/app.json", '"name": "x"', '"name": "y"', "app"),
            ("a zero instead of false", "mobile/app.json", '"debug": false', '"debug": 0', "app"),
        ]:
            with self.subTest(name):
                self.release()
                text = Path(path).read_text("utf-8")
                self.assertIn(before, text)
                self.write(path, text.replace(before, after, 1))
                self.commit()
                if name == "a repeated key":
                    # An error also runs everything.
                    with self.assertRaises(ValueError):
                        changed_jobs.jobs("HEAD^1", "HEAD")
                else:
                    self.assertTrue(changed_jobs.jobs("HEAD^1", "HEAD")[area])
                self.git("reset", "-q", "--hard", "HEAD^1")

    def test_a_release_with_another_file_runs_its_jobs(self):
        self.release()
        self.write("backend/src/A.java", "x")
        self.assertEqual(self.jobs(), EVERYTHING | {"client": False})

    def test_a_file_that_becomes_executable_is_not_a_release(self):
        self.release()
        os.chmod("backend/pom.xml", 0o700)
        self.assertTrue(self.jobs()["backend"])

    def test_a_version_without_the_manifest_is_not_a_release(self):
        self.write("mobile/package.json", json.dumps({"version": "0.2.0", "dependencies": {"a": "0.1.0"}}))
        self.assertTrue(self.jobs()["app"])

    def test_a_version_that_is_not_one_is_not_a_release(self):
        self.release()
        self.write(".release-please-manifest.json", '{".":"0.2.0; rm"}\n')
        self.assertTrue(self.jobs()["backend"])


class Sources(unittest.TestCase):
    """The suites of this repository, not the invented ones."""

    def outside(self, folder, suffixes, from_file):
        files = subprocess.run(["git", "ls-files", "-z", folder], cwd=ROOT, check=True, capture_output=True,
                               text=True).stdout.split("\0")
        found = {}
        for name in files:
            if not name.endswith(suffixes) or "/api/generated/" in name or name.endswith("package-lock.json"):
                continue
            for quoted in re.findall(r"""["'`]((?:[^"'`\n]*/)?\.\./[^"'`\n]*)["'`]""",
                                     (ROOT / name).read_text("utf-8")):
                start = (ROOT / name).parent if from_file else ROOT / folder
                path = Path(os.path.normpath(start / quoted))
                if not path.is_relative_to(ROOT / folder):
                    found.setdefault(path.relative_to(ROOT).as_posix() if path.is_relative_to(ROOT) else str(path), name)
        return found

    def test_every_file_that_the_suites_read_is_in_the_list(self):
        backend = self.outside("backend", (".java", ".yml", ".xml", ".sql"), from_file=False)
        app = self.outside("mobile", (".ts", ".tsx", ".js", ".mjs", ".json"), from_file=True)
        # If these disappear, this test no longer sees anything.
        self.assertIn("api/openapi.yaml", backend)
        self.assertIn("docs/aviso-de-privacidad.md", app)
        for area, paths in {"backend": backend, "app": app}.items():
            for path, reader in paths.items():
                self.assertTrue(changed_jobs.matches(path, changed_jobs.AREAS[area]),
                                f"{reader} reads {path}: add it to {area} in scripts/changed-jobs.py")

    def test_every_listed_file_exists(self):
        for pattern in [*changed_jobs.ALWAYS, *(path for paths in changed_jobs.AREAS.values() for path in paths)]:
            self.assertTrue((ROOT / pattern).exists(), pattern)

    def test_the_rules_of_main_decide_and_only_for_main(self):
        text = (ROOT / ".github/workflows/changes.yml").read_text("utf-8")
        # Without the base, a pull request could skip its checks against another branch and then move to main.
        self.assertIn("    if: github.event_name == 'pull_request' && github.base_ref == 'main'\n", text)
        self.assertIn('git show HEAD^1:scripts/changed-jobs.py > "$RUNNER_TEMP/changed-jobs.py"\n', text)
        self.assertIn('python3 -I "$RUNNER_TEMP/changed-jobs.py" HEAD^1 HEAD |', text)
        for area in changed_jobs.AREAS:
            self.assertIn(f"        value: ${{{{ jobs.list.outputs.{area} }}}}\n", text)
            self.assertIn(f"      {area}: ${{{{ steps.jobs.outputs.{area} }}}}\n", text)

    def test_the_jobs_are_skipped_only_by_a_clear_answer(self):
        """A path filter in the workflow would leave the required checks waiting forever."""
        for workflow, area, names in [("backend", "backend", ["Backend tests", "Compose smoke test"]),
                                      ("mobile", "app", ["Mobile app"]), ("api", "client", ["API client"])]:
            text = (ROOT / f".github/workflows/{workflow}.yml").read_text("utf-8")
            self.assertNotRegex(text, r"(?m)^\s*paths")
            if workflow == "backend":
                # Without it, the analysis would also be skipped where the list is, which is on main.
                self.assertIn("    needs: tests\n    if: ${{ !cancelled() && needs.tests.result == 'success' }}\n", text)
            for name in names:
                self.assertIn(f"    name: {name}\n    needs: changes\n"
                              f"    if: ${{{{ !cancelled() && needs.changes.outputs.{area} != 'false' }}}}\n", text)


if __name__ == "__main__":
    unittest.main()
