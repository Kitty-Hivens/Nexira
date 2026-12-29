package dev.hivens.news.packs

import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PacksFeedTest {

    private class Installed(private val packs: List<PackInstance>) : PackRepository {
        override fun observe(): StateFlow<List<PackInstance>> = MutableStateFlow(packs)
        override suspend fun list(): List<PackInstance> = packs
        override suspend fun get(id: String): PackInstance? = packs.firstOrNull { it.id == id }
        override suspend fun put(instance: PackInstance) = Unit
        override suspend fun delete(id: String) = Unit
    }

    private class Shelf(private val builds: Map<String, List<ProjectBuild>>) : PackListing {
        override suspend fun search(query: String, page: Int): List<CatalogueCard> = emptyList()
        override suspend fun details(packId: String): PackDetails = error("not asked")
        override suspend fun versions(packId: String): List<ProjectBuild> = builds[packId] ?: throw IOException("the source is down")
    }

    private fun pack(id: String, of: String, played: Long, origin: String = "Shelf") =
        PackInstance(id = id, packRef = PackReference(PackOrigin(origin), of), displayName = of.uppercase(), instanceDirName = id, createdAtEpoch = 1, lastPlayedEpochOrZero = played)

    private fun build(number: String, date: String, changelog: String? = null) =
        ProjectBuild(id = number, name = number, versionNumber = number, versionType = "release", gameVersions = emptyList(), loaders = emptyList(), datePublished = date, changelog = changelog)

    private fun feed(packs: List<PackInstance>, builds: Map<String, List<ProjectBuild>>) =
        PacksFeed(Installed(packs), object : PackSources { override fun listing(id: String): PackListing? = if (id == "Shelf") Shelf(builds) else null })

    @Test
    fun `each pack brings its newest build, once however many copies there are, and the newest is first`() = runTest {
        val items = feed(
            listOf(pack("old copy", "sky", 5), pack("copy", "sky", 9), pack("t", "tech", 1), pack("mine", "own", 20, origin = "Local")),
            mapOf(
                "sky" to listOf(build("1", "2026-01-01T00:00:00Z"), build("2", "2026-02-01T00:00:00Z", "# 2\n\n- **Fixed** the [bridge](https://x)")),
                "tech" to listOf(build("7", "2026-03-01T00:00:00Z")),
            ),
        ).page(1).items
        assertEquals(listOf("TECH 7" to "t", "SKY 2" to "copy"), items.map { it.title to it.packId })
        assertEquals(listOf(null, "Fixed the bridge"), items.map { it.text })
    }

    @Test
    fun `a source that does not answer or does not date its builds leaves the others`() = runTest {
        val items = feed(listOf(pack("a", "down", 3), pack("b", "undated", 2), pack("c", "fine", 1)), mapOf("undated" to listOf(build("1", "")), "fine" to listOf(build("1", "2026-01-01T00:00:00Z")))).page(1).items
        assertEquals(listOf("c"), items.map { it.packId })
    }

    @Test
    fun `a page none of whose sources answers is a failure and not an empty one`() = runTest {
        assertFailsWith<IOException> { feed(listOf(pack("a", "down", 3), pack("b", "gone", 2)), emptyMap()).page(1) }
        assertEquals(emptyList(), feed(listOf(pack("mine", "own", 1, origin = "Local")), emptyMap()).page(1).items, "nobody was asked")
    }

    @Test
    fun `the words of a changelog are its first line that says something`() {
        assertEquals("Added a boss", PacksFeed.firstWords("## 1.2\n![shot](https://x/a.png)\n---\n1. Added a `boss`\n2. More"))
        assertNull(PacksFeed.firstWords("# 1.2\n\n---\n"))
    }
}
