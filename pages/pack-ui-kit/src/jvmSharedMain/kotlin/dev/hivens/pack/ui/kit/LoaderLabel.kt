package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * The names of the mod loaders brought in, by the id a record keeps, in the order they are offered. A loader writes its
 * own name, so capitalising an id is never tried: one that is not brought in is shown by its id.
 */
data class LoaderNames(private val names: Map<String, String>) {
    val ids: List<String> get() = names.keys.toList()

    operator fun contains(loader: String): Boolean = loader.lowercase() in names

    operator fun get(loader: String): String = loader.lowercase().let { id -> names[id] ?: LISTED_AMONG_THEM[id] ?: loader }
}

/** What a catalogue lists among the loaders of a build and no module brings: the runtimes of shaders, and the game itself. */
private val LISTED_AMONG_THEM = mapOf(
    "optifine" to "OptiFine",
    "iris" to "Iris",
    "canvas" to "Canvas",
    "datapack" to "Datapack",
    "minecraft" to "Minecraft",
    "vanilla" to "Vanilla",
)

/** The [LoaderNames] as they are now, for more than one name or for code outside a composition. */
@Composable
fun loaderNames(): LoaderNames =
    LoaderNames(rememberScopedSource(LaunchKeys.Loaders).valueOrNull().orEmpty().associate { it.loader to strings(it.brought).text(it.label) })

/** How [loader] writes its own name. */
@Composable
fun loaderLabel(loader: String): String = loaderNames()[loader]
