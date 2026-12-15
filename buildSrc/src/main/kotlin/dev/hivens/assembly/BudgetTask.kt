package dev.hivens.assembly

import org.gradle.api.GradleException
import org.gradle.api.Named
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.TaskAction

/** What a launcher may cost while nobody touches it, on one of its screens. */
interface Budget : Named {
    /** What the launcher is started with to stand on that screen. */
    val arguments: ListProperty<String>

    /** Frames it may draw in a second. */
    val frames: Property<Double>

    /** Processor time it may take, in hundredths of one core. */
    val processor: Property<Double>

    /** Memory it may hold, in megabytes resident. */
    val memory: Property<Int>
}

/** One launcher at a time: two of them side by side would be measuring each other. */
abstract class OneAtATime : BuildService<BuildServiceParameters.None>

/**
 * Starts the launcher as it is laid out, on an empty folder and with no screen, leaves it alone and fails where it
 * costs more than it may. `:dev-tools:budget` does the measuring, started by the bootstrapper in the application's place.
 */
abstract class BudgetTask : JavaExec() {
    @get:Classpath
    abstract val judge: ConfigurableFileCollection

    @get:Input
    abstract val screen: Property<String>

    @get:Input
    abstract val application: Property<String>

    @get:Input
    abstract val arguments: ListProperty<String>

    @get:Input
    abstract val frames: Property<Double>

    @get:Input
    abstract val processor: Property<Double>

    @get:Input
    abstract val memory: Property<Int>

    /** Seconds a start has to be over with, the collector's idle rounds included. */
    @get:Input
    abstract val settle: Property<Int>

    @get:Input
    abstract val watch: Property<Int>

    @get:Internal
    abstract val launcher: DirectoryProperty

    /** Where the run keeps its things and leaves `verdict.md` and `modules.tsv`. */
    @get:Internal
    abstract val place: DirectoryProperty

    @TaskAction
    override fun exec() {
        val home = place.get().asFile
        home.deleteRecursively()
        home.mkdirs()
        // Absolute, so the launcher is measured where it lies and the judge is not in its folder.
        home.resolve("boot.conf").writeText(
            "application=dev.hivens.budget.MainKt\nmodules=${launcher.get().asFile.resolve("modules").invariantSeparatorsPath},judge\n",
        )
        judge.singleFile.copyTo(home.resolve("judge/judge.jar"))
        environment("NEXIRA_DATA_DIR", home.resolve("data").path)
        environment("SDL_VIDEO_DRIVER", "dummy")
        // Nothing of the desktop it runs on: no icon in the tray, no player on the bus, no keyring asked.
        environment("DBUS_SESSION_BUS_ADDRESS", "unix:path=/dev/null")
        environment.keys.removeAll(setOf("DISPLAY", "WAYLAND_DISPLAY"))
        jvmArgs("-Xlog:class+load=info:file=${home.resolve("classes.log").path}:uptime,level,tags")
        args = listOf(
            home.path, "name=${screen.get()}", "application=${application.get()}", "place=${home.path}",
            "frames=${frames.get()}", "processor=${processor.get()}", "memory=${memory.get()}",
            "settle=${settle.get()}", "watch=${watch.get()}", "--",
        ) + arguments.get()
        isIgnoreExitValue = true
        super.exec()
        // A launcher that ended by itself leaves no verdict, whatever code it ended with.
        val verdict = home.resolve("verdict.md").takeIf { it.isFile }?.readText()
            ?: throw GradleException("${screen.get()}: the launcher ended before it could be judged, with ${executionResult.get().exitValue}")
        logger.quiet(verdict.substringAfter('\n'))
        if (!verdict.startsWith("HOLDS")) throw GradleException("${screen.get()} costs more at rest than it may. The whole of it is in $home")
    }
}
