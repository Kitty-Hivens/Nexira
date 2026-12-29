package dev.hivens.packs.update

import dev.hivens.packs.api.PackUpdateSettings
import dev.hivens.packs.api.RuntimeChangePolicy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** The two choices the launcher's one settings file kept, taken over by the packs' own domain and written back. */
class PackSettingsDomainTest {

    private fun legacy(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `a file that holds neither choice hands over nothing`() {
        assertNull(PackSettingsDomain.imported(legacy("""{"locale":"de"}"""), current = null))
    }

    @Test
    fun `the choices are taken as the file holds them`() {
        val taken = PackSettingsDomain.imported(legacy("""{"autoUpdatePacks":false,"amberUpdatePolicy":"Hold"}"""), current = null)
        assertEquals(PackUpdateSettings(auto = false, runtimeChange = RuntimeChangePolicy.Hold), taken)
    }

    @Test
    fun `a value this build does not know keeps the one it had`() {
        val had = PackUpdateSettings(auto = false, runtimeChange = RuntimeChangePolicy.SnapshotThenApply)
        val taken = PackSettingsDomain.imported(legacy("""{"autoUpdatePacks":true,"amberUpdatePolicy":"Gamble"}"""), current = had)
        assertEquals(had.copy(auto = true), taken)
    }

    @Test
    fun `the retired experimental switch left off keeps the pass off`() {
        assertEquals(false, PackSettingsDomain.imported(legacy("""{"experimentalFeaturesEnabled":false,"autoUpdatePacks":true}"""), current = null)?.auto)
        assertEquals(false, PackSettingsDomain.imported(legacy("""{"experimentalFeaturesEnabled":false}"""), current = null)?.auto)
    }

    /** The host asks for a value again only where a mirrored field differs, and an older build changes nothing but the switch. */
    @Test
    fun `an older build that switches the experimental switch off changes a mirrored field, and the pass goes off`() {
        val had = PackUpdateSettings(auto = true, runtimeChange = RuntimeChangePolicy.Hold)
        val mirrored = PackSettingsDomain.mirrored(had)
        val older = JsonObject(mirrored + legacy("""{"experimentalFeaturesEnabled":false}"""))
        assertNotEquals(mirrored["experimentalFeaturesEnabled"], older["experimentalFeaturesEnabled"])
        assertEquals(had.copy(auto = false), PackSettingsDomain.imported(older, current = had))
    }

    @Test
    fun `what the domain writes back is what it reads`() {
        RuntimeChangePolicy.entries.forEach { policy ->
            val settings = PackUpdateSettings(auto = false, runtimeChange = policy)
            assertEquals(settings, PackSettingsDomain.imported(JsonObject(PackSettingsDomain.mirrored(settings)), current = null))
        }
    }
}
