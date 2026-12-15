package dev.hivens.assembly

import org.gradle.api.DefaultTask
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
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.register

/** What an assembly says of itself beside the list of its modules. */
interface AssemblyExtension {
    /** The main class of the module that is the application. */
    val application: Property<String>
}

/**
 * Makes a project an assembly: a launcher put together from modules, which are its dependencies, and started by
 * `:apps:boot`. The project holds no code. `layout` lays it out under `build/launcher` the way it stands on a person's
 * disk, and `run` starts it from there.
 */
class AssemblyPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val assembly = extensions.create<AssemblyExtension>("assembly")
        val boot = configurations.create("boot") { isCanBeConsumed = false }
        dependencies { add(boot.name, project(":apps:boot")) }
        val layout = tasks.register<LayoutTask>("layout") {
            group = "distribution"
            description = "Lays the launcher out as it stands on a disk."
            bootstrapper.from(boot)
            modules.from(configurations.named("runtimeClasspath"))
            application.set(assembly.application)
            into.set(project.layout.buildDirectory.dir("launcher"))
        }
        tasks.register<JavaExec>("run") {
            group = "application"
            description = "Starts the launcher through the bootstrapper. -PappArgs passes it arguments."
            dependsOn(layout)
            classpath = files(project.layout.buildDirectory.file("launcher/boot.jar"))
            mainClass.set("dev.hivens.boot.Boot")
            jvmArgs(
                "--enable-native-access=ALL-UNNAMED", "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED", "-Djava.awt.headless=true",
                "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30", "-Xmx512m",
            )
            if (System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)) jvmArgs("-XstartOnFirstThread")
            val home = project.layout.buildDirectory.dir("launcher").get().asFile.path
            args = listOf(home) + (project.findProperty("appArgs") as String?)?.split(" ")?.filter { it.isNotBlank() }.orEmpty()
        }
        Unit
    }
}

/** Puts the bootstrapper's `boot.jar` and, in the order of the class path, every module's jar in `modules`, and writes `boot.conf`. */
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
        bootstrapper.singleFile.copyTo(home.resolve("boot.jar"))
        // Numbered: two projects of one name in two folders make two jars of one name, and the order is the class path's.
        modules.files.filter { it.isFile }.forEachIndexed { i, jar -> jar.copyTo(folder.resolve("%03d-%s".format(i, jar.name))) }
        home.resolve("boot.conf").writeText("application=${application.get()}\nmodules=modules\n")
    }
}
