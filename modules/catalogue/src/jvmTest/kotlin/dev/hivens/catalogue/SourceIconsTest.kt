package dev.hivens.catalogue

import dev.hivens.cache.CacheConfig
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectFile
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectSourceEntry
import dev.hivens.catalogue.api.ProjectSources
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.launcher.cache.CacheFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The picture of a file is its own source's to give, whichever source that is, and only an answer is kept. */
class SourceIconsTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir: Path = Files.createTempDirectory("source-icons")
    private val caches = CacheFactory(dir, Json, scope)

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun cleanup() {
        scope.cancel()
        val _ = runCatching { dir.deleteRecursively() }
    }

    /** A source whose project of each of [files] is `of-<digest>`, with the picture [iconOf] gives. Each question is written down, and [fails] answers it with a failure while it has one. */
    private class Listing(private val files: Set<String> = emptySet(), private val iconOf: (String) -> String? = { "https://pictures/$it.png" }) : ProjectListing, ProjectBuilds {
        val asked = mutableListOf<String>()
        val fails = ArrayDeque<Exception>()
        override val builds: ProjectBuilds get() = this

        private fun ask(what: String) {
            asked += what
            fails.removeFirstOrNull()?.let { throw it }
        }

        override suspend fun project(id: String): ProjectDetails {
            ask("project $id")
            return ProjectDetails(source = "", id = id, slug = id, title = id, iconUrl = iconOf(id))
        }

        override suspend fun of(projectId: String): List<ProjectBuild> = emptyList()

        override suspend fun identify(sha1s: Collection<String>): Map<String, ProjectBuild> {
            ask("whose ${sha1s.joinToString()}")
            return sha1s.filter { it in files }.associateWith {
                ProjectBuild(id = "b", name = "b", versionNumber = "1", versionType = "release", gameVersions = emptyList(), loaders = emptyList(), datePublished = "", projectId = "of-$it")
            }
        }
    }

    private fun icons(vararg entries: ProjectSourceEntry, hashOf: suspend (Path) -> String? = { null }) = SourceIcons(
        sources = object : ProjectSources {
            override fun projects(id: String): ProjectListing? = entries.firstOrNull { it.id == id }?.listing
            override fun knowing(type: String): List<ProjectSourceEntry> = if (type == ProjectTypes.MOD) entries.toList() else emptyList()
        },
        hashOf = hashOf,
        byFile = caches.createInMemory("file", CacheConfig(ttlMs = Long.MAX_VALUE)),
        byProject = caches.createInMemory("project", CacheConfig(ttlMs = Long.MAX_VALUE)),
    )

    private fun searched(id: String, listing: ProjectListing) = ProjectSourceEntry(id, searches = true, listing)

    private fun mod(sha1: String, project: ProjectRef? = null) = ProjectFile(ProjectTypes.MOD, sha1, project)

    @Test
    fun `a file is asked of the source its type is searched in, and of no other`() = runBlocking {
        val registry = Listing(files = setOf("aa", "bb"))
        val first = Listing(files = setOf("aa"))
        val second = Listing(files = setOf("aa", "bb"))
        val icons = icons(ProjectSourceEntry("registry", searches = false, registry), searched("first", first), searched("second", second))
        assertEquals("https://pictures/of-aa.png", icons.of(mod("aa")))
        assertNull(icons.of(mod("bb")))
        assertNull(icons.of(ProjectFile(ProjectTypes.SHADER, "aa")), "nothing searches projects of that type")
        assertEquals(emptyList(), registry.asked + second.asked)
    }

    @Test
    fun `a project that is named is asked of its own source, and by the digest where that is not there`() = runBlocking {
        val first = Listing(files = setOf("aa"))
        val second = Listing()
        val icons = icons(searched("first", first), searched("second", second))
        assertEquals("https://pictures/p.png", icons.of(mod("aa", ProjectRef("second", "p"))))
        assertEquals(emptyList(), first.asked)
        assertEquals("https://pictures/of-aa.png", icons.of(mod("aa", ProjectRef("elsewhere", "p"))))
    }

    @Test
    fun `an answer is asked for once, that there is no picture as well`() = runBlocking {
        val source = Listing(files = setOf("aa"))
        val icons = icons(searched("first", source))
        assertNull(icons.known(mod("aa")))
        repeat(3) {
            assertEquals("https://pictures/of-aa.png", icons.of(mod("aa")))
            assertNull(icons.of(mod("unknown")))
        }
        assertEquals("https://pictures/of-aa.png", icons.known(mod("aa")))
        assertEquals(listOf("whose aa", "project of-aa", "whose unknown"), source.asked)
    }

    @Test
    fun `a failure is thrown and not kept`() = runBlocking {
        val source = Listing(files = setOf("aa"))
        val icons = icons(searched("first", source))
        source.fails += IOException("rate limited")
        assertFailsWith<IOException> { icons.of(mod("aa")) }
        source.fails += CancellationException("left the page")
        assertFailsWith<CancellationException> { icons.of(mod("aa")) }
        assertEquals("https://pictures/of-aa.png", icons.of(mod("aa")))
    }

    @Test
    fun `a file on disk is asked about by its digest, and one that cannot be read is not`() = runBlocking {
        val source = Listing(files = setOf("aa"))
        val icons = icons(searched("first", source), hashOf = { file -> "aa".takeIf { file == dir } })
        assertEquals("https://pictures/of-aa.png", icons.of(dir, ProjectTypes.MOD))
        assertNull(icons.of(dir.resolve("missing.jar"), ProjectTypes.MOD))
        assertEquals(2, source.asked.size)
    }
}
