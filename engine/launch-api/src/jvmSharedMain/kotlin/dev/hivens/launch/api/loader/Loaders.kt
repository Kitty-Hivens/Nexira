package dev.hivens.launch.api.loader

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Path

/**
 * A mod loader: what works out, for one Minecraft version and one build of the loader, what has to be on disk and
 * how the game is then started. One per loader, brought by the module that knows it.
 *
 * [loader] is the loader's name as a pack's record spells it, lowercase, which is what a manifest from anywhere
 * names it by, so it never changes. Two modules naming the same loader for the same Minecraft version is a
 * conflict, and the first brought in wins; a loader installed differently across eras declares its own era in
 * [serves], which is how launchwrapper Forge and the Forge the official installer patches can be two modules
 * under one name. [label] is the loader's name as it writes itself. It is looked up in the words of the module that
 * brings it and shown as written where they have no entry, and the game is told it as written, so a name that is the
 * same in every language stands here itself and not as a key. Vanilla is not among these at all: the absence of a loader is the vanilla case.
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name,
 * `META-INF/services/dev.hivens.launch.api.loader.LoaderContribution`, and names [dev.hivens.launch.api.LaunchApi.ID]
 * in its manifest's `Nexira-Module-Requires`, without which it cannot see this interface. A module compiled into
 * the launcher lists it among its contributions. The launch takes every one the modules brought in carry, and
 * nothing else installs a loader.
 */
interface LoaderContribution : ModuleContribution {
    /** The loader as a pack's record names it, lowercase: `forge`, `fabric`, `neoforge`. */
    val loader: String

    /**
     * Whether it is this one that installs [loader] for [mcVersion]. The default serves every version, which is
     * what a loader with one way of installing answers. A loader whose eras are installed differently answers
     * for its own era, and then each era is free to be its own module.
     */
    fun serves(mcVersion: String): Boolean = true

    /**
     * Whether a build has to be named for this loader, because it publishes no index to ask for its latest
     * (Cleanroom and lwjgl3ify are only on their release pages, which a launch does not read). Whoever offers
     * the loader to a person says so rather than letting the launch fail on a blank version.
     */
    val needsVersion: Boolean get() = false

    /** Where it stands among the loaders a person is offered, the lowest first. One that says nothing stands after those that do. */
    val rank: Int get() = Int.MAX_VALUE

    /** What else it is called where [loader] is not used: `fabric-loader` in a `.mrpack`. Lowercase. */
    val alsoCalled: Set<String> get() = emptySet()

    /** How it is drawn, null for one shown by its name alone. */
    val look: LoaderLook? get() = null

    /** What it makes of mods on [mcVersion]. The default runs the builds made for it and has nothing else to say. */
    fun mods(mcVersion: String): LoaderMods = LoaderMods(builds = listOf(loader))

    /**
     * The window it opens on [mcVersion] while mods load, as far as that is known before a build of it is resolved, for
     * a person to turn off. Null offers no such choice. What a launch goes by is [LoaderResolver.start].
     */
    fun loadingScreen(mcVersion: String): ScreenSwitch? = null

    /**
     * Whether it runs [mcVersion], a game made for LWJGL 2, on LWJGL 3. The natives of the first are built for few
     * processors and those of the second for every one the launcher runs on, so where a game is refused for want of them
     * this is the loader to be named.
     */
    fun movesToLwjgl3(mcVersion: String): Boolean = false

    /**
     * What answers for the loader, made once for the app. [services] are the app level's services as the module
     * that brings the loader sees them: what that module declared it depends on and its own settings domains, so
     * a loader that needs more than [setup] declares a service of its own through its key contribution and reads
     * it here. [setup] is what the launch offers every loader alike, and a loader that holds to it reaches no
     * network and no disk of its own.
     */
    fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver
}

/**
 * What a [LoaderContribution] answers: the loader's overlay for a Minecraft version and a build of it.
 *
 * Nothing here downloads a library. A resolver says what the launch is to place and where it comes from, and the
 * launch places it, so caching, verification and the shared root stay in one place. What a resolver does fetch is
 * its own upstream, the profile or the installer that says what the overlay is, through [LoaderSetup.fetch].
 */
interface LoaderResolver {
    /**
     * The Java [loaderVersion] is made for, for whoever has to know before a profile is resolved. Asks nothing over the
     * network: it is read out of what was kept, or is the loader's best word where nothing was. Null where the loader takes
     * the one its Minecraft version runs on.
     */
    fun knownJava(mcVersion: String, loaderVersion: String): Int? = null

    /** The overlay for [mcVersion] and [loaderVersion], the latter blank for "whatever the loader calls latest". */
    suspend fun resolve(mcVersion: String, loaderVersion: String): LoaderProfile

    /** What is peculiar to starting [profile], which [resolve] answered with for [mcVersion]. The default is nothing. */
    fun start(mcVersion: String, profile: LoaderProfile): LoaderStart = LoaderStart()

    /**
     * The versions this loader publishes for [mcVersion], newest first, for a person to pick from. Empty when
     * the loader has no listing to offer.
     */
    suspend fun availableVersions(mcVersion: String): List<LoaderVersionOption> = emptyList()
}

/** What the launch offers every loader alike, see [LoaderContribution.open]. */
interface LoaderSetup {
    /** How the loader reads its own upstream: its meta service, its maven, its release page. */
    val fetch: LoaderFetch

    /** Where what it read is kept, so a relaunch asks nothing. */
    val keep: LoaderKeep

    /** The json the launcher parses documents with, which ignores the keys nothing here reads. */
    val json: Json

    /**
     * Runs a loader's official installer, or null on a host that cannot start one. Forge from 1.13 and NeoForge
     * cannot be installed without it, so a loader that needs one and is handed none throws [LoaderRefused], before
     * it writes anything.
     */
    val installer: InstallerRunner?
}

/**
 * [loader] cannot be installed for [mcVersion] on this device, because its official installer is a process the device
 * cannot start.
 *
 * Known before anything is tried, so it is a type and not only a message: whoever shows it finds it among the causes
 * and says it in the language of the screen. The message is for the log.
 */
class LoaderRefused(val loader: String, val mcVersion: String) :
    IOException("$loader for Minecraft $mcVersion is installed by its official installer, which this device cannot run")

/**
 * How a loader reads its upstream. Answered by the launch over the channel it fetches everything else on, so one
 * place holds the timeouts, the retries and what is trusted, and a loader carries no network of its own.
 */
interface LoaderFetch {
    /** The body at [url] as text, or null when there is none to read. Any other failure is thrown. */
    suspend fun textOrNull(url: String): String?

    /** The body at [url] as text. Nothing being there is a failure like any other. */
    suspend fun text(url: String): String = textOrNull(url) ?: throw IOException("GET $url -> HTTP 404")

    /**
     * [url] into [dest], staged so a cut transfer is retried and resumed rather than left truncated at the final
     * path. For the one file a loader fetches whole, which is an installer jar.
     */
    suspend fun file(url: String, dest: Path)
}

/**
 * Where a loader keeps what it fetched for one named version: the profile a meta service answered with, the
 * installer a release page served, or the tree an installer wrote.
 *
 * A named loader version is fixed upstream, so what was fetched for it once is what would be fetched again.
 * Fetched on every launch instead, a pack whose runtime was already on disk could not start without the network,
 * which is the one thing a warm relaunch is meant not to need. Only named versions are worth keeping: "the
 * latest" is a question whose answer moves, and asking it is what the network is for.
 *
 * Every answer is null where nothing is kept, which is what a loader stood up without a disk is handed.
 */
interface LoaderKeep {
    /** A folder of its own for [key], for a loader whose installer writes a tree. */
    fun dirFor(key: String): Path?

    /** The file [name] kept for [key]. */
    fun fileFor(key: String, name: String): Path?

    /** What is in [file], or null where there is nothing or it does not read. */
    fun readText(file: Path?): String?

    /** Keeps [text] in [file]. A write that fails is logged and nothing more: what is kept is a convenience. */
    fun writeText(file: Path?, text: String)

    /** Drops an entry that turned out unreadable, so the next attempt fetches it again. */
    fun discard(file: Path?)
}

/**
 * Runs a loader's official installer, which needs a Java of its own and a process to run it in.
 *
 * Offered through [LoaderSetup.installer], and null there on a host that cannot start such a process.
 */
interface InstallerRunner {

    /**
     * Runs `--installClient` of the jar at [installer] into [dotMinecraft].
     *
     * [javaMajor] is the Java to run it under, or null for the one [mcVersion] itself runs on. A caller that is
     * cancelled stops the installer, and anything it started, before this returns.
     */
    suspend fun installClient(javaMajor: Int?, mcVersion: String, installer: Path, dotMinecraft: Path, loaderId: String)
}
