package dev.hivens.packs.api

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Who a pack needs is on every record there is, written by launchers that knew two needs by name. */
class SignInNeedTest {

    private val written = mapOf(
        SignInNeed(SignInNeed.SMARTYCRAFT, "hitech") to """{"type":"hivens.core.data.PackAuthRequirement.SmartyCraft","serverId":"hitech"}""",
        SignInNeed.LICENCE to """{"type":"hivens.core.data.PackAuthRequirement.Microsoft"}""",
        SignInNeed("elyby") to """{"provider":"elyby"}""",
        SignInNeed("elyby", "one") to """{"provider":"elyby","server":"one"}""",
    )

    @Test
    fun `the two old needs are read and written as they were, and any other by its provider`() {
        listOf(Json, Json { encodeDefaults = true; ignoreUnknownKeys = true }).forEach { json ->
            written.forEach { (need, text) ->
                assertEquals(text, json.encodeToString(SignInNeed.serializer(), need))
                assertEquals(need, json.decodeFromString(SignInNeed.serializer(), text))
            }
        }
    }

    @Test
    fun `a need that names no provider is not read as one`() {
        assertFailsWith<SerializationException> { Json.decodeFromString(SignInNeed.serializer(), """{"type":"somebody"}""") }
    }
}
