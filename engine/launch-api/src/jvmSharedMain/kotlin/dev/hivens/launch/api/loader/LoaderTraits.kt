package dev.hivens.launch.api.loader

/*
 * What is peculiar to a loader, as plain values. Everything that has to do something for one loader and not for
 * another asks for these, so none of it names a loader. Every default is a loader with nothing peculiar to it.
 */

/** What a loader makes of the mods of a pack, on one Minecraft version. See [LoaderContribution.mods]. */
data class LoaderMods(
    /**
     * The loaders whose builds of a mod it runs, by the names the catalogues list them under, its own first. A loader
     * no catalogue lists names only the ones whose mods it takes. Empty for a runtime that loads no mods.
     */
    val builds: List<String>,
    /**
     * The loaders whose manifest inside a mod it reads, the most specific first. The needs a jar states in any other
     * are not asked of the pack. Empty checks nothing, and null, for a loader nobody named, reads them all.
     */
    val manifests: List<String>? = emptyList(),
    /** The mod ids it answers itself, lowercase, which nothing in `mods/` has to provide. The game and Java are never among them. */
    val satisfies: Set<String> = emptySet(),
    /** How it lays out the libraries a mod carries, null for a loader that writes none beside the mods. */
    val unpacks: UnpackedLibraries? = null,
)

/**
 * The libraries a loader takes out of a mod's jar and writes beside the mods, into the folder of the Minecraft version.
 *
 * [attribute] is the attribute of the jar's manifest that lists their file names, separated by spaces, and [folders]
 * are where in the jar they lie, each ending with a slash, the empty one for its root.
 */
data class UnpackedLibraries(val attribute: String, val folders: List<String>)

/** How a loading screen is turned off. */
sealed interface ScreenSwitch {
    /** By a JVM argument, [off] whole. */
    data class JvmArgument(val off: String) : ScreenSwitch

    /** By a boolean at the top level of a TOML file, [file] from the folder of the game with forward slashes. A missing [key] is on. */
    data class TomlKey(val file: String, val key: String) : ScreenSwitch

    /** By a boolean of a properties file, [file] from the folder of the game with forward slashes. A missing [key] is on. */
    data class PropertiesKey(val file: String, val key: String) : ScreenSwitch
}

/** What is peculiar to starting one resolved profile. See [LoaderResolver.start]. */
class LoaderStart(
    /**
     * The libraries the game is booted through. The client jar stands on the class path right behind the last of them,
     * and first where there is none.
     */
    val bootsThrough: (MavenCoord) -> Boolean = { false },
    /** The window this build opens while mods load and hands over to the game, null for one that opens none. */
    val loadingScreen: ScreenSwitch? = null,
    /**
     * What it draws in the window of the game from a second, hidden one, null for one that draws nothing so. A device
     * with room for one window turns it off.
     */
    val splash: ScreenSwitch? = null,
    /**
     * The system properties whose value names code to load. A launch that carries a session's token takes none of them
     * from what a person typed.
     */
    val codeProperties: Set<String> = emptySet(),
    /**
     * What it makes of the mods, or reads beside them, and runs on a later start without comparing it with the mods again:
     * files and folders, from the folder of the game with forward slashes. A launch that carries a session's token removes
     * them first, and the loader makes them anew.
     */
    val remade: Set<String> = emptySet(),
    /**
     * The one of [LoaderProfile.placeOnlyFiles] that holds the resources of the client and none of its classes, null where
     * there is none. It goes on the class path for a mod that reads `version.json` there, which a client loaded from
     * elsewhere leaves without one.
     */
    val clientResources: PlaceOnlyFile? = null,
)

/** How a loader is drawn: [color] as `0xAARRGGBB`, and its [mark], empty for one that has none. */
data class LoaderLook(val color: Long, val mark: List<MarkStroke> = emptyList())

/**
 * One line of a mark in a square of 24 by 24: [path] in the notation of an SVG path, [width] of the line, and
 * [matrix], the six numbers of an SVG `matrix(...)`, or null for a path that stands where it is drawn.
 */
data class MarkStroke(val path: String, val width: Float, val matrix: List<Float>? = null)
