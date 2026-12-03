package dev.hivens.services

import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The host's own services declared beside the modules': who reads each, what is made at start, how each closes. */
class HostDeclarationsTest {

    private class Engine
    private class Secret
    private class Words
    private class Launcher(val engine: Engine)
    private class Collector(val log: MutableList<String>) : AutoCloseable {
        init {
            log += "made"
        }

        override fun close() {
            log += "closed"
        }
    }
    private class PerWindow
    private class Handle(val log: MutableList<String>)

    private val services = ContributedServices(host = HOST).apply {
        see(dependsOn = { DEPENDS.getValue(it) }, providerOf = { if (it == ENGINE_API || it == AUTH_API) HOST else null })
    }

    @Test
    fun `a host service is offered as it says and to nobody else`() {
        services.declare(HOST) {
            single(offer = Offer.Under(ENGINE_API)) { Engine() }
            single(offer = Offer.Under(AUTH_API)) { Secret() }
            single(offer = Offer.Everyone) { Words() }
            single { Launcher(get()) }
        }
        val app = services.host()

        val packs = services.viewOf(app, PACKS)
        assertNotNull(packs.find(Engine::class), "the engine is offered under its API")
        assertNull(packs.find(Secret::class), "depending on the engine is no way to the credentials")
        assertNotNull(packs.find(Words::class))
        assertNull(packs.find(Launcher::class), "what the host offers nobody stays its own")

        val loner = services.viewOf(app, LONER)
        assertNull(loner.find(Engine::class))
        assertNotNull(loner.find(Words::class), "offered to everyone")

        assertNotNull(app.services.find(Words::class), "a widget reads what is offered to everyone")
        assertNull(app.services.find(Engine::class), "and nothing else")

        val launcher = assertNotNull(app.hostServices.find(Launcher::class), "the host reaches all of its own")
        assertSame(app.hostServices.get(Engine::class), launcher.engine, "one for the app, made from the host's view")
    }

    @Test
    fun `a host maker reads a module's service, a module maker reads no host service it was not offered`() {
        services.declare(MODULE) { at(ScopeLevel.App, offer = Offer.Dependents) { Words() } }
        services.declare(HOST) { single { Launcher(Engine()) } }
        services.declare(LONER) { single { Handle(mutableListOf(find<Launcher>()?.let { "saw" } ?: "blind")) } }
        val app = services.host()

        assertNotNull(app.hostServices.find(Words::class))
        assertEquals(listOf("blind"), app.hostServices.get(Handle::class).log)
    }

    @Test
    fun `the eager ones are made at start in the order declared, and closed newest first with their level`() {
        val log = mutableListOf<String>()
        services.declare(HOST) {
            single(eager = true) { Collector(log) }
            single(eager = true, close = { it.log += "handle closed" }) { Handle(log.also { it += "handle made" }) }
            single { Engine().also { log += "engine made" } }
        }
        val app = services.host()
        assertEquals(emptyList(), log, "nothing is made before start")

        services.start(app)
        assertEquals(listOf("made", "handle made"), log, "the eager ones, in order, and nothing else")

        app.close()
        assertEquals(listOf("made", "handle made", "handle closed", "closed"), log)
    }

    @Test
    fun `only an app service is made at start`() {
        assertFailsWith<IllegalArgumentException> {
            services.declare(HOST) { at(ScopeLevel.Window, eager = true) { PerWindow() } }
        }
    }

    @Test
    fun `a maker that fails at start names its type`() {
        services.declare(HOST) { single(eager = true) { error("no disk") as Engine } }
        val failure = assertFailsWith<IllegalStateException> { services.start(services.host()) }
        assertTrue("Engine" in failure.message.orEmpty(), failure.message)
    }

    @Test
    fun `a level's service is one per level and closes with it`() {
        services.declare(HOST) { at(ScopeLevel.Window) { PerWindow() } }
        val app = services.host()
        val first = app.child(ScopeLevel.Window)
        val second = app.child(ScopeLevel.Window)

        val one = first.hostServices.get(PerWindow::class)
        assertSame(one, first.hostServices.get(PerWindow::class))
        assertTrue(one !== second.hostServices.get(PerWindow::class), "each window its own")
        assertNull(app.hostServices.find(PerWindow::class), "and none above the windows")
    }

    @Test
    fun `what the host lists as offered is offered so whether it declares the type before or after`() {
        services.expose(Words::class)
        services.declare(HOST) {
            single { Words() }
            single { Engine() }
        }
        services.exposeUnder(ENGINE_API, listOf(Engine::class))
        val app = services.host()

        assertNotNull(services.viewOf(app, LONER).find(Words::class))
        assertNull(services.viewOf(app, LONER).find(Engine::class))
        assertNotNull(services.viewOf(app, PACKS).find(Engine::class))
    }

    @Test
    fun `a type the host declares for itself it may also make for each module, and each reads its own`() {
        services.declare(HOST) { single { Handle(mutableListOf("host")) } }
        services.exposeFor(Handle::class) { moduleId -> Handle(mutableListOf(moduleId)) }
        val app = services.host()

        assertEquals(listOf("host"), app.hostServices.get(Handle::class).log)
        assertEquals(listOf(PACKS), services.viewOf(app, PACKS).get(Handle::class).log)
        assertFailsWith<IllegalArgumentException> { services.declare(MODULE) { single { Handle(mutableListOf()) } } }
    }

    @Test
    fun `a module declares no type the host offers, and the host offers no type a module declared`() {
        services.expose(Words::class)
        assertFailsWith<IllegalArgumentException> { services.declare(MODULE) { single { Words() } } }
        services.declare(MODULE) { single { Engine() } }
        assertFailsWith<IllegalArgumentException> { services.expose(Engine::class) }
    }

    private companion object {
        const val HOST = "nexira.host"
        const val ENGINE_API = "nexira.host.engine"
        const val AUTH_API = "nexira.host.auth"
        const val PACKS = "packs"
        const val LONER = "loner"
        const val MODULE = "module"
        val DEPENDS = mapOf(PACKS to setOf(ENGINE_API), LONER to emptySet(), MODULE to emptySet(), HOST to emptySet())
    }
}
