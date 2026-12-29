package dev.hivens.pack.content

/**
 * The name a file sits under while it is switched off: its own with [SUFFIX] after it, in the same folder.
 *
 * The bytes are the same under both names, so switching is a rename and needs no network. Neither the
 * loader nor the game reads a file under its off name.
 */
object OffName {
    const val SUFFIX = ".disabled"

    /** The off name of [name], a file name or a path. */
    fun of(name: String): String = name + SUFFIX

    fun isOff(name: String): Boolean = name.endsWith(SUFFIX)

    /** The own name of a file found as [name], under either of its two. */
    fun own(name: String): String = name.removeSuffix(SUFFIX)

    /** The other of a file's two names. */
    fun other(name: String): String = if (isOff(name)) own(name) else of(name)

    /** Each of [names] under both of its names. */
    fun both(names: Iterable<String>): Set<String> = names.flatMapTo(LinkedHashSet()) { listOf(it, of(it)) }

    /**
     * Whether a file at [path], relative to the instance, can be switched off at all: anything under
     * `mods/`, or a pack the game lists, see [isPackArchive].
     */
    fun appliesTo(path: String): Boolean = path.startsWith(MODS) || isPackArchive(path)

    /**
     * Whether [path] is a pack the game lists as one entry: a `.zip` directly in `resourcepacks/` or
     * `shaderpacks/`. A file a level further down is part of a pack shipped unpacked, and a sibling such as
     * OptiFine's `X.zip.txt` is the settings of one, so an off name on either breaks the pack it belongs to
     * rather than switching anything off.
     */
    fun isPackArchive(path: String): Boolean = PACK_DIRS.any { dir ->
        path.startsWith(dir) && '/' !in path.removePrefix(dir) && path.endsWith(".zip", ignoreCase = true)
    }

    /** Whether [path] is one of [isPackArchive] the game lists among its resource packs. */
    fun isResourcePack(path: String): Boolean = path.startsWith(RESOURCE_PACKS) && isPackArchive(path)

    private const val MODS = "mods/"
    private const val RESOURCE_PACKS = "resourcepacks/"
    private val PACK_DIRS = listOf(RESOURCE_PACKS, "shaderpacks/")
}
