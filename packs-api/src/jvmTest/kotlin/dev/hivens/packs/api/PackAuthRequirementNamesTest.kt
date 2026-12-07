package dev.hivens.packs.api

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** A pack's record written before the packages moved still reads, since each requirement keeps the name it was written under. */
class PackAuthRequirementNamesTest {

    private val json = Json

    @Test
    fun `requirements written under the old names read back`() {
        assertEquals(
            PackAuthRequirement.SmartyCraft("hitech"),
            json.decodeFromString(PackAuthRequirement.serializer(), """{"type":"hivens.core.data.PackAuthRequirement.SmartyCraft","serverId":"hitech"}"""),
        )
        assertEquals(
            PackAuthRequirement.Microsoft,
            json.decodeFromString(PackAuthRequirement.serializer(), """{"type":"hivens.core.data.PackAuthRequirement.Microsoft"}"""),
        )
        assertEquals(
            PackAuthRequirement.Both("hitech"),
            json.decodeFromString(PackAuthRequirement.serializer(), """{"type":"hivens.core.data.PackAuthRequirement.Both","serverId":"hitech"}"""),
        )
    }

    @Test
    fun `they are written under the same names`() {
        assertEquals(
            """{"type":"hivens.core.data.PackAuthRequirement.Microsoft"}""",
            json.encodeToString(PackAuthRequirement.serializer(), PackAuthRequirement.Microsoft),
        )
    }
}
