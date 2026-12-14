package dev.hivens.module.loader

import dev.hivens.module.ModuleGraph
import dev.hivens.module.ModuleManifest
import dev.hivens.module.ModuleManifestFormat
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile

/**
 * Reading modules out of artifacts, which is what turns a pile of jars into a graph.
 *
 * It knows nothing of widgets, windows or anything else a module might be for. It reads what each artifact says
 * about itself, resolves who provides what, and answers which modules run, in what order, and why the rest do not.
 * Binding a name to the module that provides it is the whole job: a contract is a name, a provider is a module that
 * provides it, and nothing here needs to know what either of them means.
 *
 * Nothing throws on a bad artifact. A jar that cannot be opened, or carries a manifest that cannot be read, is a
 * module that does not load with a reason to show the person who installed it. A loader that fell over on one bad
 * file would be a launcher a single bad file could stop.
 */
object Modules {

    /** One artifact, read. */
    sealed interface Found {
        val at: Path

        /** It said what it is. */
        data class Module(override val at: Path, val manifest: ModuleManifest) : Found

        /** It carries no module manifest at all, which is an ordinary library rather than a fault. */
        data class NotAModule(override val at: Path) : Found

        /** It is meant to be a module and cannot be read as one. [why] is what to tell whoever installed it. */
        data class Unreadable(override val at: Path, val why: String) : Found
    }

    /** What [read] found and what it makes: the graph, and every artifact with what became of it. */
    data class Loaded(val graph: ModuleGraph, val found: List<Found>) {
        /** The modules that will run, in order, with where each came from. */
        val running: List<Found.Module>
            get() = graph.order.mapNotNull { id -> modules.firstOrNull { it.manifest.id == id } }

        /** Every artifact that said it is a module. */
        val modules: List<Found.Module> get() = found.filterIsInstance<Found.Module>()

        /** Everything that is meant to be a module and is not readable as one. */
        val broken: List<Found.Unreadable> get() = found.filterIsInstance<Found.Unreadable>()
    }

    /**
     * The modules among [artifacts], resolved.
     *
     * An artifact is a jar or a directory. [off] names modules a person switched off: they are read, so another
     * module waiting on one can say which, and they never run.
     */
    fun read(artifacts: List<Path>, off: Set<String> = emptySet()): Loaded {
        val found = artifacts.map(::readOne)
        val modules = found.filterIsInstance<Found.Module>()
        val graph = ModuleGraph.of(modules.map { it.manifest.node(off = it.manifest.id in off) })
        return Loaded(graph, found)
    }

    /** What one artifact turns out to be. */
    fun readOne(artifact: Path): Found = runCatching {
        val text = when {
            artifact.isDirectory() -> artifact.resolve(ModuleManifestFormat.PATH).takeIf { it.isRegularFile() }?.let(Files::readString)
            artifact.isRegularFile() -> ZipFile(artifact.toFile()).use { zip ->
                zip.getEntry(ModuleManifestFormat.PATH)?.let { zip.getInputStream(it).use { stream -> stream.readBytes().decodeToString() } }
            }
            else -> return Found.Unreadable(artifact, "there is nothing at this path")
        } ?: return Found.NotAModule(artifact)
        when (val read = ModuleManifestFormat.read(ModuleManifestFormat.fields(text))) {
            is ModuleManifestFormat.Read.Manifest -> Found.Module(artifact, read.manifest)
            is ModuleManifestFormat.Read.Malformed -> Found.Unreadable(artifact, read.why)
        }
    }.getOrElse { Found.Unreadable(artifact, it.message ?: "it could not be opened") }

    /** Every artifact in [directory], one level down, which is what a modules folder is. */
    fun artifactsIn(directory: Path): List<Path> =
        if (!directory.isDirectory()) emptyList()
        else Files.list(directory).use { paths -> paths.sorted().toList() }
}
