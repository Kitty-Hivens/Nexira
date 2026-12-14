---
title: Building from Source
description: How to build and run Nexira locally.
---

## Requirements

- An installed JDK 25, any vendor. The Gradle daemon has to run on it, and Gradle finds it on its own. It is 25 rather than the newest because a native image is built against the long-term lines only, and one toolchain is cheaper than a second one for a native variant.
- The included `./gradlew` wrapper, which brings its own Gradle.
- For the Android app only: the Android SDK, found through `ANDROID_HOME` or `local.properties`. Without it the Android module is left out of the build and everything else still builds.

## Clone and run

```bash
git clone https://github.com/Kitty-Hivens/Nexira.git
cd Nexira

# Run in development mode
./gradlew :apps:legacy-app:run

# Run the tests of one module
./gradlew :engine:client-launcher:test
```

Every module with tests is listed in `.github/workflows/tests.yml`, which is the command line the pull request checks run.

## Build release artifacts

```bash
# Windows: the jpackage app image, fed into Inno Setup (setup.iss) for the installer
./gradlew :apps:legacy-app:customJpackageImage

# macOS: DMG
./gradlew :apps:legacy-app:customDmg

# Linux: the uber jar, which scripts/build-appimage.sh wraps into the AppImage
./gradlew :apps:legacy-app:packageReleaseUberJarForCurrentOS

# Android: APK
./gradlew :apps:android-app:assembleRelease
```

Packaging runs on the system it packages for: a Windows image is built on Windows, a DMG on macOS.

## CI / Release pipeline

Releases are built by `.github/workflows/build_release.yml` when a tag (`v*.*.*`) is pushed.

The pipeline:
1. Runs the tests. The build fails if any test fails.
2. Builds the Windows installer and portable ZIP, the Linux AppImage, the macOS DMG and the Android APK in parallel.
3. Generates SHA256 checksums.
4. Publishes a GitHub Release with the notes extracted from `CHANGELOG.md`.

Nightly builds come from `.github/workflows/nightly.yml`, every night from the development branch.

## The resvg library

Vector pictures, which is every badge in a pack or a mod description, are drawn by resvg through `java.lang.foreign`, and the library ships with the launcher rather than being expected on the machine. The bundle for the platform being built for is packed into `:modules:vector-resvg`'s own jar and unpacked into the system's cache directory on first use.

```bash
# Build the library for this machine and pack that instead of a released bundle
tools/build-resvg.sh /tmp/resvg
./gradlew :apps:legacy-app:run -PresvgBundleDir=/tmp/resvg

# Pack no library at all, leaving the launcher to find the machine's own copy
./gradlew :apps:legacy-app:run -PresvgBundle=off

# Check that a build really carries one. The release jobs ask this before packaging.
./gradlew :modules:vector-resvg:verifyResvgBundle
```

The shipped bundles are built by `.github/workflows/resvg-natives.yml`, which is dispatched by hand, holds every binary to the provider's own live probe on the platform that will run it, and uploads to the rolling `resvg-natives-<version>` release. After a rebuild, run `./gradlew :modules:vector-resvg:refreshBundleChecksums` and review the diff to `bundle-checksums.txt`: a line that moved is a library that changed.

Where the library comes from at run time, in order: a path named by `nexira.resvg.library` (or `NEXIRA_RESVG_LIBRARY`), the bundle in the build, then whatever the machine has installed. A launcher built without a bundle draws no vector pictures on a machine with no resvg of its own, and says so once in the log.

## Platform notes

:::note[AppImage on Linux]
Assembled by `scripts/build-appimage.sh` with `appimagetool` and a `jlink`-built runtime, not by Compose's built-in packaging. See the `build-linux` job in `build_release.yml`.
:::

:::note[The runtime on Windows]
`jlink` takes the runtime's native files unsigned from the JDK's jmods. The build swaps each one for the signed copy in the JDK's own `bin` when the two are the same file apart from the signature, so the runtime ships with the JDK vendor's signatures.
:::
