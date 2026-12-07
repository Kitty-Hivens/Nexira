#!/usr/bin/env python3
"""The module census: how many parts of this launcher are modules, and what stands in the way of the rest.

A part is every Gradle subproject except the applications, the benches, the worked examples and the dev
tools. A part's main dependency on another project is ALLOWED when that project is an API, one of the
kernel's own, or one of the shared artifacts named below. Everything else is counted against the part
that names it, and is called a blocker here.

The point of this script is that the number it prints can be checked. A count carried in somebody's head
is a count nobody can argue with, and the first two attempts at this one disagreed with each other
because the rule was never written down.

It reads build files and nothing else, so it is cheap and it needs no build. What it CANNOT answer is
whether a part ought to be a shared artifact: that is a judgement about whether a change in the thing can
break somebody who named nothing, and no property of the dependency graph decides it. The two sets below
are therefore maintained by hand, and a wrong entry in them invents or hides offences. ARTIFACTS is where
that goes wrong most easily: leaving one out reports a whole column of parts as dirty for naming
something they are entitled to name.

    python3 scripts/module-census.py            # the counts and what holds the most
    python3 scripts/module-census.py --parts     # every part with its blockers

Main is told from test by the enclosing source set, never by the configuration name: in a Kotlin
Multiplatform build file the function is `implementation` whatever the source set, so a parser that reads
the function name alone counts test dependencies as main and reports parts as dirty that are not.
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))

from _modules import module_dirs  # noqa: E402

# The kernel and what sits under it. A part may compile against these the way it compiles against an API.
KERNEL = {
    ":widget-api",
    ":widget-model",
    ":services",
    ":module-api",
    ":module-model",
    ":module-loader",
    ":scope",
}

# Things no module owns as a subject, which anything may depend on freely.
ARTIFACTS = {
    ":files",
    ":http",
    ":transfers",
    ":clock",
    ":cache",
    ":redaction",
    ":machine",
    ":jvm-args",
    ":file-manifest",
    ":pictures",
    ":read-only-stores",
    ":loaders:kit",
    ":sdl-keys",
    ":pixel-art",
    ":ui-puppet",
    ":skinema",
    ":libsound",
}

# Library modules: they own no subject, and they publish an API id with a version that the parts
# naming them declare in their own requires or uses. Allowed for that reason and not by their name,
# which is also why the list is here rather than derived: what justifies each entry is
# ModuleRequirementsTest holding every declaration to what the classes actually name.
LIBRARY_MODULES = {
    ":ui-layers",
    ":nx-ui",
}

# An application, a bench, a worked example or a tool is not a part.
NOT_A_PART = ("app", "legacy-app")
NOT_A_PART_UNDER = ("examples/", "dev-tools/")

DEPENDENCY = re.compile(r"(\w+)\(project\(\"(:[\w:.\-]+)\"\)\)")
SOURCE_SET = re.compile(r"(?:getByName|create)\(\"(\w+)\"\)")


def parts() -> dict[str, Path]:
    found = {}
    for directory in module_dirs(ROOT):
        if not (directory / "src").is_dir():
            continue
        rel = directory.relative_to(ROOT).as_posix()
        if rel in NOT_A_PART or rel.startswith(NOT_A_PART_UNDER) or "bench" in rel:
            continue
        found[":" + rel.replace("/", ":")] = directory
    return found


def main_dependencies(build: Path) -> set[str]:
    """Project dependencies that land on a main compile class path."""
    if not build.is_file():
        return set()
    found: set[str] = set()
    depth = 0
    # The named source-set blocks we are inside, each with the brace depth it opened at.
    enclosing: list[tuple[int, str]] = []
    for line in build.read_text(encoding="utf-8").split("\n"):
        named = SOURCE_SET.search(line)
        opens = line.count("{")
        closes = line.count("}")
        if named:
            enclosing.append((depth + opens, named.group(1)))
        for configuration, project in DEPENDENCY.findall(line):
            source_set = enclosing[-1][1] if enclosing else ""
            if "test" not in configuration.lower() and "Test" not in source_set:
                found.add(project)
        depth += opens - closes
        while enclosing and depth < enclosing[-1][0]:
            enclosing.pop()
    return found


def allowed(project: str) -> bool:
    return project.endswith("-api") or project in KERNEL or project in ARTIFACTS or project in LIBRARY_MODULES


def main() -> int:
    arguments = argparse.ArgumentParser(description="Count the parts whose dependencies are clean.")
    arguments.add_argument("--parts", action="store_true", help="list every part with its blockers")
    options = arguments.parse_args()

    rows = []
    for path, directory in sorted(parts().items()):
        blockers = sorted(x for x in main_dependencies(directory / "build.gradle.kts") if not allowed(x))
        rows.append((path, blockers))

    clean = [path for path, blockers in rows if not blockers]
    print(f"parts: {len(rows)}   clean: {len(clean)}   with blockers: {len(rows) - len(clean)}")

    blocks: dict[str, list[str]] = {}
    for path, blockers in rows:
        for blocker in blockers:
            blocks.setdefault(blocker, []).append(path)

    print()
    print("what holds the most:")
    for blocker, held in sorted(blocks.items(), key=lambda pair: -len(pair[1])):
        if len(held) < 2:
            continue
        sole = [path for path, blockers in rows if blockers == [blocker]]
        print(f"  {len(held):3} blocks, sole blocker of {len(sole):2}  {blocker}")

    one_away = [(path, blockers[0]) for path, blockers in rows if len(blockers) == 1]
    print()
    print(f"one move away ({len(one_away)}):")
    for path, blocker in sorted(one_away, key=lambda pair: (pair[1], pair[0])):
        print(f"  {path:38} waits on {blocker}")

    if options.parts:
        print()
        print("every part with blockers:")
        for path, blockers in rows:
            if blockers:
                print(f"  {path:38} {' '.join(blockers)}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
