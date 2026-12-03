package hivens.ui.feature.catalogue.project

import hivens.catalogue.api.BuildPageView
import hivens.catalogue.api.ProjectPageView
import hivens.catalogue.api.ProjectTarget
import hivens.core.api.dto.modrinth.ModrinthProject
import hivens.core.api.dto.modrinth.ModrinthVersion
import hivens.ui.feature.catalogue.toBuild
import hivens.ui.feature.catalogue.toDetails
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a build's page decides from what it has loaded. */
class ProjectPageStateTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader.getResourceAsStream("catalogue/$name")) { "missing fixture $name" }
            .bufferedReader().use { it.readText() }

    private val project by lazy { json.decodeFromString<ModrinthProject>(resource("sodium.project.json")) }
    private val builds by lazy { json.decodeFromString<List<ModrinthVersion>>(resource("iris.versions.json")) }

    /** The page as a load leaves it, the project read. */
    private fun state() = ProjectPageView(
        target = ProjectTarget.Catalogue(project.id, intoInstanceId = "inst"),
        visit = "test",
        loading = false,
        project = project.toDetails(),
    )

    /** A page whose project loaded without a catalogue entry has no build to wait for. */
    @Test
    fun `a build's page says there is nothing to ask about instead of waiting`() {
        val build = BuildPageView(versionId = builds.first().id, visit = "test")
        val noEntry = state().copy(project = null)
        assertEquals(BuildPageState.NoEntry, buildPageView(noEntry, build))

        val loading = state().copy(project = null, loading = true)
        assertEquals(BuildPageState.Loading, buildPageView(loading, build))

        val failed = state().copy(failed = true)
        assertEquals(BuildPageState.Failed, buildPageView(failed, build))

        assertEquals(BuildPageState.Ready, buildPageView(state(), build.copy(build = builds.first().toBuild())))
    }
}
