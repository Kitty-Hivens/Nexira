package dev.hivens.launch

import dev.hivens.app.information.api.AppInformation
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.files.resolveWithinRoot
import dev.hivens.launch.api.loader.ScreenSwitch
import dev.hivens.machine.OS
import dev.hivens.launch.runtime.MojangVersion
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import dev.hivens.launch.JvmArgPolicy
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException
import java.nio.file.Path

/**
 * What the game is started with, without saying how the JVM that runs it is found.
 *
 * Separate from the command line because a host that runs the game as a child
 * process wants the `java` executable in front of these, and a host that embeds the
 * JVM in its own process wants the options, the class and the arguments apart. The
 * builder knows where the JVM's options end and the program's begin, so it says so
 * instead of leaving the host to find the main class in a list of strings.
 */
data class GameLaunch(
    /** Everything the JVM reads before the main class: options, agents, `-cp`, the module path. */
    val jvmArgs: List<String>,
    val mainClass: String,
    /** What the game itself is called with. */
    val gameArgs: List<String>,
    /**
     * What the loader draws in the window of the game from a second, hidden one, null for one that draws nothing so. For a
     * host with room for one window, see [withoutSplash].
     */
    val splash: ScreenSwitch? = null,
) {
    /**
     * The options for a JVM created in this process through the invocation API.
     *
     * The `java` launcher accepts forms that the API does not: `-cp X` is its
     * spelling of `-Djava.class.path=X`, and the options that take a value as a
     * separate word (`--add-modules X`, `-p X`) are written `--add-modules=X` once
     * they reach the VM. A host that creates the JVM itself has to do the same
     * translation, and gets it from here so it is made in one place.
     */
    fun embeddedVmOptions(): List<String> {
        val out = ArrayList<String>(jvmArgs.size)
        var i = 0
        while (i < jvmArgs.size) {
            val arg = jvmArgs[i]
            val value = jvmArgs.getOrNull(i + 1)
            when {
                arg in CLASS_PATH_FLAGS && value != null -> { out.add("-Djava.class.path=$value"); i += 2 }
                arg == "-p" && value != null -> { out.add("--module-path=$value"); i += 2 }
                arg in VALUE_FLAGS && value != null -> { out.add("$arg=$value"); i += 2 }
                else -> { out.add(arg); i += 1 }
            }
        }
        return out
    }

    /** The directories native libraries are looked for in, from the JVM's library path and LWJGL's own, in the order they were given. */
    fun libraryDirectories(): List<String> = jvmArgs
        .flatMap { arg -> LIBRARY_PATH_PREFIXES.mapNotNull { prefix -> arg.removePrefix(prefix).takeIf { it != arg } } }
        .flatMap { it.split(File.pathSeparatorChar) }
        .filter { it.isNotEmpty() }

    /**
     * This launch with the loader's splash off, whether its file under [gameDir] is what says so or a JVM argument. The
     * file is set again for every launch, since a loader may write its own default into it on every start. Throws where
     * the file cannot be written.
     */
    fun withoutSplash(gameDir: Path): GameLaunch {
        val switch = splash ?: return this
        if (switch is ScreenSwitch.JvmArgument) return copy(jvmArgs = listOf(switch.off) + jvmArgs)
        val _ = EarlyLoadingScreen.writeConfig(gameDir, switch, enabled = false)
        return this
    }

    /** The whole command for a host that runs the Java at [javaExec]. */
    fun commandLine(javaExec: String): List<String> =
        ArrayList<String>(jvmArgs.size + gameArgs.size + 2).apply {
            add(javaExec)
            addAll(jvmArgs)
            add(mainClass)
            addAll(gameArgs)
        }

    private companion object {
        val CLASS_PATH_FLAGS = setOf("-cp", "-classpath", "--class-path")
        val LIBRARY_PATH_PREFIXES = listOf("-Djava.library.path=", "-Dorg.lwjgl.librarypath=")

        /** The launcher's options whose value is a separate word on the command line and joined with `=` in the VM. */
        val VALUE_FLAGS = setOf(
            "--module-path", "--upgrade-module-path", "--add-modules", "--limit-modules",
            "--add-opens", "--add-exports", "--add-reads", "--patch-module", "--enable-native-access",
        )
    }
}

class GameCommandBuilder {
    private val logger = LoggerFactory.getLogger(GameCommandBuilder::class.java)


    /** The half of [EarlyLoadingScreen] that lives on the command line. A screen a config file switches is the launch path's to set. */
    private fun addEarlyWindowGuard(args: MutableList<String>, screen: ScreenSwitch?, earlyLoadingScreen: Boolean?) {
        if (earlyLoadingScreen == false && screen is ScreenSwitch.JvmArgument) args.add(screen.off)
    }

    /**
     * Per-instance natives directory. Works for any Minecraft version: the pack
     * runtime is resolved generically, so the natives folder is just the
     * conventional `bin/natives-<version>`.
     */
    fun packNativesDir(mcVersion: String): String = "bin/natives-$mcVersion"

    /**
     * Closes the JVM's attach listener for a launch carrying a session token.
     *
     * Without it, any process running as the same user loads an agent into the
     * live game through the attach socket -- `jattach`, `jcmd`, the Attach API
     * -- which needs no cooperation from the launcher at all, since it happens
     * after the command line stopped mattering. Placed after the user's own
     * arguments so it wins on order as well as by policy, HotSpot taking the
     * last occurrence of a flag.
     *
     * The cost is real and worth naming: a thread dump of the game (`jstack`,
     * `jcmd`) stops working, so a hang in someone's bug report is harder to
     * read. It buys the convenient half of runtime injection; ptrace and
     * `/proc/pid/mem` are not addressable from in here and are not pretended to
     * be.
     */
    private fun addAttachGuard(args: MutableList<String>, restrict: Boolean) {
        if (restrict) args.add("-XX:+DisableAttachMechanism")
    }

    /**
     * Splits and, for a launch that will carry a token, filters the user's own
     * JVM arguments through [JvmArgPolicy], [codeProperties] being the loader's
     * own that load code. What is refused is logged rather
     * than dropped in silence -- a flag that quietly stops applying reads as the
     * launcher being broken.
     */
    private fun userJvmArgs(raw: String?, restrict: Boolean, codeProperties: Set<String>): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        if (!restrict) return raw.trim().split(Regex("\\s+"))
        val result = JvmArgPolicy.filter(raw, codeProperties)
        if (result.refused.isNotEmpty()) {
            logger.warn(
                "Refused {} JVM argument(s) on a server-bound launch: {}",
                result.refused.size, result.refused,
            )
        }
        return result.kept
    }

    /**
     * Profile-driven command for a pack-centric launch. Everything that varies
     * by loader -- main class, classpath, jvm/game args (e.g. the FML tweak) --
     * comes from the resolved [runtime]. Assets and libraries come from the
     * SHARED roots; natives stay per-instance.
     *
     * Handles all three launch eras:
     * - launchwrapper / Knot (vanilla, Forge <=1.12.2, Fabric, Quilt): plain
     *   `-cp` + main class + game args; no arg templating.
     * - modlauncher Forge 1.13-1.16: the modern `arguments` template (inherited
     *   from vanilla) with `${...}` substitution, but launched off the classpath
     *   with no JPMS module path.
     * - BootstrapLauncher (Forge 1.17+, all NeoForge): same templating plus the
     *   module path (`-p`) carried in the version json's jvm args.
     *
     * [javaMajor] decides `-noverify` (legitimate on Java 8, warns on 17+).
     * [sharedLibrariesDir] backs the `${library_directory}` placeholder.
     */
    fun buildPackLaunch(
        memoryMB: Int,
        gameDir: Path,
        sharedAssetsDir: Path,
        sharedLibrariesDir: Path,
        nativesDirName: String,
        versionLabel: String,
        javaMajor: Int,
        runtime: ResolvedRuntime,
        session: SessionData,
        jvmArgsOverride: String?,
        // What the provider of the session wants the game started with.
        terms: GameTerms = GameTerms(),
        // Hold the user's own JVM arguments to what a launch carrying a session
        // token may pass on. Same partition as the roster sweep and the
        // environment seal: a pack with no server binding is its owner's game.
        restrictJvmArgs: Boolean = true,
        agentJarPath: Path? = null,
        metricsOutPath: Path? = null,
        // The agents of those terms that are on disk, each with the options it starts with.
        termAgents: List<Pair<Path, String>> = emptyList(),
        windowWidth: Int? = null,
        windowHeight: Int? = null,
        fullScreen: Boolean = false,
        // What EarlyLoadingScreen.enforced answered: false turns off a
        // screen an argument switches, true and null leave the loader's default.
        earlyLoadingScreen: Boolean? = null,
        // What GameLogConfig answered for this runtime.
        logArgs: List<String> = emptyList(),
        // What TargetArguments answered for the place this launch goes to.
        targetArgs: List<String> = emptyList(),
    ): GameLaunch {
        val args = ArrayList<String>()

        // A loader that boots through a JPMS module path names it among its
        // arguments (`-p`); the modern `arguments` template (anything with a
        // ${placeholder}) needs substitution and a self-built classpath, and may
        // come with no module path.
        val usesModulePath = runtime.jvmArgs.any { it in MODULE_PATH_FLAGS }
        val usesModernArgs = usesModulePath || runtime.jvmArgs.any { it.contains($$"${") }
        if (javaMajor <= 8) args.add("-noverify")
        addMacOsStartupFlags(args)

        args.addAll(terms.jvmArgs)
        val launcherName = terms.launcherName ?: AppInformation.found.name
        args.add("-Dminecraft.launcher.brand=$launcherName")
        args.add("-Dminecraft.launcher.version=${AppInformation.found.version}")

        val nativesPath = resolveWithinRoot(gameDir, nativesDirName).toAbsolutePath()
        args.add("-Djava.library.path=$nativesPath")
        addEarlyWindowGuard(args, runtime.start.loadingScreen, earlyLoadingScreen)

        val userArgs = userJvmArgs(jvmArgsOverride, restrictJvmArgs, runtime.start.codeProperties)
        args.addAll(userArgs)
        addAttachGuard(args, restrictJvmArgs)
        if (usesModernArgs) {
            args.addAll(modernJvmArgs(runtime, gameDir, sharedAssetsDir, sharedLibrariesDir, nativesPath, versionLabel, launcherName))
            // Java 9+ Vector API speeds up some mods (JEI, Ars Nouveau); only
            // meaningful where the module path is in play.
            if (usesModulePath) args.add("--add-modules=jdk.incubator.vector")
        } else {
            args.addAll(runtime.jvmArgs)
        }
        // Last, since the last one of a property is the one that holds. A configuration somebody typed for a pack of their own stays.
        if (restrictJvmArgs || userArgs.none { it.startsWith("-D${GameLogConfig.PROPERTY}=") }) args.addAll(logArgs)
        // A heap typed into the arguments is the one the game gets. See JvmHeapArgs.
        if (JvmHeapArgs.maxIn(userArgs).isEmpty()) {
            val typedMin = JvmHeapArgs.minIn(userArgs).isNotEmpty()
            if (!typedMin) args.add("-Xms${minOf(memoryMB, 512)}M")
            args.add("-Xmx${maxOf(memoryMB.toLong(), JvmHeapArgs.minMb(userArgs) ?: 0L)}M")
        }
        addProfilerArgs(args, agentJarPath, metricsOutPath)
        for ((jar, options) in termAgents) args.add("-javaagent:${jar.toAbsolutePath()}=$options")

        args.add("-cp")
        args.add(if (usesModernArgs) modernClasspath(runtime) else packClasspath(runtime))
        val jvmArgs: List<String> = args

        val gamePath = gameDir.toAbsolutePath().toString()
        val assetsPath = (runtime.namedAssets ?: sharedAssetsDir).toAbsolutePath().toString()
        val game = ArrayList<String>()
        if (runtime.gameTemplate.isEmpty()) {
            game.add("--username"); game.add(session.playerName)
            game.add("--version"); game.add(versionLabel)
            game.add("--gameDir"); game.add(gamePath)
            game.add("--assetsDir"); game.add(assetsPath)
            game.add("--assetIndex"); game.add(runtime.assetIndexId)
            addSessionAuthArgs(game, session)
        } else {
            game.addAll(filledIn(runtime.gameTemplate, session, versionLabel, gamePath, assetsPath))
        }
        addWindowArgs(game, windowWidth, windowHeight, fullScreen)
        game.addAll(runtime.gameArgs)
        game.addAll(targetArgs)

        return GameLaunch(jvmArgs, runtime.mainClass, game, runtime.start.splash)
    }

    /**
     * [buildPackLaunch] as one command line for a host that starts the game by
     * running the Java at [javaExec].
     */
    fun buildPackCommand(
        javaExec: String,
        memoryMB: Int,
        gameDir: Path,
        sharedAssetsDir: Path,
        sharedLibrariesDir: Path,
        nativesDirName: String,
        versionLabel: String,
        javaMajor: Int,
        runtime: ResolvedRuntime,
        session: SessionData,
        jvmArgsOverride: String?,
        // What the provider of the session wants the game started with.
        terms: GameTerms = GameTerms(),
        // Hold the user's own JVM arguments to what a launch carrying a session
        // token may pass on. Same partition as the roster sweep and the
        // environment seal: a pack with no server binding is its owner's game.
        restrictJvmArgs: Boolean = true,
        agentJarPath: Path? = null,
        metricsOutPath: Path? = null,
        // The agents of those terms that are on disk, each with the options it starts with.
        termAgents: List<Pair<Path, String>> = emptyList(),
        windowWidth: Int? = null,
        windowHeight: Int? = null,
        fullScreen: Boolean = false,
        // What EarlyLoadingScreen.enforced answered: false turns off a
        // screen an argument switches, true and null leave the loader's default.
        earlyLoadingScreen: Boolean? = null,
        // What GameLogConfig answered for this runtime.
        logArgs: List<String> = emptyList(),
    ): List<String> = buildPackLaunch(
        memoryMB = memoryMB,
        gameDir = gameDir,
        sharedAssetsDir = sharedAssetsDir,
        sharedLibrariesDir = sharedLibrariesDir,
        nativesDirName = nativesDirName,
        versionLabel = versionLabel,
        javaMajor = javaMajor,
        runtime = runtime,
        session = session,
        jvmArgsOverride = jvmArgsOverride,
        terms = terms,
        restrictJvmArgs = restrictJvmArgs,
        agentJarPath = agentJarPath,
        metricsOutPath = metricsOutPath,
        termAgents = termAgents,
        windowWidth = windowWidth,
        windowHeight = windowHeight,
        fullScreen = fullScreen,
        earlyLoadingScreen = earlyLoadingScreen,
        logArgs = logArgs,
    ).commandLine(javaExec)

    /**
     * Optional game-window geometry. Fullscreen wins (the client ignores an
     * explicit size in that mode); otherwise a non-null width/height emits
     * `--width`/`--height`. A null size means "keep the client's own remembered
     * size" -- the pack path only passes a value when the instance opted into a
     * window-size override, so an untouched instance launches unchanged.
     */
    private fun addWindowArgs(args: MutableList<String>, width: Int?, height: Int?, fullScreen: Boolean) {
        if (fullScreen) {
            args.add("--fullscreen")
            return
        }
        if (width != null && width > 0) { args.add("--width"); args.add(width.toString()) }
        if (height != null && height > 0) { args.add("--height"); args.add(height.toString()) }
    }

    /**
     * Ordered `-cp` for a pack: the libraries in the order the loader declared
     * them, with the client jar inserted right after the last jar the loader
     * boots through ([dev.hivens.launch.api.loader.LoaderStart.bootsThrough]),
     * which is what keeps the bootstrap ahead of the client the way the legacy
     * Forge path always did. Mods stay
     * off this list. The loader scans the per-instance mods/ dir for them.
     *
     * Only the client jar moves, and that matters. Hoisting the bootstrap jars
     * to the front instead, which is what this did before, also lifted them over
     * loader jars declared ahead of them, and classpath order decides which
     * duplicate RESOURCE wins as much as which class. Three jars in a 1.12.2
     * launch carry a root `log4j2.xml`: the vanilla client, the loader core
     * (forge universal, cleanroom) and Cleanroom's foundation. So the hoist was
     * choosing the logging config, and it chose wrong both times. For Cleanroom
     * it picked foundation's, whose pattern calls a `%rgbFormat` converter that
     * nothing in the runtime registers, so log4j read `%r` as "millis since
     * start", left `gbFormat` as a literal and dropped the message. That pattern
     * also keeps its `%n` inside the missing converter, which is why stdout
     * arrived without a single newline and [LineAssembler] had to fall back to
     * splitting on the record header. For legacy Forge it picked the vanilla
     * client's, which carries neither the `[%logger]` field nor the
     * `forge.logging.*` levels. Declared order hands each loader the config it
     * ships.
     */
    private fun packClasspath(runtime: ResolvedRuntime): String {
        val libPaths = runtime.libraries.map { it.path }
        // A runtime that boots through none has indexOfLast answer
        // -1 and the client jar lands at the head of the classpath.
        val afterBootstrap = runtime.libraries.indexOfLast { runtime.start.bootsThrough(it.coord) } + 1
        // listOf(clientJar), NOT `+ clientJar`: a Path is Iterable<Path> over its
        // name segments, so `List<Path> + Path` would spread the client jar into
        // its path components instead of appending it as one classpath entry.
        val ordered = libPaths.take(afterBootstrap) +
            listOf(runtime.clientJar) +
            libPaths.drop(afterBootstrap)
        return joinClasspath(ordered)
    }

    /**
     * The entries as one `-cp` value. An entry that itself carries the separator
     * is refused rather than joined: its path is built from a coordinate a loader
     * profile named, and joined as it is it would reach the JVM as two entries,
     * one of them a location nothing here chose.
     */
    private fun joinClasspath(entries: List<Path>): String =
        entries.joinToString(File.pathSeparator) { entry ->
            entry.toAbsolutePath().toString().also {
                if (File.pathSeparator in it) throw IOException("classpath entry '$it' contains the path separator, refusing to launch with it")
            }
        }

    /**
     * Full `-cp` for a modern (templated) launch: the resolved libraries only,
     * NOT the class-bearing client jar. Modern Forge/NeoForge load minecraft from
     * the installer's processor output (the slim/srg client) through FML's own path
     * locator; putting the class-bearing client on `-cp` too yields a second module
     * named `minecraft` and "reads more than one module named minecraft". Boot
     * modules stay on `-cp` -- the version json's `-DignoreList` tells
     * BootstrapLauncher which entries to keep flat versus promote to modules,
     * mirroring the official launcher.
     *
     * The resources-only client jar ([ResolvedRuntime.clientResourcesJar]) IS appended: it carries `version.json` but no
     * classes, so it restores that resource on `-cp` (the official launcher ships
     * it there) without creating a second `minecraft` module. Without it, mods that
     * read the MC version from `version.json` as a resource -- CustomSkinLoader --
     * detect "version 0" and mis-patch.
     */
    private fun modernClasspath(runtime: ResolvedRuntime): String =
        joinClasspath(runtime.libraries.map { it.path } + listOfNotNull(runtime.clientResourcesJar))

    /**
     * Resolves the modern `arguments.jvm` template to concrete tokens. The
     * version json's `${...}` placeholders are substituted from the known
     * paths; the `-cp ${classpath}` pair and any `-Djava.library.path` are
     * dropped because the builder emits its own, while `-p <module path>` is
     * kept (its value substituted) so BootstrapLauncher gets the exact boot
     * module set the installer chose.
     */
    private fun modernJvmArgs(
        runtime: ResolvedRuntime,
        gameDir: Path,
        sharedAssetsDir: Path,
        sharedLibrariesDir: Path,
        nativesPath: Path,
        versionLabel: String,
        launcherName: String,
    ): List<String> {
        val substitutions = mapOf(
            $$"${library_directory}" to sharedLibrariesDir.toAbsolutePath().toString(),
            $$"${classpath_separator}" to File.pathSeparator,
            $$"${version_name}" to versionLabel,
            $$"${natives_directory}" to nativesPath.toString(),
            $$"${assets_root}" to sharedAssetsDir.toAbsolutePath().toString(),
            $$"${game_directory}" to gameDir.toAbsolutePath().toString(),
            $$"${primary_jar}" to runtime.clientJar.toAbsolutePath().toString(),
            $$"${launcher_name}" to launcherName,
            $$"${launcher_version}" to AppInformation.found.version,
        )
        fun substitute(token: String): String {
            var result = token
            for ((placeholder, value) in substitutions) result = result.replace(placeholder, value)
            return result
        }

        val jvm = runtime.jvmArgs
        val out = ArrayList<String>(jvm.size)
        var i = 0
        while (i < jvm.size) {
            val token = jvm[i]
            when {
                token == "-cp" || token == "-classpath" || token == "--class-path" ->
                    i += if (i + 1 < jvm.size) 2 else 1
                token in MODULE_PATH_FLAGS -> {
                    if (i + 1 < jvm.size) {
                        out.add(token)
                        out.add(substitute(jvm[i + 1]))
                        i += 2
                    } else i += 1
                }
                token == $$"${classpath}" || token.startsWith("-Djava.library.path") -> i += 1
                else -> {
                    out.add(substitute(token))
                    i += 1
                }
            }
        }
        return out
    }

    /** -XstartOnFirstThread is mandatory for LWJGL on macOS; no-op on other OSes. */
    private fun addMacOsStartupFlags(args: MutableList<String>) {
        if (OS.isMacOS) {
            args.add("-XstartOnFirstThread")
            args.add("-Djava.awt.headless=false")
        }
    }

    /**
     * Attaches the heap-profiler agent for an adaptive launch. Both flags go in
     * as discrete argv elements (ProcessBuilder's list form passes each verbatim,
     * so a path with spaces is safe). The metrics out-path rides a `-D` property,
     * NOT the `-javaagent:jar=opts` suffix -- that suffix splits on its first `=`
     * and mangles Windows drive/paths. No-op unless both paths are present.
     */
    private fun addProfilerArgs(args: MutableList<String>, agentJarPath: Path?, metricsOutPath: Path?) {
        if (agentJarPath == null || metricsOutPath == null) return
        args.add("-Dnexira.profiler.out=${metricsOutPath.toAbsolutePath()}")
        args.add("-javaagent:${agentJarPath.toAbsolutePath()}")
    }

    /**
     * [template] with each `${...}` of it filled in. One is always a word of its own there, so a folder with a space in its
     * name stays one argument.
     */
    private fun filledIn(template: List<String>, session: SessionData, versionLabel: String, gamePath: String, assetsPath: String): List<String> {
        val values = mapOf(
            $$"${auth_player_name}" to session.playerName,
            // A dash is what these versions take for no session where they are given none.
            MojangVersion.SESSION to if (session.accessToken.isBlank()) "-" else "token:${session.accessToken}:${session.uuid}",
            $$"${auth_uuid}" to session.uuid.ifBlank { "0" },
            $$"${auth_access_token}" to session.accessToken.ifBlank { "0" },
            $$"${version_name}" to versionLabel,
            $$"${game_directory}" to gamePath,
            $$"${game_assets}" to assetsPath,
        )
        return template.map { values[it] ?: it }
    }

    private fun addSessionAuthArgs(args: MutableList<String>, session: SessionData) {
        // Never emit a blank uuid/token. A launch with no session
        // of the provider the pack is bound to leaves accessToken empty,
        // which puts an empty element in argv ("--accessToken" then "") -- the
        // client crashes parsing it before it can even report a bad session.
        // A "0" placeholder degrades to a clean in-game "invalid session" instead.
        args.add("--uuid"); args.add(session.uuid.ifBlank { "0" })
        args.add("--accessToken"); args.add(session.accessToken.ifBlank { "0" })
        args.add("--userProperties"); args.add("{}")
        // Offline play has no Mojang/SC session: userType "legacy" tells the client
        // not to expect one. The uuid is the vanilla OfflinePlayer:<name> value, so
        // singleplayer world data lines up with other launchers' offline mode.
        args.add("--userType"); args.add(if (session.accessToken.isBlank()) "legacy" else session.gameUserType)
    }

    private companion object {
        val MODULE_PATH_FLAGS = setOf("-p", "--module-path")
    }
}
