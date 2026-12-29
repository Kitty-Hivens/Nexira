package dev.hivens.assembly

import org.gradle.api.DefaultTask
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.bundling.Jar
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import dev.hivens.notices.thirdPartyNotices
import java.io.File
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/** What an assembly says of itself beside the list of its modules. */
interface AssemblyExtension {
    /** The main class of the module that is the application. */
    val application: Property<String>

    /** The screens it is held to a budget on, by name. */
    val budgets: NamedDomainObjectContainer<Budget>
}

/**
 * The launch profile people get, see `launcherJvmBase` and what follows it in `:apps:legacy-app`, less the class archive.
 * An assembly measured under another one would be measured for nobody.
 */
private fun profile(system: String): List<String> = buildList {
    add("--add-opens=java.base/sun.nio.ch=ALL-UNNAMED")
    add("--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED")
    add("--enable-native-access=ALL-UNNAMED")
    add("-Djava.awt.headless=true")
    addAll(listOf("-XX:+UseG1GC", "-XX:+UseStringDeduplication", "-XX:MinHeapFreeRatio=10", "-XX:MaxMetaspaceSize=256m", "-XX:ReservedCodeCacheSize=128m"))
    if (system.startsWith("Linux", ignoreCase = true)) {
        addAll(listOf("-XX:MaxHeapFreeRatio=25", "-XX:G1PeriodicGCInterval=5000", "-XX:+G1PeriodicGCInvokesConcurrent", "-XX:TrimNativeHeapInterval=10000"))
    } else {
        addAll(listOf("-Xms64m", "-Xmx512m", "-XX:MaxHeapFreeRatio=30"))
    }
    if (system.startsWith("Mac", ignoreCase = true)) add("-XstartOnFirstThread")
}

/** What glibc's allocator is told, which it reads as the process starts. Nothing to any other. */
private val ALLOCATOR = mapOf("MALLOC_ARENA_MAX" to "2", "MALLOC_TRIM_THRESHOLD_" to "131072")

/**
 * Makes a project an assembly: a launcher put together from modules, which are its dependencies, and started by
 * `:apps:boot`. The project holds no code. `layout` lays it out under `build/launcher` the way it stands on a person's
 * disk, `run` starts it from there, and `budget` fails where it costs more at rest than it may.
 */
class AssemblyPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val assembly = extensions.create<AssemblyExtension>("assembly")
        val boot = configurations.create("boot") { isCanBeConsumed = false }
        dependencies { add(boot.name, project(":apps:boot")) }
        // What the assembly ships from others, read off its own class path, in a jar of its own among the modules, for
        // the page of licenses. See ThirdPartyTask.
        val notices = thirdPartyNotices("runtimeClasspath")
        val noticesJar = tasks.register<Jar>("thirdPartyNoticesJar") {
            from(notices)
            archiveFileName.set("third-party-notices.jar")
            destinationDirectory.set(project.layout.buildDirectory.dir("third-party"))
        }
        val layout = tasks.register<LayoutTask>("layout") {
            group = "distribution"
            description = "Lays the launcher out as it stands on a disk."
            bootstrapper.from(boot)
            modules.from(configurations.named("runtimeClasspath"))
            modules.from(noticesJar)
            application.set(assembly.application)
            into.set(project.layout.buildDirectory.dir("launcher"))
        }
        val flags = profile(System.getProperty("os.name").orEmpty())
        tasks.register<JavaExec>("run") {
            group = "application"
            description = "Starts the launcher through the bootstrapper. -PappArgs passes it arguments."
            dependsOn(layout)
            classpath = files(project.layout.buildDirectory.file("launcher/boot.jar"))
            mainClass.set("dev.hivens.boot.Boot")
            jvmArgs(flags)
            // Beside the launcher and not in it: laying it out anew clears the folder, and the JVM makes the archive anew with it.
            val archive = project.layout.buildDirectory.file("archive/launcher.jsa").get().asFile
            jvmArgs("-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=${archive.path}")
            doFirst { archive.parentFile.mkdirs() }
            environment(ALLOCATOR)
            val home = project.layout.buildDirectory.dir("launcher").get().asFile.path
            args = listOf(home) + (project.findProperty("appArgs") as String?)?.split(" ")?.filter { it.isNotBlank() }.orEmpty()
        }

        val judge = configurations.create("judge") {
            isCanBeConsumed = false
            isTransitive = false
        }
        dependencies { add(judge.name, project(":dev-tools:budget")) }
        val oneAtATime = gradle.sharedServices.registerIfAbsent("oneLauncherAtATime", OneAtATime::class) { maxParallelUsages.set(1) }
        val budget = tasks.register("budget") {
            group = "verification"
            description = "Holds the launcher to what it may cost at rest, on every screen that has a budget."
        }
        assembly.budgets.all {
            val one = this
            val task = tasks.register<BudgetTask>("budget" + one.name.replaceFirstChar(Char::uppercase)) {
                group = "verification"
                description = "Holds the launcher to what it may cost at rest on ${one.name}."
                dependsOn(layout)
                usesService(oneAtATime)
                classpath = files(project.layout.buildDirectory.file("launcher/boot.jar"))
                mainClass.set("dev.hivens.boot.Boot")
                jvmArgs(flags)
                environment(ALLOCATOR)
                this.judge.from(judge)
                screen.set("${project.name}, ${one.name}")
                application.set(assembly.application)
                arguments.set(one.arguments)
                frames.set(one.frames)
                processor.set(one.processor)
                memory.set(one.memory)
                settle.set(45)
                watch.set(30)
                place.set(project.layout.buildDirectory.dir("budget/${one.name}"))
            }
            budget.configure { dependsOn(task) }
        }
    }
}

/**
 * Puts every module's jar in `modules` and the bootstrapper in `boot.jar`, whose manifest names them in the order of the
 * class path, and writes `boot.conf`.
 */
abstract class LayoutTask : DefaultTask() {
    @get:Classpath
    abstract val bootstrapper: ConfigurableFileCollection

    @get:Classpath
    abstract val modules: ConfigurableFileCollection

    @get:Input
    abstract val application: Property<String>

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun lay() {
        val home = into.get().asFile
        home.deleteRecursively()
        val folder = home.resolve("modules").apply { mkdirs() }
        // Numbered: two projects of one name in two folders make two jars of one name, and the order is the class path's.
        val laid = modules.files.filter { it.isFile }.mapIndexed { i, jar -> jar.copyTo(folder.resolve("%03d-%s".format(i, jar.name))) }
        bootstrap(bootstrapper.singleFile, home.resolve("boot.jar"), laid)
        home.resolve("boot.conf").writeText("application=${application.get()}\n")
    }
}

/** Writes the bootstrapper [from] to [into] with [classPath] in its manifest, each jar by its address from where [into] lies. */
internal fun bootstrap(from: File, into: File, classPath: List<File>) = JarFile(from).use { jar ->
    val manifest = Manifest().apply {
        mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
        mainAttributes[Attributes.Name.MAIN_CLASS] = "dev.hivens.boot.Boot"
        mainAttributes[Attributes.Name.CLASS_PATH] = classPath.joinToString(" ") { it.toURI().rawPath.removePrefix(into.parentFile.toURI().rawPath) }
    }
    JarOutputStream(into.outputStream(), manifest).use { out ->
        jar.entries().asSequence().filter { !it.isDirectory && !it.name.startsWith("META-INF/") }.forEach { entry ->
            out.putNextEntry(JarEntry(entry.name))
            jar.getInputStream(entry).use { it.copyTo(out) }
            out.closeEntry()
        }
    }
}
