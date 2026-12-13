"""The matrix gate reads the workflow the way bash runs it and the aggregate the way Gradle builds it.

Run with `python3 -m unittest discover -s scripts/tests`, which the suite-lint workflow does.
"""

from __future__ import annotations

import importlib.util
import sys
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(SCRIPTS))
_spec = importlib.util.spec_from_file_location("check_ci_suites", SCRIPTS / "check-ci-suites.py")
check = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check)

STEP = """
      - name: Run unit tests
        run: >-
          ./gradlew
          :a:test :b:test
{middle}
          :c:test
          --continue
"""


def tasks(workflow: str) -> set[str]:
    words = [word for command in check.shell_commands(workflow) for word in command]
    return {word for word in words if check.TASK_WORD.fullmatch(word)}


class RunLineTest(unittest.TestCase):

    def test_a_folded_block_is_one_command(self):
        self.assertEqual({":a:test", ":b:test", ":c:test"}, tasks(STEP.format(middle="")))

    def test_a_hash_line_inside_the_block_drops_every_later_task(self):
        found = tasks(STEP.format(middle="          # the look modules below"))
        self.assertEqual({":a:test", ":b:test"}, found, "bash reads the folded block as one line and the # starts a comment")

    def test_a_trailing_note_drops_the_rest_of_the_command(self):
        found = tasks(STEP.format(middle="          :d:test # added later"))
        self.assertEqual({":a:test", ":b:test", ":d:test"}, found)

    def test_a_task_named_only_in_a_yaml_comment_runs_nothing(self):
        workflow = "      # :z:test was absent here\n" + STEP.format(middle="")
        self.assertNotIn(":z:test", tasks(workflow))

    def test_a_hash_inside_a_word_is_not_a_comment(self):
        found = tasks(STEP.format(middle="          -Pnote=a#b :d:test"))
        self.assertIn(":d:test", found)

    def test_the_build_logic_line_is_found_as_a_command(self):
        workflow = "      - name: Logic\n        run: ./gradlew -p buildSrc test\n"
        self.assertIn(check.BUILD_LOGIC_RUN.split(), check.shell_commands(workflow))
        commented = "      - name: Logic\n        run: echo skipped # ./gradlew -p buildSrc test\n"
        self.assertNotIn(check.BUILD_LOGIC_RUN.split(), check.shell_commands(commented))


class AggregateTest(unittest.TestCase):
    """The task the workflows run, and what the root build has to do for it to reach anything."""

    def test_the_root_build_registers_the_aggregate_over_its_subprojects(self):
        self.assertTrue(check.aggregate_registered())

    def test_a_root_build_that_registers_nothing_reaches_nothing(self):
        kept = check.ROOT_BUILD
        try:
            check.ROOT_BUILD = SCRIPTS / "tests" / "no-such-build.gradle.kts"
            self.assertFalse(check.aggregate_registered())
        finally:
            check.ROOT_BUILD = kept


class AndroidApplicationTest(unittest.TestCase):
    """An Android application is left out of the aggregate, and told by its plugin rather than by its name."""

    def test_the_android_app_is_recognised_as_an_application(self):
        self.assertTrue(check.is_android_application(check.ROOT / "apps/android-app"))

    def test_an_ordinary_module_is_not(self):
        self.assertFalse(check.is_android_application(check.ROOT / "widget-model"))

    def test_a_module_with_no_build_file_is_not(self):
        self.assertFalse(check.is_android_application(check.ROOT / "scripts"))


class SuiteTest(unittest.TestCase):
    """What the gate believes about this repository, which is what it is for."""

    def setUp(self):
        self.suites = check.module_suites()

    def test_the_android_app_is_seen_at_all(self):
        """Its include() sits behind a condition, and an anchored pattern hid it: three tests ran nowhere."""
        self.assertIn(":apps:android-app", self.suites, "the scanner cannot see the Android app again")
        self.assertTrue(self.suites[":apps:android-app"][2], "it is an application and must be marked as one")

    def test_a_multiplatform_module_runs_under_desktopTest(self):
        self.assertEqual("desktopTest", self.suites[":ui:nx-ui"][0])

    def test_a_plain_module_runs_under_test(self):
        self.assertEqual("test", self.suites[":kernel:widget-model"][0])

    def test_both_workflows_and_what_they_call_are_read(self):
        names = {f.name for f in check.workflow_files()}
        self.assertIn("tests.yml", names)
        self.assertIn("build_release.yml", names)
        self.assertIn("unit-tests.yml", names, "the workflow they both call carries the steps and must be read")


if __name__ == "__main__":
    unittest.main()
