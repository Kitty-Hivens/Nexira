package dev.hivens.loader.cleanroom

import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderVersionOption
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import dev.hivens.loader.kit.githubReleaseVersions

/** What the create dialog's loader version picker is offered, for a loader published on a release page. */
class CleanroomVersionListTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun serving(routes: Map<String, String>): LoaderSetup = testSetup(
        MockEngine { req ->
            routes[req.url.toString()]?.let { respond(it, HttpStatusCode.OK) } ?: respond("missing", HttpStatusCode.NotFound)
        },
        json,
    )

    /** Cleanroom tags every build `-alpha` without flagging it pre-release. */
    @Test
    fun `a release listing keeps releases that carry the asset and marks alphas`() = runTest {
        val setup = serving(mapOf(
            "https://api.test/releases" to """[
                {"tag_name":"0.6.13-alpha","prerelease":false,"assets":[{"name":"cleanroom-0.6.13-alpha-installer.jar"}]},
                {"tag_name":"0.6.12","prerelease":false,"assets":[{"name":"cleanroom-0.6.12-installer.jar"}]},
                {"tag_name":"0.6.11","prerelease":false,"assets":[{"name":"sources.jar"}]}
            ]""",
        ))

        val options = githubReleaseVersions(setup, "https://api.test/releases") { "cleanroom-$it-installer.jar" }

        assertEquals(listOf(LoaderVersionOption("0.6.13-alpha", stable = false), LoaderVersionOption("0.6.12")), options)
    }
}
