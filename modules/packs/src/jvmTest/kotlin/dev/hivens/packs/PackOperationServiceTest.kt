package dev.hivens.packs

import dev.hivens.launch.InstanceWorkMarks
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.InstanceWorkRegistry
import dev.hivens.packs.instance.InstanceSizeService
import dev.hivens.launcher.sources.EngineSources
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PackOperationServiceTest {

    private lateinit var dataDir: Path

    private val instance = PackInstance(
        id = "inst-1",
        packRef = PackReference(EngineSources.Mirror, "Industrial", "5"),
        displayName = "Industrial",
        instanceDirName = "industrial",
        createdAtEpoch = 0L,
    )

    @BeforeTest
    fun setUp() {
        dataDir = Files.createTempDirectory("pack-operation-test")
        val dir = Files.createDirectories(dataDir.resolve("instances").resolve("industrial"))
        Files.write(dir.resolve("pack.jar"), ByteArray(700))
    }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        if (::dataDir.isInitialized) {
            val _ = runCatching { dataDir.deleteRecursively() }
        }
    }

    @Test
    fun `progress and outcome are published under the instance`() = runTest {
        val service = service()

        val started = service.start(instance, PackOperationKind.Repair) { progress ->
            progress(1, 2, "mods/a.jar")
            OperationStatus.Repaired(checked = 2, repaired = 1)
        }
        advanceUntilIdle()

        assertTrue(started)
        val operation = service.operations.value[instance.id]
        assertEquals(PackOperationKind.Repair, operation?.kind)
        val status = operation?.status
        assertIs<OperationStatus.Repaired>(status)
        assertEquals(2, status.checked)
        assertEquals(1, status.repaired)
    }

    @Test
    fun `a second start while one is in flight is refused`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val runs = AtomicInteger(0)
        val service = service()

        val first = service.start(instance, PackOperationKind.Repair) {
            runs.incrementAndGet()
            gate.await()
            OperationStatus.Repaired(1, 0)
        }
        advanceUntilIdle()
        val second = service.start(instance, PackOperationKind.Update) {
            runs.incrementAndGet()
            OperationStatus.Done("6")
        }
        advanceUntilIdle()

        assertTrue(first)
        assertFalse(second, "the instance already has an operation in flight")
        assertEquals(1, runs.get())
        assertEquals(PackOperationKind.Repair, service.operations.value[instance.id]?.kind, "the running one keeps the footer")

        gate.complete(Unit)
        advanceUntilIdle()
        assertIs<OperationStatus.Repaired>(service.operations.value[instance.id]?.status)
    }

    @Test
    fun `a finished operation lets the next one start`() = runTest {
        val service = service()

        service.start(instance, PackOperationKind.Repair) { OperationStatus.Repaired(1, 0) }
        advanceUntilIdle()
        val second = service.start(instance, PackOperationKind.Update) { OperationStatus.Done("6") }
        advanceUntilIdle()

        assertTrue(second)
        assertIs<OperationStatus.Done>(service.operations.value[instance.id]?.status)
    }

    @Test
    fun `a throwing operation lands in Failed carrying the message`() = runTest {
        val service = service()

        service.start(instance, PackOperationKind.Update) { throw IOException("mirror unreachable") }
        advanceUntilIdle()

        val status = service.operations.value[instance.id]?.status
        assertIs<OperationStatus.Failed>(status)
        assertEquals("mirror unreachable", status.message)
    }

    @Test
    fun `dismiss evicts a finished operation but not a running one`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val service = service()

        service.start(instance, PackOperationKind.Repair) {
            gate.await()
            OperationStatus.Repaired(1, 0)
        }
        advanceUntilIdle()
        service.dismiss(instance.id)
        assertIs<OperationStatus.Running>(service.operations.value[instance.id]?.status, "closing a window does not end the work")

        gate.complete(Unit)
        advanceUntilIdle()
        service.dismiss(instance.id)
        assertNull(service.operations.value[instance.id])
    }

    @Test
    fun `the instance is measured again once the operation is done`() = runTest {
        val sizes = sizes()
        val service = PackOperationService(scope = this, sizes = sizes, work = InstanceWorkMarks())

        service.start(instance, PackOperationKind.Repair) { OperationStatus.Repaired(1, 0) }
        advanceUntilIdle()

        assertEquals(700L, sizes.sizes.value[instance.id]?.bytes, "an operation that rewrote files invalidates the measured size")
    }

    private fun TestScope.sizes() = InstanceSizeService(
        dataDir = dataDir,
        scope = this,
        ioDispatcher = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun `other work on the instance refuses an operation`() = runTest {
        val work = InstanceWorkMarks()
        val release = CompletableDeferred<Unit>()
        val install = launch { work.during(instance.id, InstanceWork.ContentInstall) { release.await() } }
        advanceUntilIdle()
        val service = service(work)

        val started = service.start(instance, PackOperationKind.Update) { OperationStatus.Done("6") }

        assertFalse(started, "an update under an install plans against files that are about to change")
        assertEquals(
            OperationStatus.Refused(InstanceWork.ContentInstall),
            service.operations.value[instance.id]?.status,
            "the button that asked says why nothing happened",
        )
        assertFalse(service.operations.value[instance.id]?.isRunning ?: true)
        release.complete(Unit)
        install.join()
    }

    @Test
    fun `the instance is marked when the operation is accepted, not when its job first runs`() = runTest {
        val work = InstanceWorkMarks()
        val service = service(work)

        service.start(instance, PackOperationKind.Repair) { OperationStatus.Repaired(1, 0) }

        assertEquals(InstanceWork.Repair, work.workOn(instance.id), "nothing may start between the answer and the mark")
        advanceUntilIdle()
        assertNull(work.workOn(instance.id))
    }

    private fun TestScope.service(work: InstanceWorkRegistry = InstanceWorkMarks()) =
        PackOperationService(scope = this, sizes = sizes(), work = work)
}
