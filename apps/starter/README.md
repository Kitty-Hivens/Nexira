# starter

What the launcher as it was installed runs first, built as a native binary. It decides whether the newest set an update made starts instead of the launcher it was installed with, hands the start to that set and waits until it draws, and otherwise tells whoever started it to start the launcher it carries. It loads nothing of the launcher, so a start after an update costs no second JVM.

## Building it

```sh
GRAALVM_HOME=/usr/lib/jvm/java-25-graalvm ./gradlew :apps:starter:nativeImage -PappVersion=2.5.0
```

The binary is `apps/starter/build/nativeImage/nexira-starter`. `-PappVersion` is the version it compares a set against, the same as the launcher it ships beside. It is built with `-march=compatibility`, so it runs on any processor of its architecture. The metadata native-image needs is in `src/main/resources/META-INF/native-image`, collected by running the starter under the tracing agent on both of its paths.

## What it answers

| Exit | Meaning                                                                                                   |
|------|-----------------------------------------------------------------------------------------------------------|
| `0`  | A set an update made runs now and has drawn, or another copy of the launcher runs. Nothing is left to do. |
| `10` | The launcher it was installed with is to start. Start it with `NEXIRA_START_DECIDED` set.                 |
| else | The starter itself failed. Start the launcher as if there were no starter, and it decides by itself.      |

`scripts/build-appimage.sh` puts it in front of the AppImage's JVM when `STARTER` names it.

## What to know

- **Its lines go to `<dataDir>/logs/starter.log`**, since whoever started it reads neither of its streams.
- **The decision is `SetHandOff` of [`update-sets`](../../modules/update-sets/README.md)**, the same one a launcher without a starter makes for itself, so a set started either way is held to the same rules.
