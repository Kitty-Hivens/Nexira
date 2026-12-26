package dev.hivens.ui.host

import dev.hivens.stores.ModuleStore
import dev.hivens.stores.NewerBuildData
import dev.hivens.files.AtomicFiles
import dev.hivens.module.api.BootFiles
import dev.hivens.module.api.HostFiles
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import dev.hivens.editor.EditorSession

/**
 * The entries directly under the data directory that the host hands over from before the modules, for the one module
 * that claims each ([dev.hivens.scope.ModuleKeys.files]): what a build from before the module still reads, the theme
 * file, a person's own translations, the presets, the skins with what is kept of the network, their own pool of news
 * lines, the wallpaper's settings and its copies, how the console draws, the covers it shows the desktop, the videos it
 * fetched with the program it fetched them by, where two sign-ins go out, and the list of the accounts. Data history, so it
 * names files and no module.
 */
// The translations folder is written out rather than read off the language module: this is the name a launcher
// from before the modules wrote on disk, which is data history, and the host may not name a module's own class.
// That the module declares the same name for itself today is what makes it the module's to claim, not what makes
// it this name.
// The launcher's sets are under `app` for the same reason: the folder the installed launcher reads them from, and a
// launcher from before the update module kept them there.
internal val HandedOver: Set<String> = setOf("themes.json", "translations", EditorSession.PRESETS, "skins", "skin-cache", "app", "news-curated.txt", "notifications.json", "background.json", "background-cache", "console.json", "media-session", "video-cache", "tools", "server-config.json", "msa-config.json", "credentials.json")

/**
 * The host's own file from before the modules that a module reads what it carries over from, never written through
 * [HostFiles.carried]: the list of modules, where what is set for the effects was.
 */
internal val Carried: Set<String> = setOf("widget-modules.json")

/** Where under the data directory a module's own folder is. */
internal fun ownFolder(dataDir: Path, moduleId: String): Path = dataDir.resolve(MODULES_DIR).resolve(moduleId)

private const val MODULES_DIR = "modules"

/**
 * The module [moduleId]'s files under [dataDir], as the host hands them to it: its own folder, the entries it claimed,
 * [claims] answering them as they are now, and the host's file it carries over from. Written whole through the
 * launcher's one atomic write, and only inside what is the module's, saved by [save], the writer the interface's other
 * choices go through, and a file a newer build wrote put on record, under the name the module gives it, for the notice
 * that says what this session changes in it is not kept.
 */
internal class LauncherFiles(
    private val dataDir: Path,
    private val moduleId: String,
    private val claims: () -> Set<String>,
    private val save: (what: String, block: () -> Unit) -> Unit = { _, block -> block() },
) : HostFiles {

    override val own: Path = ownFolder(dataDir, moduleId)

    override fun claimed(name: String): Path {
        require(name in claims()) { "module '$moduleId' did not claim '$name'" }
        return dataDir.resolve(name)
    }

    override fun carried(name: String): Path? = dataDir.resolve(name).takeIf { name in Carried }

    override fun publish(file: Path, content: String) = AtomicFiles.writeString(inside(file), content)

    override fun write(what: String, block: () -> Unit) = save(what, block)

    override fun newerBuild(file: Path, name: String) {
        log.warn("{} of the module '{}' was written by a newer build and is not written this session", file, moduleId)
        NewerBuildData.record(ModuleStore(moduleId, name))
    }

    /**
     * [file] where it is inside the module's own folder or an entry it claimed, or a refusal. A link on the way there,
     * the file itself among them, is followed, so one that leads out of them is refused as well.
     */
    private fun inside(file: Path): Path {
        val target = file.toAbsolutePath().normalize()
        val roots = listOf(own) + claims().map { dataDir.resolve(it) }
        val root = roots.map { it.toAbsolutePath().normalize() }.firstOrNull { target.startsWith(it) }
        require(root != null && (target != root || root != own.toAbsolutePath().normalize())) { "$file is none of the files of module '$moduleId'" }
        // The root as the data directory really is, without following the root itself: a claimed file that is a link
        // leading out is refused like any other link on the way.
        val base = dataDir.toAbsolutePath().normalize()
        val realRoot = realOf(base).resolve(base.relativize(root)).normalize()
        val real = realOf(target)
        require(real.startsWith(realRoot)) { "$file leads out of the files of module '$moduleId', to $real" }
        return target
    }

    private companion object {
        val log = LoggerFactory.getLogger(LauncherFiles::class.java)
    }
}

/** [path] with the links on the way to it followed, as far as it exists. */
private fun realOf(path: Path): Path {
    var existing: Path = path
    while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) existing = existing.parent ?: return path
    return existing.toRealPath().resolve(existing.relativize(path)).normalize()
}

/** [LauncherFiles] as a module reads them before the host is up: the same paths, nothing written. */
internal class LauncherBootFiles(private val dataDir: Path, moduleId: String, private val claims: Set<String>) : BootFiles {
    override val own: Path = ownFolder(dataDir, moduleId)

    override fun claimed(name: String): Path {
        require(name in claims) { "the module did not claim '$name'" }
        return dataDir.resolve(name)
    }

    override fun carried(name: String): Path? = dataDir.resolve(name).takeIf { name in Carried }
}
