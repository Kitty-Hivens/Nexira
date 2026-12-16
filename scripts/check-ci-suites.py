#!/usr/bin/env python3
# Fails when a module's test suite is one nothing runs.
#
# Gradle runs the tasks it is given and says nothing about the ones it is not, so
# a suite CI does not ask for is a suite that has never run and never reported.
# That is not hypothetical and it has happened three times here: the widget
# kernel's default-layout drift guard sat red on both branches through several
# releases because :kernel:widget-model:test was absent from the workflow, the widget
# loader was absent for as long again, and :apps:android-app's three tests had never
# run at all because the scanner could not see a module whose include() sits
# behind a condition.
#
# What the workflows name changed, and so did this. CI used to spell out about a
# hundred task names, in the pull-request workflow AND again byte for byte in the
# release one, with only the first of the two checked here -- so a suite added to
# one and forgotten in the other was unguarded on the run that gates a tag, which
# is what happened to the toolkit modules. Both now run one task, `moduleTests`,
# which the root build registers over every subproject. A list nobody writes is a
# list nobody can forget to extend.
#
# So the question here is no longer "is this module in the list". It is whether
# anything reaches the module at all, which has three answers:
#
#   - an ordinary module is reached by `moduleTests`;
#   - an Android APPLICATION is not, deliberately: its `test` is a lifecycle task
#     over every variant, so asking for it builds the whole application and needs
#     an SDK the three-OS job does not install. Its suite is named by the Android
#     job instead, and has to be named somewhere;
#   - buildSrc is a build of its own, so it runs on a line of its own.
#
# Both directions are still checked. A module whose suite nothing runs is the
# first; a task named in a workflow whose module has no tests is a rename that
# will fail the whole step the next time it fires.

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

from _modules import source_dirs

ROOT = Path(__file__).resolve().parent.parent
WORKFLOWS = [
    ROOT / ".github" / "workflows" / "tests.yml",
    ROOT / ".github" / "workflows" / "build_release.yml",
]
ROOT_BUILD = ROOT / "build.gradle.kts"

SOURCE_EXTS = {".kt", ".java"}
# JUnit 4 and 5 both, plus kotlin.test, which is what most of this tree uses.
TEST_MARKER = re.compile(r"^\s*@Test\b", re.MULTILINE)
# `:module:test` / `:experimental:client-boot:test`, a whole word of the command.
TASK_WORD = re.compile(r":[A-Za-z0-9\-]+(?::[A-Za-z0-9\-]+)*:[A-Za-z]*[Tt]est[A-Za-z]*")

# The task both workflows run, and what the root build has to do for it to mean anything.
AGGREGATE = "moduleTests"
REGISTERS = f'tasks.register("{AGGREGATE}")'
OVER_SUBPROJECTS = "rootProject.subprojects"

# The halves the aggregate is run in, see nexira.tests in the root build. A run that names one and not the other
# leaves the tests of the other unrun with every module still reached.
HALVES = ("-Pnexira.tests=logic", "-Pnexira.tests=integration")

# buildSrc's suite cannot be named from the root build, so a workflow runs it on
# its own line, and this is the line it has to have.
BUILD_LOGIC_RUN = "./gradlew -p buildSrc test"

# How an Android application declares itself, in either spelling the build uses.
ANDROID_APPLICATION = ("libs.plugins.android.application", "com.android.application")


def _is_test_source_set(path: Path) -> bool:
    """A test source set, as opposed to main: `test`, anything `*Test`, and `testFixtures`."""
    name = path.name
    return name == "test" or name.endswith("Test") or name == "testFixtures"


def test_counts(module: Path) -> dict[str, int]:
    """Test source set name -> test count, for the sets of [module] that hold any."""
    out: dict[str, int] = {}
    for source_set in (p for p in (module / "src").iterdir() if p.is_dir() and _is_test_source_set(p)):
        count = 0
        for f in source_set.rglob("*"):
            if f.suffix in SOURCE_EXTS and f.is_file():
                count += len(TEST_MARKER.findall(f.read_text(encoding="utf-8", errors="replace")))
        if count:
            out[source_set.name] = count
    return out


def is_android_application(module: Path) -> bool:
    """Whether [module] is an Android application, which `moduleTests` leaves out on purpose."""
    build = module / "build.gradle.kts"
    if not build.is_file():
        return False
    script = build.read_text(encoding="utf-8")
    return any(mark in script for mark in ANDROID_APPLICATION)


def module_suites() -> dict[str, tuple[str, int, bool]]:
    """Gradle path -> (task name, test count, is an Android application) for every module that has tests."""
    out: dict[str, tuple[str, int, bool]] = {}
    for module in source_dirs(ROOT):
        rel = module.relative_to(ROOT).as_posix()
        # buildSrc runs as a build of its own, see BUILD_LOGIC_RUN.
        if rel == "buildSrc":
            continue
        counts = test_counts(module)
        if not counts:
            continue
        # A multiplatform module targeting the desktop runs its tests under desktopTest, not test.
        task = "desktopTest" if (module / "src" / "desktopTest").is_dir() else "test"
        out[":" + rel.replace("/", ":")] = (task, sum(counts.values()), is_android_application(module))
    return out


def run_values(workflow: str) -> list[str]:
    """
    The value of every `run:` key in [workflow], as YAML gives it to the shell: a
    folded block (`>`, `>-`) has its lines joined by spaces and a blank line kept
    as a line break, a literal block (`|`) keeps its lines, and a plain value is
    itself. A `#` line inside a block is part of the value, not a YAML comment.
    """
    lines = workflow.splitlines()
    values: list[str] = []
    i = 0
    while i < len(lines):
        match = re.match(r"^(\s*)(?:-\s+)?run:\s*(.*)$", lines[i])
        if match is None:
            i += 1
            continue
        indent = len(match.group(1))
        rest = match.group(2).strip()
        i += 1
        if not rest or rest[0] not in ">|":
            values.append(rest)
            continue
        block: list[str] = []
        while i < len(lines) and (not lines[i].strip() or len(lines[i]) - len(lines[i].lstrip()) > indent):
            block.append(lines[i].strip())
            i += 1
        while block and not block[-1]:
            block.pop()
        if rest[0] == "|":
            values.append("\n".join(block))
        else:
            folded = ""
            for line in block:
                if not line:
                    folded += "\n"
                else:
                    folded += ("" if not folded or folded.endswith("\n") else " ") + line
            values.append(folded)
    return values


def shell_commands(workflow: str) -> list[list[str]]:
    """The words of every command line the shell runs for [workflow], each cut at the word a `#` starts, as bash cuts a comment."""
    commands: list[list[str]] = []
    for value in run_values(workflow):
        for line in value.split("\n"):
            words: list[str] = []
            for word in line.split():
                if word.startswith("#"):
                    break
                words.append(word)
            if words:
                commands.append(words)
    return commands


def workflow_files() -> list[Path]:
    """The workflows that exist, plus any reusable workflow they call, since the steps may live there."""
    found = [w for w in WORKFLOWS if w.is_file()]
    called: list[Path] = []
    for workflow in found:
        for match in re.finditer(r"uses:\s*\./(\.github/workflows/[A-Za-z0-9_.\-]+\.ya?ml)", workflow.read_text(encoding="utf-8")):
            path = ROOT / match.group(1)
            if path.is_file() and path not in found and path not in called:
                called.append(path)
    return found + called


def workflow_words() -> set[str]:
    """Every word the shell sees across the workflows, which is where a task name has to appear to run."""
    words: set[str] = set()
    for workflow in workflow_files():
        text = workflow.read_text(encoding="utf-8")
        words |= {word for command in shell_commands(text) for word in command}
    return words


def aggregate_registered() -> bool:
    """Whether the root build registers the aggregate over its subprojects, without which it reaches nothing."""
    if not ROOT_BUILD.is_file():
        return False
    script = ROOT_BUILD.read_text(encoding="utf-8")
    return REGISTERS in script and OVER_SUBPROJECTS in script


def build_logic_unrun(words: set[str]) -> bool:
    """Whether buildSrc has tests that no workflow asks for."""
    tests = ROOT / "buildSrc" / "src" / "test"
    if not tests.is_dir():
        return False
    has_tests = any(
        TEST_MARKER.search(f.read_text(encoding="utf-8", errors="replace"))
        for f in tests.rglob("*")
        if f.suffix in SOURCE_EXTS and f.is_file()
    )
    listed = any(" ".join(command) == BUILD_LOGIC_RUN for workflow in workflow_files() for command in shell_commands(workflow.read_text(encoding="utf-8")))
    return has_tests and not listed


def main() -> int:
    parser = argparse.ArgumentParser(description="Test-suite coverage gate for CI.")
    parser.add_argument(
        "--strict",
        action="store_true",
        help="exit 1 if any suite is unrun or any named task has no tests (CI uses this).",
    )
    args = parser.parse_args()

    suites = module_suites()
    words = workflow_words()
    named = {word for word in words if TASK_WORD.fullmatch(word)}
    aggregated = AGGREGATE in words and aggregate_registered()

    problems: list[str] = []

    if AGGREGATE not in words:
        problems.append(f"[unrun] no workflow runs {AGGREGATE}, so no module's suite runs at all")
    elif not aggregate_registered():
        problems.append(
            f"[unrun] {ROOT_BUILD.name} does not register {AGGREGATE} over {OVER_SUBPROJECTS}, "
            f"so the task the workflows run reaches nothing"
        )

    for workflow in workflow_files():
        runs = [c for c in shell_commands(workflow.read_text(encoding="utf-8")) if AGGREGATE in c]
        halves = [h for h in HALVES if any(h in c for c in runs)]
        if halves and len(halves) < len(HALVES) and not any(h not in c for c in runs for h in halves):
            problems.append(f"[unrun] {workflow.name} runs {AGGREGATE} with {halves[0]} alone, so the other half never runs")

    for path, (task, count, android) in sorted(suites.items()):
        if android:
            if f"{path}:{task}" not in named:
                problems.append(
                    f"[unrun] {path}:{task} has {count} test(s) and is an Android application, which {AGGREGATE} "
                    f"leaves out, so a workflow has to name it"
                )
        elif not aggregated:
            problems.append(f"[unrun] {path}:{task} has {count} test(s) and nothing reaches it")

    known = {f"{p}:{v[0]}" for p, v in suites.items()}
    for task in sorted(named - known):
        problems.append(f"[stale] {task} is named in a workflow but that module has no tests under that name")

    if build_logic_unrun(words):
        problems.append(f"[unrun] buildSrc has tests and no workflow has a '{BUILD_LOGIC_RUN}' step")

    if not problems:
        total = sum(v[1] for v in suites.values())
        reached = sum(1 for v in suites.values() if not v[2])
        print(f"check-ci-suites: {len(suites)} module suites, {total} tests. {reached} through {AGGREGATE}, the rest named.")
        return 0

    for line in problems:
        print(line)
    return 1 if args.strict else 0


if __name__ == "__main__":
    sys.exit(main())
