@file:OptIn(HostApi::class)

package dev.hivens.look.packs

import dev.hivens.scope.boot
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.graphics.Color
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.ColourAnswers
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.colour.ColourModule
import dev.hivens.look.colour.api.Ink
import dev.hivens.look.cursor.api.Cursor
import dev.hivens.look.cursor.CursorModule
import dev.hivens.look.manager.LookManagerModule
import dev.hivens.look.motion.api.Motion
import dev.hivens.look.motion.MotionModule
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.ShapeModule
import dev.hivens.look.sound.SoundModule
import dev.hivens.look.sound.api.Sound
import dev.hivens.look.stroke.api.Stroke
import dev.hivens.look.stroke.StrokeModule
import dev.hivens.look.surface.api.Surface
import dev.hivens.look.surface.SurfaceModule
import dev.hivens.look.timing.api.Timing
import dev.hivens.look.timing.TimingModule
import dev.hivens.look.feedback.api.Feedback
import dev.hivens.look.feedback.FeedbackModule
import dev.hivens.look.type.api.Type
import dev.hivens.look.type.TypeModule
import dev.hivens.look.icon.api.Icon
import dev.hivens.look.icon.IconModule
import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookAxis
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.manager.api.LookSource
import dev.hivens.module.api.BootContext
import dev.hivens.module.api.BootFiles
import dev.hivens.scope.BootValues
import dev.hivens.module.api.CompiledModule
import dev.hivens.services.HostApi
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.SettingsDomain
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.ApiVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The default pack names nx for colour, motion, stroke, surface, timing, feedback, type, cursor and sound, the rounded
 * corners for shape and Google's icons for icon, which is every axis that exists, and the look manager takes the colour axis and the pack from the modules compiled in, read
 * here the way the boot window reads them.
 */
class NexiraPackTest {

    @Test
    fun `the default pack names a family for every axis that exists, and no axis that does not exist`() {
        assertEquals(LookApi.DEFAULT_PACK, NexiraPack.id)
        assertEquals(mapOf(Colour.id to "nx", Motion.id to "nx", Shape.id to "rounded", Stroke.id to "nx", Surface.id to "nx", Timing.id to "nx", Feedback.id to "nx", Type.id to "nx", Cursor.id to "nx", Sound.id to "nx", Icon.id to "google-rounded"), NexiraPack.providers)
        val axes = (ColourModule.contributions + MotionModule.contributions + ShapeModule.contributions + StrokeModule.contributions +
            SurfaceModule.contributions + TimingModule.contributions + FeedbackModule.contributions +
            TypeModule.contributions + IconModule.contributions + CursorModule.contributions + SoundModule.contributions)
            .filterIsInstance<LookAxis<*>>().map { it.id }.toSet()
        assertTrue(axes.containsAll(NexiraPack.providers.keys), "the pack names an axis no look module brings: ${NexiraPack.providers.keys - axes}")
        assertEquals(listOf<Any>(NexiraPack), LookPacksModule.contributions)
        assertTrue(LookPacksModule.strings.tables.values.all { NexiraPack.label in it }, "the pack is named in every language the module ships")
    }

    @Test
    fun `the manager takes the colour axis and the pack, and colour draws its base answers while no nx provider is there`() {
        val boot = bootOf(listOf(LookManagerModule, ColourModule, LookPacksModule))
        val state = requireNotNull(boot[LookKeys.State])
        val colour = requireNotNull(state.axis(Colour.id)) { "the manager has no colour axis" }
        assertEquals(ColourApi.VERSION, colour.contract)
        assertNull(colour.family)
        assertEquals(LookSource.Base, colour.source)
        assertEquals(listOf(LookPacksModule.ID to LookApi.DEFAULT_PACK), state.packs.map { it.moduleId to it.id })

        assertSame(ColourAnswers.BASE, requireNotNull(boot[LookKeys.Answers]).of(Colour))
        var main: Color? = null
        composeOnce { requireNotNull(boot[LookKeys.Provide]).Provide { main = Ink.main } }
        assertEquals(ColourAnswers.BASE.inkMain, main, "a widget inside the look reads the base answers")
    }

    @Test
    fun `an nx provider of colour answers it through the default pack`() {
        val answers = ColourAnswers.build { inkMain = Color(0xFFFFEEDD) }
        val nx = object : LookProvider<ColourAnswers> {
            override val label = "nx"
            override val axis = Colour.id
            override val family = "nx"
            override val contract = ColourApi.VERSION
            override fun open(context: LookContext): LookAnswers<ColourAnswers> = LookAnswers.of(answers)
        }
        val provider = object : CompiledModule {
            override val id = "test.colour.nx"
            override val name = id
            override val contributions: List<ModuleContribution> = listOf(nx)
        }
        val boot = bootOf(listOf(LookManagerModule, ColourModule, LookPacksModule, provider))
        val colour = requireNotNull(requireNotNull(boot[LookKeys.State]).axis(Colour.id))
        assertEquals("nx", colour.family)
        assertEquals(LookSource.DefaultPack, colour.source)
        assertSame(answers, requireNotNull(boot[LookKeys.Answers]).of(Colour))
    }

    /** What the look manager answers before the boot, with [compiled] compiled in and nothing chosen. */
    private fun bootOf(compiled: List<CompiledModule>): BootValues {
        val kinds = compiled.flatMap { it.contributionKinds }
        val carried = compiled.flatMap { module ->
            module.contributions.filter { item -> kinds.any { it.isInstance(item) } }.map { TakenContribution(module.id, it) }
        }
        val taken = object : TakenContributions {
            override val all: StateFlow<List<TakenContribution<ModuleContribution>>> = MutableStateFlow(emptyList())
            override val compiledIn: List<TakenContribution<ModuleContribution>> = carried
        }
        val context = object : BootContext {
            override val files: BootFiles = object : BootFiles {
                override val own: Path = Path.of("unused")
                override fun claimed(name: String): Path = Path.of("unused").resolve(name)
                override fun carried(name: String): Path? = Path.of("unused").resolve(name)
            }
            override fun <T : Any> settings(domain: SettingsDomain<T>): T = domain.defaults()
            override val services: LevelServices = object : LevelServices {
                @Suppress("UNCHECKED_CAST")
                // One service, handed out for its own type only.
                override fun <T : Any> find(type: KClass<T>): T? = if (type == TakenContributions::class) taken as T else null

                override fun <T : Any> get(type: KClass<T>): T = find(type) ?: throw NoSuchElementException(type.qualifiedName)
            }
        }
        val answers = requireNotNull(LookManagerModule.boot) { "the look manager carries no boot answers" }
        return answers.answer(context)
    }
}

/** Composes [content] once, with nothing drawn, and disposes it. */
private fun composeOnce(content: @Composable () -> Unit) {
    val recomposer = Recomposer(Dispatchers.Unconfined)
    val composition = Composition(NothingApplier, recomposer)
    try {
        composition.setContent(content)
    } finally {
        composition.dispose()
        recomposer.cancel()
    }
}

private object NothingApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) = Unit
    override fun insertBottomUp(index: Int, instance: Unit) = Unit
    override fun remove(index: Int, count: Int) = Unit
    override fun move(from: Int, to: Int, count: Int) = Unit
    override fun onClear() = Unit
}
