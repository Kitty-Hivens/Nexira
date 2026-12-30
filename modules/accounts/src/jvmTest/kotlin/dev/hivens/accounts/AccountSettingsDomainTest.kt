package dev.hivens.accounts

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountSettingsDomainTest {

    private fun legacy(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `what was chosen before the move is taken over, each by itself`() {
        assertNull(AccountSettingsDomain.imported(legacy("""{"locale":"de"}"""), current = null))
        assertEquals(AccountSettings(face = "microsoft"), AccountSettingsDomain.imported(legacy("""{"preferredFaceProvider":"microsoft"}"""), current = null))
        assertEquals(AccountSettings(face = "microsoft", remember = false), AccountSettingsDomain.imported(legacy("""{"saveCredentials":false}"""), current = AccountSettings(face = "microsoft")))
    }

    @Test
    fun `an older build reads the choice made here, and one it took back is gone`() {
        for (value in listOf(AccountSettings(), AccountSettings("smartycraft", remember = false))) {
            assertEquals(value, AccountSettingsDomain.imported(JsonObject(AccountSettingsDomain.mirrored(value)), current = AccountSettings(face = "microsoft")))
        }
    }

    @Test
    fun `a choice goes with the provider it names and with no other`() {
        val chosen = AccountSettings(face = "microsoft", remember = false)
        assertEquals(AccountSettings(remember = false), chosen.releasing("microsoft"))
        assertEquals(chosen, chosen.releasing("smartycraft"))
    }
}
