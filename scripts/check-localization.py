#!/usr/bin/env python3
# Finds faults in localization that the compiler does not see:
#
#   - Cyrillic text in a string literal of shipped code. It should be a localization key.
#   - A key that a module reads and its English file does not have. The interface would show the key itself.
#   - A module that reads the launcher's own strings (client-i18n). A module ships its own.
#   - Localization files inside an API module. They belong to the module that shows the text.

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

from _modules import module_dirs, source_dirs

ROOT = Path(__file__).resolve().parent.parent

# The launcher's own strings, and the host that reads them.
HOST = ("engine/client-i18n/", "apps/legacy-app/")

# A language is named in itself, whatever the interface speaks.
LANGUAGE_NAMES = "modules/i18n/src/jvmSharedMain/kotlin/dev/hivens/i18n/Languages.kt"

# Written with chr() so this file stays ASCII.
CYRILLIC = re.compile('"[^"]*[' + chr(0x0400) + "-" + chr(0x04FF) + ']+[^"]*"')
# The key in an annotation is looked up elsewhere.
ANNOTATION = re.compile(r'@\w+\s*\([^)]*\)|\bdisplayName\s*=\s*"[^"]*"')
HOST_DEPENDENCY = re.compile(r'project\(":engine:client-i18n"\)')
HOST_STRINGS = re.compile(r"\b(?:nexiraStrings|NexiraStrings|modrinthCategory)\b")
LOOKUP = re.compile(r'\.text\(\s*"([^"\\$]+)"')


def code(line: str) -> str:
    """[line] without its comment."""
    body = line.split("//", 1)[0]
    return "" if body.lstrip().startswith(("*", "/*")) else body


def is_api(module: Path) -> bool:
    return module.name.endswith("-api") or module.name == "widget-model"


def files(module: Path, pattern: str, shipped: bool) -> list[Path]:
    """The source files of [module] that match [pattern], without its tests when [shipped]."""
    sets = [s for s in (module / "src").iterdir() if s.is_dir() and (not shipped or s.name == "main" or s.name.endswith("Main"))]
    return sorted(p for s in sets for p in s.glob(pattern))


def english_keys(module: Path) -> set[str] | None:
    """The keys of the module's only English file, or None where it has none or several."""
    english = files(module, "resources/i18n/*/en.properties", shipped=True)
    if len(english) != 1:
        return None
    lines = (line.strip() for line in english[0].read_text(encoding="utf-8").splitlines())
    return {line.split("=", 1)[0].strip() for line in lines if line and line[0] not in "#!" and "=" in line}


def faults(module: Path) -> list[tuple[Path, int, str]]:
    found: list[tuple[Path, int, str]] = []
    host = (module.relative_to(ROOT).as_posix() + "/").startswith(HOST)
    build = module / "build.gradle.kts"
    if build.is_file() and not host:
        for n, line in enumerate(build.read_text(encoding="utf-8").splitlines(), start=1):
            if HOST_DEPENDENCY.search(code(line)):
                found.append((build, n, "depends on client-i18n: ship the strings in this module"))
    if not (module / "src").is_dir():
        return found
    if is_api(module):
        found += [(p, 1, "an API module ships localization: move it to the module that shows the text")
                  for p in files(module, "resources/**/*.properties", shipped=True)]
    keys = None if host else english_keys(module)
    shipped = set(files(module, "**/*.kt", shipped=True))
    for path in files(module, "**/*.kt", shipped=False):
        named = path.relative_to(ROOT).as_posix() == LANGUAGE_NAMES
        for n, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), start=1):
            body = code(line)
            if path in shipped and not named and CYRILLIC.search(ANNOTATION.sub("", body)):
                found.append((path, n, "Cyrillic text in code: make it a localization key"))
            if not host and HOST_STRINGS.search(body):
                found.append((path, n, "reads the launcher's own strings: ship them in this module"))
            if keys is not None and path in shipped:
                found += [(path, n, f"reads the key '{key}', which en.properties does not have") for key in LOOKUP.findall(body) if key not in keys]
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description="Faults in localization that the compiler does not see.")
    parser.add_argument("--strict", action="store_true", help="exit non-zero on any finding")
    args = parser.parse_args()

    modules = sorted({*module_dirs(ROOT), *source_dirs(ROOT)})
    found = [fault for module in modules for fault in faults(module)]
    for path, n, message in found:
        print(f"{path.relative_to(ROOT).as_posix()}:{n}: {message}")
    print(f"localization: {len(found)} fault(s) in {len(modules)} modules")
    return 1 if found and args.strict else 0


if __name__ == "__main__":
    sys.exit(main())
