package dev.hivens.core.smrt

import dev.hivens.core.api.dto.smrt.SmrtAssetEntry
import dev.hivens.core.api.dto.smrt.SmrtDisplay
import dev.hivens.core.api.dto.smrt.SmrtJava
import dev.hivens.core.api.dto.smrt.SmrtLoader
import dev.hivens.core.api.dto.smrt.SmrtMinecraft
import dev.hivens.core.api.dto.smrt.SmrtModEntry
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtRequirement
import dev.hivens.core.api.dto.smrt.SmrtSource
import dev.hivens.packs.api.ContentToggle
import dev.hivens.packs.api.EntryProject
import dev.hivens.packs.api.switches
import dev.hivens.packs.api.toggles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The mirror's manifest as the contents every source describes a build with. */
class MirrorContentsTest {
    private fun source(project: String?, name: String) =
        if (project != null) SmrtSource.Modrinth(project, "$project-v1") else SmrtSource.SmrtStatic("https://example.invalid/$name")

    private fun mod(name: String, project: String? = null, slug: String? = null, required: Boolean = false, display: SmrtDisplay? = null) =
        SmrtModEntry(name, "x", 1, required, slug = slug, source = source(project, name), display = display)

    private fun asset(dest: String, project: String? = null, required: Boolean = false) = SmrtAssetEntry(dest, "x", 1, required, source = source(project, dest))

    private fun manifest(mods: List<SmrtModEntry> = emptyList(), assets: List<SmrtAssetEntry> = emptyList()) = SmrtPackManifest(
        schemaVersion = 2, packId = "p", packVersion = "1", generatedAt = "now",
        minecraft = SmrtMinecraft("1.20.1"), loader = SmrtLoader("fabric", "0.16"), java = SmrtJava(21), mods = mods, assets = assets,
    )

    @Test
    fun `a reference by file name or by key comes to paths, every one it names, and one to nothing is dropped`() {
        val build = manifest(
            listOf(
                mod("viewer.jar", display = SmrtDisplay(
                    incompatibleWith = listOf("modrinth:SHARED", "gone.jar"),
                    requires = listOf(SmrtRequirement("lib-1.jar"), SmrtRequirement("soft.jar", optional = true)),
                )),
                mod("a-1.jar", "SHARED"), mod("b-1.jar", "SHARED"), mod("lib-1.jar", required = true), mod("soft.jar"),
            ),
        ).contents()
        val viewer = build.byPath.getValue("mods/viewer.jar")
        assertEquals(listOf("mods/a-1.jar", "mods/b-1.jar"), viewer.excludes)
        assertEquals(listOf("mods/lib-1.jar"), viewer.requires, "what it works without is no requirement")
        assertEquals(EntryProject("Modrinth", "SHARED"), build.byPath.getValue("mods/a-1.jar").project)
    }

    @Test
    fun `a choice kept by a file name or by a path is read, and written under the key`() {
        val build = manifest(listOf(mod("jei-1.jar", "JEI")), listOf(asset("resourcepacks/Faithful-1.zip", "FAITH"))).contents()
        val kept = listOf(ContentToggle("jei-1.jar", false), ContentToggle("asset:resourcepacks/Faithful-1.zip", false))
        val on = build.switches(kept)
        assertEquals(mapOf("mods/jei-1.jar" to false, "resourcepacks/Faithful-1.zip" to false), on)
        assertEquals(listOf("modrinth:JEI", "asset:modrinth:FAITH"), build.toggles(on).map { it.entryId })
    }

    @Test
    fun `two switchable resource packs of one project are two choices, and a mod of it a third`() {
        val build = manifest(listOf(mod("duo.jar", "DUO")), listOf(asset("resourcepacks/Day.zip", "DUO"), asset("resourcepacks/Night.zip", "DUO"))).contents()
        val keys = build.entries.map { it.key }
        assertEquals(3, keys.toSet().size, "$keys")
        assertNotEquals(keys[1], keys[2])
    }

    @Test
    fun `a config is placed whatever its flag says, since a game has no off for a file it reads by its path`() {
        val build = manifest(assets = listOf(asset("config/a.json"), asset("shaderpacks/b.zip"), asset("shaderpacks/c.zip", required = true))).contents()
        assertEquals(listOf("shaderpacks/b.zip"), build.optional.map { it.path })
    }

    @Test
    fun `what the build runs on is the manifest's own word, its Java included`() {
        val runs = checkNotNull(manifest().contents().runsOn)
        assertEquals(listOf("1.20.1", "fabric", "0.16"), listOf(runs.minecraftVersion, runs.loaderName, runs.loaderVersion))
        assertEquals(21, runs.declaredJava)
    }
}
