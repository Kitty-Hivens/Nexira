package dev.hivens.scope


import dev.hivens.services.LevelServicesHost
import dev.hivens.services.LevelServices
import dev.hivens.services.Offer
import dev.hivens.services.ServiceContext
import dev.hivens.services.ContributedServices
import dev.hivens.services.get
import dev.hivens.services.find
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import dev.hivens.scope.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * A module's keys and services, registered through its key contribution the way the
 * host brings them in: all of a module's or none of them, made where their level is,
 * closed with it, and missing rather than broken once the module is gone.
 */
class ModuleKeysHostTest {

    private val greeting = SourceKey<String>("test.greeting")
    private val perWindow = SourceKey<Int>("test.window", ScopeLevel.Window)
    private val shout = CommandKey<String>("test.shout")

    /** Something a module makes once per level of a kind and lets go of with it. */
    private class Counter : AutoCloseable {
        val count = AtomicInteger()
        var closed = false
        override fun close() {
            closed = true
        }
    }

    private class Contribution(private val body: (ModuleKeys) -> Unit) : KeyContribution {
        override val id = "test.keys"
        override val label = "Test keys"
        override fun declare(keys: ModuleKeys) = body(keys)
    }

    private val shouted = CopyOnWriteArrayList<String>()

    private val module = Contribution { keys ->
        keys.service(ScopeLevel.App) { Counter() }
        keys.service(ScopeLevel.Window) { context -> WindowThing(context.services.get<Counter>()) }
        keys.source(greeting, sample = { "sample" }) { app -> flowSource(MutableStateFlow("hello ${app.services.get<Counter>().count.incrementAndGet()}")) }
        keys.source(perWindow) { window -> flowSource(MutableStateFlow(System.identityHashCode(window.services.get<WindowThing>()))) }
        keys.command(shout) { command { shouted += it } }
    }

    private class WindowThing(val app: Counter) : AutoCloseable {
        var closed = false
        override fun close() {
            closed = true
        }
    }

    private class Tree(contribution: KeyContribution, live: () -> Boolean = { true }) {
        val sources: SourceRegistry = SourceRegistry()
        val commands: CommandRegistry = CommandRegistry()
        val services: ContributedServices = ContributedServices()
        val result: ModuleKeysResult = registerModuleKeys("test", { contribution.takeIf { live() } }, sources, commands, services)
        val fault: String? = (result as? ModuleKeysResult.Refused)?.reason
        val host: LevelServicesHost = services.host(MemoryLevelServices.app(), Dispatchers.Unconfined)
        val access: HostAccess = HostAccess()
        val app: LevelScope = LevelScope.app(sources, host, Dispatchers.Unconfined, commands, access = access)

        /** What [level] holds as the host sees it, every module's services among it. */
        fun hostView(level: LevelScope): LevelServices = assertNotNull(access.servicesOf(level))
    }

    @Test
    fun `a module's keys answer at their levels, with the samples it gave`() {
        val tree = Tree(module)
        assertNull(tree.fault)
        assertEquals("hello 1", tree.app.current(greeting))
        assertEquals("sample", tree.sources.sampleOf(greeting.id)?.invoke())
        assertEquals(KeyOrigin.Factory, tree.app.declarationOf(perWindow.id)?.origin)
        assertNull(tree.app.find(perWindow), "a window key has no answer above a window")
        val window = tree.app.child(ScopeLevel.Window)
        assertNotNull(window.current(perWindow))
        assertNotNull(window.findCommand(shout)).run("hi")
        assertEquals(listOf("hi"), shouted.toList())
    }

    @Test
    fun `a module's service is one per level of its kind, seen from below, and closed with its level`() {
        val tree = Tree(module)
        val first = tree.app.child(ScopeLevel.Window)
        val second = tree.app.child(ScopeLevel.Window)
        val page = first.child(ScopeLevel.Composition).child(ScopeLevel.Page)
        val firstThing = assertNotNull(tree.hostView(first).find<WindowThing>())
        assertSame(firstThing, tree.hostView(page).find<WindowThing>(), "a level below sees its window's")
        val secondThing = assertNotNull(tree.hostView(second).find<WindowThing>())
        assertTrue(firstThing !== secondThing, "two windows, two of them")
        assertSame(firstThing.app, secondThing.app, "and the app's is one")
        assertNull(tree.hostView(tree.app).find<WindowThing>(), "the app is above every window")

        first.close()
        assertTrue(firstThing.closed)
        assertFalse(secondThing.closed)

        val appCounter = tree.hostView(tree.app).get<Counter>()
        tree.host.close()
        assertTrue(appCounter.closed, "the app's go when the host closes the app's handle")
    }

    @Test
    fun `the host's own service of a type wins over a module's`() {
        val mine = Counter()
        val sources = SourceRegistry()
        val services = ContributedServices()
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("test", module, sources, CommandRegistry(), services))
        val host = services.host(MemoryLevelServices.app(mapOf(ScopeLevel.App to listOf({ mine }))), Dispatchers.Unconfined)
        assertSame(mine, host.hostServices.get<Counter>())
    }

    @Test
    fun `a module that declares an id already answered registers nothing at all`() {
        val sources = SourceRegistry().apply { register(greeting, flowSource(MutableStateFlow("the host's"))) }
        val commands = CommandRegistry()
        val services = ContributedServices()
        val fault = assertIs<ModuleKeysResult.Refused>(registerModuleKeys("test", module, sources, commands, services)).reason
        assertTrue(greeting.id in fault, fault)
        assertNull(commands.declarationOf(shout.id), "the module's other keys did not go in either")
        assertNull(sources.declarationOf(perWindow.id))
        assertNull(services.ownerOf(Counter::class))
    }

    @Test
    fun `a module whose declaration throws registers nothing and says why`() {
        val sources = SourceRegistry()
        val result = registerModuleKeys(
            "test",
            Contribution { keys ->
                keys.source(greeting) { flowSource(MutableStateFlow("x")) }
                error("half way")
            },
            sources,
            CommandRegistry(),
            ContributedServices(),
        )
        val refused = assertIs<ModuleKeysResult.Refused>(result)
        assertTrue("half way" in refused.reason, refused.reason)
        assertNotNull(refused.cause, "the module's own failure, for the host to pin on it")
        assertNull(sources.declarationOf(greeting.id))
    }

    @Test
    fun `two modules cannot declare one service type`() {
        val services = ContributedServices()
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("first", Contribution { it.service(ScopeLevel.App) { Counter() } }, SourceRegistry(), CommandRegistry(), services))
        val fault = assertIs<ModuleKeysResult.Refused>(
            registerModuleKeys("second", Contribution { it.service(ScopeLevel.App) { Counter() } }, SourceRegistry(), CommandRegistry(), services),
        ).reason
        assertTrue("first" in fault, fault)
    }

    @Test
    fun `an app key cannot be one an owner provides`() {
        assertIs<ModuleKeysResult.Refused>(registerModuleKeys("test", Contribution { it.owned(greeting) }, SourceRegistry(), CommandRegistry(), ContributedServices()))
    }

    @Test
    fun `the keys of a module that is gone go missing rather than run its code`() {
        var live = true
        val tree = Tree(module) { live }
        live = false
        assertNull(tree.app.find(greeting), "the factory was not run")
        assertNull(tree.app.findCommand(shout))
        assertFailsWith<IllegalStateException> { tree.host.hostServices.get<Counter>() }
    }

    @Test
    fun `a service's coroutines stop when its level's services close`() {
        lateinit var context: ServiceContext
        val tree = Tree(Contribution { keys -> keys.service(ScopeLevel.Window) { context = it; Counter() } })
        val window = tree.app.child(ScopeLevel.Window)
        assertNotNull(tree.hostView(window).find<Counter>())
        assertTrue(context.coroutineScope.isActive)
        assertEquals(ScopeLevel.Window, context.level)
        window.close()
        assertFalse(context.coroutineScope.isActive)
    }

    /** Something the host keeps for itself, a session store with its tokens say. */
    private class Secret

    /** Something the host lets every module read. */
    private class Shared

    private fun hostWith(vararg made: () -> Any): MemoryLevelServices = MemoryLevelServices.app(mapOf(ScopeLevel.App to made.toList()))

    @Test
    fun `a jar module reaches the services modules declared and what the host exposed, never the rest of the host`() {
        val seen = HashMap<String, Any?>()
        val reader = Contribution { keys ->
            keys.service(ScopeLevel.App) { context ->
                seen["service.secret"] = context.services.find<Secret>()
                Counter()
            }
            keys.source(greeting) { app ->
                seen["secret"] = app.hostServices.find<Secret>()
                seen["shared"] = app.hostServices.find<Shared>()
                seen["counter"] = app.services.find<Counter>()
                flowSource(MutableStateFlow("read"))
            }
        }
        val sources = SourceRegistry()
        val services = ContributedServices().apply { expose(Shared::class) }
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("jar", reader, sources, CommandRegistry(), services))
        val host = services.host(hostWith({ Secret() }, { Shared() }), Dispatchers.Unconfined)
        val access = HostAccess()
        val app = LevelScope.app(sources, host, Dispatchers.Unconfined, access = access)

        assertEquals("read", app.current(greeting))
        assertNull(seen["secret"], "the host's own service reached a module")
        assertNull(seen["service.secret"], "nor its service maker")
        assertNotNull(seen["shared"], "what the host exposed is there")
        assertNotNull(seen["counter"], "and what modules declared")
        assertNull(app.services.find<Secret>(), "a module widget reads the level as modules see it")
        assertNull(app.hostServices.find<Secret>(), "and a level it holds hands it no host view")
        assertNotNull(access.servicesOf(app)?.find<Secret>(), "the host still has its own")
    }

    @Test
    fun `a level answers its host view only to the access its tree was made with`() {
        val access = HostAccess()
        val app = LevelScope.app(SourceRegistry(), hostWith({ Secret() }), Dispatchers.Unconfined, access = access)
        val page = app.child(ScopeLevel.Window).child(ScopeLevel.Composition).child(ScopeLevel.Page)
        assertNotNull(access.servicesOf(page)?.find<Secret>(), "from any level of its tree")
        assertNull(HostAccess().servicesOf(page), "another access is answered nothing")
        val bare = LevelScope.app(SourceRegistry(), hostWith({ Secret() }), Dispatchers.Unconfined)
        assertNull(access.servicesOf(bare), "nor is a tree made without one")
        val held: LevelContext = page
        assertNull(held as? HostLevelContext, "a level is no factory's context")
    }

    @Test
    fun `two threads asking for a service at once make it once, and both get that one`() {
        val made = AtomicInteger()
        val inMaker = CountDownLatch(1)
        val release = CountDownLatch(1)
        val tree = Tree(Contribution { keys ->
            keys.service(ScopeLevel.App) {
                made.incrementAndGet()
                inMaker.countDown()
                release.await(5, TimeUnit.SECONDS)
                Counter()
            }
        })
        val got = CopyOnWriteArrayList<Counter>()
        val first = Thread { got += tree.hostView(tree.app).get<Counter>() }.apply { start() }
        assertTrue(inMaker.await(5, TimeUnit.SECONDS), "the first maker never ran")
        val second = Thread { got += tree.hostView(tree.app).get<Counter>() }.apply { start() }
        // Long enough for a second maker to have started, had the gate let it.
        Thread.sleep(200)
        release.countDown()
        first.join(5_000)
        second.join(5_000)
        assertEquals(1, made.get(), "a second maker ran beside the first")
        assertEquals(2, got.size)
        assertSame(got[0], got[1])
    }

    @Test
    fun `every module sees the same of the host, compiled in or a jar`() {
        val seen = HashMap<String, Any?>()
        val reader = { name: String ->
            Contribution { keys ->
                keys.source(SourceKey<String>("test.$name")) { app ->
                    seen[name] = app.hostServices.find<Secret>()
                    flowSource(MutableStateFlow(name))
                }
            }
        }
        val sources = SourceRegistry()
        val services = ContributedServices()
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("compiled", reader("compiled"), sources, CommandRegistry(), services))
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("jar", reader("jar"), sources, CommandRegistry(), services))
        val app = LevelScope.app(sources, services.host(hostWith({ Secret() }), Dispatchers.Unconfined), Dispatchers.Unconfined)
        assertEquals("compiled", app.current(SourceKey<String>("test.compiled")))
        assertEquals("jar", app.current(SourceKey<String>("test.jar")))
        assertNull(seen["compiled"], "no module is trusted with the host's own services")
        assertNull(seen["jar"])
    }

    /** What the host offers each module of its own, the contributions of the kinds it takes say. */
    private class Offered(val moduleId: String)

    @Test
    fun `what the host offers each module of its own reaches that module alone, and no widget`() {
        val seen = HashMap<String, Any?>()
        val reader = { name: String ->
            Contribution { keys ->
                keys.service(ScopeLevel.App) { context ->
                    seen["maker.$name"] = context.services.find<Offered>()?.moduleId
                    Counter()
                }
                keys.source(SourceKey<String>("test.$name")) { app ->
                    seen[name] = app.services.find<Offered>()?.moduleId
                    flowSource(MutableStateFlow(name))
                }
            }
        }
        val sources = SourceRegistry()
        val services = ContributedServices().apply { exposeFor(Offered::class) { Offered(it) } }
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("one", reader("one"), sources, CommandRegistry(), services))
        val access = HostAccess()
        val app = LevelScope.app(sources, services.host(hostWith(), Dispatchers.Unconfined), Dispatchers.Unconfined, access = access)
        app.current(SourceKey<String>("test.one"))
        assertNotNull(access.servicesOf(app)).get<Counter>()
        assertEquals("one", seen["one"], "a factory is handed its own module's")
        assertEquals("one", seen["maker.one"], "and so is a service maker")
        assertNull(app.services.find<Offered>(), "a widget, which is no module, is handed none")
    }

    @Test
    fun `the host opens a module's contribution with what that module sees`() {
        val services = ContributedServices().apply { exposeFor(Offered::class) { Offered(it) } }
        val host = services.host(hostWith(), Dispatchers.Unconfined)
        assertEquals("one", services.viewOf(host, "one").find<Offered>()?.moduleId)
        assertEquals("two", services.viewOf(host, "two").find<Offered>()?.moduleId)
    }

    @Test
    fun `a module claims only what the host hands over, and each entry once`() {
        val services = ContributedServices().apply { handOver(setOf("themes.json")) }
        val claim = { name: String -> Contribution { keys -> keys.files(name) } }
        val unhanded = assertIs<ModuleKeysResult.Refused>(registerModuleKeys("greedy", claim("accounts.json"), SourceRegistry(), CommandRegistry(), services))
        assertTrue("does not hand over" in unhanded.reason, unhanded.reason)
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("themes", claim("themes.json"), SourceRegistry(), CommandRegistry(), services))
        assertEquals("themes", services.ownerOfFile("themes.json"))
        assertEquals(setOf("themes.json"), services.filesOf("themes"))
        val second = assertIs<ModuleKeysResult.Refused>(registerModuleKeys("other", claim("themes.json"), SourceRegistry(), CommandRegistry(), services))
        assertTrue("already claimed" in second.reason, second.reason)
        val outside = assertIs<ModuleKeysResult.Refused>(registerModuleKeys("climber", claim("../secrets"), SourceRegistry(), CommandRegistry(), services))
        assertTrue("directly under" in outside.reason, outside.reason)
    }

    @Test
    fun `a module whose declaration throws an error, not an exception, is refused and handed back, not thrown`() {
        val todo = registerModuleKeys("todo", Contribution { TODO("not written yet") }, SourceRegistry(), CommandRegistry(), ContributedServices())
        assertIs<NotImplementedError>(assertIs<ModuleKeysResult.Refused>(todo).cause)
        fun deep(n: Int): Int = deep(n + 1) + 1
        val overflow = registerModuleKeys("deep", Contribution { deep(0) }, SourceRegistry(), CommandRegistry(), ContributedServices())
        assertIs<StackOverflowError>(assertIs<ModuleKeysResult.Refused>(overflow).cause)
    }

    @Test
    fun `a factory that throws an error leaves its key missing instead of crashing the read`() {
        val sources = SourceRegistry()
        val commands = CommandRegistry()
        val broken = Contribution { keys ->
            keys.source(greeting) { TODO("later") }
            keys.command(shout) { throw LinkageError("a class the jar lacks") }
        }
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("broken", broken, sources, commands, ContributedServices()))
        val app = LevelScope.app(sources, MemoryLevelServices.app(), Dispatchers.Unconfined, commands)
        assertNull(app.find(greeting))
        assertNull(app.findCommand(shout))
    }

    @Test
    fun `a sample asks whether the module is still there, like its factory`() {
        var live = true
        val tree = Tree(module) { live }
        assertEquals("sample", tree.sources.sampleOf(greeting.id)?.invoke())
        live = false
        assertFailsWith<IllegalStateException> { tree.sources.sampleOf(greeting.id)?.invoke() }
    }

    @Test
    fun `a module that conflicts on a command id registers nothing at all, its sources included`() {
        val sources = SourceRegistry()
        val commands = CommandRegistry().apply { registerFactory(shout) { command { } } }
        val services = ContributedServices()
        val refused = assertIs<ModuleKeysResult.Refused>(registerModuleKeys("test", module, sources, commands, services))
        assertTrue(shout.id in refused.reason, refused.reason)
        assertNull(sources.declarationOf(greeting.id), "a source of the module went in")
        assertNull(sources.declarationOf(perWindow.id))
        assertNull(services.ownerOf(Counter::class), "a service of the module went in")
    }

    @Test
    fun `a module loaded again answers with its new code once what the old code made is dropped`() {
        var current: KeyContribution? = Contribution { keys -> keys.source(greeting) { flowSource(MutableStateFlow("first")) } }
        val sources = SourceRegistry()
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("test", { current }, sources, CommandRegistry(), ContributedServices()))
        val app = LevelScope.app(sources, MemoryLevelServices.app(), Dispatchers.Unconfined)
        val window = app.child(ScopeLevel.Window)
        assertEquals("first", window.current(greeting))

        current = Contribution { keys -> keys.source(greeting) { flowSource(MutableStateFlow("second")) } }
        assertEquals("first", app.current(greeting), "what was made stays until the host drops it")
        app.forgetMade(setOf(greeting.id))
        assertEquals("second", window.current(greeting), "made again from the new code")

        current = Contribution { }
        app.forgetMade(setOf(greeting.id))
        assertNull(app.current(greeting), "a key the new code no longer declares is missing")

        current = null
        app.forgetMade(setOf(greeting.id))
        assertNull(app.current(greeting), "and so is every key of a module that left")
    }

    @Test
    fun `dropping what was made closes it, in every level, and the next read makes it again`() {
        val made = CopyOnWriteArrayList<Counter>()
        val window = SourceKey<Counter>("test.counter", ScopeLevel.Window)
        val sources = SourceRegistry().apply {
            registerFactory(window) { _ -> object : DataSource<Counter>, AutoCloseable {
                val counter = Counter().also { made += it }
                override val state = MutableStateFlow(counter)
                override fun close() = counter.close()
            } }
        }
        val app = LevelScope.app(sources, MemoryLevelServices.app(), Dispatchers.Unconfined)
        val first = app.child(ScopeLevel.Window)
        val firstCounter = assertNotNull(first.current(window))
        app.forgetMade(setOf(window.id))
        assertTrue(firstCounter.closed)
        assertTrue(first.current(window) !== firstCounter)
        assertEquals(2, made.size)
    }

    /** What one module declares for another to read. */
    private class Api

    /** A module of [id] that declares [Api] where [declares], and reads what it sees of [Api] and [Counter] into [seen]. */
    private fun reader(id: String, seen: MutableMap<String, Any?>, declares: Boolean = false) = Contribution { keys ->
        if (declares) keys.service(ScopeLevel.App) { Api() }
        keys.source(SourceKey<String>("test.$id")) { app ->
            seen["$id.api"] = app.services.find<Api>()
            seen["$id.counter"] = app.services.find<Counter>()
            flowSource(MutableStateFlow(id))
        }
    }

    @Test
    fun `a module sees another's services only where it declared it depends on it, by its id or an API it provides`() {
        val seen = HashMap<String, Any?>()
        val sources = SourceRegistry()
        val services = ContributedServices()
        fun register(id: String, contribution: KeyContribution) {
            assertIs<ModuleKeysResult.Registered>(registerModuleKeys(id, contribution, sources, CommandRegistry(), services))
        }
        register("provider", reader("provider", seen, declares = true))
        register("by.api", reader("by.api", seen))
        register("by.id", reader("by.id", seen))
        register("stranger", reader("stranger", seen))
        register("counter", Contribution { it.service(ScopeLevel.App) { Counter() } })
        services.see(
            dependsOn = { mapOf("by.api" to setOf("test.api"), "by.id" to setOf("provider")).getOrDefault(it, emptySet()) },
            providerOf = { name -> if (name == "test.api") "provider" else null },
        )
        val app = LevelScope.app(sources, services.host(hostWith(), Dispatchers.Unconfined), Dispatchers.Unconfined)
        listOf("provider", "by.api", "by.id", "stranger").forEach { app.current(SourceKey<String>("test.$it")) }

        assertNotNull(seen["provider.api"], "a module sees its own")
        assertNotNull(seen["by.api.api"], "through the API it depends on")
        assertNotNull(seen["by.id.api"], "through the module's id")
        assertNull(seen["stranger.api"], "a module that depends on nothing sees nothing of another's")
        assertNull(seen["by.api.counter"], "nor of a module it did not name")
        assertNull(app.services.find<Api>(), "a widget, which is no module, sees no module's service")
    }

    @Test
    fun `a service a module keeps to itself or puts under an API is not seen by one that only depends on it`() {
        val seen = HashMap<String, Any?>()
        val sources = SourceRegistry()
        val services = ContributedServices()
        fun looking(id: String) = Contribution { keys ->
            keys.source(SourceKey<String>("test.$id")) { app ->
                seen["$id.own"] = app.services.find<Counter>()
                seen["$id.gated"] = app.services.find<Gated>()
                flowSource(MutableStateFlow(id))
            }
        }
        val provider = Contribution { keys ->
            keys.service(ScopeLevel.App, Offer.Owner) { Counter() }
            keys.service(ScopeLevel.App, Offer.Under("test.gate")) { Gated() }
            looking("provider").declare(keys)
        }
        listOf("provider" to provider, "dependent" to looking("dependent"), "gated" to looking("gated")).forEach { (id, contribution) ->
            assertIs<ModuleKeysResult.Registered>(registerModuleKeys(id, contribution, sources, CommandRegistry(), services))
        }
        services.see(
            dependsOn = { mapOf("dependent" to setOf("provider"), "gated" to setOf("provider", "test.gate")).getOrDefault(it, emptySet()) },
            providerOf = { null },
        )
        val app = LevelScope.app(sources, services.host(hostWith(), Dispatchers.Unconfined), Dispatchers.Unconfined)
        listOf("provider", "dependent", "gated").forEach { app.current(SourceKey<String>("test.$it")) }

        assertNotNull(seen["provider.own"], "a module sees its own whoever it is offered to")
        assertNotNull(seen["provider.gated"])
        assertNull(seen["dependent.own"], "and nobody else does")
        assertNull(seen["dependent.gated"], "nor what stands under an API it did not declare")
        assertNull(seen["gated.own"])
        assertNotNull(seen["gated.gated"], "which one that declared it sees")
    }

    private class Gated

    @Test
    fun `a module cannot declare a service the host offers, and the host cannot offer one a module declared`() {
        val offered = ContributedServices().apply { expose(Counter::class) }
        val refused = assertIs<ModuleKeysResult.Refused>(registerModuleKeys("test", module, SourceRegistry(), CommandRegistry(), offered)).reason
        assertTrue("offers" in refused, refused)

        val declared = ContributedServices()
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("test", module, SourceRegistry(), CommandRegistry(), declared))
        assertFailsWith<IllegalArgumentException> { declared.expose(Counter::class) }
        assertFailsWith<IllegalArgumentException> { declared.exposeUnder("test.api", listOf(Counter::class)) }
        assertFailsWith<IllegalArgumentException> { declared.exposeFor(Counter::class) { Counter() } }
    }

    @Test
    fun `a stand-in answers for a module's service wherever the module's would, and its maker never runs`() {
        var made = 0
        val standIn = Counter()
        val seen = HashMap<String, Any?>()
        val sources = SourceRegistry()
        val services = ContributedServices()
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("owner", Contribution { it.service(ScopeLevel.App) { made++; Counter() } }, sources, CommandRegistry(), services))
        assertIs<ModuleKeysResult.Registered>(registerModuleKeys("stranger", reader("stranger", seen), sources, CommandRegistry(), services))
        services.standIn(Counter::class, standIn)
        val host = services.host(hostWith(), Dispatchers.Unconfined)
        val app = LevelScope.app(sources, host, Dispatchers.Unconfined)
        app.current(SourceKey<String>("test.stranger"))

        assertSame(standIn, services.viewOf(host, "owner").find<Counter>())
        assertSame(standIn, host.hostServices.find<Counter>())
        assertNull(seen["stranger.counter"], "a stand-in is seen where the module's is, and no further")
        assertEquals(0, made)
    }
}
