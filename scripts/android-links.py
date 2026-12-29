#!/usr/bin/env python3
# Finds calls a module compiled against the desktop makes and the phone's class path does not answer.
#
# A module with no platform code of its own can be one plain JVM jar for the desktop and the phone. Compose and a few
# libraries keep some functions in classes named after the platform, so such a jar may name one the phone does not
# have, which no compiler says. This reads the classes and looks every call up among those the phone carries.
#
#   ./gradlew :apps:android-app:writeClasspath
#   scripts/android-links.py [module ...]     the modules named, or every such jar the phone carries
#
# A module with sources of its own for Android is compiled against it, so with no name given it is passed over.
# Calls into the platform itself (java, android) are check-android-api.py's.

from __future__ import annotations

import re
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CLASSPATH = ROOT / "apps/android-app/build/classpath.txt"
PLATFORM = ("java/", "javax/", "android/", "sun/", "jdk/")


def parse(b: bytes):
    """A class file's name, parent, interfaces, own members, and the members it calls."""
    n, at, pool, i = struct.unpack_from(">H", b, 8)[0], 10, {}, 1
    while i < n:
        tag = b[at]
        if tag == 1:
            size = struct.unpack_from(">H", b, at + 1)[0]
            pool[i] = b[at + 3:at + 3 + size].decode("utf-8", "replace")
            at += 3 + size
        elif tag in (5, 6):
            at, i = at + 9, i + 1
        elif tag in (7, 8, 16, 19, 20):
            pool[i] = (tag, struct.unpack_from(">H", b, at + 1)[0])
            at += 3
        elif tag in (9, 10, 11, 12, 17, 18):
            pool[i] = (tag, *struct.unpack_from(">HH", b, at + 1))
            at += 5
        else:
            at += {3: 5, 4: 5, 15: 4}[tag]
        i += 1

    def name(k: int):
        return pool[pool[k][1]] if k else None

    _, this, parent, count = struct.unpack_from(">HHHH", b, at)
    interfaces = [name(k) for k in struct.unpack_from(f">{count}H", b, at + 8)]
    at += 8 + 2 * count
    members = set()
    for _ in range(2):
        count, at = struct.unpack_from(">H", b, at)[0], at + 2
        for _ in range(count):
            _, a, d, attributes = struct.unpack_from(">HHHH", b, at)
            members.add((pool[a], pool[d]))
            at += 8
            for _ in range(attributes):
                at += 6 + struct.unpack_from(">I", b, at + 2)[0]
    calls = [(name(e[1]), pool[pool[e[2]][1]], pool[pool[e[2]][2]]) for e in pool.values() if isinstance(e, tuple) and e[0] in (9, 10, 11)]
    return name(this), name(parent), interfaces, members, calls


class Phone:
    def __init__(self, carried: list[Path]):
        self.where, self.read = {}, {}
        for jar in carried:
            if jar.is_dir():
                for path in jar.rglob("*.class"):
                    self.where.setdefault(path.relative_to(jar).as_posix()[:-6], path)
                continue
            z = zipfile.ZipFile(jar)
            for entry in z.namelist():
                if entry.endswith(".class"):
                    self.where.setdefault(entry[:-6], (z, entry))

    def answers(self, owner: str | None, member: tuple[str, str]) -> bool:
        if owner is None or owner.startswith(PLATFORM):
            return owner != "java/lang/Object" or member[0] in ("hashCode", "equals", "toString", "getClass")
        if owner not in self.where:
            return False
        if owner not in self.read:
            found = self.where[owner]
            self.read[owner] = parse(found.read_bytes() if isinstance(found, Path) else found[0].read(found[1]))
        _, parent, interfaces, members, _ = self.read[owner]
        return member in members or any(self.answers(up, member) for up in [parent, *interfaces]) or not interfaces and member[0] == "hashCode"


def main() -> int:
    if not CLASSPATH.is_file():
        print("android-links: no class path of the phone, run ./gradlew :apps:android-app:writeClasspath first")
        return 1
    listed = CLASSPATH.read_text(encoding="utf-8")
    phone = Phone([Path(p) for p in listed.splitlines() if Path(p).exists()])
    builds = subprocess.run(["git", "ls-files", "*build.gradle.kts"], cwd=ROOT, capture_output=True, text=True, check=True).stdout.split()
    modules = sys.argv[1:] or [str(Path(b).parent) for b in builds if f"/{Path(b).parent}/build/" in listed]
    missing: dict[str, set[str]] = {}
    looked = 0
    for module in modules:
        shared = (ROOT / module / "src/main").is_dir()
        if not sys.argv[1:] and not shared:
            continue
        # The other one may lie there from when the module was built the other way.
        base = ROOT / module / "build/classes/kotlin" / ("main" if shared else "jvm/main")
        if not base.is_dir():
            continue
        looked += 1
        classes = [parse(p.read_bytes()) for p in base.rglob("*.class")]
        own = {c[0] for c in classes}
        for *_, calls in classes:
            for owner, member, descriptor in calls:
                if owner.startswith("[") or owner.startswith(PLATFORM) or owner in own or phone.answers(owner, (member, descriptor)):
                    continue
                missing.setdefault(f"{owner.replace('/', '.')}.{member}", set()).add(module)
    for call, users in sorted(missing.items()):
        print(f"{call}: {', '.join(sorted(users))}")
    print(f"android-links: {looked} module(s) read, {len(missing)} call(s) the phone does not answer")
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
