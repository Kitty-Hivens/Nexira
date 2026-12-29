package dev.hivens.look.motion.nx

import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.motion.api.Motion
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.module.api.BootContext
import dev.hivens.module.api.BootFiles
import dev.hivens.services.LevelServices
import dev.hivens.services.SettingsDomain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.nio.file.Path
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The module's motion provider answers the motion axis with nx's movement, the same before the boot as once the host is up, and asks nothing of the host for it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NxMotionProviderTest {

    private val scope = CoroutineScope(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = scope.cancel()

    @Test
    fun `it answers the motion axis as the nx family, named in every language the module ships`() {
        assertEquals(Motion.id, NxMotionProvider.axis)
        assertEquals("nx", NxMotionProvider.family)
        assertEquals(MotionApi.VERSION, NxMotionProvider.contract)
        assertEquals(listOf<Any>(NxMotionProvider), MotionNxModule.contributions)
        assertTrue(MotionNxModule.strings.tables.values.all { NxMotionProvider.label in it && MotionNxModule.name in it })
    }

    @Test
    fun `before the boot it answers what it answers once the host is up, and asks the host nothing for it`() {
        val services = Services()
        val boot = Boot()
        val atBoot = NxMotionProvider.open(Context(services, boot)).answers.value
        val live = NxMotionProvider.open(Context(services, null)).answers.value
        assertSame(nxMotionAnswers(), atBoot)
        assertSame(nxMotionAnswers(), live)
        assertEquals(emptyList(), services.asked)
        assertEquals(emptyList(), boot.asked)
    }

    private inner class Context(override val services: LevelServices, override val boot: BootContext?) : LookContext {
        override val coroutineScope: CoroutineScope = scope
    }

    /** Services that note what was asked of them and hand out nothing. */
    private class Services : LevelServices {
        val asked = ArrayList<KClass<*>>()

        override fun <T : Any> find(type: KClass<T>): T? {
            asked += type
            return null
        }

        override fun <T : Any> get(type: KClass<T>): T = find(type) ?: throw NoSuchElementException(type.qualifiedName)
    }

    /** A boot context that notes which domains were read and holds none. */
    private class Boot : BootContext {
        val asked = ArrayList<String>()
        override val files: BootFiles = object : BootFiles {
            override val own: Path = Path.of("unused")
            override fun claimed(name: String): Path = Path.of("unused").resolve(name)
            override fun carried(name: String): Path? = Path.of("unused").resolve(name)
        }

        override fun <T : Any> settings(domain: SettingsDomain<T>): T {
            asked += domain.id
            return domain.defaults()
        }

        override val services: LevelServices = Services()
    }
}
