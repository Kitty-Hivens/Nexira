# loaders/kit

What more than one mod loader needs, and no loader owns: the shared answers of the loaders that run on Forge's FML, the arguments of a launchwrapper profile, the digest of a library whose profile gives none, and the releases of a GitHub repository as versions to pick from. It brings no loader itself.

## Using it

```kotlin
dependencies {
    implementation(project(":loaders:kit"))   // brings :engine:launch-api
}
```

A loader on the FML of Minecraft 1.12.2 and earlier takes the family's answers:

```kotlin
object MyLoader : LoaderContribution {
    override val id = "myloader"
    override val label = "My Loader"
    override val loader = "myloader"

    override fun mods(mcVersion: String): LoaderMods = ForgeFamily.launchwrapperMods()

    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = MyResolver(setup)
}

// in the resolver
override fun start(mcVersion: String, profile: LoaderProfile): LoaderStart = LoaderStart(
    bootsThrough = ForgeFamily::bootsThrough,
    splash = ForgeFamily.SPLASH,
    codeProperties = ForgeFamily.CODE_PROPERTIES,
    remade = ForgeFamily.remadeByLaunchwrapper(mcVersion),
)
```

## What is in it

| Name                                | What it answers                                                                      |
|-------------------------------------|--------------------------------------------------------------------------------------|
| `ForgeFamily.launchwrapperMods`     | Forge's builds, Forge's manifest, the ids FML answers, and the libraries it unpacks. |
| `ForgeFamily.IDS`                   | The ids FML answers alone, for a loader that differs in the rest.                    |
| `ForgeFamily.CONTAINED_DEPS`        | How FML lays out what a mod carries, up to 1.12.2.                                   |
| `ForgeFamily.bootsThrough`          | launchwrapper and ASM, which stand ahead of the client.                              |
| `ForgeFamily.CODE_PROPERTIES`       | The properties that load code, refused on a launch with a session.                   |
| `ForgeFamily.remadeByLaunchwrapper` | What FML up to 1.12.2 keeps of the mods, removed before a launch with a session.     |
| `ForgeFamily.REMADE`                | The same for 1.13 and later, with what Connector keeps.                              |
| `ForgeFamily.SPLASH`                | The key that turns the splash on LWJGL 2 off.                                        |
| `ForgeFamily.ANY_CLIENT_SIGNATURE`  | The argument that has FML start on a client jar of any signature.                    |
| `extractTweakClassArgs`             | The `--tweakClass` pairs of a profile's arguments.                                   |
| `MOJANG_LIBRARIES`                  | Where Mojang keeps a library that is named with no address.                          |
| `publishedSha1`                     | The sha1 a maven publishes beside a file, null where it publishes none.              |
| `githubReleaseVersions`             | The releases of a repository as versions.                                            |

## Worth knowing

- **A loader answers for itself.** The kit is taken from by name in the loader's module, and nothing hands its answers out by the id of a loader.
- **What only one loader needs stays with it.** The manifest NeoForge took with 1.20.5 and the screens of modern Forge are in `loaders/forge`.

What each answer is for is in the [README of launch-api](../../engine/launch-api/README.md).
