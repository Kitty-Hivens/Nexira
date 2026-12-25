package dev.hivens.update.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.updateApi")) { "the build did not pass nexira.updateApi" }
        assertEquals(UpdateApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every typed key carries the id its constant names, at the app level`() {
        val pairs = listOf<Pair<String, Any>>(
            UpdateKeys.STATE_ID to UpdateKeys.State,
            UpdateKeys.CHECK_ID to UpdateKeys.Check,
            UpdateKeys.FETCH_ID to UpdateKeys.Fetch,
            UpdateKeys.RESTART_ID to UpdateKeys.Restart,
            UpdateKeys.DETAILS_ID to UpdateKeys.ShowDetails,
            UpdateKeys.DETAILS_ASKED_ID to UpdateKeys.DetailsAsked,
            UpdateKeys.ORIGIN_ID to UpdateKeys.Origin,
        )
        pairs.forEach { (id, key) ->
            val (keyId, level) = when (key) {
                is SourceKey<*> -> key.id to key.level
                is CommandKey<*> -> key.id to key.level
                else -> error("not a key: $key")
            }
            assertEquals(id, keyId)
            assertEquals(ScopeLevel.App, level, id)
        }
        assertEquals(pairs.size, pairs.map { it.first }.toSet().size, "two keys share an id")
    }
}
