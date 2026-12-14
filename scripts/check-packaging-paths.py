#!/usr/bin/env python3
# Holds the packaging files to Gradle projects that exist.
#
# The installer script and the release workflow name a project's build directory by
# hand, as text, and only the release job for one OS ever reads them. So a project
# renamed in the Gradle build leaves them pointing at nothing, every test and every
# pull request stays green, and the first thing that notices is the tag: the 2.4.8
# cut built every artifact, failed Inno Setup on "No files found matching
# app\build\customJpackageImage\Nexira\*", and published nothing.
#
# This reads every <name>/build/ and <name>\build\ a packaging file names and fails
# when <name> is not a project directory with a build file. Mechanical only: whether
# the path points at the RIGHT project is a human question.

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# What names a build directory by hand. The workflows that only call Gradle tasks are
# left out: a task name that no longer exists fails the build on its own.
FILES = (
    "setup.iss",
    ".github/workflows/build_release.yml",
    "scripts/build-appimage.sh",
)

# `<path>/build/` or `<path>\build\`. More than one segment, because a project now lives inside a
# folder of its kind (apps/legacy-app), and a line often carries a prefix of its own as well, a
# workspace variable say. So the whole run of segments is read and the tails of it are what decide.
PATTERN = re.compile(r"(?:^|[\s\"'=(/\\])([A-Za-z][\w.-]*(?:[/\\][A-Za-z][\w.-]*)*)[/\\]build[/\\]")

# Names that are not projects: jpackage lays an `app` directory inside what it builds,
# and the launcher's own update layer is called `app` too.
NOT_PROJECTS = frozenset({"lib", "Contents"})


def is_project(name: str) -> bool:
    directory = ROOT / name
    return directory.is_dir() and any((directory / f).is_file() for f in ("build.gradle.kts", "build.gradle"))


def names_a_project(captured: str) -> bool:
    """Whether any tail of the captured path is a project, which is what a prefix in the line leaves."""
    parts = re.split(r"[/\\]", captured)
    return any(is_project("/".join(parts[at:])) for at in range(len(parts)))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--strict", action="store_true", help="kept for the shape every check script has")
    parser.parse_args()

    bad = []
    for relative in FILES:
        path = ROOT / relative
        if not path.is_file():
            bad.append(f"{relative}: the packaging file this checks is gone")
            continue
        for number, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            if line.lstrip().startswith((";", "#")):
                continue
            for name in PATTERN.findall(line):
                if re.split(r"[/\\]", name)[-1] in NOT_PROJECTS or names_a_project(name):
                    continue
                bad.append(f"{relative}:{number}: names {name}/build/, and {name} is no Gradle project")

    for line in bad:
        print(line, file=sys.stderr)
    if bad:
        print(f"\n{len(bad)} packaging path(s) point at a project that does not exist.", file=sys.stderr)
        return 1
    print("packaging paths: every build directory named belongs to a project")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
