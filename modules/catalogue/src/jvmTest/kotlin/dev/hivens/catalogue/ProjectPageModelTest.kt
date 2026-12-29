package dev.hivens.catalogue

import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.ListedAs
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectSourceEntry
import dev.hivens.catalogue.api.ProjectSources
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launcher.instance.ContentInstaller
import dev.hivens.launcher.instance.ModInstaller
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
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** What the project page decides from what it has loaded. */
class ProjectPageModelTest {

    private val project = ProjectDetails(source = "Listed", id = "AANobbMI", slug = "sodium", title = "Sodium", body = "")
    private val builds = listOf("newest", "oldest").map(::build)

    private fun build(id: String) = ProjectBuild(
        id = id, name = id, versionNumber = id, versionType = "release", gameVersions = listOf("1.21.1"), loaders = listOf("neoforge"),
        datePublished = "2026-01-01T00:00:00Z", projectId = "AANobbMI",
    )

    /** A source that knows [project] by either name, and the files with [files] as builds of it, or fails at every question. */
    private inner class Listing(val files: Set<String> = emptySet(), val down: Boolean = false, val answer: ProjectDetails = project) : ProjectListing, ProjectBuilds {
        override val builds: ProjectBuilds get() = this
        override suspend fun project(id: String): ProjectDetails = if (!down && id in setOf(answer.id, answer.slug)) answer else throw IOException("not answering")
        override suspend fun of(projectId: String): List<ProjectBuild> = this@ProjectPageModelTest.builds
        override suspend fun identify(sha1s: Collection<String>): Map<String, ProjectBuild> =
            if (down) throw IOException("not answering") else sha1s.filter { it in files }.associateWith { build("held").copy(projectId = answer.id) }
    }

    private class Sources(private val entries: List<ProjectSourceEntry>) : ProjectSources {
        override fun projects(id: String): ProjectListing? = entries.firstOrNull { it.id == id }?.listing
        override fun knowing(type: String): List<ProjectSourceEntry> = entries
    }

    private fun listed(listing: ProjectListing = Listing()) = ProjectSourceEntry("Listed", searches = true, listing)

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

        override suspend fun install(dir: Path, source: ProjectBuilds, build: ProjectBuild, mc: String, loader: String): ModInstaller.Outcome {
            asked += build.id
            if (asked.size == 1) throw IOException("the download broke")
            return ModInstaller.Outcome(installed = listOf("${build.id}.jar"))
        }

        override suspend fun presentProjects(dir: Path, source: ProjectBuilds): Set<String> = emptySet()
    }

    /** An installer that lands once it is let go, and says when it was reached. */
    private class GatedInstall : PageInstall {
        val reached = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()

        override suspend fun install(dir: Path, source: ProjectBuilds, build: ProjectBuild, mc: String, loader: String): ModInstaller.Outcome {
            reached.complete(Unit)
            gate.await()
            return ModInstaller.Outcome(installed = listOf("${build.id}.jar"), missing = listOf("sodium"))
        }

        override suspend fun presentProjects(dir: Path, source: ProjectBuilds): Set<String> = emptySet()
    }

    /**
     * A page stood up as a load would leave it. Its own reads never run, the page's
     * scope being stopped, so nothing they read writes over the seed.
     */
    private fun page(install: PageInstall): ProjectPageModel = ProjectPageModel(
        sources = Sources(listOf(listed())),
        packOf = { id -> pack.takeIf { it.id == id } },
        instancesDir = Path.of("/tmp/nexira-page-state/instances"),
        scanner = null,
        open = OpenProjects(),
        versionTags = GameVersionList { emptyList() },
        scope = CoroutineScope(Job().apply { cancel() }),
        work = work,
        pageInstall = install,
    ).also { model ->
        model.show(ProjectTarget.Catalogue(project.ref, intoInstanceId = "inst"), "visit")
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
        val holding = object : PageInstall {
            override suspend fun install(dir: Path, source: ProjectBuilds, build: ProjectBuild, mc: String, loader: String) = error("not asked")
            override suspend fun presentProjects(dir: Path, source: ProjectBuilds): Set<String> = setOf(project.id)
        }
        val page = ProjectPageModel(
            sources = Sources(listOf(listed())),
            packOf = { id -> pack.takeIf { it.id == id } },
            instancesDir = Path.of("/tmp/nexira-page-state/instances"),
            scanner = null,
            open = OpenProjects(),
            versionTags = GameVersionList { emptyList() },
            scope = work,
            work = work,
            pageInstall = holding,
        )
        page.show(ProjectTarget.Catalogue(ProjectRef(project.source, project.slug), intoInstanceId = "inst"), "visit")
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
            override suspend fun install(dir: Path, source: ProjectBuilds, build: ProjectBuild, mc: String, loader: String) =
                ModInstaller.Outcome(refusal = ContentInstaller.Refusal.GameRunning)
            override suspend fun presentProjects(dir: Path, source: ProjectBuilds): Set<String> = emptySet()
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

        page.show(ProjectTarget.Catalogue(project.ref, intoInstanceId = "inst"), "later")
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

    /** Named by its id and drawn with its initials until the answer came, though the card pressed a moment earlier had both. */
    @Test
    fun `a page opened from a card stands on what the card said until its source answers`() {
        fun opened(scope: CoroutineScope) = ProjectPageModel(
            sources = Sources(listOf(listed())),
            packOf = { null },
            instancesDir = Path.of("/tmp/nexira-page-state/instances"),
            scanner = null,
            open = OpenProjects(),
            versionTags = GameVersionList { emptyList() },
            scope = scope,
            work = work,
            listedAs = { ListedAs("Sodium as listed", "A line", "https://cdn.test/icon.png").takeIf { _ -> it == project.ref } },
        ).also { it.show(ProjectTarget.Catalogue(project.ref), "visit") }

        val waiting = checkNotNull(opened(CoroutineScope(Job().apply { cancel() })).view.value)
        assertTrue(waiting.loading)
        assertEquals(listOf("Sodium as listed", "A line", "https://cdn.test/icon.png"), listOf(waiting.title, waiting.description, waiting.iconUrl))

        val read = opened(work).await("the page read") { !it.loading }
        assertEquals("Sodium", read.title)
        assertEquals(null, read.iconUrl, "a project without a picture is not given the card's")
    }

    // ── A file in a pack ────────────────────────────────────────────

    /** A page opened on a file of the pack, asked of [sources], once it has been read. */
    private fun filePage(vararg sources: ProjectSourceEntry): ProjectPageView {
        val dir = Files.createTempDirectory("project-page").also { it.toFile().deleteOnExit() }
        val mods = Files.createDirectories(dir.resolve("inst/mods"))
        Files.writeString(mods.resolve("held.jar"), "held")
        val page = ProjectPageModel(
            sources = Sources(sources.toList()),
            packOf = { id -> pack.takeIf { it.id == id } },
            instancesDir = dir,
            scanner = null,
            open = OpenProjects(),
            versionTags = GameVersionList { emptyList() },
            scope = work,
            work = work,
        )
        page.show(ProjectTarget.Installed("inst", ProjectKind.Mod, "held.jar"), "visit")
        return page.await("the page read") { !it.loading }
    }

    private val registered = project.copy(source = "Registry", id = "reg", title = "Registered")

    private fun registry(down: Boolean = false) = ProjectSourceEntry("Registry", searches = false, Listing(setOf(HELD), down, registered))

    @Test
    fun `a file is the project of the first source that knows it`() {
        assertEquals("Listed", filePage(listed(Listing(setOf(HELD))), registry()).project?.source)
        assertEquals("Registry", filePage(listed(), registry()).project?.source, "the next is asked where the first has never seen it")
    }

    @Test
    fun `a file nobody knows is an answer, and one a searched source could not be asked about is not`() {
        val unknown = filePage(listed())
        assertEquals(null, unknown.project)
        assertFalse(unknown.failed)
        assertTrue(filePage(listed(Listing(down = true))).failed)
    }

    @Test
    fun `a source that only describes files fails no page, and answers for one that is down`() {
        assertFalse(filePage(listed(), registry(down = true)).failed)
        assertEquals("Registered", filePage(listed(Listing(down = true)), registry()).project?.title)
    }

    private companion object {
        /** The sha1 of the file the pack holds. */
        val HELD: String = DigestAlgorithm.SHA1.let { algorithm ->
            Files.createTempFile("held", null).let { file ->
                Files.writeString(file, "held")
                algorithm.of(file).also { Files.delete(file) }
            }
        }
    }
}
