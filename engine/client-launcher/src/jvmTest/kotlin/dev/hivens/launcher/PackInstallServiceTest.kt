package dev.hivens.launcher

import dev.hivens.core.api.catalogue.CataloguePack
import dev.hivens.core.api.catalogue.CataloguePackVersion
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.api.loader.LoaderRefused
import dev.hivens.transfer.Digest
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.KeptDownloads
import dev.hivens.transfer.of
import dev.hivens.launcher.sources.EngineSources
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PackInstallServiceTest {

    private lateinit var sandbox: Path

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        if (::sandbox.isInitialized) {
            val _ = runCatching { sandbox.deleteRecursively() }
        }
    }

    private val pack = CataloguePack(
        origin = EngineSources.Mirror, id = "Industrial", title = "Industrial", tagline = "",
    )
    private val version = CataloguePackVersion(id = "2026.05.23", name = "May", versionNumber = "2026.05.23")

    private fun instance(id: String) = PackInstance(
        id = id,
        packRef = PackReference(EngineSources.Mirror, "Industrial", "2026.05.23"),
        displayName = "Industrial",
        instanceDirName = "Industrial-$id",
        createdAtEpoch = 1_700_000_000L,
        runtime = InstanceRuntime(),
    )

    @Test
    fun `success path lands in Succeeded carrying the instance id`() = runTest {
        val service = PackInstallService(
            runInstall = { _, _, _, progress ->
                progress(1, 2, "mods/a.jar")
                instance("inst-1")
            },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()

        val phase = service.installs.value[key]?.phase
        assertIs<InstallPhase.Succeeded>(phase)
        assertEquals("inst-1", phase.instanceId)
    }

    @Test
    fun `failure path lands in Failed carrying the message`() = runTest {
        val service = PackInstallService(
            runInstall = { _, _, _, _ -> throw IOException("boom") },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()

        val phase = service.installs.value[key]?.phase
        assertIs<InstallPhase.Failed>(phase)
        assertEquals("boom", phase.message)
    }

    @Test
    fun `a loader the device cannot install is named, however deep the refusal lies`() = runTest {
        val service = PackInstallService(
            runInstall = { _, _, _, _ -> throw IOException("runtime", LoaderRefused("neoforge", "1.21.1")) },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()

        assertEquals(InstallPhase.Failed("runtime", refusedLoader = "neoforge"), service.installs.value[key]?.phase)
    }

    @Test
    fun `progress that comes in after the job is over changes nothing`() = runTest {
        lateinit var late: (Int, Int, String) -> Unit
        val service = PackInstallService(
            runInstall = { _, _, _, progress ->
                late = progress
                progress(1, 2, "mods/a.jar")
                throw IOException("boom")
            },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()
        late(2, 2, "mods/b.jar")

        assertEquals(InstallPhase.Failed("boom"), service.installs.value[key]?.phase)
    }

    @Test
    fun `cancelling an install that is already over says there was nothing to stop`() = runTest {
        val service = PackInstallService(runInstall = { _, _, _, _ -> throw IOException("boom") }, scope = this)

        val key = service.start(pack, version)
        advanceUntilIdle()

        assertFalse(service.cancel(key), "a job that failed is not running to be stopped")
        assertEquals(InstallPhase.Failed("boom"), service.installs.value[key]?.phase)
    }

    @Test
    fun `starting the same pack-version twice while running does not launch twice`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val launches = AtomicInteger(0)
        val service = PackInstallService(
            runInstall = { _, _, _, _ ->
                launches.incrementAndGet()
                gate.await()
                instance("inst-1")
            },
            scope = this,
        )

        val first = service.start(pack, version)
        val second = service.start(pack, version)
        advanceUntilIdle()

        assertEquals(first, second, "same (pack, version) returns the same key")
        assertEquals(1, launches.get(), "the running install is not started a second time")

        gate.complete(Unit)
        advanceUntilIdle()
        assertIs<InstallPhase.Succeeded>(service.installs.value[first]?.phase)
    }

    @Test
    fun `cancel removes the reserved partial dir and marks Cancelled`() = runTest {
        sandbox = Files.createTempDirectory("pack-install-test")
        val partial = sandbox.resolve("instances").resolve("Industrial-partial")
        val service = PackInstallService(
            // Reserved first and made second, the order every installer keeps.
            runInstall = { _, _, onReserveDir, _ ->
                onReserveDir(partial)
                Files.createDirectories(partial)
                awaitCancellation()
            },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()
        assertTrue(Files.isDirectory(partial), "runner reserved and created the partial dir")

        assertTrue(service.cancel(key), "the install is still running")
        advanceUntilIdle()

        assertFalse(Files.exists(partial), "cancel deletes the reserved partial dir")
        assertIs<InstallPhase.Cancelled>(service.installs.value[key]?.phase)
    }

    @Test
    fun `dismiss evicts a terminal snapshot`() = runTest {
        val service = PackInstallService(
            runInstall = { _, _, _, _ -> instance("inst-1") },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()
        assertIs<InstallPhase.Succeeded>(service.installs.value[key]?.phase)

        service.dismiss(key)
        assertNull(service.installs.value[key], "dismiss removes the snapshot")
    }

    /** Each retry of a mistyped Minecraft version used to leave another unregistered directory. */
    @Test
    fun `a failed job removes the directory it reserved`() = runTest {
        sandbox = Files.createTempDirectory("pack-install-test")
        val partial = sandbox.resolve("instances").resolve("Industrial-failed")
        val service = PackInstallService(
            runInstall = { _, _, onReserveDir, _ ->
                onReserveDir(partial)
                Files.createDirectories(partial.resolve("mods"))
                throw IOException("Minecraft version 1.20.9 not found")
            },
            scope = this,
        )

        val key = service.start(pack, version)
        advanceUntilIdle()

        assertIs<InstallPhase.Failed>(service.installs.value[key]?.phase)
        assertFalse(Files.exists(partial), "the half-made instance is gone")
    }

    /** Runs one install that downloads into its directory and ends as [ending] says, and answers what was kept. */
    private suspend fun TestScope.keptAfter(ending: suspend () -> Unit): List<String> {
        sandbox = Files.createTempDirectory("pack-install-test")
        val store = sandbox.resolve("kept")
        val kept = KeptDownloads(store)
        val dir = sandbox.resolve("instances").resolve("Industrial-partial")
        val bytes = "mod".toByteArray()
        val service = PackInstallService(
            runInstall = { _, _, onReserveDir, _ ->
                onReserveDir(dir)
                val mod = dir.resolve("mods").resolve("mod.jar")
                kept.claim(mod, Digest(DigestAlgorithm.SHA1, DigestAlgorithm.SHA1.of(bytes)))
                Files.createDirectories(mod.parent)
                Files.write(mod, bytes)
                ending()
                instance("inst-1")
            },
            scope = this,
            kept = kept,
        )
        val key = service.start(pack, version)
        advanceUntilIdle()
        // Stops the one that waits, and finds nothing to stop in the ones that already ended.
        service.cancel(key)
        advanceUntilIdle()
        assertEquals(service.installs.value[key]?.phase is InstallPhase.Succeeded, Files.exists(dir), "only a finished install leaves its directory")
        return if (Files.isDirectory(store)) Files.list(store).use { all -> all.map { it.fileName.toString() }.toList() } else emptyList()
    }

    @Test
    fun `what a failed install downloaded is kept as its directory goes`() = runTest {
        assertEquals(1, keptAfter { throw IOException("a file would not come") }.size)
    }

    @Test
    fun `what a cancelled install downloaded is kept as its directory goes`() = runTest {
        assertEquals(1, keptAfter { awaitCancellation() }.size)
    }

    @Test
    fun `an install that finished keeps what it downloaded to itself`() = runTest {
        assertEquals(emptyList(), keptAfter { })
        assertTrue(Files.exists(sandbox.resolve("instances/Industrial-partial/mods/mod.jar")))
    }

    /**
     * Two packs whose names reduced to the same directory: the second install
     * reserved the first's, and cancelling it deleted the first pack, worlds and all.
     */
    @Test
    fun `a directory that was already there when reserved is never cleaned up`() = runTest {
        sandbox = Files.createTempDirectory("pack-install-test")
        val existing = Files.createDirectories(sandbox.resolve("instances").resolve("Industrial-other"))
        Files.writeString(Files.createDirectories(existing.resolve("saves/world")).resolve("level.dat"), "WORLD")
        val service = PackInstallService(
            runInstall = { _, _, onReserveDir, _ ->
                onReserveDir(existing)
                throw IOException("boom")
            },
            scope = this,
        )

        service.start(pack, version)
        advanceUntilIdle()

        assertTrue(Files.exists(existing.resolve("saves/world/level.dat")), "another pack's world survives")
    }
}
