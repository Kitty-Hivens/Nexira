package dev.hivens.module.packsconsumer

import dev.hivens.packs.api.PacksApi
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.loader.WidgetModuleLoader
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ModuleWait
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * This module's own jar, as the launcher opens it: loaded where the launcher carries a
 * packs API that serves the one it was built against, and waiting where it does not.
 */
class PackagingTest {

    private val dir: Path = Files.createTempDirectory("packs-consumer-jar")

    init {
        val jar = Path.of(requireNotNull(System.getProperty("nexira.test.moduleJar")) { "the module jar was not passed to the test JVM" })
        Files.copy(jar, dir.resolve("packs-consumer.jar"), StandardCopyOption.REPLACE_EXISTING)
    }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    // The packs API's classes are shown to the jar as the launcher shows them, from the
    // package its own object lives in.
    private val packsApiPackages = mapOf(PacksApi.ID to setOf(PacksApi::class.java.name.substringBeforeLast('.')))

    private fun scan(offered: Map<String, ApiVersion>) =
        WidgetModuleLoader(dir, parent = WithoutThisModule(javaClass.classLoader), offered = offered, apiPackages = packsApiPackages).scan()

    @Test
    fun `it loads where the launcher carries the packs API it was built against or a newer minor`() {
        val same = scan(mapOf(PacksApi.ID to PacksApi.VERSION))
        try {
            assertEquals(emptyList(), same.rejected)
            assertTrue(same.loaded.single().contributions.single() is KeyContribution)
        } finally {
            same.loaded.forEach { it.loader.close() }
        }
        val newerMinor = scan(mapOf(PacksApi.ID to ApiVersion(PacksApi.VERSION.major, PacksApi.VERSION.minor + 1)))
        try {
            assertEquals(1, newerMinor.loaded.size)
        } finally {
            newerMinor.loaded.forEach { it.loader.close() }
        }
    }

    @Test
    fun `it waits where the launcher carries another major of the packs API, or none`() {
        val major = ApiVersion(PacksApi.VERSION.major + 1, 0)
        val otherMajor = scan(mapOf(PacksApi.ID to major))
        assertEquals(emptyList(), otherMajor.loaded)
        assertEquals(listOf<ModuleWait>(ModuleWait.OtherVersion(PacksApi.ID, PacksApi.VERSION, major, PacksApi.ID)), otherMajor.waiting.single().reasons)
        val none = scan(emptyMap())
        assertEquals(emptyList(), none.loaded)
        assertEquals(listOf<ModuleWait>(ModuleWait.Missing(PacksApi.ID, PacksApi.VERSION)), none.waiting.single().reasons)
    }
}

/**
 * The test classpath carries this module's own classes, and a loader that delegates to its parent
 * first would find them there and never open the jar. This parent answers for everything but the
 * module, which is what the launcher's loader looks like to a jar that is not on its classpath.
 */
private class WithoutThisModule(parent: ClassLoader) : ClassLoader(parent) {
    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        if (name.startsWith("dev.hivens.module.packsconsumer.")) throw ClassNotFoundException(name)
        return super.loadClass(name, resolve)
    }
}
