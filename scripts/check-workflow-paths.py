#!/usr/bin/env python3
# Holds the path filters of the workflows to files that exist.
#
# A filter that matches nothing does not fail, it keeps its workflow from ever starting,
# and a check that never started looks the same as one nobody asked for. The folders at
# the root were moved, `client-**` in the AppImage check matched nothing from then on,
# and pull requests that changed only code were no longer tried on any distribution.
#
# This reads every `paths:` and `paths-ignore:` list under .github/workflows and fails on
# a pattern no tracked file matches. Whether the pattern covers everything it should is a
# human question.

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WORKFLOWS = ROOT / ".github" / "workflows"

KEY = re.compile(r"^(\s*)(paths|paths-ignore):\s*(.*?)\s*$")
ITEM = re.compile(r"^(\s*)-\s+(.*?)\s*$")


def unquoted(text: str) -> str:
    """The value of a YAML scalar as these files write one: quoted, or bare with a note behind it."""
    text = text.strip()
    if text[:1] in ("'", '"'):
        end = text.find(text[0], 1)
        return text[1:end] if end > 0 else text
    return re.split(r"\s+#", text, maxsplit=1)[0]


def patterns(workflow: str) -> list[tuple[int, str]]:
    """Every path filter of a workflow with its line. A list in a shape this cannot read is an error."""
    found: list[tuple[int, str]] = []
    inside: int | None = None
    for number, line in enumerate(workflow.splitlines(), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        if inside is not None:
            item = ITEM.match(line)
            if item and len(item.group(1)) >= inside:
                found.append((number, unquoted(item.group(2))))
                continue
            inside = None
        key = KEY.match(line)
        if not key:
            continue
        rest = key.group(3)
        if rest and not rest.startswith("#"):
            raise ValueError(f"line {number}: write {key.group(2)} as a list with one pattern per line")
        inside = len(key.group(1))
    return found


def matcher(pattern: str) -> re.Pattern[str]:
    """A pattern as GitHub reads it: `*` stops at a slash, `**` does not, and a leading `**/` may be nothing."""
    out = []
    at = 0
    while at < len(pattern):
        if pattern.startswith("**/", at) and (at == 0 or pattern[at - 1] == "/"):
            out.append("(?:.*/)?")
            at += 3
        elif pattern.startswith("**", at):
            out.append(".*")
            at += 2
        elif pattern[at] == "*":
            out.append("[^/]*")
            at += 1
        elif pattern[at] in "?+[]":
            raise ValueError(f"{pattern}: this check does not read `{pattern[at]}`, teach it first")
        else:
            out.append(re.escape(pattern[at]))
            at += 1
    return re.compile("".join(out))


def unmatched(workflow: str, files: list[str]) -> list[tuple[int, str]]:
    """The filters of [workflow] that no path in [files] matches. An exclusion is held to the same."""
    return [
        (number, pattern)
        for number, pattern in patterns(workflow)
        if not any(map(matcher(pattern.removeprefix("!")).fullmatch, files))
    ]


def tracked() -> list[str]:
    listed = subprocess.run(["git", "ls-files", "-z"], cwd=ROOT, check=True, capture_output=True)
    return [name for name in listed.stdout.decode("utf-8").split("\0") if name]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--strict", action="store_true", help="kept for the shape every check script has")
    parser.parse_args()

    files = tracked()
    bad = []
    for path in sorted([*WORKFLOWS.glob("*.yml"), *WORKFLOWS.glob("*.yaml")]):
        relative = path.relative_to(ROOT)
        try:
            for number, pattern in unmatched(path.read_text(encoding="utf-8"), files):
                bad.append(f"{relative}:{number}: {pattern} matches no file")
        except ValueError as e:
            bad.append(f"{relative}: {e}")

    for line in bad:
        print(line, file=sys.stderr)
    if bad:
        print(f"\n{len(bad)} path filter(s) keep a workflow from starting.", file=sys.stderr)
        return 1
    print("workflow paths: every filter matches a file")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
