package dev.hivens.catalogue.kit

import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.launch.api.loader.LoaderChoice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a pack made for a project can be: what the project is published for, among what the modules of this build bring. */
class NewPackChoicesTest {
    private fun build(vararg loaders: String, on: List<String>) =
        ProjectBuild(id = "v", name = "", versionNumber = "", versionType = "release", gameVersions = on, loaders = loaders.toList(), datePublished = "")

    /** Forge and Fabric for any version, Legacy Fabric for the old ones alone, and one that wants its build named. */
    private fun brought(mcVersion: String): List<LoaderChoice> = listOfNotNull(
        LoaderChoice("forge", "Forge", "nexira.loader.forge"),
        LoaderChoice("fabric", "Fabric", "nexira.loader.fabric").takeIf { mcVersion != "1.8.9" },
        LoaderChoice("legacy-fabric", "Legacy Fabric", "nexira.loader.fabric").takeIf { mcVersion == "1.8.9" },
        LoaderChoice("cleanroom", "Cleanroom", "nexira.loader.cleanroom", needsVersion = true),
    )

    private fun choices(vararg builds: ProjectBuild) = NewPackChoices(builds.toList(), ::brought)

    @Test
    fun `a loader the modules bring is offered whatever it is, and one they do not bring is not`() {
        val offered = choices(build("neoforge", "fabric", on = listOf("1.21.1")), build("legacy-fabric", "forge", on = listOf("1.8.9")))
        assertEquals(listOf("forge", "fabric", "legacy-fabric"), offered.loaders.map { it?.loader })
        assertEquals("fabric", offered.first, "it opens on what the newest build is for")
    }

    @Test
    fun `a loader is offered with the versions both it and the project have`() {
        val offered = choices(build("legacy-fabric", "forge", on = listOf("1.21.1", "1.8.9", "1.8.9-pre1")))
        assertEquals(listOf("1.8.9"), offered.versions("legacy-fabric", all = true))
        assertEquals(listOf("1.21.1", "1.8.9"), offered.versions("forge", all = false))
    }

    @Test
    fun `one that wants its build named is left out, and with nothing else there is no new pack`() {
        assertEquals(emptyList(), choices(build("cleanroom", on = listOf("1.12.2"))).loaders)
        assertEquals(emptyList(), choices(build("iris", on = listOf("1.21.1"))).loaders)
    }

    @Test
    fun `a resource pack goes into a pack with no loader`() {
        val offered = choices(build("minecraft", on = listOf("1.21.1")))
        assertEquals(listOf(null), offered.loaders)
        assertNull(offered.first)
        assertEquals(listOf("1.21.1"), offered.versions(null, all = false))
    }
}
