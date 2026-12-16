#!/usr/bin/env python3
"""Which projects declare a dependency their own compiled classes never name.

Taking something out of an artifact everybody already depends on leaves a trail of declarations nothing
needs. `:artifacts:transfers` came out of `client-core`, so everything that depended on the engine could already see
`TransferEngine` without declaring anything, and twenty projects were given the dependency at once to get the
tree green. Finding the real consumers by searching the sources does not work: the type arrives through the
signature of an interface a project implements, through the default value of a parameter in somebody else's
function, and through an inferred return type, and in none of those cases does the name appear in the file.

So this reads what `ModuleRequirementsTest` reads, one level down: the class constants of a project's own
compiled classes, which name every type its code touches however that type arrived. A declaration that no
class of that project names is a candidate to drop, and the compiler is the judge of whether it goes.

It needs compiled classes, so it is run after a build. A project with none is counted and named rather than
passed over in silence, since a scanner that judged nothing would otherwise read as a scanner that found
nothing.

`--strict` fails on the artifacts the engine's extraction produced, which is where the trail comes from and
where it is worth keeping the tree honest. Everything else is reported and not failed on: a KSP processor, a
test fixture and a resource-only dependency are all declared on purpose and named by nothing.
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from _modules import module_dirs

ROOT = Path(__file__).resolve().parent.parent

# A `dev/hivens/...` name as it appears in a class file's constant pool, descriptors included.
CLASS_NAME = re.compile(rb"dev/hivens(/[A-Za-z0-9_$]+)+")
PACKAGE = re.compile(r"^package\s+([\w.]+)", re.M)
PROJECT_DEP = re.compile(r'project\("(:[\w:.\-]+)"\)')

# What came out of `client-core` and the launcher as an artifact of its own. Each one was handed to every
# project that could already see it, so each one is where a declaration nothing needs comes from. A new
# artifact belongs in this list with the change that creates it.
EXTRACTED = (
    ":artifacts:cache",
    ":artifacts:clock",
    ":artifacts:file-manifest",
    ":artifacts:files",
    ":artifacts:http",
    ":artifacts:jvm-args",
    ":loaders:kit",
    ":artifacts:machine",
    ":artifacts:pictures",
    ":artifacts:read-only-stores",
    ":artifacts:redaction",
    ":artifacts:settings-files",
    ":artifacts:transfers",
)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--strict", action="store_true", help="exit 1 when an extracted artifact is declared and never named")
    parser.add_argument("--all", action="store_true", help="report every project, not only the extracted artifacts")
    args = parser.parse_args()

    projects = {path_of(p): p for p in module_dirs(ROOT) if (p / "src").is_dir()}

    owner: dict[str, set[str]] = {}
    for gradle_path, directory in projects.items():
        for source in (directory / "src").rglob("*.kt"):
            if "/build/" in source.as_posix():
                continue
            found = PACKAGE.search(source.read_text(encoding="utf-8", errors="replace"))
            if found:
                owner.setdefault(found.group(1), set()).add(gradle_path)

    shared_packages = {pkg: names for pkg, names in owner.items() if len(names) > 1}

    declared: dict[str, set[str]] = {}
    for gradle_path, directory in projects.items():
        build = directory / "build.gradle.kts"
        declared[gradle_path] = set(PROJECT_DEP.findall(build.read_text(encoding="utf-8"))) if build.is_file() else set()

    named: dict[str, set[str]] = {}
    unbuilt: list[str] = []
    for gradle_path, directory in projects.items():
        classes = directory / "build" / "classes"
        files = list(classes.rglob("*.class")) if classes.is_dir() else []
        if not files:
            unbuilt.append(gradle_path)
            continue
        owners: set[str] = set()
        for class_file in files:
            for match in CLASS_NAME.finditer(class_file.read_bytes()):
                owners |= owner_of(match.group(0).decode().replace("/", "."), owner)
        named[gradle_path] = owners - {gradle_path}

    problems: list[str] = []
    reported = 0
    for gradle_path in sorted(named):
        extra = sorted(declared[gradle_path] - named[gradle_path])
        if not extra:
            continue
        theirs = [dep for dep in extra if dep in EXTRACTED]
        if theirs:
            problems.append(f"{gradle_path} declares {', '.join(theirs)} and names none of them")
        if args.all:
            reported += len(extra)
            print(f"{gradle_path}: declares and never names {' '.join(extra)}")

    if shared_packages:
        print(f"artifact-deps: {len(shared_packages)} package(s) more than one project writes into, attributed to none:")
        for pkg, names in sorted(shared_packages.items()):
            print(f"    {pkg} <- {' '.join(sorted(names))}")

    if unbuilt:
        print(f"artifact-deps: {len(unbuilt)} project(s) with no compiled classes, not looked at: {' '.join(unbuilt)}")

    for problem in problems:
        print(f"[unused] {problem}")

    print(f"artifact-deps: {len(named)} project(s) read, {len(problems)} declaring an extracted artifact nothing names.")
    if args.all:
        print(f"artifact-deps: {reported} declaration(s) nothing names, every project counted.")

    return 1 if (args.strict and problems) else 0


def path_of(directory: Path) -> str:
    return ":" + directory.relative_to(ROOT).as_posix().replace("/", ":")


def owner_of(class_name: str, owner: dict[str, set[str]]) -> set[str]:
    """The project that writes the longest package [class_name] sits in, or none where more than one does."""
    package = class_name.rsplit(".", 1)[0]
    while package.count(".") >= 2:
        if package in owner:
            names = owner[package]
            return set(names) if len(names) == 1 else set()
        package = package.rpartition(".")[0]
    return set()


if __name__ == "__main__":
    sys.exit(main())
