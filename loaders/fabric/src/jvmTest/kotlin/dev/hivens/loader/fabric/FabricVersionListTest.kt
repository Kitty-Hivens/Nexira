package dev.hivens.loader.fabric

import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderVersionOption
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the create dialog's loader version picker is offered, for Fabric and its forks. */
class FabricVersionListTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun serving(routes: Map<String, String>): LoaderSetup = testSetup(
        MockEngine { req ->
            routes[req.url.toString()]?.let { respond(it, HttpStatusCode.OK) } ?: respond("missing", HttpStatusCode.NotFound)
        },
        json,
    )

    @Test
    fun `Fabric lists its loaders newest first and says which are stable`() = runTest {
        val setup = serving(mapOf(
            "https://meta.test/v2/versions/loader/1.21.1" to
                """[{"loader":{"version":"0.20.0","stable":false}},{"loader":{"version":"0.19.3","stable":true}}]""",
        ))

        val options = FabricLikeResolver(setup, "fabric", "https://meta.test/v2").availableVersions("1.21.1")

        assertEquals(listOf(LoaderVersionOption("0.20.0", stable = false), LoaderVersionOption("0.19.3")), options)
    }

    /** Quilt flags nothing stable, which would read as every build a beta. */
    @Test
    fun `a meta that flags nothing stable does not mark everything a pre-release`() = runTest {
        val setup = serving(mapOf(
            "https://meta.test/v3/versions/loader/1.21.1" to """[{"loader":{"version":"0.29.0"}},{"loader":{"version":"0.28.1"}}]""",
        ))

        val options = FabricLikeResolver(setup, "quilt", "https://meta.test/v3").availableVersions("1.21.1")

        assertTrue(options.all { it.stable }, "$options")
    }
}
