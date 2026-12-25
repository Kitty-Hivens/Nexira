# launch-api

Where the launch of a game stands, what games are launched with by default, and the contract a mod loader is brought in through.

## Using it

```kotlin
dependencies {
    implementation(project(":engine:launch-api"))
}
```

```kotlin
val launch = rememberScopedSource(LaunchKeys.Launch).valueOrNull()
val defaults = rememberScopedSource(LaunchKeys.Defaults).valueOrNull()
val update = rememberScopedCommand(LaunchKeys.UpdateDefaults)

update?.invoke(SettingsChange { it.copy(memoryMb = 4096) })
```

| Key              | What it carries                                                                                        |
|------------------|--------------------------------------------------------------------------------------------------------|
| `Launch`         | The one launch the launcher runs at a time: idle, preparing, downloading, running, stopping or failed. |
| `Defaults`       | `LaunchDefaults`: the memory, the JVM arguments and the window of a pack that sets none of its own.    |
| `UpdateDefaults` | A change of them. The next launch takes it, a running game does not.                                   |

All three are at the app level. Starting and stopping a pack are commands of the packs API, since what is launched is a pack.

## What a pack can run on

`RuntimeChoices` is a service of the launch at the app level. A module that uses this API reads it where it makes its own services:

```kotlin
val runtimes = services.find<RuntimeChoices>()   // null where the build carries no launch

runtimes?.gameVersions()                         // every version of Minecraft, newest first
runtimes?.loaders("1.20.1")                      // the loaders the modules brought for it
runtimes?.loaderVersions("forge", "1.20.1")      // the builds one of them publishes
runtimes?.javaMajor("1.12.2", "cleanroom", "0.7.21-alpha")  // the Java a launch of it takes, 25 here
```

`gameVersions` and `loaderVersions` ask the network and throw where it does not answer.

## Worth knowing

- **What a pack sets itself wins.** To show what a pack will be launched with, put its record and the defaults together rather than showing either.
- **There is no default Java.** The major is declared by the pack's loader, and one Java for every pack would start a loader written for Java 8 on a newer one.
- **`Failed.code` is a word and not a sentence.** Choose your own text by it, and expect codes you do not know.

## Bringing a mod loader

Implement `LoaderContribution` and list it among the contributions of your module. A jar lists it in `META-INF/services/dev.hivens.launch.api.loader.LoaderContribution`.

```kotlin
object MyLoader : LoaderContribution {
    override val id = "my.loader"
    override val label = "my.loader.name"
    override val loader = "myloader"
    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = MyResolver(setup)
}
```

- **`loader` is for good.** A pack's record names the loader by it, in lower case.
- **The resolver downloads no libraries.** It says what has to be placed and where it comes from, and the launch places it. What it reads of its own upstream goes through `LoaderSetup.fetch`.
- **`LoaderSetup.installer` may be null.** A loader that needs the official installer throws `LoaderRefused` there, before it writes anything. The launcher finds it by its type and says it in the language of the interface.

## Who answers it

[`launch`](../launch/README.md). A module outside this tree names the API in its manifest as `nexira.launch=1.5`.
