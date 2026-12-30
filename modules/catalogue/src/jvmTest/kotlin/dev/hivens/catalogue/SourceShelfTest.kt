package dev.hivens.catalogue

import dev.hivens.catalogue.api.BrowseSort
import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallSubject
import dev.hivens.catalogue.api.NewPackRequest
import dev.hivens.catalogue.api.NewPackState
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.ProjectHit
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectSourceContribution
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.catalogue.api.SourceFilter
import dev.hivens.catalogue.api.SourceView
import dev.hivens.packs.api.CreatePackRequest
import dev.hivens.packs.api.InstallStatus
import dev.hivens.packs.api.InstallView
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launcher.instance.ContentDestination
import dev.hivens.launcher.instance.InstallTargets
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What the shelf takes of the sources the modules bring, and what it refuses: a source
 * whose own code throws or cannot link, one with an id the launcher keeps, one with the
 * id of a source compiled in from another module, and the second of two with one id.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SourceShelfTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = scope.cancel()

    /** A module's services, which hold nothing and say whose they are. */
    private class ModuleServices(val module: String) : LevelServices {
        override fun <T : Any> find(type: KClass<T>): T? = null
        override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException(type.qualifiedName)
    }

    private object NoListing : PackListing {
        override suspend fun search(query: String, page: Int): List<CatalogueCard> = emptyList()
        override suspend fun details(packId: String): PackDetails = error("not read here")
        override suspend fun versions(packId: String): List<ProjectBuild> = emptyList()
    }

    private open class Source(override val id: String, private val opened: AtomicInteger = AtomicInteger()) : PackSourceContribution {
        override val label: String = id
        override fun open(services: LevelServices): PackListing {
            opened.incrementAndGet()
            return NoListing
        }
    }

    /** A source whose declaration fails the way a jar built against another launcher does, with [failure]. */
    private class Broken(id: String, private val failure: Throwable) : Source(id) {
        override val filters: List<SourceFilter> get() = throw failure
    }

    /** A source that declares itself and fails as it is opened. */
    private class FailsToOpen(id: String, private val failure: Throwable) : Source(id) {
        override fun open(services: LevelServices): PackListing = throw failure
    }

    private fun taken(vararg items: Pair<String, ModuleContribution>) =
        MutableStateFlow<List<TakenContribution<ModuleContribution>>>(items.map { (module, item) -> TakenContribution(module, item, ModuleServices(module)) })

    private fun shelf(
        taken: MutableStateFlow<List<TakenContribution<ModuleContribution>>>,
        compiledIn: List<TakenContribution<ModuleContribution>> = emptyList(),
    ) = SourceShelf(taken, scope, compiledIn)

    private fun ids(shelf: SourceShelf) = shelf.views.value.map { it.id }

    @Test
    fun `a source that cannot link or throws is left out, and the others are listed and open`() {
        listOf(NoClassDefFoundError("dev/hivens/catalogue/api/SomethingNewer"), AbstractMethodError("open"), IllegalStateException("boom")).forEach { failure ->
            val shelf = shelf(taken("jar.broken" to Broken("Broken", failure), "jar.ok" to Source("Healthy")))
            assertEquals(listOf("Healthy"), ids(shelf), "after ${failure.javaClass.simpleName}")
            assertNotNull(shelf.pack("Healthy"))
            assertNull(shelf.pack("Broken"))
        }
    }

    @Test
    fun `a source whose opening cannot link is not opened, and its neighbour is`() {
        val shelf = shelf(taken("jar.broken" to FailsToOpen("Broken", NoClassDefFoundError("x/Y")), "jar.ok" to Source("Healthy")))
        assertNull(shelf.pack("Broken"), "left out rather than thrown on")
        assertNull(shelf.listing("Broken"))
        assertNotNull(shelf.listing("Healthy"))
    }

    @Test
    fun `an error of the virtual machine is not taken for the source's fault`() {
        assertFailsWith<OutOfMemoryError> { shelf(taken("jar.broken" to Broken("Broken", OutOfMemoryError("heap")))) }
    }

    @Test
    fun `an id the launcher keeps for itself is refused`() {
        val shelf = shelf(taken("jar.a" to Source("Local"), "jar.b" to Source("Smartycraft"), "jar.c" to Source("Unknown"), "jar.d" to Source("Shelf")))
        assertEquals(listOf("Shelf"), ids(shelf))
        assertNull(shelf.listing("Local"), "and never installed from")
    }

    @Test
    fun `an id a source compiled in declares is refused from another module, whether or not that module is brought in`() {
        val compiled = listOf(TakenContribution<ModuleContribution>("nexira.source.compiled", Source("Compiled")))
        val notBrought = shelf(taken("jar.impostor" to Source("Compiled")), compiledIn = compiled)
        assertEquals(emptyList(), ids(notBrought), "the compiled source is not brought in, and the jar may not stand in for it")
        assertNull(notBrought.listing("Compiled"))

        val brought = shelf(taken("nexira.source.compiled" to compiled.single().item, "jar.impostor" to Source("Compiled")), compiledIn = compiled)
        assertEquals(listOf(SourceView("Compiled", "nexira.source.compiled", "Compiled")), brought.views.value, "its own module still brings it")
    }

    @Test
    fun `of two sources with one id the first brought in is taken and the second refused`() {
        val first = AtomicInteger()
        val second = AtomicInteger()
        val shelf = shelf(taken("jar.first" to Source("Shelf", first), "jar.second" to Source("Shelf", second)))
        assertEquals(listOf(SourceView("Shelf", "jar.first", "Shelf")), shelf.views.value)
        assertNotNull(shelf.listing("Shelf"))
        assertEquals(1 to 0, first.get() to second.get(), "the refused one is never opened")
    }

    @Test
    fun `an install and the list read the one listing the shelf opened`() {
        val opened = AtomicInteger()
        val shelf = shelf(taken("jar.shelf" to Source("Shelf", opened)))
        val listed = assertNotNull(shelf.pack("Shelf")).listing
        assertSame(listed, shelf.listing("Shelf"))
        assertEquals(1, opened.get())
    }

    @Test
    fun `a module that leaves lets its opened listing go, and is opened again when it comes back`() {
        val opened = AtomicInteger()
        val source = Source("Shelf", opened)
        val taken = taken("jar.shelf" to source)
        val shelf = shelf(taken)
        assertNotNull(shelf.pack("Shelf"))
        taken.value = emptyList()
        assertNull(shelf.pack("Shelf"))
        taken.value = listOf(TakenContribution("jar.shelf", source))
        assertNotNull(shelf.pack("Shelf"))
        assertEquals(2, opened.get(), "nothing of the module that left is kept to be handed back")
    }

    @Test
    fun `a source is opened with the services its own module sees`() {
        val asked = ArrayList<String>()
        class Asking(id: String) : Source(id) {
            override fun open(services: LevelServices): PackListing {
                asked += (services as ModuleServices).module
                return super.open(services)
            }
        }
        val shelf = shelf(taken("jar.shelf" to Asking("Shelf"), "jar.other" to Asking("Other")))
        shelf.pack("Shelf")
        shelf.pack("Other")
        assertEquals(listOf("jar.shelf", "jar.other"), asked)
    }

    @Test
    fun `the generation moves when a module brings another instance of its source, and not otherwise`() {
        val taken = taken("jar.shelf" to Source("Shelf"))
        val shelf = shelf(taken)
        val before = shelf.generation.value
        taken.value = taken.value.toList()
        assertEquals(before, shelf.generation.value, "the same sources again are no change")
        taken.value = listOf(TakenContribution("jar.shelf", Source("Shelf")))
        assertEquals(before + 1, shelf.generation.value)
    }

    // ── Projects ────────────────────────────────────────────────────

    /** A project source that lists, describes what it is asked about, and gives builds where [gives]. */
    private class Projects(override val id: String, override val searches: Boolean = true, private val gives: ProjectBuilds? = null) : ProjectSourceContribution {
        override val label: String = id
        override val types: Set<String> = setOf("mod")
        override fun open(services: LevelServices): ProjectListing = object : ProjectListing {
            override val builds: ProjectBuilds? = gives
            override suspend fun search(type: String, query: String, filters: Set<SearchFilter>, offset: Int, limit: Int, sort: BrowseSort): List<ProjectHit> =
                listOf(ProjectHit("found-by-$id"))
            override suspend fun project(id: String): ProjectDetails = ProjectDetails(source = this@Projects.id, id = id, slug = "", title = id)
        }
    }

    /** Services with nothing in them: whatever a refused install would reach for fails the test. */
    private object NoServices : LevelServices {
        override fun <T : Any> find(type: KClass<T>): T? = null
        override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException(type.qualifiedName)
    }

    @Test
    fun `a file is asked about of the sources that are searched first, and a search never goes to one that is not`() {
        val shelf = shelf(taken("jar.registry" to Projects("Registry", searches = false), "jar.third" to Projects("Third")))
        assertEquals(listOf("Third", "Registry"), shelf.knowing("mod").map { it.id })
        assertEquals("Third", shelf.searching("mod")?.id)
        assertEquals(null, shelf.searching("shader"))
        assertEquals(null, shelf(taken("jar.registry" to Projects("Registry", searches = false))).searching("mod"))
    }

    @Test
    fun `a project is asked of the source it names`() = runBlocking {
        val shelf = shelf(taken("jar.one" to Projects("One"), "jar.two" to Projects("Two")))
        assertEquals("Two", shelf.projects("Two")?.project("x")?.source)
        assertEquals(null, shelf.projects("Gone"))
    }

    private val pack = ContentDestination.Pack.of(
        PackInstance("p", PackReference(PackOrigin.Local, "p"), "P", "p", 0),
        Path.of("/nonexistent"),
        { false },
    ) { _, _ -> emptyList() }

    @Test
    fun `a project of a source that gives no builds is not installed, and says why`() = runBlocking {
        val projects = ShelfProjects(shelf(taken("jar.third" to Projects("Third"))), NoServices)
        assertEquals("Third", projects.sourceOf("mod"))
        assertEquals(listOf("found-by-Third"), projects.search("mod", "", emptySet(), 0, 10, BrowseSort.Relevance).map { it.projectId })
        val refused = assertFailsWith<SourceCannotInstall> { projects.installNewest("mod", "found-by-Third", pack) }
        assertEquals("Third", refused.source)
    }

    /** It would answer for the projects of the other: a project is asked of the source it names. */
    @Test
    fun `a project source with an id that is another's is left out`() = runBlocking {
        val own = Projects("Own")
        val compiled = listOf(TakenContribution<ModuleContribution>("nexira.own", own, ModuleServices("nexira.own")))
        val impostor = SourceShelf(taken("jar.impostor" to Projects("Own")), scope, compiled)
        assertEquals(null, impostor.projects("Own"), "even while the module it belongs to is switched off")
        assertEquals("Own", SourceShelf(taken("nexira.own" to own), scope, compiled).searching("mod")?.id)

        val two = shelf(taken("jar.one" to Projects("Same"), "jar.two" to Projects("Same"), "jar.local" to Projects("Local")))
        assertEquals(listOf("Same"), two.knowing("mod").map { it.id })
    }

    /** Builds that are none, counting how often they are asked for. */
    private open class Builds : ProjectBuilds {
        val asked = AtomicInteger()
        override suspend fun of(projectId: String): List<ProjectBuild> = emptyList<ProjectBuild>().also { asked.incrementAndGet() }
        override suspend fun identify(sha1s: Collection<String>): Map<String, ProjectBuild> = emptyMap()
    }

    /** The engine as the install that asks where reaches it, [ownSource] alone giving builds. */
    private class Work(private val ownSource: String, val builds: Builds = Builds()) : InstallWork {
        override fun buildsOf(source: String): ProjectBuilds? = builds.takeIf { source == ownSource }
        override suspend fun candidates(projectId: String, listing: List<ProjectBuild>): List<InstallTargets.Candidate> = emptyList()
        override suspend fun install(dir: Path, source: ProjectBuilds, build: ProjectBuild, mc: String, loader: String): ModInstaller.Outcome = error("not installed here")
        override suspend fun packOf(id: String): PackInstance? = null
        override fun destinationOf(pack: PackInstance): ContentDestination.Pack = error("no pack is made here")
    }

    @Test
    fun `the install that asks where says a source without builds cannot install, and asks no other`() = runBlocking {
        val work = Work(ownSource = "Engine")
        val choices = InstallChoices(work, scope, scope)
        choices.choose(InstallSubject(ProjectRef("Third", "found-by-Third"), "Found"))
        val refused = withTimeout(5.seconds) { choices.view.first { it?.unsupported == true } }
        assertEquals(emptyList(), refused?.candidates, "no pack is offered")
        assertEquals(0, work.builds.asked.get(), "another source was never asked for the builds of a project it did not list")

        choices.choose(InstallSubject(ProjectRef("Engine", "engine-project"), "Own"))
        val offered = withTimeout(5.seconds) { choices.view.first { it?.subject?.project?.id == "engine-project" && it.candidates != null } }
        assertEquals(false, offered?.unsupported)
        assertEquals(1, work.builds.asked.get(), "its own source's project is read")
    }

    @Test
    fun `a read of the packs that runs out of its time ends as one that failed, and is read again when asked`() = runBlocking {
        var reads = 0
        val slow = object : Builds() {
            override suspend fun of(projectId: String): List<ProjectBuild> =
                if (reads++ == 0) withTimeout(20.milliseconds) { awaitCancellation() } else emptyList()
        }
        val work = Work(ownSource = "Engine", slow)
        val choices = InstallChoices(work, scope, scope)
        choices.choose(InstallSubject(ProjectRef("Engine", "slow-project"), "Slow"))
        val ended = withTimeout(5.seconds) { choices.view.first { it?.candidates != null } }
        assertEquals(true, ended?.failed)

        choices.retry()
        val again = withTimeout(5.seconds) { choices.view.first { it?.candidates != null && !it.failed } }
        assertEquals(emptyList(), again?.candidates)
    }

    @Test
    fun `a pack for a project is asked of the packs module, and what it says of it is what the dialog says`() = runBlocking {
        val choices = InstallChoices(Work(ownSource = "Engine"), scope, scope)
        choices.choose(InstallSubject(ProjectRef("Engine", "engine-project"), "Own"))
        val request = NewPackRequest("Mine", "1.20.1", "fabric")
        choices.installNewPack(request, packs = null)
        val _ = withTimeout(5.seconds) { choices.view.first { it?.newPack is NewPackState.Failed } }

        val installs = MutableStateFlow<Map<String, InstallView>>(emptyMap())
        fun at(asked: CreatePackRequest, status: InstallStatus) {
            installs.value = mapOf(asked.key to InstallView(asked.key, "Local", asked.key, "", asked.name, status = status))
        }
        val asked = CompletableDeferred<CreatePackRequest>()
        choices.installNewPack(request, PackMaking(create = { asked.complete(it); at(it, InstallStatus.Running(1, 4, "a.jar")) }, installs = installs, dismiss = {}))
        val _ = withTimeout(5.seconds) { choices.view.first { it?.newPack == NewPackState.Creating(1, 4) } }
        at(asked.await(), InstallStatus.Failed("no", refusedLoader = "forge"))
        assertEquals(NewPackState.Failed("no", "forge"), withTimeout(5.seconds) { choices.view.first { it?.newPack is NewPackState.Failed } }?.newPack)
        assertEquals(CreatePackRequest(asked.await().key, "Mine", "1.20.1", "fabric"), asked.await())
    }

    @Test
    fun `a search install refused by its source reads as that, not as a failed download`() = runTest {
        val search = ProjectSearch(
            kind = ProjectKind.Mod,
            destination = pack,
            search = { _, _, _, _ -> listOf(ProjectHit("x")) },
            installInto = { throw SourceCannotInstall("Third") },
            presentProjects = { emptySet() },
            hideInstalled = false,
            session = ProjectSnapshots { 0L },
            keyOf = { q -> ProjectSnapshots.Key("mod", q, BrowseSort.Relevance, emptySet(), "p", false) },
            contentStamp = { null },
            changed = {},
        )
        search.install("x")
        assertEquals(InstallProblem.SourceCannotInstall, search.problems["x"])
    }

    // ── Browse ──────────────────────────────────────────────────────

    /** A list that changes between the view's first reading and its collector's start is still shown. */
    @Test
    fun `a change of the sources as Browse is made is not lost`() = runTest {
        val a = SourceView("A", "jar.a", "a")
        val b = SourceView("B", "jar.b", "b")
        val sources = MutableStateFlow(listOf(a))
        val window = TestScope(StandardTestDispatcher(testScheduler))
        val browse = BrowseState(sources, { null }, Path.of("/nonexistent"), window)
        sources.value = listOf(a, b)
        window.advanceUntilIdle()
        assertEquals(listOf(a, b), browse.view.value.sources)
        val _ = withTimeout(5.seconds) { browse.view.first { it.sources.size == 2 } }
        window.cancel()
    }
}
