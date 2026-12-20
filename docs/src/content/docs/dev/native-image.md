---
title: Native image (Oracle GraalVM)
description: The nexira.native-image build plugin, its tasks and defaults, and why the Compose GUI is not built native today.
---

`nexira.native-image` is a `buildSrc` convention plugin (`dev.hivens.nativeimage`)
that builds a JVM application module into a GraalVM native
binary. `:apps:starter` applies it. The launcher itself is not built native
yet; see [Why not the GUI](#why-not-the-gui) for what stands in the
way.

It has the same shape as `nexira.packaging`: typed `ExecOperations` tasks, no
third-party Gradle plugin, configuration-cache clean.

## Applying it

```kotlin
plugins {
    application
    id("nexira.native-image")
}

application {
    mainClass.set("example.MainKt")
}

nativeImage {
    imageName.set("nexira")
    buildArgs.add("--initialize-at-run-time=...")  // appended to the defaults
}
```

The plugin builds from the module's `jar` task and its `runtimeClasspath`
configuration, so the module needs both. The jar carries the compiled classes
and the committed reachability metadata, the configuration carries the
dependencies.

## Tasks

All three sit in the `native-image` group.

| Task                      | What it does                                                                 |
|---------------------------|------------------------------------------------------------------------------|
| `nativeImage`             | Builds the binary with `native-image`.                                       |
| `nativeImageAgentRun`     | Runs the app on the GraalVM JVM under the tracing agent to harvest metadata. |
| `nativeImageMetadataCopy` | Copies the harvested metadata into the committed resources.                  |

`nativeImage` is never taken from the build cache: the binary is large and tied
to the host it was built on. It is still skipped as up to date when its
classpath, arguments, main class and output are unchanged. `nativeImageAgentRun`
always runs, since it executes the app.

## Defaults

Everything is set in the `nativeImage { }` block, and every value has a
default.

| Property               | Default                                                                                                              |
|------------------------|----------------------------------------------------------------------------------------------------------------------|
| `imageName`            | `app`                                                                                                                |
| `mainClass`            | The `application` plugin's `mainClass`, when that plugin is applied.                                                 |
| `buildArgs`            | `--no-fallback`, `-H:+UnlockExperimentalVMOptions`, `--enable-native-access=ALL-UNNAMED`, `-Djava.awt.headless=true` |
| `agentArgs`            | None. The arguments the agent run hands to `main`.                                                                   |
| `graalvmHome`          | Unset, which means auto-detect (see below).                                                                          |
| `outputDir`            | `build/nativeImage`                                                                                                  |
| `agentOutputDir`       | `build/native/agent-output`                                                                                          |
| `committedMetadataDir` | `src/main/resources/META-INF/native-image/hivens/<imageName>`                                                        |

`--no-fallback` makes a gap in the metadata a build failure instead of an image
that quietly needs a JVM. `--enable-native-access=ALL-UNNAMED` is there for
Panama bindings such as the keyring's. `-Djava.awt.headless=true` suits an app
that opens no window and has to be dropped for one that does. There is no
`--gc=G1` by default: that collector is Oracle GraalVM's, on Linux, and a module that
wants it adds it, which then builds on Oracle GraalVM alone.

## Prerequisites

- A GraalVM distribution with `native-image`, on at least the Java version the
  build compiles to (25 at the moment): an older one cannot read the class
  files. Oracle GraalVM is the project's toolchain, for G1 and profile-guided
  optimization, which only it has. Any GraalVM builds what uses neither.
  - Arch: `jdk25-graalvm-bin`, or the archive from graalvm.org.
  - Oracle GraalVM is under the GraalVM Free Terms and Conditions: a binary built
    with it may be redistributed only free of charge, and the parts of GraalVM
    it carries may not be reverse engineered. Under GPLv3 that runtime is a
    System Library of the compiler, so no further permission is needed.
- A C toolchain for the final link: `gcc` and the `zlib` headers
  (`base-devel` on Arch, `build-essential zlib1g-dev` on Debian and Ubuntu).
- About 4 GB of free memory and a few minutes. `native-image` runs as its own
  process, apart from the Gradle and Kotlin daemons.

The plugin finds `native-image` without assuming a vendor, in this order: the
`nativeImage { graalvmHome }` property, `GRAALVM_HOME`, `NATIVE_IMAGE_HOME`, a
scan of `/usr/lib/jvm` (Oracle GraalVM wins when there are several, told by its release file),
then `PATH`. Set `GRAALVM_HOME` when the detection picks the wrong one:

```sh
export GRAALVM_HOME=/usr/lib/jvm/java-25-graalvm
```

## Building

```sh
GRAALVM_HOME=... ./gradlew :<module>:nativeImage
```

The binary lands in `<module>/build/nativeImage/<imageName>`. The lookup
expects a Unix layout (`bin/native-image`), and `native-image` does not
cross-compile, so build on the system the binary is for.

### CPU target (`-march`)

`native-image` fixes the CPU instruction set when it builds, where the JVM's JIT
adapts at run time. The default target is `x86-64-v3`, which needs AVX2 (CPUs
from about 2013 on). Override it with `-PnativeMarch=<value>`:

```sh
./gradlew :<module>:nativeImage -PnativeMarch=native      # fastest, this CPU only
./gradlew :<module>:nativeImage -PnativeMarch=x86-64-v2   # a portable floor for a binary you hand out
```

A `-march=native` binary dies with SIGILL on any CPU older than the build host,
so never hand one out: pick a baseline (`x86-64-v2` or `v3`) for that.
`native-image -march=list` lists the options.

## Reachability metadata

With `--no-fallback`, anything reached through reflection, resources,
`ServiceLoader` or the FFM API has to be declared, or the image fails: at build
time for most kinds, at the first call for an FFM downcall nobody registered.
The metadata is harvested with GraalVM's tracing agent rather than written by
hand, and committed under `committedMetadataDir`, where the jar picks it up.

The agent merges what each run records, so run every path the binary will
take, one run per set of arguments:

```sh
GRAALVM_HOME=... ./gradlew :<module>:nativeImageAgentRun -PnativeAgentArgs="<args>"
GRAALVM_HOME=... ./gradlew :<module>:nativeImageAgentRun -PnativeAgentArgs="<other args>"

./gradlew :<module>:nativeImageMetadataCopy   # build/native/agent-output -> committed resources
git diff <module>/src/main/resources/META-INF/native-image   # review before committing
```

`-PnativeAgentArgs` is split on spaces. The run uses the GraalVM home's own
`java`, since the agent library ships with GraalVM, and passes
`--enable-native-access=ALL-UNNAMED` and `-Djava.awt.headless=true`. A path the
agent never saw is a path the image does not know, so harvest again whenever
the app gains one.

## Why not the GUI

**Corrected 2026-12-13, and the correction matters: Skia's load path is not the blocker and never was.** This page used to say that Skiko derives `libjawt` and its own library from `java.home`, which a native binary has not. Measured against the shipped version: `skiko.library.path` is read BEFORE any `java.home` lookup, so an assembly that sets it is answered. What is left of that claim is AWT, and AWT was mostly ours.

The launcher draws through its own window on SDL now, so the windowing half of AWT is gone from the process: no `libawt_xawt`, no toolkit thread, no X11 connection. What went with it, in order, is on #873. What is left is five ties of Compose's own and one of libtray's:

| what                                           | whose   | state                                                                                                                                                                  |
|------------------------------------------------|---------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| a typed character as `java.awt.event.KeyEvent` | Compose | needs a `Component` as its source, so the host keeps one `Canvas` that is never shown                                                                                  |
| the clipboard as a `Transferable`              | Compose | foundation's own desktop code builds and reads them, whatever the launcher hands it                                                                                    |
| accessibility through `javax.accessibility`    | Compose | the bridge is internal to Compose and needs an AWT component, #876                                                                                                     |
| the main dispatcher                            | Compose | the one piece of work a root puts off as it attaches goes to skiko's `MainUIDispatcher`, a Swing timer, before the toolkit takes the rest to the platform thread, #966 |
| the pointer's shape                            | Compose | `PointerIcon.Default` and the other three are `java.awt.Cursor`s, asked for on every pointer event that sets no icon                                                   |
| the tray icon through ImageIO                  | libtray | decoded into a `BufferedImage` to scale it and to hand Linux its pixels, libtray#77                                                                                    |

The clipboard's tie loads no AWT native library and starts no thread: measured, its data classes bring eleven classes of `java.awt` and nothing else. The accessibility bridge is not used. The other four do load `libawt`, because the static initializer of `java.awt.Component` and of `java.awt.Cursor` calls `Toolkit.loadLibraries()`: the dispatcher at about 2 seconds of every start, the pointer at the first pointer event, the tray icon at about 4 seconds, and the typed character as soon as the `Canvas` it needs is made. All six keep `java.desktop` in the jlink module list.

The window icon, the mod icons of the content scan and the skins of the wardrobe used to be read through ImageIO too. They go through the `nexira.raster` contract now, with Skia behind it on the desktop.

SVG was the fifth item and is gone as of this change. It went through jsvg, which rasterises with Java2D into a `BufferedImage`, and it is now the `nexira.vector` contract with resvg behind it through `java.lang.foreign`.

So `:apps:legacy-app` stays on the JVM for now, and what it is waiting for is no longer an upstream fix to Skiko. The starting point for a native build is this plugin, the headless flag out of its build arguments, and the rows above.
