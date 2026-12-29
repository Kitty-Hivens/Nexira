package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderVersionOption
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the create dialog's loader version picker is offered, for Forge in both eras and NeoForge. */
class ForgeVersionListTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun serving(routes: Map<String, String>): LoaderSetup = testSetup(
        MockEngine { req ->
            routes[req.url.toString()]?.let { respond(it, HttpStatusCode.OK) } ?: respond("missing", HttpStatusCode.NotFound)
        },
        json,
    )

    @Test
    fun `Forge lists every build for the version newest first with the recommended one marked`() = runTest {
        val setup = serving(mapOf(
            "https://forge.test/net/minecraftforge/forge/maven-metadata.xml" to
                "<metadata><versioning><versions><version>1.12.2-14.23.5.2859</version>" +
                "<version>1.12.2-14.23.5.2864</version><version>1.20.1-47.4.10</version></versions></versioning></metadata>",
            ModernInstallerResolver.FORGE_PROMOTIONS to """{"promos":{"1.12.2-recommended":"14.23.5.2859","1.12.2-latest":"14.23.5.2864"}}""",
        ))

        val options = ForgeLegacyResolver(setup, forgeMavenBase = "https://forge.test").availableVersions("1.12.2")

        assertEquals(listOf("14.23.5.2864", "14.23.5.2859"), options.map { it.version })
        assertEquals(listOf(false, true), options.map { it.recommended })
    }

    @Test
    fun `a build with a branch behind its number is ordered and recommended by the number`() = runTest {
        val setup = serving(mapOf(
            "https://forge.test/net/minecraftforge/forge/maven-metadata.xml" to
                "<metadata><versioning><versions><version>1.7.10-10.13.4.1614-1.7.10</version>" +
                "<version>1.7.10-10.13.2.1291</version></versions></versioning></metadata>",
            ModernInstallerResolver.FORGE_PROMOTIONS to """{"promos":{"1.7.10-recommended":"10.13.4.1614"}}""",
        ))

        val options = ForgeLegacyResolver(setup, forgeMavenBase = "https://forge.test").availableVersions("1.7.10")

        assertEquals(listOf("10.13.4.1614-1.7.10", "10.13.2.1291"), options.map { it.version })
        assertEquals(listOf(true, false), options.map { it.recommended })
    }

    @Test
    fun `a build published with no installer is not offered`() = runTest {
        val setup = serving(mapOf(
            "https://forge.test/net/minecraftforge/forge/maven-metadata.xml" to
                "<metadata><versioning><versions><version>1.6.4-9.11.1.960</version>" +
                "<version>1.6.4-9.11.1.1345</version></versions></versioning></metadata>",
        ))

        val options = ForgeLegacyResolver(setup, forgeMavenBase = "https://forge.test").availableVersions("1.6.4")

        assertEquals(listOf("9.11.1.1345"), options.map { it.version })
    }

    /** One maven serves both eras, so a person picking a modern build sees the same listing. */
    @Test
    fun `modern Forge lists the same builds the launchwrapper era does`() = runTest {
        val setup = serving(mapOf(
            "${ModernInstallerResolver.FORGE_MAVEN}/net/minecraftforge/forge/maven-metadata.xml" to
                "<metadata><versioning><versions><version>1.20.1-47.4.9</version>" +
                "<version>1.20.1-47.4.10</version><version>1.12.2-14.23.5.2864</version></versions></versioning></metadata>",
            ModernInstallerResolver.FORGE_PROMOTIONS to """{"promos":{"1.20.1-recommended":"47.4.9"}}""",
        ))

        val options = ModernInstallerResolver.forge(setup).availableVersions("1.20.1")

        assertEquals(listOf("47.4.10", "47.4.9"), options.map { it.version })
        assertEquals(listOf(false, true), options.map { it.recommended })
    }

    @Test
    fun `NeoForge lists its line newest first, betas marked, snapshots left out`() = runTest {
        val setup = serving(mapOf(
            "${ModernInstallerResolver.NEOFORGE_META_VERSIONS}/neoforge" to
                """{"versions":["21.1.250","26.3.0.0-alpha.1+snapshot-1","26.3.0.15-beta","26.3.0.16-beta","26.2.0.88"]}""",
        ))

        val options = ModernInstallerResolver.neoforge(setup).availableVersions("26.3")

        assertEquals(listOf(LoaderVersionOption("26.3.0.16-beta", stable = false), LoaderVersionOption("26.3.0.15-beta", stable = false)), options)
    }
}
