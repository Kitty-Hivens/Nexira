package dev.hivens.loader.kit

import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.api.loader.ScreenSwitch
import dev.hivens.launch.api.loader.UnpackedLibraries

/**
 * What the loaders that carry Forge's own mod loader, FML, have in common, Forge itself among them. Each of them
 * answers for itself and takes from here what it shares with the others.
 */
object ForgeFamily {
    /** The ids a mod's manifest needs that FML answers: the loader, its language providers and the mappings of old. */
    val IDS: Set<String> = setOf("forge", "fml", "javafml", "lowcodefml", "mcp")

    /**
     * How FML lays out a mod's `ContainedDeps` up to Minecraft 1.12.2: out of the root of the jar, and where later builds
     * for 1.12.2 look as well. From 1.13 on a library stays inside the jar it came in.
     */
    val CONTAINED_DEPS: UnpackedLibraries = UnpackedLibraries("ContainedDeps", listOf("", "META-INF/libraries/"))

    /** What names a coremod to load on the command line. It reads like an ordinary setting. */
    val CODE_PROPERTIES: Set<String> = setOf("fml.coreMods.load")

    /** Has FML up to Minecraft 1.12.2 start on a client jar whose signature it does not find, a repacked one of an older launcher. */
    const val ANY_CLIENT_SIGNATURE: String = "-Dfml.ignoreInvalidMinecraftCertificates=true"

    /** The splash of FML on LWJGL 2, drawn on a thread of its own through a second, hidden window. FML writes `enabled=true` into the file on every start. */
    val SPLASH: ScreenSwitch = ScreenSwitch.PropertiesKey("config/splash.properties", "enabled")

    /** Whether a loader on launchwrapper boots through [library]: launchwrapper itself, and the ASM it rewrites classes with. */
    fun bootsThrough(library: MavenCoord): Boolean = "launchwrapper" in library.artifact || "asm" in library.artifact

    /** What a loader on the FML of Minecraft 1.12.2 and earlier makes of mods: Forge's, whatever it is called itself. */
    fun launchwrapperMods(): LoaderMods =
        LoaderMods(builds = listOf("forge"), manifests = listOf("forge"), satisfies = IDS, unpacks = CONTAINED_DEPS)
}
