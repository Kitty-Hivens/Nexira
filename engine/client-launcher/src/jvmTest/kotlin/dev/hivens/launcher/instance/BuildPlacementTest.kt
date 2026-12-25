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
        assertEquals(into(ContentKind.Mod), build(BuildContent.Mod, loaders = listOf("neoforge")).placementIn("neoforge", "1.21.1"))
        assertEquals(into(ContentKind.Mod), build(BuildContent.Mod, loaders = listOf("fabric", "quilt")).placementIn("fabric", "1.21.1"))
    }

    @Test
    fun `a mod that is also a data pack is a mod where its loader runs`() {
        val hybrid = build(BuildContent.Mod, BuildContent.DataPack, loaders = listOf("datapack", "fabric"))
        assertEquals(into(ContentKind.Mod), hybrid.placementIn("fabric", "1.21.1"))
        assertEquals(refused(PlacementRefusal.WrongLoader), hybrid.placementIn("neoforge", "1.21.1"))
    }

    @Test
    fun `resource and shader packs go to their folders whatever the pack runs`() {
        for (loader in listOf("neoforge", "fabric", "")) {
            assertEquals(into(ContentKind.ResourcePack), build(BuildContent.ResourcePack).placementIn(loader, "1.21.1"))
            assertEquals(into(ContentKind.ShaderPack), build(BuildContent.ShaderPack).placementIn(loader, "1.21.1"))
        }
    }

    @Test
    fun `what has no place says why`() {
        val fabric = build(BuildContent.Mod, loaders = listOf("fabric"))
        assertEquals(refused(PlacementRefusal.WrongLoader), fabric.placementIn("neoforge", "1.21.1"))
        assertEquals(refused(PlacementRefusal.WrongLoader), fabric.placementIn("", "1.21.1"))
        assertEquals(refused(PlacementRefusal.Datapack), build(BuildContent.DataPack).placementIn("neoforge", "1.21.1"))
        assertEquals(refused(PlacementRefusal.Plugin), build(BuildContent.Plugin).placementIn("neoforge", "1.21.1"))
        assertEquals(refused(PlacementRefusal.Unknown), build().placementIn("neoforge", "1.21.1"))
    }

    /** A source may list a modpack under the loaders its pack runs, and read by those a Fabric modpack is a Fabric mod. */
    @Test
    fun `a modpack listed under its pack's loaders is still a modpack`() {
        val modpack = build(BuildContent.Modpack, loaders = listOf("fabric"))
        assertEquals(refused(PlacementRefusal.Modpack), modpack.placementIn("fabric", "1.21.1"))
        assertEquals(null, chooseBuild(listOf(modpack), "1.21.1", "fabric"), "nothing a pack could take")
    }

    @Test
    fun `the loaders a pack takes mods for`() {
        assertEquals(listOf("quilt", "fabric"), acceptedLoaders("quilt", "1.21.1"))
        assertEquals(listOf("neoforge", "forge"), acceptedLoaders("neoforge", "1.20.1"))
        assertEquals(listOf("neoforge"), acceptedLoaders("neoforge", "1.20.2"))
        assertEquals(listOf("forge"), acceptedLoaders("cleanroom", "1.12.2"))
        assertEquals(listOf("forge"), acceptedLoaders("lwjgl3ify", "1.12.2"))
        assertEquals(listOf("legacy-fabric"), acceptedLoaders("Legacy-Fabric", "1.8.9"))
        assertEquals(emptyList(), acceptedLoaders("vanilla", "1.21.1"))
        assertEquals(emptyList(), acceptedLoaders("", "1.21.1"))
    }
}
