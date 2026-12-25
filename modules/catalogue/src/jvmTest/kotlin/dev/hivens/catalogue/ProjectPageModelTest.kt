package dev.hivens.catalogue

import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.http.HttpClientProvider
import dev.hivens.core.api.dto.modrinth.ModrinthProject
import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.transfer.TransferEngine
import dev.hivens.launcher.instance.ContentInstaller
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.launcher.modrinth.ModrinthClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Path
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.seconds

/** What the project page decides from what it has loaded. */
class ProjectPageModelTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader.getResourceAsStream("catalogue/$name")) { "missing fixture $name" }
            .bufferedReader().use { it.readText() }

    private val project by lazy { json.decodeFromString<ModrinthProject>(resource("sodium.project.json")) }
    private val builds by lazy { json.decodeFromString<List<ModrinthVersion>>(resource("iris.versions.json")) }

    /** A client stood up and never reached: whatever a test asks of the network fails. */
    private fun offline(): ModrinthClient {
        val http = HttpClientProvider { error("no network in a page test") }
        return ModrinthClient(http, TransferEngine(http))
    }

    private val pack = PackInstance(
        id = "inst",
        packRef = PackReference(PackOrigin.Local, "inst"),
        displayName = "Industrial",
        instanceDirName = "inst",
        createdAtEpoch = 0L,
        iconUrl = "",
        cachedManifest = CachedManifestSnapshot(minecraftVersion = "1.21.1", loaderName = "neoforge", loaderVersion = "21.1.200", javaMajor = 21),
    )

    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = work.cancel()

    /** An installer that fails the first time it is asked and lands every time after. */
    private class FlakyInstall : PageInstall {
        val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())

        override suspend fun install(dir: Path, version: ModrinthVersion, mc: String, loader: String): ModInstaller.Outcome {
            asked += version.id
            if (asked.size == 1) throw IOException("the download broke")
            return ModInstaller.Outcome(installed = listOf("${version.id}.jar"))
        }

        override suspend fun presentProjects(dir: Path): Set<String> = emptySet()
    }

    /** An installer that lands once it is let go, and says when it was reached. */
    private class GatedInstall : PageInstall {
        val reached = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()

        override suspend fun install(dir: Path, version: ModrinthVersion, mc: String, loader: String): ModInstaller.Outcome {
            reached.complete(Unit)
            gate.await()
            return ModInstaller.Outcome(installed = listOf("${version.id}.jar"), missing = listOf("sodium"))
        }

        override suspend fun presentProjects(dir: Path): Set<String> = emptySet()
    }

    /**
     * A page stood up as a load would leave it. Its own reads never run, the page's
     * scope being stopped, so nothing the offline client fails at writes over the seed.
     */
    private fun page(install: PageInstall): ProjectPageModel = ProjectPageModel(
        modrinth = offline(),
        packOf = { id -> pack.takeIf { it.id == id } },
        instancesDir = Path.of("/tmp/nexira-page-state/instances"),
        scanner = null,
        open = OpenProjects(),
        versionTags = GameVersionList { emptyList() },
        scope = CoroutineScope(Job().apply { cancel() }),
        work = work,
        pageInstall = install,
    ).also { model ->
        model.show(ProjectTarget.Catalogue(project.id, intoInstanceId = "inst"), "visit")
        model.seed(project, builds) { it.copy(install = InstallOffer.Install("Industrial")) }
    }

    private fun ProjectPageModel.await(what: String, until: (ProjectPageView) -> Boolean): ProjectPageView = runBlocking {
        try {
            withTimeout(5.seconds) { view.first { it != null && until(it) }!! }
        } catch (e: Exception) {
            throw AssertionError("$what never came: last was ${view.value}", e)
        }
    }

    /** A link names a project by its short name, and what a pack holds is listed by id. */
    @Test
    fun `a page opened by a short name knows what the pack already has`() {
        val http = HttpClientProvider {
            HttpClient(MockEngine { request ->
                if (request.url.encodedPath.endsWith("/project/${project.slug}")) {
                    respond(resource("sodium.project.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                } else {
                    respond("", HttpStatusCode.NotFound)
                }
            })
        }
        val holding = object : PageInstall {
            override suspend fun install(dir: Path, version: ModrinthVersion, mc: String, loader: String) = error("not asked")
            override suspend fun presentProjects(dir: Path): Set<String> = setOf(project.id)
        }
        val page = ProjectPageModel(
            modrinth = ModrinthClient(http, TransferEngine(http)),
            packOf = { id -> pack.takeIf { it.id == id } },
            instancesDir = Path.of("/tmp/nexira-page-state/instances"),
            scanner = null,
            open = OpenProjects(),
            versionTags = GameVersionList { emptyList() },
            scope = work,
            work = work,
            pageInstall = holding,
        )
        page.show(ProjectTarget.Catalogue(checkNotNull(project.slug), intoInstanceId = "inst"), "visit")
        assertEquals(InstallOffer.Present("Industrial"), page.await("the page read") { !it.loading && it.install != InstallOffer.None }.install)
    }

    /**
     * The header's Retry went through the newest build that fits, so a row's build
     * that failed was retried as a different build than the one the reader chose.
     */
    @Test
    fun `a retry repeats the build a row asked for`() {
        val install = FlakyInstall()
        val page = page(install)
        val chosen = builds.last()

        page.install(chosen.id)
        page.await("the failed install") { it.installFailed && !it.installing }
        page.retryInstall()
        page.await("the install that landed") { it.install is InstallOffer.Present }

        assertEquals(listOf(chosen.id, chosen.id), install.asked)
        assertEquals(InstallOffer.Present("Industrial"), page.view.value?.install)
    }

    /** Drawn as a failure the button became a retry, which was refused for as long as the game ran. */
    @Test
    fun `a refused install is told and not offered as a retry`() {
        val page = page(object : PageInstall {
            override suspend fun install(dir: Path, version: ModrinthVersion, mc: String, loader: String) =
                ModInstaller.Outcome(refusal = ContentInstaller.Refusal.GameRunning)
            override suspend fun presentProjects(dir: Path): Set<String> = emptySet()
        })

        page.install(builds.last().id)
        val refused = page.await("the refusal") { it.installRefusal != null && !it.installing }

        assertEquals(InstallRefusal.GameRunning, refused.installRefusal)
        assertFalse(refused.installFailed)
        assertEquals<InstallOffer>(InstallOffer.Install("Industrial"), refused.install)
    }

    /**
     * An install runs on the app's work, past the page it was clicked on. The page
     * shown by then is another visit, which asked for nothing, and the install's end
     * is not its news.
     */
    @Test
    fun `an install that ends after its page was left writes nothing over the next visit`() {
        val install = GatedInstall()
        val page = page(install)
        page.install(builds.last().id)
        runBlocking { withTimeout(5.seconds) { install.reached.await() } }

        page.show(ProjectTarget.Catalogue(project.id, intoInstanceId = "inst"), "later")
        val later = page.view.value
        install.gate.complete(Unit)
        runBlocking { withTimeout(5.seconds) { work.coroutineContext.job.children.toList().forEach { it.join() } } }

        val shown = checkNotNull(page.view.value)
        assertEquals("later", shown.visit)
        assertEquals(later, shown, "the visit that asked for nothing is as it was shown")
        assertNotEquals<InstallOffer>(InstallOffer.Present("Industrial"), shown.install)
        assertFalse(shown.installing)
        assertEquals(emptyList(), shown.installMissing)
    }
}
