#!/usr/bin/env python3
"""Pins the natives for Android that the nexira-android-lwjgl repository has released.

    scripts/pin-android-natives.py 3.3.3 3.4.3-r2

Reads the SHA-256 file published beside each archive of the release lwjgl-<release> and rewrites AndroidNativesPins.kt
with one entry per LWJGL version, so all of them are named. A release is a version of LWJGL, with -r2 and so on behind
it where the natives of one version were released again. The launcher pins the digests in its own source rather than trusting the host that
serves the archives, so this runs when a release is cut and its output is committed with the launcher.
"""
import re
import sys
import urllib.request
from pathlib import Path

RELEASES = "https://github.com/Kitty-Hivens/nexira-android-lwjgl/releases/download"
OUT = Path(__file__).resolve().parent.parent / "engine/launch/src/jvmSharedMain/kotlin/dev/hivens/launch/runtime/AndroidNativesPins.kt"


def version_of(release: str) -> str:
    return re.sub(r"-r[0-9]+$", "", release)


def archives(version: str) -> list[str]:
    # What scripts/package.sh and scripts/package-host.sh name their archives
    return [f"lwjgl-{version}-natives-android-arm64.jar", "nexira-host-natives-android-arm64.jar"]


def digest(release: str, name: str) -> str:
    url = f"{RELEASES}/lwjgl-{release}/{name}.sha256"
    with urllib.request.urlopen(url) as response:
        line = response.read().decode().strip()
    found = line.split()[0].lower()
    if not re.fullmatch(r"[0-9a-f]{64}", found):
        raise SystemExit(f"{url} does not hold a SHA-256: {line!r}")
    return found


def main(names: list[str]) -> None:
    if not names:
        raise SystemExit(__doc__)
    if len({version_of(name) for name in names}) != len(names):
        raise SystemExit("two releases for one LWJGL version")
    releases = []
    for release in sorted(names):
        version = version_of(release)
        assets = ",\n".join(
            f'            AndroidNativesAsset("{name}", AndroidNativesCatalog.assetUrl("{release}", "{name}"),\n'
            f'                "{digest(release, name)}")'
            for name in archives(version)
        )
        releases.append(f'    AndroidNativesRelease("{version}", listOf(\n{assets},\n    )),')
    OUT.write_text(
        "package dev.hivens.launch.runtime\n\n"
        "/**\n"
        " * The natives for Android this launcher was released with, one release per LWJGL version.\n"
        " * Written by scripts/pin-android-natives.py from the releases of the build repository.\n"
        " */\n"
        "internal val ANDROID_NATIVES_PINS: List<AndroidNativesRelease> = listOf(\n" + "\n".join(releases) + "\n)\n"
    )
    print(f"pinned {len(releases)} releases in {OUT}")


if __name__ == "__main__":
    main(sys.argv[1:])
