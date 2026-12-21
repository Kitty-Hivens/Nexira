package dev.hivens.packs.api

/** How far a build moves an installed pack's game and loader. */
enum class CompatChange {
    /** The same Minecraft, loader and loader version. */
    Same,

    /** The same Minecraft and loader, another loader version. */
    LoaderBump,

    /** Another Minecraft version, the same loader. */
    McBump,

    /** Another loader. */
    LoaderSwap,

    /** Nothing installed to compare with. */
    Unknown;

    /** Whether the move keeps the game and the loader, so an update may apply it without asking. */
    val isSafe: Boolean get() = this == Same || this == LoaderBump
}

/**
 * How far moving from [installed] to a build on [targetMinecraft] with [targetLoaderName] at
 * [targetLoaderVersion] goes. The largest change wins: a loader swap over a Minecraft bump over a loader bump.
 * The loader name is compared without case.
 */
fun classifyCompat(
    installed: CachedManifestSnapshot?,
    targetMinecraft: String,
    targetLoaderName: String,
    targetLoaderVersion: String,
): CompatChange {
    if (installed == null) return CompatChange.Unknown
    return when {
        !installed.loaderName.equals(targetLoaderName, ignoreCase = true) -> CompatChange.LoaderSwap
        installed.minecraftVersion != targetMinecraft -> CompatChange.McBump
        installed.loaderVersion != targetLoaderVersion -> CompatChange.LoaderBump
        else -> CompatChange.Same
    }
}
