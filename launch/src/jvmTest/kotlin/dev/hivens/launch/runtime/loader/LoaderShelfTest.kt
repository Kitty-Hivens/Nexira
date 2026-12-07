package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderProfile
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.services.LevelServices
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The loaders the modules bring, as a launch reaches them. */
class LoaderShelfTest {

    private val setup = testSetup(MockEngine { respond("", HttpStatusCode.OK) })

    /** A loader that answers with nothing, which is enough to be found. */
    private class Named(
        override val id: String,
        override val loader: String,
        private val eras: (String) -> Boolean = { true },
        private val needs: Boolean = false,
        private val opens: () -> LoaderResolver = { Nothing },
    ) : LoaderContribution {
        override val label: String = id
        override val needsVersion: Boolean get() = needs
        var opened: Int = 0

        override fun serves(mcVersion: String): Boolean = eras(mcVersion)

        override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver {
            opened++
            return opens()
        }

        object Nothing : LoaderResolver {
            override suspend fun resolve(mcVersion: String, loaderVersion: String): LoaderProfile =
                error("this test never resolves")
        }
    }

    private fun shelf(
        vararg brought: Pair<String, LoaderContribution>,
        compiledIn: List<Pair<String, LoaderContribution>> = emptyList(),
    ): Pair<LoaderShelf, MutableStateFlow<List<TakenContribution<ModuleContribution>>>> {
        val taken = MutableStateFlow(brought.map { (module, item) -> TakenContribution<ModuleContribution>(module, item) })
        val shelf = LoaderShelf(
            taken = taken,
            setupFor = { setup },
            compiledIn = compiledIn.map { (module, item) -> TakenContribution<ModuleContribution>(module, item) },
        )
        return shelf to taken
    }

    @Test
    fun `a loader is found by the name a record spells, whatever case it is asked in`() {
        val fabric = Named("fabric", "fabric")
        val (shelf, _) = shelf("mod.fabric" to fabric)

        assertSame(Named.Nothing, shelf.resolver("fabric", "1.21.1"))
        assertSame(Named.Nothing, shelf.resolver("Fabric", "1.21.1"))
        assertNull(shelf.resolver("forge", "1.21.1"), "an unrelated loader must not match")
    }

    @Test
    fun `a loader is opened once however many launches ask for it`() {
        val fabric = Named("fabric", "fabric")
        val (shelf, _) = shelf("mod.fabric" to fabric)

        repeat(3) { shelf.resolver("fabric", "1.21.1") }

        assertEquals(1, fabric.opened)
    }

    /** One loader name, two modules behind it, each for its own Minecraft versions. */
    @Test
    fun `the module that serves this Minecraft version is the one asked`() {
        val legacy = Named("forge-legacy", "forge", eras = { it.startsWith("1.12") }, opens = { Legacy })
        val modern = Named("forge", "forge", eras = { !it.startsWith("1.12") })
        val (shelf, _) = shelf("mod.legacy" to legacy, "mod.modern" to modern)

        assertSame(Legacy, shelf.resolver("forge", "1.12.2"))
        assertSame(Named.Nothing, shelf.resolver("forge", "1.20.1"))
    }

    @Test
    fun `where two modules bring one loader for one version, the first brought in wins`() {
        val first = Named("fabric", "fabric", opens = { Legacy })
        val second = Named("fabric", "fabric")
        val (shelf, _) = shelf("mod.first" to first, "mod.second" to second)

        assertSame(Legacy, shelf.resolver("fabric", "1.21.1"))
        assertEquals(0, second.opened, "the one left out is never opened")
    }

    /** A jar must not take the place of a loader the launcher ships. */
    @Test
    fun `a module cannot bring a loader a compiled-in module brings`() {
        val ours = Named("fabric", "fabric", opens = { Legacy })
        val jar = Named("fabric", "fabric")
        val (shelf, _) = shelf("jar.fabric" to jar, compiledIn = listOf("nexira.launch" to ours))

        assertNull(shelf.resolver("fabric", "1.21.1"))
        assertEquals(0, jar.opened)
    }

    @Test
    fun `a loader whose own code throws is left out, and is not opened again`() {
        val broken = Named("fabric", "fabric", opens = { throw LinkageError("built against another launcher") })
        val (shelf, _) = shelf("mod.broken" to broken)

        assertNull(shelf.resolver("fabric", "1.21.1"))
        assertNull(shelf.resolver("fabric", "1.21.1"))
        assertEquals(1, broken.opened, "what failed once is not tried again until its module brings another")
    }

    @Test
    fun `a loader whose module leaves leaves with it`() {
        val fabric = Named("fabric", "fabric")
        val (shelf, taken) = shelf("mod.fabric" to fabric)
        assertTrue(shelf.resolver("fabric", "1.21.1") != null)

        taken.value = emptyList()

        assertNull(shelf.resolver("fabric", "1.21.1"))
    }

    /** The registry over a shelf: vanilla belongs to nobody, and nothing attached finds nothing. */
    @Test
    fun `vanilla names no loader, and a registry with nothing attached finds none`() {
        val fabric = Named("fabric", "fabric")
        val (shelf, _) = shelf("mod.fabric" to fabric)
        val registry = LoaderRegistry(shelf)

        assertNull(registry.resolverFor("vanilla", "1.21.1"))
        assertNull(registry.resolverFor("none", "1.21.1"))
        assertNull(registry.resolverFor("", "1.21.1"))
        assertNull(registry.resolverFor(null, "1.21.1"))
        assertSame(Named.Nothing, registry.resolverFor("fabric", "1.21.1"))
        assertNull(LoaderRegistry().resolverFor("fabric", "1.21.1"))
        assertEquals(emptyList(), LoaderRegistry().choices("1.21.1"), "and offers none to pick")
    }

    /** What a person may pick is what the modules declared, without opening any of them. */
    @Test
    fun `the loaders on offer are the declarations, named by the module that brought each`() {
        val legacy = Named("forge-legacy", "forge", eras = { it.startsWith("1.12") })
        val modern = Named("forge", "forge", eras = { !it.startsWith("1.12") })
        val cleanroom = Named("cleanroom", "cleanroom", needs = true)
        val (shelf, _) = shelf("mod.legacy" to legacy, "mod.modern" to modern, "mod.cleanroom" to cleanroom)

        val forModern = shelf.choices("1.20.1")
        assertEquals(listOf("forge", "cleanroom"), forModern.map { it.loader })
        assertEquals(listOf("mod.modern", "mod.cleanroom"), forModern.map { it.brought })
        assertEquals(listOf(false, true), forModern.map { it.needsVersion })
        assertEquals(0, legacy.opened + modern.opened + cleanroom.opened, "a declaration is read, not opened")

        // One name, two modules: the one that serves this version is the one offered, and only once.
        assertEquals(listOf("forge", "cleanroom"), shelf.choices("1.12.2").map { it.loader })
        assertEquals(listOf("mod.legacy", "mod.cleanroom"), shelf.choices("1.12.2").map { it.brought })
    }

    /** What a shelf answers with where a test wants to tell two loaders apart. */
    private object Legacy : LoaderResolver {
        override suspend fun resolve(mcVersion: String, loaderVersion: String): LoaderProfile =
            error("this test never resolves")
    }
}
