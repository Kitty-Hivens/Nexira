package dev.hivens.ui.host

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.loader.LoaderShelf
import dev.hivens.launch.runtime.loader.LoadersBrought
import dev.hivens.scope.LevelScope
import dev.hivens.services.find

/**
 * What the modules brought of mod loaders, as the launch opened them under [app]: which loader installs a name
 * for a Minecraft version, what it says of itself, and which loaders a person may pick for one. Read at every question, so a module
 * brought in, taken away or loaded again is what the next one reads, and a build that carries no launch has
 * no loader at all.
 */
internal fun loadersOf(app: LevelScope): LoadersBrought = object : LoadersBrought {
    override fun resolver(loader: String, mcVersion: String): LoaderResolver? = shelf(app)?.resolver(loader, mcVersion)

    override fun choices(mcVersion: String): List<LoaderChoice> = shelf(app)?.choices(mcVersion).orEmpty()

    override fun contribution(loader: String, mcVersion: String): LoaderContribution? = shelf(app)?.contribution(loader, mcVersion)

    override fun all(): List<LoaderChoice> = shelf(app)?.all().orEmpty()
}

private fun shelf(app: LevelScope): LoaderShelf? = app.launcherServices.find<LoaderShelf>()
