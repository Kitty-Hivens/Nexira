#!/usr/bin/env python3
# Holds every module to naming what it carries from others.
#
# A font, an icon set or a native library a module keeps in its own sources ships under a license of its own, and the
# page of licenses names it only when the module does, in the third-party.json beside its build file. This scan fails
# where a module carries such a file that its third-party.json does not list, where the license text it points at is not
# among its resources, and where it lists a file that is not there. The libraries of the class path are the assembly's
# build's to name, from gradle/third-party.json, and this scan does not look at them.

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from _modules import source_dirs

ROOT = Path(__file__).resolve().parent.parent

# What counts as carried from others: faces and native code. Pictures are the launcher's own.
CARRIED = (".ttf", ".otf", ".so", ".dll", ".dylib", ".jnilib")

# Sources that do not ship.
SKIPPED = ("/build/", "/src/test/", "/src/jvmTest/", "/src/desktopTest/", "/src/commonTest/", "/src/androidUnitTest/")

# Modules outside what any assembly ships.
OUTSIDE = ("examples/", "dev-tools/")


def carried(module: Path) -> set[str]:
    found = set()
    for path in (module / "src").rglob("*"):
        text = path.as_posix()
        if path.is_file() and path.suffix.lower() in CARRIED and not any(s in text for s in SKIPPED):
            found.add(path.name)
    return found


def resource_exists(module: Path, resource: str) -> bool:
    relative = resource.lstrip("/")
    return any(root.is_dir() and (root / relative).is_file() for root in (module / "src").glob("*/resources"))


def problems(module: Path) -> list[str]:
    name = module.relative_to(ROOT).as_posix()
    files = carried(module)
    notice = module / "third-party.json"
    if not notice.is_file():
        return [f"{name}: carries {sorted(files)} and has no third-party.json naming them"] if files else []
    found: list[str] = []
    try:
        components = json.loads(notice.read_text(encoding="utf-8"))["components"]
    except (ValueError, KeyError) as error:
        return [f"{name}/third-party.json: not a list of components ({error})"]
    listed = set()
    for component in components:
        for key in ("kind", "name", "license"):
            if not component.get(key):
                found.append(f"{name}/third-party.json: a component has no {key}")
        listed.update(component.get("files", []))
        text = component.get("text")
        if text and not resource_exists(module, text):
            found.append(f"{name}/third-party.json: {component.get('name')}'s license text {text} is not among the module's resources")
    found += [f"{name}: carries {f} and its third-party.json names it under no component" for f in sorted(files - listed)]
    found += [f"{name}/third-party.json: lists {f}, which the module does not carry" for f in sorted(listed - files)]
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--strict", action="store_true", help="exit non-zero on any finding")
    args = parser.parse_args()
    modules = [m for m in source_dirs(ROOT) if not any(m.relative_to(ROOT).as_posix().startswith(o) for o in OUTSIDE)]
    found = [p for m in modules for p in problems(m)]
    for line in found:
        print(line)
    if found:
        print(f"\n{len(found)} thing(s) carried from others without their license named")
    return 1 if found and args.strict else 0


if __name__ == "__main__":
    sys.exit(main())
