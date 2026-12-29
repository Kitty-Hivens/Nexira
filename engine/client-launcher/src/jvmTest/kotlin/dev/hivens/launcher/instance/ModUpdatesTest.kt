package dev.hivens.launcher.instance

import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.ContentRef
import dev.hivens.catalogue.api.BuildDependency
import dev.hivens.catalogue.api.BuildFile
import dev.hivens.catalogue.api.DependencyKind
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.VersionChannel
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import dev.hivens.launcher.content.ModUpdateChannel

/**
 * What counts as an update, and what the replace does to the folder.
 *
 * Both halves have a wrong answer that looks like success: an endpoint that
 * answers "the newest version matching this instance" hands a current file back
 * to itself, and a replace that deletes before it installs loses a mod whenever
 * the install is the half that fails.
 */
class ModUpdatesTest {

    @TempDir lateinit var dir: Path

    private fun version(
        number: String,
        published: String,
        sha1: String,
        fileName: String = "mod-$number.jar",
        type: String = "release",
    ) = ProjectBuild(
        id            = "v-$number",
        projectId     = "proj",
        name          = number,
        versionNumber = number,
        versionType   = type,
        gameVersions  = listOf("1.21.1"),
        loaders       = listOf("neoforge"),
        datePublished = published,
        files         = listOf(
            BuildFile(filename = fileName, size = 10, primary = true, url = "https://cdn/$fileName", sha1 = sha1),
        ),
    )

    private val ref = ContentRef(ContentKind.Mod, "mod-1.0.jar")

    // ── what the answer means ────────────────────────────────────────────────

    @Test
    fun `an answer that is the installed file is not an update`() {
        val current = version("1.0", "2026-01-01T00:00:00Z", sha1 = "aaaa")
        assertNull(
            updateFrom(ref, installedSha1 = "aaaa", installedVersion = "1.0", candidates = listOf(current)),
            "the endpoint answers with the newest MATCHING version, which for a current file is itself",
        )
    }

    @Test
    fun `a differing hash is the update, and it carries what to download`() {
        val next = version("1.1", "2026-02-01T00:00:00Z", sha1 = "bbbb", fileName = "mod-1.1.jar")
        val update = updateFrom(ref, "aaaa", "1.0", listOf(next))
        assertNotNull(update)
        update!!
        assertEquals("v-1.1", update.versionId)
        assertEquals("1.1", update.versionNumber)
        assertEquals("mod-1.1.jar", update.fileName)
        assertEquals("bbbb", update.sha1)
        assertEquals("1.0", update.installedVersion, "the row still has to say what it is moving from")
        assertEquals(ref, update.ref)
    }

    @Test
    fun `hash comparison ignores case`() {
        val current = version("1.0", "2026-01-01T00:00:00Z", sha1 = "AAAA")
        assertNull(updateFrom(ref, "aaaa", "1.0", listOf(current)))
    }

    @Test
    fun `the newest by publish date wins, whatever order they arrive in`() {
        val older = version("1.1", "2026-02-01T00:00:00Z", sha1 = "bbbb")
        val newer = version("1.2", "2026-03-01T00:00:00Z", sha1 = "cccc")
        val update = updateFrom(ref, "aaaa", "1.0", listOf(newer, older))!!
        assertEquals("1.2", update.versionNumber)
        val reordered = updateFrom(ref, "aaaa", "1.0", listOf(older, newer))!!
        assertEquals("1.2", reordered.versionNumber, "list order is not part of the API contract")
    }

    @Test
    fun `a version carrying no file is skipped rather than crashing the check`() {
        val empty = version("1.3", "2026-04-01T00:00:00Z", sha1 = "cccc").copy(files = emptyList())
        val good = version("1.1", "2026-02-01T00:00:00Z", sha1 = "bbbb")
        val update = updateFrom(ref, "aaaa", "1.0", listOf(empty, good))!!
        assertEquals("1.1", update.versionNumber, "one malformed project must not cost the others their answer")
        assertNull(updateFrom(ref, "aaaa", "1.0", listOf(empty)))
    }

    @Test
    fun `nothing offered means nothing to do`() {
        assertNull(updateFrom(ref, "aaaa", "1.0", emptyList()))
    }

    // ── an older answer is not an update ─────────────────────────────────────

    @Test
    fun `a release older than the installed beta is not an update`() {
        // Exactly the Iris case: 1.8.14-beta.1 installed, and the release channel
        // answers with 1.8.12 from a year earlier. Different hash, older build.
        val older = version("1.8.12", "2025-06-17T00:00:00Z", sha1 = "bbbb")
        assertNull(
            updateFrom(ref, "aaaa", "1.8.14-beta.1", listOf(older), installedPublishedAt = "2026-06-13T00:00:00Z"),
            "asking the release channel about a beta must not offer a rollback as an upgrade",
        )
    }

    @Test
    fun `a build published the same instant is not an update either`() {
        val same = version("1.1", "2026-02-01T00:00:00Z", sha1 = "bbbb")
        assertNull(updateFrom(ref, "aaaa", "1.1", listOf(same), installedPublishedAt = "2026-02-01T00:00:00Z"))
    }

    @Test
    fun `builds are told apart by the moment and not by the text of the date`() {
        // As text the whole second sorts above the half after it.
        val half = version("1.2", "2026-02-01T10:00:00.5Z", sha1 = "cccc")
        val whole = version("1.1", "2026-02-01T10:00:00Z", sha1 = "bbbb")

        assertEquals("1.2", updateFrom(ref, "aaaa", "1.0", listOf(whole, half))?.versionNumber)
        assertEquals("1.2", updateFrom(ref, "bbbb", "1.1", listOf(half), installedPublishedAt = whole.datePublished)?.versionNumber)
        assertTrue(isBehind(whole, half))
        assertFalse(isBehind(half, whole))
    }

    @Test
    fun `a genuinely newer build still comes through`() {
        val newer = version("1.2", "2026-03-01T00:00:00Z", sha1 = "cccc")
        val update = updateFrom(ref, "aaaa", "1.1", listOf(newer), installedPublishedAt = "2026-02-01T00:00:00Z")!!
        assertEquals("1.2", update.versionNumber)
    }

    @Test
    fun `a file the source cannot date falls back to the hash`() {
        val other = version("1.2", "2026-03-01T00:00:00Z", sha1 = "cccc")
        val update = updateFrom(ref, "aaaa", "1.1", listOf(other), installedPublishedAt = null)!!
        assertEquals("1.2", update.versionNumber, "no date to compare means the hash decides, as before")
    }

    // ── the channel follows what is installed ────────────────────────────────

    @Test
    fun `a beta on disk is asked about betas`() {
        assertEquals(ModUpdateChannel.Beta, effectiveChannel(ModUpdateChannel.Release, "beta"))
        assertEquals(ModUpdateChannel.Alpha, effectiveChannel(ModUpdateChannel.Release, "alpha"))
    }

    @Test
    fun `a release on disk keeps the instance preference`() {
        assertEquals(ModUpdateChannel.Release, effectiveChannel(ModUpdateChannel.Release, "release"))
        assertEquals(ModUpdateChannel.Release, effectiveChannel(ModUpdateChannel.Release, null))
        assertEquals(ModUpdateChannel.Beta, effectiveChannel(ModUpdateChannel.Beta, "release"))
    }

    @Test
    fun `the preference is a floor, never lowered by what is installed`() {
        assertEquals(ModUpdateChannel.Alpha, effectiveChannel(ModUpdateChannel.Alpha, "beta"))
        assertEquals(ModUpdateChannel.Alpha, effectiveChannel(ModUpdateChannel.Alpha, "release"))
    }

    // ── what an install has to drag along ────────────────────────────────────

    private fun dep(project: String?, kind: DependencyKind = DependencyKind.Required, buildId: String? = null) =
        BuildDependency(kind, projectId = project, buildId = buildId)

    private fun withDeps(vararg deps: BuildDependency) =
        version("1.0", "2026-01-01T00:00:00Z", sha1 = "aaaa").copy(dependencies = deps.toList())

    @Test
    fun `required dependencies are what gets fetched`() {
        val v = withDeps(dep("curios"), dep("patchouli"))
        val needed = requiredDependencies(v, present = emptySet())
        assertEquals(listOf("curios", "patchouli"), needed.map { it.projectId })
    }

    @Test
    fun `optional, embedded and incompatible are left alone`() {
        val v = withDeps(
            dep("curios"),
            dep("jei", DependencyKind.Optional),
            dep("fabric_api", DependencyKind.Embedded),
            dep("embeddium", DependencyKind.Incompatible),
        )
        assertEquals(listOf("curios"), requiredDependencies(v, emptySet()).map { it.projectId },
            "a suggestion is not an instruction, and an embedded jar is already inside")
    }

    @Test
    fun `a dependency already installed is not fetched again`() {
        val v = withDeps(dep("curios"), dep("patchouli"))
        val needed = requiredDependencies(v, present = setOf("curios"))
        assertEquals(listOf("patchouli"), needed.map { it.projectId },
            "whatever version is already there stays: replacing it is how Sodium went out from under Iris")
    }

    @Test
    fun `a pinned dependency survives with its build id`() {
        val v = withDeps(dep("sodium", buildId = "Pb3OXVqC"))
        val needed = requiredDependencies(v, emptySet())
        assertEquals("Pb3OXVqC", needed.single().buildId, "the author pinned a build; the installer must honour it")
    }

    @Test
    fun `a dependency naming nothing at all is dropped`() {
        val v = withDeps(dep(null))
        assertTrue(requiredDependencies(v, emptySet()).isEmpty())
    }

    // ── the channel ladder ───────────────────────────────────────────────────

    @Test
    fun `the release ladder widens one rung at a time`() {
        val (release, beta, alpha) = VersionChannel.entries
        assertEquals(listOf(setOf(release), setOf(beta), setOf(alpha)), ModUpdateChannel.Release.rungs)
        assertEquals(listOf(setOf(release, beta), setOf(alpha)), ModUpdateChannel.Beta.rungs)
        assertEquals(listOf(setOf(release, beta, alpha)), ModUpdateChannel.Alpha.rungs)
    }

    // ── the swap on disk ─────────────────────────────────────────────────────

    private fun mods(): Path = dir.resolve("mods").also { Files.createDirectories(it) }

    @Test
    fun `replacing installs the new file and retires the old one`() = runBlocking {
        val folder = mods()
        Files.writeString(folder.resolve("mod-1.0.jar"), "old")
        val scratch = Files.writeString(folder.resolve(".part"), "new")

        val ok = InstanceContentManager().replace(
            instanceDir = dir, kind = ContentKind.Mod,
            oldFileName = "mod-1.0.jar", source = scratch, newFileName = "mod-1.1.jar", enabled = true,
        )

        assertTrue(ok)
        assertFalse(Files.exists(folder.resolve("mod-1.0.jar")), "the replaced jar must not stay beside its replacement")
        assertEquals("new", Files.readString(folder.resolve("mod-1.1.jar")))
        assertFalse(Files.exists(scratch), "the scratch copy was moved, not left behind")
    }

    @Test
    fun `a new name that leaves the folder is refused and nothing is placed`() = runBlocking {
        val folder = mods()
        Files.writeString(folder.resolve("mod-1.0.jar"), "old")
        val scratch = Files.writeString(folder.resolve(".part"), "new")

        val ok = InstanceContentManager().replace(
            instanceDir = dir, kind = ContentKind.Mod,
            oldFileName = "mod-1.0.jar", source = scratch, newFileName = "../../escaped.jar", enabled = true,
        )

        assertFalse(ok)
        assertFalse(Files.exists(dir.parent.resolve("escaped.jar")))
        assertEquals("old", Files.readString(folder.resolve("mod-1.0.jar")), "the installed file is left alone")
        assertFalse(Files.exists(scratch), "the download is taken down with the refusal")
    }

    @Test
    fun `a disabled item stays disabled after an update`() = runBlocking {
        val folder = mods()
        Files.writeString(folder.resolve("mod-1.0.jar.disabled"), "old")
        val scratch = Files.writeString(folder.resolve(".part"), "new")

        InstanceContentManager().replace(
            instanceDir = dir, kind = ContentKind.Mod,
            oldFileName = "mod-1.0.jar", source = scratch, newFileName = "mod-1.1.jar", enabled = false,
        )

        assertTrue(Files.exists(folder.resolve("mod-1.1.jar.disabled")), "a mod turned off was not asked to come back on")
        assertFalse(Files.exists(folder.resolve("mod-1.1.jar")))
        assertFalse(Files.exists(folder.resolve("mod-1.0.jar.disabled")))
    }

    @Test
    fun `an update that keeps the file name still replaces its contents`() = runBlocking {
        val folder = mods()
        Files.writeString(folder.resolve("mod.jar"), "old")
        val scratch = Files.writeString(folder.resolve(".part"), "new")

        val ok = InstanceContentManager().replace(
            instanceDir = dir, kind = ContentKind.Mod,
            oldFileName = "mod.jar", source = scratch, newFileName = "mod.jar", enabled = true,
        )

        assertTrue(ok)
        assertEquals("new", Files.readString(folder.resolve("mod.jar")), "same name, new bytes -- and the delete must not run after the move")
    }

    // ── pinned dependencies ──────────────────────────────────────────────────

    @Test
    fun `only a required dependency that names a build is a pin`() {
        val deps = listOf(
            dep("a", buildId = "a-2"),
            dep("b"),
            dep("c", DependencyKind.Optional, buildId = "c-1"),
            dep(null, buildId = "d-1"),
        )
        assertEquals(listOf("a"), pinnedRequirements(deps).map { it.projectId })
    }

    @Test
    fun `an installed build is behind a pin only when it is older`() {
        val pinned = version("2.0", "2026-03-01T00:00:00Z", sha1 = "b")
        assertTrue(isBehind(version("1.0", "2026-01-01T00:00:00Z", sha1 = "a"), pinned))
        assertFalse(isBehind(version("2.0", "2026-03-01T00:00:00Z", sha1 = "b"), pinned), "the pinned build itself")
        assertFalse(isBehind(version("3.0", "2026-05-01T00:00:00Z", sha1 = "c"), pinned), "newer stays, stepping back would break whatever needed it")
    }

    @Test
    fun `an update and a picked build carry when they were published`() {
        val newer = version("2.0", "2026-03-01T00:00:00Z", sha1 = "bbbb")
        assertEquals("2026-03-01T00:00:00Z", updateFrom(ref, "aaaa", "1.0", listOf(newer))?.datePublished)
        assertEquals("2026-03-01T00:00:00Z", newer.swapFor(ref, "1.0")?.datePublished)
    }
}
