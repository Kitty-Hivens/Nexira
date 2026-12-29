package dev.hivens.packs

import dev.hivens.catalogue.api.BuildDownload as CatalogueDownload
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.packs.api.BuildDownload
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.SourceBuild
import dev.hivens.packs.instance.PackInstanceService.DeleteOutcome
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackOperationView
import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import dev.hivens.packs.api.PlayedBy
import dev.hivens.packs.api.SignInNeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** The engine's records as the packs API carries them: plain data, words a widget can match on. */
class PackViewsTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    @Test
    fun `a pack reads as its plain facts, the build installed and what it runs on`() {
        val pack = PackInstance(
            id = "p1",
            packRef = PackReference(PackOrigin("Mirror"), "industrial", "5"),
            displayName = "Industrial",
            instanceDirName = "industrial-dir",
            createdAtEpoch = 100,
            lastPlayedEpochOrZero = 200,
            playtimeSeconds = 7200,
            pinnedPackVersion = "5.1",
            forkedFrom = PackReference(PackOrigin("Modrinth"), "upstream", null),
            cachedManifest = CachedManifestSnapshot("1.21.1", "neoforge", "21.1.0", 21),
            iconUrl = "icon",
            bannerUrl = "banner",
            followLatest = false,
        )
        assertEquals(
            PackView(
                id = "p1",
                name = "Industrial",
                // The source's id as the record carries it.
                source = PackSource("Mirror", "industrial", "5"),
                forkedFrom = PackSource("Modrinth", "upstream", null),
                packVersion = "5.1",
                gameVersion = "1.21.1",
                loader = "neoforge",
                loaderVersion = "21.1.0",
                iconUrl = "icon",
                bannerUrl = "banner",
                folder = "industrial-dir",
                createdAtEpochSecond = 100,
                lastPlayedEpochSecond = 200,
                playtimeSeconds = 7200,
                followLatest = false,
                playedBy = PlayedBy(null),
            ),
            pack.toPackView(),
        )
        val bound = pack.copy(cachedManifest = pack.cachedManifest?.copy(authRequirement = SignInNeed("elsewhere")))
        assertEquals(PlayedBy("elsewhere"), bound.toPackView().playedBy)
    }

    @Test
    fun `a pack from a source no module brings lists under that source's id`() {
        val pack = PackInstance("p", PackReference(PackOrigin("Curseforge"), "cozy", "1"), "Cozy", "cozy", 0)
        assertEquals(PackSource("Curseforge", "cozy", "1"), pack.toPackView().source)
    }

    @Test
    fun `a pack not prepared yet says nothing of what it runs on, rather than a blank`() {
        val pack = PackInstance("p", PackReference(PackOrigin.Local, "p", null), "P", "p", 0, cachedManifest = CachedManifestSnapshot("", "", "", 0))
        val view = pack.toPackView()
        assertEquals(null, view.gameVersion)
        assertEquals(null, view.loader)
        assertEquals(null, view.packVersion)
        assertEquals(null, view.playedBy)
    }

    @Test
    fun `a build is installed by its id, and a size the source does not give is none`() {
        val build = ProjectBuild(
            id = "b1", name = "One", versionNumber = "1.0", versionType = "release", gameVersions = emptyList(), loaders = emptyList(),
            datePublished = "", download = CatalogueDownload("https://shelf/one.zip", "sha", -1L),
        )
        val asked = PackDetails("Shelf", "old", "Old", "", iconUrl = "icon").toInstall(build)
        assertEquals(SourceBuild(PackOrigin("Shelf"), "old", "Old", "b1", "1.0", iconUrl = "icon", download = BuildDownload("https://shelf/one.zip", "sha", null)), asked)
    }

    @Test
    fun `a delete says how it ended, and one that left the pack is not a success`() {
        assertEquals(OperationStatus.Done(), DeleteOutcome.Deleted.toStatus())
        assertEquals(OperationStatus.GameRunning, DeleteOutcome.GameRunning.toStatus())
        assertEquals(OperationStatus.Refused(InstanceWork.Repair), DeleteOutcome.Busy(InstanceWork.Repair).toStatus())
        assertEquals(OperationStatus.Incomplete, DeleteOutcome.Incomplete.toStatus())
    }

    @Test
    fun `the last operation per pack is whichever changed last, a delete or the service's`() = runBlocking {
        val updated = PackOperationView(PackOperationKind.Update, OperationStatus.Done("2"))
        val operations = MutableStateFlow(mapOf("p" to updated))
        val outcomes = PackOutcomes(operations, scope)
        assertEquals(updated, outcomes.all.value["p"])

        val refused = OperationStatus.Refused(InstanceWork.Repair)
        val delete = outcomes.started("p", PackOperationKind.Delete)
        outcomes.dismiss("p")
        assertEquals(true, outcomes.all.value["p"]?.isRunning, "what still runs is not forgotten")
        outcomes.ended("p", delete, refused)
        assertEquals(PackOperationView(PackOperationKind.Delete, refused), outcomes.all.value["p"])

        val running = PackOperationView(PackOperationKind.Repair, OperationStatus.Running(1, 4, "x"))
        operations.value = mapOf("p" to running)
        withTimeout(5.seconds) { outcomes.all.first { it["p"] == running } }

        // The service dropping its entry takes away what it showed, and leaves a delete written since.
        operations.value = mapOf("p" to PackOperationView(PackOperationKind.Repair, OperationStatus.Repaired(4, 4)), "r" to updated)
        withTimeout(5.seconds) { outcomes.all.first { "r" in it } }
        outcomes.ended("p", outcomes.started("p", PackOperationKind.Delete), OperationStatus.Done())
        operations.value = emptyMap()
        withTimeout(5.seconds) { outcomes.all.first { "r" !in it } }
        assertEquals(PackOperationView(PackOperationKind.Delete, OperationStatus.Done()), outcomes.all.value["p"])
        outcomes.dismiss("p")
        assertEquals(null, outcomes.all.value["p"])
    }

    @Test
    fun `a check covers no running update, and one nobody waits for is forgotten`() = runBlocking {
        val running = PackOperationView(PackOperationKind.Update, OperationStatus.Running(1, 4, "x"))
        val operations = MutableStateFlow(emptyMap<String, PackOperationView>())
        val outcomes = PackOutcomes(operations, scope)
        val check = outcomes.started("p", PackOperationKind.Check)
        operations.value = mapOf("p" to running)
        withTimeout(5.seconds) { outcomes.all.first { it["p"] == running } }
        outcomes.ended("p", check, OperationStatus.Failed("offline"))
        assertEquals(running, outcomes.all.value["p"])
        assertEquals(null, outcomes.started("p", PackOperationKind.Check))

        val left = outcomes.started("q", PackOperationKind.Check)
        outcomes.dismiss("q")
        outcomes.ended("q", left, OperationStatus.Failed("offline"))
        assertEquals(null, outcomes.all.value["q"])
    }
}
