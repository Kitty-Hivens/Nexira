package dev.hivens.pack.page.settings

import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackBuild
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import kotlin.test.Test
import kotlin.test.assertEquals

class BuildFactsTest {
    private val pack = PackInstance(
        id = "i",
        packRef = PackReference(EngineSources.Mirror, "create", "B"),
        displayName = "Create",
        instanceDirName = "create",
        createdAtEpoch = 0L,
        pinnedPackVersion = "B",
    )

    /** A curator puts the latest back to an older build, and the newest stays in the listing above it. */
    @Test
    fun `the latest build is the one the source serves, not the newest it lists`() {
        val facts = buildFactsOf(listOf(PackBuild("C"), PackBuild("B", servedAsLatest = true), PackBuild("A")), pack)
        assertEquals("B", facts.latest?.versionNumber)
        assertEquals("B", facts.installed?.versionNumber)
    }

    @Test
    fun `of two builds of one number the installed one is the one for the pack's loader`() {
        val forge = PackBuild("B", versionType = "alpha", id = "forge", minecraftVersion = "1.20.1", loaderName = "forge")
        val fabric = PackBuild("B", versionType = "release", id = "fabric", minecraftVersion = "1.20.1", loaderName = "fabric")
        val facts = buildFactsOf(listOf(forge, fabric), pack.copy(cachedManifest = CachedManifestSnapshot("1.20.1", "fabric", "0.16", 17)))
        assertEquals("fabric", facts.installed?.id)
        assertEquals(VersionChannel.Release, facts.installedChannel)
    }
}
