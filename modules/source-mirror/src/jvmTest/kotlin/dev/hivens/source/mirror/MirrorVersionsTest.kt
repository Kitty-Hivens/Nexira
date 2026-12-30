package dev.hivens.source.mirror

import dev.hivens.source.mirror.wire.SmrtBuildDiff
import dev.hivens.source.mirror.wire.SmrtDiffEntry
import dev.hivens.source.mirror.wire.SmrtDiffUpdate
import dev.hivens.packs.api.BuildChanges
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryChange
import kotlin.test.Test
import kotlin.test.assertEquals

/** The versions the mirror's own comparison knows, on the changes worked out from its manifests. */
class MirrorVersionsTest {
    private fun entry(path: String) = BuildEntry(path, key = path, sha1 = "x", size = 1)

    @Test
    fun `each mod gets the versions the mirror knows, and what it does not know stays without`() {
        val changes = BuildChanges(
            listOf(
                EntryChange.Updated(entry("mods/sodium-1.jar"), entry("mods/sodium-2.jar")),
                EntryChange.Updated(entry("mods/own-1.jar"), entry("mods/own-2.jar")),
                EntryChange.Added(entry("mods/iris.jar")),
                EntryChange.Removed(entry("mods/old.jar")),
                EntryChange.Added(entry("config/iris.jar")),
            ),
        ).withVersions(
            SmrtBuildDiff(
                schemaVersion = 2, packId = "p", from = "1", to = "2", contentChanged = true,
                modsUpdated = listOf(SmrtDiffUpdate("sodium-2.jar", versionFrom = "0.6.0", versionTo = "0.6.13", sha1From = "a", sha1To = "b")),
                modsAdded = listOf(SmrtDiffEntry("iris.jar", version = "1.8")), modsRemoved = listOf(SmrtDiffEntry("old.jar", version = "0.1")),
            ),
        )
        val said = changes.entries.map { listOfNotNull((it as? EntryChange.Updated)?.from?.version, it.entry.version) }
        assertEquals(listOf(listOf("0.6.0", "0.6.13"), emptyList(), listOf("1.8"), listOf("0.1"), emptyList()), said)
    }
}
