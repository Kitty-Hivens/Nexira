package dev.hivens.launcher.instance

import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.BuildFile
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.pack.content.ContentKind
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a build goes, by what its source says it is and by what the pack runs. */
class BuildPlacementTest {

    private fun into(kind: ContentKind) = Placement.Into(kind)
    private fun refused(reason: PlacementRefusal) = Placement.Refused(reason)

    private fun build(vararg content: BuildContent, loaders: List<String> = emptyList()) = ProjectBuild(
        id = "b", name = "b", versionNumber = "1", versionType = "release", gameVersions = listOf("1.21.1"), loaders = loaders,
        datePublished = "2026-01-01T00:00:00Z", files = listOf(BuildFile("b.jar", 1, primary = true, url = "https://cdn.test/b", sha1 = "ab")),
        projectId = "p", content = content.toSet(),
    )

    @Test
    fun `a mod for the pack's loader is a mod`() {
        assertEquals(into(ContentKind.Mod), build(BuildContent.Mod, loaders = listOf("neoforge")).placementIn(listOf("neoforge")))
        assertEquals(into(ContentKind.Mod), build(BuildContent.Mod, loaders = listOf("fabric", "quilt")).placementIn(listOf("fabric")))
    }

    @Test
    fun `a mod that is also a data pack is a mod where its loader runs`() {
        val hybrid = build(BuildContent.Mod, BuildContent.DataPack, loaders = listOf("datapack", "fabric"))
        assertEquals(into(ContentKind.Mod), hybrid.placementIn(listOf("fabric")))
        assertEquals(refused(PlacementRefusal.WrongLoader), hybrid.placementIn(listOf("neoforge")))
    }

    @Test
    fun `resource and shader packs go to their folders whatever the pack runs`() {
        for (runs in listOf(listOf("neoforge"), listOf("unheard", "fabric"), emptyList())) {
            assertEquals(into(ContentKind.ResourcePack), build(BuildContent.ResourcePack).placementIn(runs))
            assertEquals(into(ContentKind.ShaderPack), build(BuildContent.ShaderPack).placementIn(runs))
        }
    }

    @Test
    fun `what has no place says why`() {
        val fabric = build(BuildContent.Mod, loaders = listOf("fabric"))
        assertEquals(refused(PlacementRefusal.WrongLoader), fabric.placementIn(listOf("neoforge")))
        assertEquals(refused(PlacementRefusal.WrongLoader), fabric.placementIn(emptyList()))
        assertEquals(refused(PlacementRefusal.Datapack), build(BuildContent.DataPack).placementIn(listOf("neoforge")))
        assertEquals(refused(PlacementRefusal.Plugin), build(BuildContent.Plugin).placementIn(listOf("neoforge")))
        assertEquals(refused(PlacementRefusal.Unknown), build().placementIn(listOf("neoforge")))
    }

    /** A source may list a modpack under the loaders its pack runs, and read by those a Fabric modpack is a Fabric mod. */
    @Test
    fun `a modpack listed under its pack's loaders is still a modpack`() {
        val modpack = build(BuildContent.Modpack, loaders = listOf("fabric"))
        assertEquals(refused(PlacementRefusal.Modpack), modpack.placementIn(listOf("fabric")))
        assertEquals(null, chooseBuild(listOf(modpack), "1.21.1", listOf("fabric")), "nothing a pack could take")
    }
}
