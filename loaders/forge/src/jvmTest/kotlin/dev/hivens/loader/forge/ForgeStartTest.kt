package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LoaderProfile
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderStart
import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.api.loader.PlaceOnlyFile
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is peculiar to starting Forge and NeoForge, as each of them answers for a resolved build. */
class ForgeStartTest {

    private val setup = testSetup(MockEngine { respond("", HttpStatusCode.OK) })

    private fun LoaderResolver.startOf(mcVersion: String, vararg libraries: String): LoaderStart = start(
        mcVersion,
        LoaderProfile(libraries = libraries.map { LibrarySpec(MavenCoord.parse(it)) }, mainClass = "Main", version = "1"),
    )

    @Test
    fun `old forge boots through launchwrapper and asm, and nothing else goes ahead of the client`() {
        val start = ForgeLegacyResolver(setup).startOf("1.12.2")
        assertTrue(start.bootsThrough(MavenCoord.parse("net.minecraft:launchwrapper:1.12")))
        assertTrue(start.bootsThrough(MavenCoord.parse("org.ow2.asm:asm-debug-all:5.2")))
        assertFalse(start.bootsThrough(MavenCoord.parse("com.google.guava:guava:21.0")))
    }

    @Test
    fun `the loading screen is switched where the resolved build reads it`() {
        val forge = ModernInstallerResolver.forge(setup)
        assertEquals(EARLY_WINDOW, forge.startOf("1.20.1", "net.minecraftforge:fmlearlydisplay:1.20.1-47.4.20").loadingScreen)
        assertEquals(EARLY_PROGRESS, forge.startOf("1.16.5", "net.minecraftforge:forge:1.16.5-36.2.39").loadingScreen)
        assertEquals(EARLY_WINDOW, ModernInstallerResolver.neoforge(setup).startOf("1.21.1", "net.neoforged.fancymodloader:earlydisplay:4.0.44").loadingScreen)
        assertNull(ForgeLegacyResolver(setup).startOf("1.12.2").loadingScreen)
    }

    @Test
    fun `a pack is offered the choice on the versions that open a window of their own`() {
        for (version in listOf("1.20.1", "26.1")) assertEquals(EARLY_WINDOW, ForgeModernLoader.loadingScreen(version), version)
        for (version in listOf("1.13.2", "1.16.5")) assertEquals(EARLY_PROGRESS, ForgeModernLoader.loadingScreen(version), version)
        for (version in listOf("1.17.1", "1.18.2", "1.19.4", "")) assertNull(ForgeModernLoader.loadingScreen(version), version)
        assertNull(ForgeLegacyLoader.loadingScreen("1.12.2"))
        assertEquals(EARLY_WINDOW, NeoForgeLoader.loadingScreen("1.21.1"))
    }

    /** CustomSkinLoader reads the version of the game out of it, and took a pack without it for version 0. */
    @Test
    fun `the half of the client with no classes is the one named for the class path`() {
        fun placed(name: String) = PlaceOnlyFile("net/minecraft/client/1.21.1-x/client-1.21.1-x-$name.jar", Path.of("/cache/$name.jar"))
        val profile = LoaderProfile(libraries = emptyList(), mainClass = "Main", version = "1", placeOnlyFiles = listOf(placed("srg"), placed("extra"), placed("slim")))
        assertEquals(placed("extra"), ModernInstallerResolver.neoforge(setup).start("1.21.1", profile).clientResources)
        assertNull(ModernInstallerResolver.neoforge(setup).start("1.21.1", profile.copy(placeOnlyFiles = listOf(placed("srg")))).clientResources)
    }

    /** A launch that carries a session refuses it, whichever of the family it is. */
    @Test
    fun `the property that loads a coremod is named by every one of them`() {
        for (each in listOf(ForgeLegacyResolver(setup), ModernInstallerResolver.forge(setup), ModernInstallerResolver.neoforge(setup))) {
            assertTrue("fml.coreMods.load" in each.startOf("1.20.1").codeProperties)
        }
    }

    @Test
    fun `what each keeps of the mods is named for its version`() {
        assertEquals(setOf("mods/memory_repo", "mods/mod_list.json", "mods/1.12.2/mod_list.json"), ForgeLegacyResolver(setup).startOf("1.12.2").remade)
        for (each in listOf(ModernInstallerResolver.forge(setup), ModernInstallerResolver.neoforge(setup))) {
            assertEquals(setOf(".cache/jij", "mods/.connector", ".cache/connector"), each.startOf("1.21.1").remade)
        }
    }
}
