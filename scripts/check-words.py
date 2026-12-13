#!/usr/bin/env python3
# Keeps the launcher's own table of words inside the host.
#
# The host's words (dev.hivens.ui.i18n.nexiraStrings, NexiraStrings, modrinthCategory in
# :client-i18n) are the words of the code that still lives in app. A module carries
# its own words (CompiledModule.strings, read through i18n-api), so a part cut out of the
# host takes its keys with it. This scan fails the build where a module other than the host
# depends on :engine:client-i18n or names the host's table, which is how a cut would carry the old
# words along instead.
#
# It also fails where a module with its own words looks a key up by a literal that its own
# English table lacks: such a word shows on screen as its key, the way a cut that left the key
# behind in the host's table shows it. The build's translation check says the same as a warning.
#
# And it fails where an API module ships a table of words: an API is the lookup and the keys a
# module compiles against, the words are each module's own, which the language module takes in
# one module at a time.
#
# Mechanical only. Which keys a cut takes is a human question.

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

from _modules import module_dirs

ROOT = Path(__file__).resolve().parent.parent

EXCLUDE_PATH_FRAGMENTS = ("/build/", "/.gradle/", "/.idea/")

# The table itself, and the host that still reads it.
OWNERS = ("engine/client-i18n/", "apps/legacy-app/")

DEPENDENCY = re.compile(r'project\(":engine:client-i18n"\)')
NAMES = re.compile(r"\b(?:nexiraStrings|NexiraStrings|modrinthCategory)\b")
LOOKUP = re.compile(r'\.text\(\s*"([^"\\$]+)"')


def strip_comment(line: str) -> str:
    body = line.split("//", 1)[0]
    return "" if body.lstrip().startswith(("*", "/*")) else body


def violations() -> list[tuple[str, int, str]]:
    found: list[tuple[str, int, str]] = []
    for module in module_dirs(ROOT):
        rel_module = module.relative_to(ROOT).as_posix() + "/"
        if rel_module.startswith(OWNERS):
            continue
        build = module / "build.gradle.kts"
        if build.is_file():
            for n, line in enumerate(build.read_text(encoding="utf-8").splitlines(), start=1):
                if DEPENDENCY.search(strip_comment(line)):
                    found.append((build.relative_to(ROOT).as_posix(), n, "depends on :client-i18n, the host's words: carry the module's own"))
        src = module / "src"
        if not src.is_dir():
            continue
        for path in sorted(src.rglob("*.kt")):
            rel = path.relative_to(ROOT).as_posix()
            if any(frag in "/" + rel for frag in EXCLUDE_PATH_FRAGMENTS):
                continue
            for n, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), start=1):
                if NAMES.search(strip_comment(line)):
                    found.append((rel, n, "names the host's table of words: read the module's own through i18n-api"))
        found.extend(unknown_lookups(module))
        found.extend(api_tables(module))
    return found


def is_api(module: Path) -> bool:
    name = module.name
    return name.endswith("-api") or name in ("widget-api", "widget-model")


def api_tables(module: Path) -> list[tuple[str, int, str]]:
    if not is_api(module):
        return []
    tables = [p for p in (module / "src").glob("*Main/resources/**/*.properties") if not any(f in "/" + p.as_posix() for f in EXCLUDE_PATH_FRAGMENTS)]
    return [(p.relative_to(ROOT).as_posix(), 1, "an API ships a table of words: words are the module's own, not the API's") for p in sorted(tables)]


def english_keys(table: Path) -> set[str]:
    keys: set[str] = set()
    for line in table.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and line[0] not in "#!" and "=" in line:
            keys.add(line.split("=", 1)[0].strip())
    return keys


def unknown_lookups(module: Path) -> list[tuple[str, int, str]]:
    tables = sorted((module / "src" / "jvmSharedMain" / "resources" / "i18n").glob("*/en.properties"))
    if len(tables) != 1:
        return []
    own = english_keys(tables[0])
    found: list[tuple[str, int, str]] = []
    for path in sorted((module / "src").glob("*Main/**/*.kt")):
        rel = path.relative_to(ROOT).as_posix()
        if any(frag in "/" + rel for frag in EXCLUDE_PATH_FRAGMENTS):
            continue
        for n, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), start=1):
            for key in LOOKUP.findall(strip_comment(line)):
                if key not in own:
                    found.append((rel, n, f"looks up '{key}', which the module's own words lack, so it shows as written"))
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description="The host's words used outside the host.")
    parser.add_argument("--strict", action="store_true", help="exit non-zero on any finding")
    args = parser.parse_args()

    found = violations()
    for rel, n, message in found:
        print(f"{rel}:{n}: {message}")
    if not found:
        print("words: only the host reads its own table of words, and every module finds the words it looks up")
        return 0
    print(f"\n{len(found)} site(s) reach the host's words from outside the host or look up a word the module lacks")
    return 1 if args.strict else 0


if __name__ == "__main__":
    sys.exit(main())
