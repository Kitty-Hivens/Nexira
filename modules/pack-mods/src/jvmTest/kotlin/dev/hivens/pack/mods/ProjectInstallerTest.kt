package dev.hivens.pack.mods

import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SkipReason
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.mods.api.LeftOutProject
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProjectInstallerTest {
    private val instances: Path = Files.createTempDirectory("pack-targets")

    @AfterTest
    fun tearDown() = instances.toFile().deleteRecursively().let { }

    private fun at(origin: PackOrigin, keepsMods: Boolean, runs: List<String>) = ContentDestination.Pack.of(
        PackInstance(
            id = "p", packRef = PackReference(origin, "p"), displayName = "P", instanceDirName = "p", createdAtEpoch = 0L,
            cachedManifest = CachedManifestSnapshot(minecraftVersion = "1.21.1", loaderName = "neoforge", loaderVersion = "21.1.200", javaMajor = 21),
        ),
        instances, { keepsMods },
    ) { _, _ -> runs }

    @Test
    fun `a pack whose source keeps its mods takes none and a pack with no loader runs none`() {
        assertEquals(listOf(ProjectKind.ResourcePack, ProjectKind.ShaderPack), kindsFor(at(PackOrigin("Any"), keepsMods = true, listOf("neoforge"))))
        assertEquals(ProjectKind.entries, kindsFor(at(PackOrigin.Local, keepsMods = false, listOf("neoforge"))))
        assertFalse(ProjectKind.Mod in kindsFor(at(PackOrigin.Local, keepsMods = false, emptyList())))
        assertEquals(emptyList(), kindsFor(at(PackOrigin("Any"), keepsMods = false, listOf("neoforge"))), "a tracked pack with no record of its files takes nothing")
    }

    @Test
    fun `a stamp moves when a file is put in and not when nothing is`() {
        val before = contentStampOf(instances)
        assertEquals(before, contentStampOf(instances))
        Files.writeString(Files.createDirectories(instances.resolve("mods")).resolve("a.jar"), "a")
        assertNotEquals(before, contentStampOf(instances))
    }

    @Test
    fun `an install tells why the build asked for is not in, and names what was left out`() {
        val busy = ModInstaller.Outcome(refusal = ContentInstaller.Refusal.GameRunning).toView("head")
        assertEquals(InstallProblem.Refused(InstallRefusal.GameRunning), busy.problem)

        val owned = ContentInstaller.Skip.NotAllowed("head", ContentKind.Mod)
        val refused = ModInstaller.Outcome(skips = listOf(owned), headLeftOut = owned).toView("head")
        assertEquals(InstallProblem.LeftOut(SkipReason.NotAllowed), refused.problem)
        assertEquals(listOf(LeftOutProject("head", SkipReason.NotAllowed)), refused.leftOut)

        assertEquals(InstallProblem.NotLanded, ModInstaller.Outcome().toView("head").problem)

        val landed = ModInstaller.Outcome(
            installed = listOf("head.jar"), missing = listOf("lib"),
            skips = listOf(ContentInstaller.Skip.Present("api"), ContentInstaller.Skip.NoBuild("lib")),
        ).toView("head")
        assertTrue(landed.landed)
        assertEquals(listOf("lib"), landed.missing)
        assertEquals(listOf(LeftOutProject("lib", SkipReason.NoBuild)), landed.leftOut, "what the pack already had is not named")
    }
}
