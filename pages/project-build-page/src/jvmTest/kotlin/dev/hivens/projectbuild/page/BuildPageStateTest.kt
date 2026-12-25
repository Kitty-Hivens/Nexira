package dev.hivens.projectbuild.page

import dev.hivens.catalogue.api.BuildPageView
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectTarget
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a build's page decides from what it has loaded. */
class BuildPageStateTest {

    private val project = ProjectDetails(
        source = "Listed",
        id = "AANobbMI",
        slug = "sodium",
        title = "Sodium",
        description = "A rendering engine.",
        body = "",
        categories = listOf("optimization"),
        downloads = 1,
        followers = 1,
        loaders = listOf("fabric"),
        gameVersions = listOf("1.21.1"),
        clientSide = "required",
        serverSide = "unsupported",
    )

    private val build = ProjectBuild(
        id = "v1",
        name = "1.8.0",
        versionNumber = "1.8.0",
        versionType = "release",
        gameVersions = listOf("1.21.1"),
        loaders = listOf("fabric"),
        datePublished = "2026-01-01T00:00:00Z",
    )

    /** The page as a load leaves it, the project read. */
    private fun state() = ProjectPageView(
        target = ProjectTarget.Catalogue(project.ref, intoInstanceId = "inst"),
        visit = "test",
        loading = false,
        project = project,
    )

    /** A page whose project loaded without a catalogue entry has no build to wait for. */
    @Test
    fun `a build's page says there is nothing to ask about instead of waiting`() {
        val page = BuildPageView(versionId = build.id, visit = "test")
        val noEntry = state().copy(project = null)
        assertEquals(BuildPageState.NoEntry, buildPageView(noEntry, page))

        val loading = state().copy(project = null, loading = true)
        assertEquals(BuildPageState.Loading, buildPageView(loading, page))

        val failed = state().copy(failed = true)
        assertEquals(BuildPageState.Failed, buildPageView(failed, page))

        assertEquals(BuildPageState.Ready, buildPageView(state(), page.copy(build = build)))
    }
}
