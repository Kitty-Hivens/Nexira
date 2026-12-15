#!/usr/bin/env python3
# Holds the API versions written in the documentation to the versions the APIs declare.
#
# The docs show a module author what to put in a manifest, as a literal line of
# `Nexira-Module-Requires`. Those numbers are copied prose: nothing compiles them and no
# test reads them, so they stay at whatever the APIs stood at on the day the page was
# written. Found stale on 2026-12-08 at six ids at once, and not slightly: the loader
# refuses a jar built against another major, so the page was handing out a manifest the
# launcher would turn away.
#
# The README of a part is documentation as well, and the site shows it, so those are read too.
#
# Each `*-api` names itself in code, `const val ID` beside `val VERSION`, which is what
# this reads. Mechanical only: whether the page names the RIGHT api for what it teaches
# is a human question.

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

DOCS = ROOT / "docs" / "src" / "content" / "docs"

# An API says what it is and what version it is, in one object.
DECLARED_ID = re.compile(r'const val ID:\s*String\s*=\s*"(nexira[\w.]*)"')
DECLARED_VERSION = re.compile(r"VERSION:\s*ApiVersion\s*=\s*ApiVersion\((\d+)\s*,\s*(\d+)\)")

# `nexira.packs=6.1` as the docs write it, inside a manifest line or on its own.
IN_DOCS = re.compile(r"\b(nexira\.[\w.]*?)=(\d+(?:\.\d+)?)")

# The widget ABI is one integer and has no ApiVersion, so its own file states it.
WIDGET_ABI = re.compile(r"const val VERSION:\s*Int\s*=\s*(\d+)")


def pages() -> list[Path]:
    """The site's pages and the README of every part of the tree."""
    readmes = [p for name in ("README.md", "README.ru.md") for p in ROOT.rglob(name)]
    return sorted([*DOCS.rglob("*.md"), *(p for p in readmes if not {"build", "node_modules", ".gradle"} & set(p.parts))])


def declared() -> dict[str, str]:
    """Every API id in the tree with the version its own code gives it."""
    out: dict[str, str] = {}
    for path in ROOT.rglob("*.kt"):
        text = str(path)
        if "/build/" in text or "/src/test/" in text or "Test" in path.name:
            continue
        body = path.read_text(encoding="utf-8", errors="replace")
        ids = DECLARED_ID.findall(body)
        if not ids:
            continue
        version = DECLARED_VERSION.search(body)
        if version:
            out[ids[0]] = f"{version.group(1)}.{version.group(2)}"
            continue
        abi = WIDGET_ABI.search(body)
        if abi:
            out[ids[0]] = abi.group(1)
    return out


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--strict", action="store_true", help="kept for the shape every check script has")
    parser.parse_args()

    known = declared()
    if not known:
        print("doc versions: no API declares an id, which cannot be right", file=sys.stderr)
        return 1

    bad = []
    checked = 0
    for path in pages():
        for number, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            for api, written in IN_DOCS.findall(line):
                if api not in known:
                    bad.append(f"{path.relative_to(ROOT)}:{number}: names {api}, which no API declares")
                    continue
                checked += 1
                if written != known[api]:
                    bad.append(
                        f"{path.relative_to(ROOT)}:{number}: says {api}={written}, the API is at {known[api]}"
                    )

    for line in bad:
        print(line, file=sys.stderr)
    if bad:
        print(f"\n{len(bad)} version(s) in the docs do not match the API that declares them.", file=sys.stderr)
        return 1
    print(f"doc versions: {checked} written version(s) match the {len(known)} APIs that declare themselves")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
