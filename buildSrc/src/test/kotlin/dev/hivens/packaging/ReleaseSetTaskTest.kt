package dev.hivens.packaging

import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The set an update installs, laid out from the runtime and the separate jars: classpath order, layers, launch options. */
class ReleaseSetTaskTest {

    private val dir: File = createTempDirectory("release-set-task").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun file(path: String, text: String = path): File = dir.resolve(path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    private val moduleArgs = listOf("--add-opens=java.base/sun.nio.ch=ALL-UNNAMED", "--enable-native-access=ALL-UNNAMED")

    private fun task(launchArgs: List<String> = moduleArgs + "-Xmx512m"): Pair<ReleaseSetTask, File> {
        val project = ProjectBuilder.builder().withProjectDir(dir.resolve("project")).build()
        val runtime = dir.resolve("runtime").apply { file("runtime/bin/java"); file("runtime/lib/modules") }
        val own = file("project/libs/client-core-jvm.jar")
        val okio = file("cache/com.squareup.okio/okio/3.9.0/abc/okio-jvm-3.9.0.jar")
        val stdlib = file("cache/org.jetbrains.kotlin/kotlin-stdlib/2.3.0/def/kotlin-stdlib-2.3.0.jar")
        val clash = file("cache/org.other/okio/1.0/ghi/okio-jvm-3.9.0.jar", "another okio")
        val out = dir.resolve("out")
        val task = project.tasks.register("releaseSet", ReleaseSetTask::class.java) {
            runtimeImage.set(runtime)
            appJar.set(file("project/libs/legacy-app-desktop.jar"))
            classpath.from(stdlib, own, okio, clash)
            ownJars.from(own)
            this.launchArgs.set(launchArgs)
            cdsDumpArgs.set(moduleArgs)
            outputDir.set(out)
        }.get()
        return task to out
    }

    @Test
    fun `the classpath keeps the launcher's jar first and the order it was given, and each jar goes to its layer`() {
        val (task, out) = task()
        task.layOut()

        assertEquals(
            listOf("lib/legacy-app-desktop.jar", "lib/kotlin-stdlib-2.3.0.jar", "lib/client-core-jvm.jar", "lib/okio-jvm-3.9.0.jar", "lib/org.other-okio-jvm-3.9.0.jar"),
            out.resolve("files/classpath").readLines(),
        )
        assertEquals("another okio", out.resolve("files/lib/org.other-okio-jvm-3.9.0.jar").readText(), "a second jar of one name is kept under its group")
        assertTrue(out.resolve("files/runtime/lib/modules").isFile)
        assertEquals(moduleArgs + "-Xmx512m", out.resolve("files/launch.args").readLines())

        val layers = out.resolve("layers.json").readText()
        assertTrue(""""runtime": ["runtime"]""" in layers, layers)
        assertTrue(""""libraries": ["lib/kotlin-stdlib-2.3.0.jar", "lib/okio-jvm-3.9.0.jar", "lib/org.other-okio-jvm-3.9.0.jar"]""" in layers, layers)
        assertTrue(""""app": ["lib/legacy-app-desktop.jar", "lib/client-core-jvm.jar", "classpath", "launch.args"]""" in layers, layers)
    }

    @Test
    fun `launch options whose module flags differ from the class-data archive's fail the build`() {
        val (task, _) = task(launchArgs = listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED", "-Xmx512m"))
        assertFailsWith<GradleException> { task.layOut() }
    }

    /**
     * The set's own launch line is the one place that could name both kinds of archive, and a JVM handed an AOT cache
     * and a class-data archive at once does not start. Caught here, it is a failed build. Not caught, it is a launcher
     * that refuses to run for whoever installed the update.
     */
    @Test
    fun `launch options naming both an AOT cache and a class-data archive fail the build`() {
        val (task, _) = task(launchArgs = moduleArgs + listOf("-XX:AOTCache=\$SETDIR/../app.aot", "-XX:+AutoCreateSharedArchive"))
        assertFailsWith<GradleException> { task.layOut() }
    }

    @Test
    fun `an AOT cache on its own is laid out as the set's launch option`() {
        val (task, out) = task(launchArgs = moduleArgs + "-XX:AOTCache=\$SETDIR/../app.aot")
        task.layOut()
        assertEquals(moduleArgs + "-XX:AOTCache=\$SETDIR/../app.aot", out.resolve("files/launch.args").readLines())
    }
}
