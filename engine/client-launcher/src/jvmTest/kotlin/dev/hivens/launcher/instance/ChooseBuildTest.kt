package dev.hivens.launcher.instance

import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.BuildFile
import dev.hivens.catalogue.api.ProjectBuild
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [chooseBuild], by which the search and the project page install: the build a pack takes out of a project's listing. */
class ChooseBuildTest {

    private fun build(
        id: String,
        published: String,
        loaders: List<String>,
        games: List<String> = listOf("1.21.1"),
        type: String = "release",
        content: BuildContent = BuildContent.Mod,
    ) = ProjectBuild(
        id = id, name = id, versionNumber = id, versionType = type, gameVersions = games, loaders = loaders, datePublished = published,
        files = listOf(BuildFile("$id.jar", 1, primary = true, url = "https://cdn.test/$id.jar", sha1 = "00")),
        projectId = "p", content = setOf(content),
    )

    @Test
    fun `the newest fitting build by publish date is taken, whatever the listing order`() {
        val older = build("old", "2025-01-01T00:00:00Z", listOf("neoforge"))
        val newer = build("new", "2026-01-01T00:00:00Z", listOf("neoforge"))

        assertEquals("new", chooseBuild(listOf(older, newer), "1.21.1", listOf("neoforge"))?.id)
    }

    @Test
    fun `the newest is told by the moment, and a build with no readable date is the last`() {
        val whole = build("whole", "2026-01-01T10:00:00Z", listOf("neoforge"))
        val half = build("half", "2026-01-01T10:00:00.5Z", listOf("neoforge"))
        val undated = build("undated", "soon", listOf("neoforge"))

        assertEquals("half", chooseBuild(listOf(undated, whole, half), "1.21.1", listOf("neoforge"))?.id)
    }

    @Test
    fun `a release is taken over a newer beta, and a beta when there is no release`() {
        val release = build("release", "2025-01-01T00:00:00Z", listOf("neoforge"))
        val beta = build("beta", "2026-01-01T00:00:00Z", listOf("neoforge"), type = "beta")

        assertEquals("release", chooseBuild(listOf(beta, release), "1.21.1", listOf("neoforge"))?.id)
        assertEquals("beta", chooseBuild(listOf(beta), "1.21.1", listOf("neoforge"))?.id)
    }

    /** Which loader runs whose mods is the loader's to state, so one nobody here has heard of is answered the same. */
    @Test
    fun `a loader that runs another loader's mods takes its builds`() {
        val fabric = build("fabric", "2026-01-01T00:00:00Z", listOf("fabric"))

        assertEquals("fabric", chooseBuild(listOf(fabric), "1.21.1", listOf("unheard", "fabric"))?.id)
        assertNull(chooseBuild(listOf(fabric), "1.21.1", listOf("unheard")))
    }

    @Test
    fun `a build for another game version or loader is no answer`() {
        val other = build("other", "2026-01-01T00:00:00Z", listOf("neoforge"), games = listOf("1.20.1"))

        assertNull(chooseBuild(listOf(other), "1.21.1", listOf("neoforge")))
    }

    @Test
    fun `a pack with no loader runs no mods, and still takes a resource pack`() {
        val mod = build("mod", "2026-01-01T00:00:00Z", listOf("fabric"))
        val pack = build("pack", "2026-01-01T00:00:00Z", listOf("minecraft"), content = BuildContent.ResourcePack)

        assertNull(chooseBuild(listOf(mod), "1.21.1", emptyList()))
        assertEquals("pack", chooseBuild(listOf(pack), "1.21.1", emptyList())?.id)
    }

    @Test
    fun `a blank game version is not a constraint`() {
        val any = build("any", "2026-01-01T00:00:00Z", listOf("fabric"), games = listOf("1.20.1"))

        assertEquals("any", chooseBuild(listOf(any), "", listOf("fabric"))?.id)
    }

    @Test
    fun `a build whose file has no address or no digest is not one to install`() {
        val whole = build("whole", "2025-01-01T00:00:00Z", listOf("fabric"))
        fun without(change: (BuildFile) -> BuildFile) = build("newer", "2026-01-01T00:00:00Z", listOf("fabric")).let { it.copy(files = it.files.map(change)) }

        assertEquals("whole", chooseBuild(listOf(whole, without { it.copy(url = null) }), "1.21.1", listOf("fabric"))?.id)
        assertEquals("whole", chooseBuild(listOf(whole, without { it.copy(sha1 = null) }), "1.21.1", listOf("fabric"))?.id)
    }
}
