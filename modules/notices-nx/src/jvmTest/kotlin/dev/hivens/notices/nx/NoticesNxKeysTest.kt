@file:OptIn(HostApi::class)

package dev.hivens.notices.nx

import dev.hivens.notices.api.NoticeCall
import dev.hivens.module.api.NoServices
import dev.hivens.scope.CommandKey
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.services.HostApi
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a notice's button runs from where it stands, and the choice not to be disturbed. */
class NoticesNxKeysTest {

    private val ran = ArrayList<String>()

    /** A host with no service of its own. */
    private object Bare : LevelServicesHost {
        override val services: LevelServices = NoServices
        override fun child(level: ScopeLevel): LevelServicesHost = this
        override fun close() = Unit
    }

    @Test
    fun `a button reaches a command of its composition and one of the app, with its argument or with none`() {
        val commands = CommandRegistry().apply {
            registerFactory(CommandKey<String>("page.open", ScopeLevel.Composition)) { command { id -> ran += "page $id" } }
            register(CommandKey<Unit>("console.show", ScopeLevel.App), command { ran += "console" })
        }
        val app = LevelScope.app(SourceRegistry(), Bare, context = Dispatchers.Unconfined, commands = commands)
        val composition = app.child(ScopeLevel.Window).child(ScopeLevel.Composition)

        composition.runCall(NoticeCall("page.open", "a"))
        composition.runCall(NoticeCall("console.show"))
        composition.runCall(NoticeCall("nobody.answers", "a"))
        app.runCall(NoticeCall("page.open", "b"))

        assertEquals(listOf("page a", "console"), ran, "one nothing answers there runs nothing and throws nothing")

        ran.clear()
        val either = NoticeCall("nobody.answers", otherwise = NoticeCall("page.open", "c"))
        composition.runCall(either)
        composition.runCall(NoticeCall("console.show", otherwise = either))
        assertEquals(listOf("page c", "console"), ran, "the second is for where the first is not answered")
        app.close()
    }

    @Test
    fun `what the launcher kept before is taken over, and written there for a build from before`() {
        val kept = buildJsonObject { put("doNotDisturb", true) }
        assertEquals(NoticesNxSettings(doNotDisturb = true), NoticesNxSettingsDomain.imported(kept, null))
        assertNull(NoticesNxSettingsDomain.imported(buildJsonObject { put("locale", "ru") }, null))
        assertEquals(mapOf("doNotDisturb" to JsonPrimitive(true)), NoticesNxSettingsDomain.mirrored(NoticesNxSettings(true)))
    }
}
