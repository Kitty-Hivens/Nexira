package dev.hivens.look.shape.rounded

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.shape.api.PlateOutline
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.api.ShapeApi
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
 * The module's shape provider answers the shape axis with the rounded corners, the same before the boot as once the host is up, and asks nothing of the host for them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RoundedShapeProviderTest {

    private val scope = CoroutineScope(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = scope.cancel()

    @Test
    fun `it answers the shape axis as the rounded family, named in every language the module ships`() {
        assertEquals(Shape.id, RoundedShapeProvider.axis)
        assertEquals("rounded", RoundedShapeProvider.family)
        assertEquals(ShapeApi.VERSION, RoundedShapeProvider.contract)
        assertEquals(listOf<Any>(RoundedShapeProvider), ShapeRoundedModule.contributions)
        assertTrue(ShapeRoundedModule.strings.tables.values.all { RoundedShapeProvider.label in it && ShapeRoundedModule.name in it })
    }

    @Test
    fun `before the boot it answers what it answers once the host is up, and asks the host nothing for it`() {
        val services = Services()
        val boot = Boot()
        val atBoot = RoundedShapeProvider.open(Context(services, boot)).answers.value
        val live = RoundedShapeProvider.open(Context(services, null)).answers.value
        assertSame(roundedShapeAnswers(), atBoot)
        assertSame(roundedShapeAnswers(), live)
        assertEquals(emptyList(), services.asked)
        assertEquals(emptyList(), boot.asked)
    }

    @Test
    fun `a control is cut tighter than a card, and a dialog rounds the most`() {
        val rounded = roundedShapeAnswers()
        assertEquals(RoundedCornerShape(8.dp), rounded.control)
        assertEquals(RoundedCornerShape(12.dp), rounded.card)
        assertEquals(RoundedCornerShape(50), rounded.capsule)
        assertEquals(RectangleShape, rounded.indicator)
        assertEquals(RoundedCornerShape(12.dp), rounded.menu)
        assertEquals(RoundedCornerShape(4.dp), rounded.tooltip)
        assertEquals(RoundedCornerShape(16.dp), rounded.sheet)
        assertEquals(RoundedCornerShape(24.dp), rounded.dialog)
        assertEquals(RoundedCornerShape(8.dp), rounded.thumb)
        assertEquals(PlateOutline(12.dp, 0f, 0f), rounded.plate)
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
