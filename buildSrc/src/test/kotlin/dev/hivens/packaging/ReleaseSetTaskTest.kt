package dev.hivens.packaging

import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.util.jar.JarFile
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

        // One entry however many jars there are: Windows refuses a command line that names each by its full path.
        assertEquals(listOf("lib/classpath.jar"), out.resolve("files/classpath").readLines())
        val named = JarFile(out.resolve("files/lib/classpath.jar")).use { it.manifest.mainAttributes.getValue("Class-Path") }
        assertEquals("legacy-app-desktop.jar kotlin-stdlib-2.3.0.jar client-core-jvm.jar okio-jvm-3.9.0.jar org.other-okio-jvm-3.9.0.jar", named)
        assertEquals("another okio", out.resolve("files/lib/org.other-okio-jvm-3.9.0.jar").readText(), "a second jar of one name is kept under its group")
        assertTrue(out.resolve("files/runtime/lib/modules").isFile)
        assertEquals(moduleArgs + "-Xmx512m", out.resolve("files/launch.args").readLines())

        val layers = out.resolve("layers.json").readText()
        assertTrue(""""runtime": ["runtime"]""" in layers, layers)
        assertTrue(""""libraries": ["lib/kotlin-stdlib-2.3.0.jar", "lib/okio-jvm-3.9.0.jar", "lib/org.other-okio-jvm-3.9.0.jar"]""" in layers, layers)
        assertTrue(""""app": ["lib/legacy-app-desktop.jar", "lib/client-core-jvm.jar", "lib/classpath.jar", "classpath", "launch.args"]""" in layers, layers)
    }

    @Test
    fun `launch options whose module flags differ from the class-data archive's fail the build`() {
        val (task, _) = task(launchArgs = listOf("--add-opens=java.base/sun.nio.ch=ALL-UNNAMED", "-Xmx512m"))
        assertFailsWith<GradleException> { task.layOut() }
    }
}
