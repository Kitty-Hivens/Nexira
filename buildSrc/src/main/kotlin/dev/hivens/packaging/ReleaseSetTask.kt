package dev.hivens.packaging

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import javax.inject.Inject

/**
 * Lays out the launcher as a set an update installs: the files the installed launcher runs once an update made them,
 * and the map of which layer each belongs to. `scripts/make-release-set.py` cuts the layers and writes the release index
 * from it.
 *
 * ```
 * <outputDir>/files/runtime/...   the runtime image
 * <outputDir>/files/lib/<jar>     the classpath, every jar on its own
 * <outputDir>/files/classpath     the jars in classpath order, one path within files/ per line
 * <outputDir>/files/launch.args   the JVM options, one per line
 * <outputDir>/layers.json         {"runtime": [...], "libraries": [...], "app": [...]}, paths within files/
 * ```
 *
 * The jars stay apart rather than merged as the installed launcher has them, so the libraries, which change seldom,
 * are a layer of their own and an update fetches only the launcher's own code. A library jar keeps its bytes as the
 * repository published them, so the same library is the same file in every release. The classpath is written out in
 * one order, the launcher's own jar first and then resolution order, rather than left to a wildcard the system lists
 * in any order, so where two jars hold one class the same one wins on every start.
 *
 * The launch options are checked against the flags the runtime's class-data archive was dumped under, the way the
 * other launchers agree with it by construction: a mismatch would cost the archived module graph on every start.
 */
@CacheableTask
abstract class ReleaseSetTask : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val runtimeImage: DirectoryProperty

    /** The launcher's own jar, the one holding its main class. First on the classpath. */
    @get:Classpath
    abstract val appJar: RegularFileProperty

    /** The runtime classpath after [appJar], in resolution order. */
    @get:Classpath
    abstract val classpath: ConfigurableFileCollection

    /** The jars of [classpath] the build's own projects make, which go with the launcher's code rather than the libraries. */
    @get:Classpath
    abstract val ownJars: ConfigurableFileCollection

    /** The JVM options the set is started with, `$SETDIR` standing for its files. */
    @get:Input
    abstract val launchArgs: ListProperty<String>

    /** The module-system flags the runtime's base class-data archive was dumped under. */
    @get:Input
    abstract val cdsDumpArgs: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun layOut() {
        val moduleArgs = ModuleSystemArgs.filter(launchArgs.get())
        if (moduleArgs != cdsDumpArgs.get()) {
            throw GradleException(
                "releaseSet: the set's module-system flags $moduleArgs differ from those the runtime's class-data archive " +
                    "was dumped under ${cdsDumpArgs.get()}",
            )
        }

        // An AOT cache and a class-data archive are alternatives, not layers. The JVM refuses to start at all on a line
        // naming one of each ("Option AOTCache cannot be used at the same time with ... SharedArchiveFile"), so a set
        // built with both would be a launcher nobody can start, found only by somebody installing the update.
        val aot = launchArgs.get().filter { it.startsWith("-XX:AOTCache") }
        val archive = launchArgs.get().filter { "SharedArchiveFile" in it || "AutoCreateSharedArchive" in it }
        if (aot.isNotEmpty() && archive.isNotEmpty()) {
            throw GradleException(
                "releaseSet: the set's launch options name both an AOT cache $aot and a class-data archive $archive, " +
                    "and a JVM given both refuses to start",
            )
        }

        val out = outputDir.get().asFile
        fileSystem.delete { delete(out) }
        val files = out.resolve("files")
        val lib = files.resolve("lib").apply { mkdirs() }

        fileSystem.copy {
            from(runtimeImage)
            into(files.resolve("runtime"))
        }

        val taken = HashSet<String>()
        fun place(jar: File): String {
            val name = uniqueName(jar, taken)
            jar.copyTo(lib.resolve(name))
            return "lib/$name"
        }

        val own = ownJars.files
        val order = ArrayList<String>()
        val app = ArrayList<String>()
        val libraries = ArrayList<String>()
        order += place(appJar.get().asFile).also { app += it }
        classpath.files.filter { it.isFile }.forEach { jar ->
            val path = place(jar)
            order += path
            if (jar in own) app += path else libraries += path
        }

        files.resolve(CLASSPATH).writeText(order.joinToString("\n", postfix = "\n"))
        files.resolve(LAUNCH_ARGS).writeText(launchArgs.get().joinToString("\n", postfix = "\n"))
        app += CLASSPATH
        app += LAUNCH_ARGS

        val layers = linkedMapOf(
            "runtime" to listOf("runtime"),
            "libraries" to libraries,
            "app" to app,
        )
        out.resolve("layers.json").writeText(
            layers.entries.joinToString(",\n", "{\n", "\n}\n") { (id, paths) ->
                "  ${quote(id)}: [" + paths.joinToString(", ") { quote(it) } + "]"
            },
        )
        logger.lifecycle("releaseSet: ${libraries.size} library jars and ${app.size - 2} of the launcher's own in $out")
    }

    private fun quote(text: String): String = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun uniqueName(jar: File, taken: MutableSet<String>): String {
        if (taken.add(jar.name)) return jar.name
        // Two artifacts of one file name from different groups. The Gradle cache keeps a file under
        // <group>/<module>/<version>/<hash>/, so the group tells them apart.
        val group = jar.parentFile?.parentFile?.parentFile?.parentFile?.name
        val named = if (group != null) "$group-${jar.name}" else jar.name
        var candidate = named
        var n = 2
        while (!taken.add(candidate)) candidate = "${named.removeSuffix(".jar")}-${n++}.jar"
        return candidate
    }

    private companion object {
        const val LAUNCH_ARGS = "launch.args"
        const val CLASSPATH = "classpath"
    }
}
