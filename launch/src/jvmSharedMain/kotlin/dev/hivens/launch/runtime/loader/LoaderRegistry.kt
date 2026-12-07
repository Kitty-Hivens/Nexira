package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderResolver
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

/**
 * Which loader installs a pack's runtime. `vanilla`, `none`, blank and null all mean no overlay at all, which is
 * the vanilla case and belongs to nobody.
 *
 * It holds no loader itself. The loaders are brought by modules, and what finds one among them is attached here
 * once the modules are up, so a module brought in, switched off or loaded again is what the next question reads.
 * Before anything is attached it finds none, which is what a launcher with no modules has: a pack that names a
 * loader is refused by name instead of starting as bare vanilla with every mod ignored.
 */
class LoaderRegistry(find: (loader: String, mcVersion: String) -> LoaderResolver? = { _, _ -> null }) {

    private val log = LoggerFactory.getLogger(LoaderRegistry::class.java)

    @Volatile
    private var find: (loader: String, mcVersion: String) -> LoaderResolver? = find

    /** Answers every later question with [find]: the loader a module brought, or null where none brings it. */
    fun attach(find: (loader: String, mcVersion: String) -> LoaderResolver?) {
        this.find = find
    }

    /**
     * What installs [loaderName] for [mcVersion], or null where it names vanilla, no module brings that loader,
     * or none of the modules that bring it serves this Minecraft version. A loader's own code failing while it is
     * looked up, an exception or a class its module cannot link, is logged and taken as not brought in, so one
     * broken module does not take a launch with it.
     */
    fun resolverFor(loaderName: String?, mcVersion: String): LoaderResolver? {
        if (isVanilla(loaderName)) return null
        val id = loaderName!!.trim().lowercase()
        return try {
            find(id, mcVersion)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("The loader '{}' could not be looked up, and it is taken as not brought in", id, e)
            null
        } catch (e: LinkageError) {
            log.warn("The loader '{}' could not be linked, and it is taken as not brought in", id, e)
            null
        }
    }

    companion object {
        /** Whether [loaderName] means no loader at all, as opposed to one nothing here brings. */
        fun isVanilla(loaderName: String?): Boolean {
            val id = loaderName?.trim()?.lowercase()
            return id.isNullOrEmpty() || id == "vanilla" || id == "none"
        }
    }
}
