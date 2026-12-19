package dev.hivens.wardrobe.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlin.test.Test
import kotlin.test.assertEquals

class WardrobeApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.wardrobeApi")) { "the build did not pass nexira.wardrobeApi" }
        assertEquals(WardrobeApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every typed key carries the id its constant names, at the app level`() {
        val pairs = listOf<Pair<String, Any>>(
            WardrobeKeys.WARDROBE_ID to WardrobeKeys.Wardrobe,
            WardrobeKeys.WEARING_ID to WardrobeKeys.Wearing,
            WardrobeKeys.ADDED_ID to WardrobeKeys.Added,
            WardrobeKeys.PLAYERS_ID to WardrobeKeys.Players,
            WardrobeKeys.WEAR_ID to WardrobeKeys.Wear,
            WardrobeKeys.ADD_ID to WardrobeKeys.Add,
            WardrobeKeys.RENAME_ID to WardrobeKeys.Rename,
            WardrobeKeys.REMOVE_ID to WardrobeKeys.Remove,
            WardrobeKeys.ASK_PLAYER_ID to WardrobeKeys.AskPlayer,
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
