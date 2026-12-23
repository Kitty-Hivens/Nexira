package dev.hivens.packs

import dev.hivens.packs.update.PackUpdateStatusHub
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.packs.instance.InstanceBusyException
import dev.hivens.packs.instance.PackInstanceService
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackAbilities
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepair
import dev.hivens.packs.api.PackRepairer
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.PackUpdater
import dev.hivens.packs.api.ReattachTarget
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.packs.api.UpdateOutcome
import dev.hivens.packs.api.UpdatePlan
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** What the commands do to an installed pack, and what each says of how it went. */
@OptIn(ExperimentalCoroutinesApi::class)
class PackCommandsTest {

    private val shelf = PackOrigin("Shelf")
    private val pack = PackInstance(id = "p", packRef = PackReference(shelf, "old", "1"), displayName = "Old", instanceDirName = "old", createdAtEpoch = 0)
    private val updates = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
    private val hub = object : PackUpdateStatusHub {
        override val statuses = updates
        override fun report(id: String, status: PackUpdateView) {
            updates.value += id to status
        }
        override fun forget(id: String) {
            updates.value -= id
        }
    }
    private val updater = mockk<PackUpdater>()
    private val instances = mockk<PackInstanceService>()
    private val packs = mockk<PackRepository>().also { packs ->
        every { packs.observe() } returns MutableStateFlow(listOf(pack))
        coEvery { packs.get("p") } returns pack
    }

    private fun TestScope.operations() = PackOperationService(this, mockk(relaxed = true), InstanceWorkRegistry())

    private fun actions(operations: PackOperationService, sources: SourceWorks = SourceWorks()) = LauncherPackActions(
        controller = mockk(), host = mockk(), installService = mockk(), operations = operations, updater = updater, hub = hub,
        instances = instances, packs = packs, sources = sources, creator = mockk(), imports = mockk(), iconOf = { null }, copies = mockk(),
    )

    @Test
    fun `a switch lands on the build asked for and a rollback on the build of its snapshot`() = runTest {
        val operations = operations()
        coEvery { updater.applyUpdate(pack, "b7", any()) } returns UpdateOutcome.Applied("0.7", CompatChange.Same, null)
        updates.value = mapOf("p" to PackUpdateView.Pending("0.7", UpdateDirection.Newer, CompatChange.Same))
        actions(operations).switchTo(pack, "b7")
        advanceUntilIdle()
        assertEquals(OperationStatus.Done("0.7"), operations.operations.value["p"]?.status)
        assertEquals(null, updates.value["p"], "nothing waits for the player, and a build picked by hand is not said to be the latest")

        coEvery { updater.rollback(pack, "snap") } returns pack.copy(pinnedPackVersion = "0.5")
        actions(operations).rollback(pack, "snap")
        advanceUntilIdle()
        assertEquals(OperationStatus.Done("0.5"), operations.operations.value["p"]?.status)
    }

    @Test
    fun `a repair says what it could not put right, and one its source cannot do says that`() = runTest {
        val operations = operations()
        val repairs = object : SourcePackWork {
            override val repairer = PackRepairer { _, _ -> PackRepair(9, 1, listOf("b.jar")) }
        }
        actions(operations, SourceWorks.of(shelf to repairs)).repair(pack)
        advanceUntilIdle()
        assertEquals(OperationStatus.Repaired(9, 1, listOf("b.jar")), operations.operations.value["p"]?.status)

        actions(operations, SourceWorks.of(shelf to SourceWorks.ListingOnly)).repair(pack)
        advanceUntilIdle()
        assertEquals(OperationStatus.SourceRefused("Shelf", SourceOperation.Repair), operations.operations.value["p"]?.status)

        actions(operations).repair(pack)
        advanceUntilIdle()
        assertEquals(OperationStatus.SourceRefused("Shelf"), operations.operations.value["p"]?.status)
    }

    @Test
    fun `a check tells the updates what it found with its plan, and one that failed leaves them as they were`() = runTest {
        val operations = operations()
        val actions = actions(operations)
        val outcomes = PackOutcomes(operations.operations, backgroundScope)
        val plan = UpdatePlan(toAdd = listOf("mods/new.jar"))
        coEvery { updater.checkForUpdate(pack, forceRefresh = true) } returns UpdateCheck.Available("1", "2", UpdateDirection.Newer, CompatChange.McBump, plan)
        fun check() = runOn("p", PackOperationKind.Check, packs, outcomes, this) { actions.check(it); OperationStatus.Done() }
        check()
        advanceUntilIdle()
        val found = PackUpdateView.Pending("2", UpdateDirection.Newer, CompatChange.McBump, plan = plan)
        assertEquals(found, updates.value["p"])
        assertEquals(OperationStatus.Done(), outcomes.all.value["p"]?.status)

        coEvery { updater.checkForUpdate(pack, forceRefresh = true) } throws IOException("offline")
        check()
        advanceUntilIdle()
        assertEquals(found, updates.value["p"])
        assertEquals(OperationStatus.Failed("offline"), outcomes.all.value["p"]?.status)
    }

    @Test
    fun `a detach refused by other work says which`() = runTest {
        coEvery { instances.detachToLocal(pack) } throws InstanceBusyException("p", InstanceWork.ContentInstall)
        assertEquals(OperationStatus.Refused(InstanceWork.ContentInstall), actions(operations()).detach(pack))
    }

    @Test
    fun `a detached pack is named by itself until its source has answered`() = runTest {
        every { instances.canReattach(pack) } returns true
        every { instances.canReattachAfterDetach(pack) } returns false
        coEvery { instances.reattachSourceName(pack) } returns "The Old Pack"
        val seen = mutableListOf<PackAbilities>()
        packAbilities(flowOf(listOf(pack)), flowOf(Unit), SourceWorks(), instances).first { all ->
            seen += all.getValue("p")
            seen.last().reattach == ReattachTarget("The Old Pack")
        }
        assertEquals(PackAbilities(repair = false, reattach = ReattachTarget("Old"), detachUndoable = false), seen.first())
    }
}
