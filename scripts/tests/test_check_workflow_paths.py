"""The filter check reads a workflow's lists the way they are written and a pattern the way GitHub does.

Run with `python3 -m unittest discover -s scripts/tests`, which the suite-lint workflow does.
"""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent.parent
_spec = importlib.util.spec_from_file_location("check_workflow_paths", SCRIPTS / "check-workflow-paths.py")
check = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check)

WORKFLOW = """
on:
  pull_request:
    branches: [dev]
    paths:
      - 'apps/**'
      # a note between two patterns
      - "**/*.kt"
      - setup.iss  # the installer
      - '!apps/phone/**'
  push:
    paths-ignore:
      - 'docs/**'
jobs:
  build:
    steps:
      - uses: actions/upload-artifact@v7
        with:
          path: build/nothing/**
"""


class PatternsTest(unittest.TestCase):

    def test_every_list_is_read_and_nothing_else(self):
        self.assertEqual(
            ["apps/**", "**/*.kt", "setup.iss", "!apps/phone/**", "docs/**"],
            [pattern for _, pattern in check.patterns(WORKFLOW)],
        )

    def test_a_list_on_one_line_is_refused_rather_than_skipped(self):
        with self.assertRaises(ValueError):
            check.patterns("on:\n  push:\n    paths: ['gone/**']\n")


class MatchTest(unittest.TestCase):

    def matches(self, pattern: str, path: str) -> bool:
        return check.matcher(pattern).fullmatch(path) is not None

    def test_two_stars_cross_a_slash_and_one_does_not(self):
        self.assertTrue(self.matches("apps/**", "apps/a/b.kt"))
        self.assertTrue(self.matches("client-**", "client-ui/src/a.kt"))
        self.assertTrue(self.matches("**.kt", "apps/a/b.kt"))
        self.assertFalse(self.matches("apps/*", "apps/a/b.kt"))

    def test_a_leading_pair_of_stars_reaches_the_root_too(self):
        self.assertTrue(self.matches("**/build.gradle.kts", "build.gradle.kts"))
        self.assertTrue(self.matches("**/build.gradle.kts", "apps/a/build.gradle.kts"))
        self.assertFalse(self.matches("**/build.gradle.kts", "apps/old-build.gradle.kts"))

    def test_a_dot_is_a_dot(self):
        self.assertFalse(self.matches("setup.iss", "setup-iss"))


class UnmatchedTest(unittest.TestCase):

    def test_what_matches_nothing_is_named_with_its_line(self):
        files = ["apps/a/b.kt", "setup.iss", "docs/a.md"]
        self.assertEqual([(10, "!apps/phone/**")], check.unmatched(WORKFLOW, files))

    def test_the_workflows_here_match_files(self):
        files = check.tracked()
        for path in check.WORKFLOWS.glob("*.yml"):
            self.assertEqual([], check.unmatched(path.read_text(encoding="utf-8"), files), path.name)


if __name__ == "__main__":
    unittest.main()
