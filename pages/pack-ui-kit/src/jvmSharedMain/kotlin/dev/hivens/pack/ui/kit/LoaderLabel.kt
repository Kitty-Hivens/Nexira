package dev.hivens.pack.ui.kit

/**
 * How a loader writes its own name.
 *
 * Capitalising the first letter gives "Neoforge", which is not a thing. These are
 * proper nouns with their own casing and the only correct source is the project
 * itself, so they are a table rather than a rule. Anything not in it falls back
 * to the rule, which is right more often than it is wrong for a name nobody here
 * has seen yet.
 */
fun loaderLabel(loader: String): String = when (loader.lowercase()) {
    "fabric" -> "Fabric"
    "forge" -> "Forge"
    "neoforge" -> "NeoForge"
    "quilt" -> "Quilt"
    "legacy-fabric" -> "Legacy Fabric"
    "liteloader" -> "LiteLoader"
    "optifine" -> "OptiFine"
    "iris" -> "Iris"
    "canvas" -> "Canvas"
    "datapack" -> "Datapack"
    "minecraft" -> "Minecraft"
    "vanilla" -> "Vanilla"
    else -> loader.replaceFirstChar(Char::uppercase)
}
