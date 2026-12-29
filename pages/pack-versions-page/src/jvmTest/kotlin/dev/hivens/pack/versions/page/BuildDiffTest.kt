package dev.hivens.pack.versions.page

import dev.hivens.catalogue.api.ProjectFile
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.packs.api.BuildChanges
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.EntryChange
import dev.hivens.packs.api.EntryProject
import dev.hivens.packs.api.PackBuild
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the page says of two builds, out of what their source answers. */
class BuildDiffTest {
    private fun entry(name: String, title: String? = null, version: String? = null) =
        BuildEntry(path = "mods/$name", key = name, sha1 = "x", size = 1, title = title, version = version)

    @Test
    fun `a change says the versions its source knows, and the files where it knows none`() {
        assertEquals("1.0 → 1.1", EntryChange.Updated(entry("a-1.jar", version = "1.0"), entry("a-2.jar", version = "1.1")).detail())
        assertEquals("1.1", EntryChange.Updated(entry("a-1.jar"), entry("a-2.jar", version = "1.1")).detail())
        assertEquals("a-1.jar → a-2.jar", EntryChange.Updated(entry("a-1.jar"), entry("a-2.jar", title = "A")).detail())
        assertEquals("a.jar", EntryChange.Updated(entry("a.jar", title = "A"), entry("a.jar", title = "A")).detail())
        assertEquals("1.1", EntryChange.Added(entry("a.jar", version = "1.1")).detail())
        assertNull(EntryChange.Removed(entry("a.jar")).detail(), "the title says it already")
    }

    @Test
    fun `the picture of a file is asked for by the project its build names, and by what the file is`() {
        assertEquals(
            ProjectFile(ProjectTypes.MOD, "x", ProjectRef("Somewhere", "7")),
            entry("a.jar").copy(project = EntryProject("Somewhere", "7")).published(),
        )
        assertEquals(ProjectFile(ProjectTypes.RESOURCE_PACK, "x"), entry("a.zip").copy(path = "resourcepacks/a.zip").published())
        assertEquals(ProjectFile(ProjectTypes.SHADER, "x"), entry("a.zip").copy(path = "shaderpacks/a.zip").published())
    }

    @Test
    fun `what the builds run on is told where it differs, and not where a source says nothing of it`() {
        val old = CachedManifestSnapshot("1.20.1", "forge", "47.2", 17)
        val new = CachedManifestSnapshot("1.21.1", "neoforge", "21.1", 17)
        assertEquals(listOf("Minecraft: 1.20.1 → 1.21.1", "forge 47.2 → neoforge 21.1"), runtimeChanges(BuildChanges(emptyList(), old, new)))
        assertEquals(emptyList(), runtimeChanges(BuildChanges(emptyList(), old, old)))
        assertEquals(emptyList(), runtimeChanges(BuildChanges(emptyList(), null, new)))
    }

    @Test
    fun `rebuild runs group only consecutive equal non-null fingerprints`() {
        fun build(v: String, fp: String?) = PackBuild(versionNumber = v, fingerprint = fp)
        val runs = groupRebuildRuns(listOf(
            build("0.1.2", "b1"), build("0.1.1", "b1"), build("0.1.0", "b1"),
            build("s8", "724a"), build("s7", "ed4a"), build("s6", "ed4a"),
            build("old1", null), build("old2", null),
        ))
        assertEquals(
            listOf(listOf("0.1.2", "0.1.1", "0.1.0"), listOf("s8"), listOf("s7", "s6"), listOf("old1"), listOf("old2")),
            runs.map { run -> run.map { it.versionNumber } },
        )
    }
}
