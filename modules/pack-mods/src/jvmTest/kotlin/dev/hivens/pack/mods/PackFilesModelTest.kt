package dev.hivens.pack.mods

import dev.hivens.activity.api.ActivityPhase
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.launch.InstanceWorkMarks
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.mods.api.FileOwner
import dev.hivens.pack.mods.api.FileRef
import dev.hivens.pack.mods.api.FileWarning
import dev.hivens.pack.mods.api.OptionalChoices
import dev.hivens.pack.mods.api.PackFilesView
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.BuildReader
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.ContentToggle
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.RunningPackSource
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.test.testTransferEngine
import dev.hivens.http.HttpClientProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** A pack's files on a real folder: whose they are, what is done to them, and that nothing is read for nobody. */
class PackFilesModelTest {
    private val dataDir: Path = Files.createTempDirectory("pack-files")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val told = MutableStateFlow(PackFilesView())

    @AfterTest
    fun tearDown() {
        scope.cancel()
        dataDir.toFile().deleteRecursively()
    }

    private fun pack(origin: PackOrigin = PackOrigin.Local) = PackInstance(
        id = "p", packRef = PackReference(origin, "p", "1"), displayName = "P", instanceDirName = "p", createdAtEpoch = 0L,
        cachedManifest = CachedManifestSnapshot(minecraftVersion = "1.21.1", loaderName = "fabric", loaderVersion = "0.16.10", javaMajor = 21),
    )

    private val mods: Path get() = Files.createDirectories(dataDir.resolve("instances").resolve("p").resolve("mods"))

    private fun mod(id: String, needs: String? = null, file: String = "$id.jar") {
        val depends = needs?.let { ""","depends":{"$it":"*"}""" }.orEmpty()
        ZipOutputStream(Files.newOutputStream(mods.resolve(file))).use { zip ->
            zip.putNextEntry(ZipEntry("fabric.mod.json"))
            zip.write("""{"schemaVersion":1,"id":"$id","version":"1.0","name":"$id"$depends}""".toByteArray())
            zip.closeEntry()
        }
    }

    /** The choice of optional mods as it was asked for, answered when a test says so. */
    private class Choices(val answer: Boolean = true) : OptionalChoices {
        val asked = mutableListOf<List<ContentToggle>>()
        override fun choose(pack: PackInstance, contents: BuildContents, toggles: List<ContentToggle>): Deferred<Boolean> =
            CompletableDeferred(answer).also { synchronized(asked) { asked += toggles } }
    }

    private fun model(pack: PackInstance = pack(), work: SourcePackWork? = null, choices: Choices = Choices()): PackFilesModel {
        val updater = InstanceContentUpdater(testTransferEngine(HttpClientProvider { error("no network here") }), InstanceContentManager(), scope, InstanceWorkMarks())
        val tools = PackFilesTools(
            dataDir = dataDir, scanner = InstanceContentScanner(), manager = InstanceContentManager(), updater = updater, optional = choices,
            running = object : RunningPackSource {
                override val runningPackInstanceId: StateFlow<String?> = MutableStateFlow(null)
            },
            workOf = { work }, icons = { null }, projectsOf = { null },
            modsOf = { _, _ -> LoaderMods(listOf("fabric"), listOf("fabric"), setOf("fabricloader")) },
        )
        return PackFilesModel(pack, tools, scope) { told.value = it }
    }

    private fun await(what: String, until: (PackFilesView) -> Boolean): PackFilesView = runBlocking {
        try {
            withTimeout(10.seconds) { told.first(until) }
        } catch (e: Exception) {
            throw AssertionError("$what never came: last was ${told.value}", e)
        }
    }

    private fun PackFilesView.named(name: String) = files.orEmpty().first { it.ref.name == name }
    private fun ref(name: String) = FileRef(ProjectKind.Mod, name)

    @Test
    fun `a pack of the person's own is theirs to switch and to delete`() {
        mod("sodium"); mod("iris")
        val model = model()
        model.show("a")
        val read = await("the files") { it.files?.size == 2 }
        assertTrue(read.files.orEmpty().all { it.canSwitch && it.canDelete && it.owner == FileOwner.Person })
        assertEquals(ProjectKind.entries.toSet(), read.takes)

        model.switch(listOf(ref("sodium.jar")), on = false)
        await("the switch") { it.files?.size == 2 && !it.named("sodium.jar").on }
        assertTrue(Files.exists(mods.resolve("sodium.jar.disabled")))

        model.delete(listOf(ref("iris.jar")))
        await("the delete") { it.files?.size == 1 }
        assertFalse(Files.exists(mods.resolve("iris.jar")))
    }

    @Test
    fun `a mod says what it needs until that is there`() {
        mod("modmenu", needs = "fabric-api")
        val model = model()
        model.show("a")
        assertEquals(FileWarning.Missing("fabric-api"), await("the files") { it.files?.size == 1 }.named("modmenu.jar").warning)
        mod("fabric-api")
        assertEquals(null, await("the file put in from outside") { it.files?.size == 2 }.named("modmenu.jar").warning)
    }

    /** What a pack holds is asked by the page that shows it, and a pack nobody shows costs nothing. */
    @Test
    fun `nothing is read before the pack is shown, and no more once nobody shows it`() {
        mod("sodium")
        val model = model()
        runBlocking { delay(200) }
        assertEquals(null, told.value.files)

        model.show("a"); model.show("b")
        await("the files") { it.files?.size == 1 }
        model.hide("a")
        mod("iris")
        await("the file put in while one still looks") { it.files?.size == 2 }
        model.hide("b")
        runBlocking { delay(300) }
        mod("lithium")
        runBlocking { delay(2500) }
        assertEquals(2, told.value.files?.size)
    }

    private class Source(private val build: BuildContents) : SourcePackWork {
        override val keepsModsToTheBuild = true
        override val contents = BuildReader { _, _ -> build }
    }

    @Test
    fun `a pack held to its build leaves the person its optional mods, and keeps the choice through the pack`() {
        mod("core"); mod("shaders"); mod("stray")
        val build = BuildContents(listOf(
            BuildEntry("mods/core.jar", key = "core", sha1 = "1", size = 1),
            BuildEntry("mods/shaders.jar", key = "shaders", sha1 = "2", size = 1, optional = true),
        ))
        val choices = Choices()
        val model = model(pack(PackOrigin("Shelf")), Source(build), choices)
        model.show("a")
        val read = await("the contents") { view -> view.files?.any { it.optional } == true }
        assertTrue(read.named("core.jar").locked && read.named("stray.jar").locked)
        assertTrue(read.named("shaders.jar").let { it.canSwitch && !it.canDelete && it.owner == FileOwner.Pack })
        assertFalse(ProjectKind.Mod in read.takes)

        model.delete(listOf(ref("core.jar")))
        model.switch(listOf(ref("core.jar"), ref("shaders.jar")), on = false)
        await("the choice") { !it.named("shaders.jar").on }
        assertEquals(listOf(listOf(ContentToggle("shaders", enabled = false))), choices.asked)
        assertTrue(Files.exists(mods.resolve("core.jar")), "the pack's own is not deleted")
        assertTrue(Files.exists(mods.resolve("shaders.jar")), "the files are switched by whoever keeps the choice")
    }

    @Test
    fun `a choice that could not be written goes back and says so`() {
        mod("shaders")
        val build = BuildContents(listOf(BuildEntry("mods/shaders.jar", key = "shaders", sha1 = "2", size = 1, optional = true)))
        val model = model(pack(PackOrigin("Shelf")), Source(build), Choices(answer = false))
        model.show("a")
        await("the contents") { view -> view.files?.any { it.optional } == true }
        model.switch(listOf(ref("shaders.jar")), on = false)
        assertTrue(await("the refusal") { it.named("shaders.jar").warning == FileWarning.NotSwitched }.named("shaders.jar").on)
    }

    @Test
    fun `a batch of updates that lost a file did not succeed`() {
        fun run(done: Int, failed: List<String>, finished: Boolean) = reportOf("p", InstanceContentUpdater.Run("P", 4, done, "sodium.jar", failed, finished))
        assertEquals(ActivityPhase.Running(1, 4, "sodium.jar"), run(1, emptyList(), finished = false).phase)
        assertEquals(ActivityPhase.Failed("iris.jar"), run(4, listOf("iris.jar"), finished = true).phase)
        assertEquals(ActivityPhase.Succeeded, run(4, emptyList(), finished = true).phase)
    }
}
