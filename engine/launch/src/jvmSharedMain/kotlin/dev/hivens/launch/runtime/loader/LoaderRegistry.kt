package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.ScreenSwitch
import dev.hivens.pack.content.CarriedLibraries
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

    /**
     * What [loader] makes of mods on [mcVersion]. Vanilla runs none, one no module brought runs the builds under its own
     * name and answers nothing else, and null or a blank is a loader nobody named: every manifest counts there, and an id
     * any loader brought answers itself is not called missing.
     */
    fun modsFor(loader: String?, mcVersion: String): LoaderMods {
        val id = loader?.trim()?.lowercase().orEmpty()
        return when {
            id.isEmpty() -> LoaderMods(
                builds = emptyList(),
                manifests = null,
                satisfies = asked("the loaders brought in", emptyList()) { brought.choices(mcVersion) }
                    .flatMapTo(HashSet()) { answer(it.loader, mcVersion) { mods(mcVersion) }?.satisfies.orEmpty() },
            )
            isVanilla(id) -> LoaderMods(builds = emptyList())
            else -> answer(id, mcVersion) { mods(mcVersion) } ?: LoaderMods(builds = listOf(id))
        }
    }

    /** The loaders whose builds of a mod a pack of [loader] on [mcVersion] runs, its own first. */
    fun buildsFor(loader: String, mcVersion: String): List<String> = modsFor(loader, mcVersion).builds

    /** How [loader] on [mcVersion] unpacks the libraries its mods carry, for whoever holds an instance to its pack. Null where it unpacks none. */
    fun carriedBy(loader: String?, mcVersion: String): CarriedLibraries? =
        modsFor(loader, mcVersion).unpacks?.let { CarriedLibraries(it.attribute, it.folders) }

    /** The window [loader] opens on [mcVersion] while mods load, null where it opens none or nothing brings it. */
    fun loadingScreenFor(loader: String?, mcVersion: String): ScreenSwitch? {
        if (isVanilla(loader)) return null
        return answer(loader!!.trim().lowercase(), mcVersion) { loadingScreen(mcVersion) }
    }

    /** The loaders that run [mcVersion] on LWJGL 3 where the game came with the second, by id, in the order they are offered. */
    fun movingToLwjgl3(mcVersion: String): List<String> =
        choices(mcVersion).map { it.loader }.filter { answer(it, mcVersion) { movesToLwjgl3(mcVersion) } == true }

    /** The loader a format calls [name], by its id or by one of the other names it goes by, null where nothing brought it. */
    fun called(name: String): LoaderChoice? {
        val wanted = name.trim().lowercase()
        val all = asked("the loaders brought in", emptyList()) { brought.all() }
        return all.firstOrNull { it.loader == wanted } ?: all.firstOrNull { wanted in it.alsoCalled }
    }

    private fun <T> answer(id: String, mcVersion: String, question: LoaderContribution.() -> T?): T? =
        asked("the loader '$id'", null) { brought.contribution(id, mcVersion)?.question() }

    /** What the code of a module answers, or [otherwise] where it throws or does not link. */
    private fun <T> asked(what: String, otherwise: T, question: () -> T): T = try {
        question()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("{} could not be asked", what, e)
        otherwise
    } catch (e: LinkageError) {
        log.warn("{} could not be linked", what, e)
        otherwise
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
 * What the modules brought, as the registry asks it: which loader installs a name for a Minecraft version, what it
 * says of itself, and which loaders a person may pick for one. All are read at every question, so a module brought
 * in, taken away or loaded again is what the next one reads.
 */
interface LoadersBrought {
    fun resolver(loader: String, mcVersion: String): LoaderResolver?

    fun choices(mcVersion: String): List<LoaderChoice>

    /** The loader itself, for what it says of itself without being opened. */
    fun contribution(loader: String, mcVersion: String): LoaderContribution? = null

    /** Every loader brought in, whatever Minecraft it is for. */
    fun all(): List<LoaderChoice> = emptyList()

    companion object {
        /** Nothing brought in, which is what a launcher answers before the modules are up. */
        val NONE: LoadersBrought = object : LoadersBrought {
            override fun resolver(loader: String, mcVersion: String): LoaderResolver? = null

            override fun choices(mcVersion: String): List<LoaderChoice> = emptyList()
        }
    }
}
