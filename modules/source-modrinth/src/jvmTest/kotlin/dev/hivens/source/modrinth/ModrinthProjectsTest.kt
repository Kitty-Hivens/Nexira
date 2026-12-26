package dev.hivens.source.modrinth

import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.BuildRuntime
import dev.hivens.catalogue.api.DependencyKind
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.core.api.dto.modrinth.ModrinthCategoryTag
import dev.hivens.core.api.dto.modrinth.ModrinthDependency
import dev.hivens.core.api.dto.modrinth.ModrinthFile
import dev.hivens.core.api.dto.modrinth.ModrinthHashes
import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.http.HttpClientProvider
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What Modrinth answers for a project, its builds and the files it knows. */
class ModrinthProjectsTest {

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader.getResourceAsStream("catalogue/$name")) { "missing fixture $name" }.bufferedReader().use { it.readText() }

    private val sent = mutableListOf<String>()

    private fun projects(vararg answers: Pair<String, String>): ModrinthProjects {
        val byPath = answers.toMap()
        val provider = HttpClientProvider {
            HttpClient(MockEngine { request ->
                sent += String(request.body.toByteArray())
                val body = byPath[request.url.encodedPath] ?: return@MockEngine respond("no", HttpStatusCode.NotFound)
                respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
            })
        }
        return ModrinthProjects(ModrinthClient(provider, testTransferEngine(provider)))
    }

    private val project = "/v2/project/sodium" to resource("sodium.project.json")

    @Test
    fun `a project read by its short name answers under its id, with its page`() = runTest {
        val found = projects(project).project("sodium")
        assertEquals(ProjectRef("Modrinth", "AANobbMI"), found.ref)
        assertEquals("https://modrinth.com/mod/sodium", found.pageUrl)
        assertNotNull(found.downloads)
        assertNotNull(found.licenseId)
    }

    /** The people and the declarations are a request each, and a page is whole without them. */
    @Test
    fun `a page is told the project first and what is kept apart behind it, and a refusal there leaves it out`() = runTest {
        val members = "/v2/project/AANobbMI/members" to
            """[{"role":"Developer","user":{"username":"b"}},{"role":"Owner","user":{"username":"a"}},{"role":"Developer","accepted":false,"user":{"username":"c"}}]"""
        val told = projects(project, members).projectStream("sodium").toList()
        assertEquals(2, told.size)
        assertTrue(told.first().creators.isEmpty())
        assertEquals(listOf("a", "b"), told.last().creators.map { it.name }, "the owner first, and an invitation nobody accepted is no credit")
        assertTrue(told.last().disclosures.isEmpty())
    }

    @Test
    fun `a build carries what an install needs of it`() = runTest {
        val builds = projects("/v2/project/p/version" to resource("iris.versions.json")).builds.of("p")
        val build = builds.first()
        assertTrue(build.projectId.isNotBlank())
        assertNotNull(build.file?.url)
        assertNotNull(build.file?.sha1)
        assertEquals(setOf(BuildContent.Mod), build.content)
    }

    @Test
    fun `newer builds of a resource pack are asked for under the loaders Modrinth files one by`() = runTest {
        val answer = projects("/v2/version_files/update_many" to "{}").builds
            .newer(listOf("ab"), BuildRuntime(ProjectKind.ResourcePack, "1.21.1", emptyList()), setOf(VersionChannel.Release, VersionChannel.Beta))
        assertTrue(answer.isEmpty())
        val asked = sent.single()
        assertTrue(""""loaders":["minecraft","canvas","vanilla"]""" in asked, asked)
        assertTrue(""""version_types":["release","beta"]""" in asked, asked)
    }

    @Test
    fun `a mod is asked about under every loader the pack runs, and a shader pack under its own two`() {
        assertEquals(listOf("quilt", "fabric"), loadersOf(BuildRuntime(ProjectKind.Mod, "1.21.1", listOf("quilt", "fabric"))))
        assertEquals(listOf("iris", "optifine"), loadersOf(BuildRuntime(ProjectKind.ShaderPack, "1.21.1", listOf("fabric"))))
    }

    @Test
    fun `what a build is follows the loaders it is published for`() {
        assertEquals(setOf(BuildContent.Mod), contentOf(listOf("fabric", "quilt")))
        assertEquals(setOf(BuildContent.Mod, BuildContent.DataPack), contentOf(listOf("datapack", "Fabric")))
        assertEquals(setOf(BuildContent.ResourcePack), contentOf(listOf("minecraft")))
        assertEquals(setOf(BuildContent.ShaderPack), contentOf(listOf("iris", "optifine")))
        assertEquals(setOf(BuildContent.ShaderPack), contentOf(listOf("iris", "canvas")), "published for Iris it is a shader pack")
        assertEquals(setOf(BuildContent.ResourcePack), contentOf(listOf("canvas")))
        assertEquals(setOf(BuildContent.ResourcePack), contentOf(listOf("vanilla")))
        assertEquals(setOf(BuildContent.Modpack), contentOf(listOf("mrpack")))
        assertEquals(setOf(BuildContent.Plugin), contentOf(listOf("paper", "spigot")))
        assertEquals(emptySet(), contentOf(emptyList()))
    }

    /** The v2 API lists a modpack's build under the loaders its pack runs. Its file is what it is. */
    @Test
    fun `a modpack listed under its pack's loaders is a modpack`() {
        assertEquals(setOf(BuildContent.Modpack), contentOf(version("Pack 1.0.mrpack")))
        assertEquals(setOf(BuildContent.Mod), contentOf(version("mod.jar")))
    }

    @Test
    fun `an author's words about other projects keep their kind, and an unknown word is a suggestion`() {
        val kinds = listOf("required", "optional", "incompatible", "embedded", "liked").map { type ->
            version("mod.jar", ModrinthDependency(projectId = "a", versionId = "a-1", dependencyType = type)).toBuild().dependencies.single()
        }
        assertEquals(
            listOf(DependencyKind.Required, DependencyKind.Optional, DependencyKind.Incompatible, DependencyKind.Embedded, DependencyKind.Optional),
            kinds.map { it.kind },
        )
        assertEquals("a" to "a-1", kinds.first().projectId to kinds.first().buildId)
    }

    private fun version(file: String, vararg dependencies: ModrinthDependency) = ModrinthVersion(
        id = "v", projectId = "p", loaders = listOf("fabric"), dependencies = dependencies.toList(),
        files = listOf(ModrinthFile(ModrinthHashes("ab"), "https://cdn.test/v", file, primary = true, size = 1)),
    )

    /** As the catalogue sends it, backslash and all. */
    @Test
    fun `the icon of the modded category can be read as markup`() {
        val sent = """<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linejoin="round"\><rect x="3" y="3" width="18" height="18" rx="2" ry="2"/></svg>"""
        val icon = ModrinthCategoryTag("modded", projectType = "resourcepack", header = "categories", icon = sent).toTag().icon
        assertEquals("svg", DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(icon.byteInputStream()).documentElement.tagName)
    }
}
