package dev.hivens.ui.host

import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.loader.LoaderShelf
import dev.hivens.scope.LevelScope
import dev.hivens.services.find

/**
 * What installs a pack's mod loader, as the launch opened the loaders the modules brought under [app]: the loader
 * a module brings for that name and that Minecraft version, and null where no module brings one. Read at every
 * question, so a module brought in, taken away or loaded again is what the next one reads, and a document that
 * brings in no launch has no loader at all.
 */
internal fun loadersOf(app: LevelScope): (loader: String, mcVersion: String) -> LoaderResolver? = { loader, mcVersion ->
    app.launcherServices.find<LoaderShelf>()?.resolver(loader, mcVersion)
}
