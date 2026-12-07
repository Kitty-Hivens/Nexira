package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderChoice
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
class LoaderRegistry(brought: LoadersBrought = LoadersBrought.NONE) {

    private val log = LoggerFactory.getLogger(LoaderRegistry::class.java)

    @Volatile
    private var brought: LoadersBrought = brought

    /** Answers every later question with [brought]: what the modules brought, as it stands when asked. */
    fun attach(brought: LoadersBrought) {
        this.brought = brought
    }

    /**
     * The loaders a person can pick for [mcVersion], which is what offers them draws instead of carrying a list
     * of its own. Empty before anything is attached, which is a launcher that can install none.
     */
    fun choices(mcVersion: String): List<LoaderChoice> = try {
        brought.choices(mcVersion)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("the loaders a person can pick could not be read", e)
        emptyList()
    } catch (e: LinkageError) {
        log.warn("the loaders a person can pick could not be linked", e)
        emptyList()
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
            brought.resolver(id, mcVersion)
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

/**
 * What the modules brought, as the registry asks it: which loader installs a name for a Minecraft version, and
 * which loaders a person may pick for one. Both are read at every question, so a module brought in, taken away
 * or loaded again is what the next one reads.
 */
interface LoadersBrought {
    fun resolver(loader: String, mcVersion: String): LoaderResolver?

    fun choices(mcVersion: String): List<LoaderChoice>

    companion object {
        /** Nothing brought in, which is what a launcher answers before the modules are up. */
        val NONE: LoadersBrought = object : LoadersBrought {
            override fun resolver(loader: String, mcVersion: String): LoaderResolver? = null

            override fun choices(mcVersion: String): List<LoaderChoice> = emptyList()
        }
    }
}
