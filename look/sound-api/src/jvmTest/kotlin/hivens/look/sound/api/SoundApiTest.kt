package hivens.look.sound.api

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import hivens.sound.api.LocalSoundOut
import hivens.sound.api.SoundClip
import hivens.sound.api.SoundLoop
import hivens.sound.api.SoundOut
import hivens.widget.model.ApiVersion
import kotlinx.coroutines.Dispatchers
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SoundApiTest {

    private val blip = SoundClip.mono(48_000, floatArrayOf(0.5f, -0.5f))

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.lookSoundApi")) { "the build did not pass nexira.lookSoundApi" }
        assertEquals(SoundApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the compiled module brings the sound axis, answered in its own type with the base answers when none is chosen`() {
        assertEquals(listOf<Any>(Sound), SoundModule.contributions)
        assertEquals("sound", Sound.id)
        assertEquals(SoundApi.VERSION, Sound.contract)
        assertEquals(SoundAnswers::class, Sound.type)
        assertSame(SoundAnswers.BASE, Sound.base)
        assertEquals(mapOf(SoundApi.ID to SoundApi.VERSION), SoundModule.provides)
        assertEquals(mapOf(SoundApi.ID to setOf("hivens.look.sound.api")), SoundModule.apiPackages)
        assertTrue(SoundModule.strings.tables.values.all { Sound.label in it }, "the axis is named in every language the module ships")
    }

    @Test
    fun `every rule of the answers is filled by the builder and asked through Sound`() {
        fun members(type: Class<*>) = type.declaredMethods
            .filter { Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name.substringBefore('-').removePrefix("get").removePrefix("set").replaceFirstChar(Char::lowercaseChar) }
            .toSet()
        assertEquals(setOf("cue"), members(SoundAnswers::class.java))
        assertEquals(setOf("cue"), members(SoundAnswers.Builder::class.java))
        assertEquals(setOf("cue", "label"), members(Sound::class.java))
    }

    @Test
    fun `with no provider nothing is heard`() {
        SoundRole.entries.forEach { assertNull(SoundAnswers.BASE.cue(it), "$it") }
    }

    @Test
    fun `a rule left alone keeps that of the answers it is built over`() {
        val press = SoundCue(blip)
        val pressing = SoundAnswers.build { cue = { if (it == SoundRole.Press) press else null } }
        assertSame(press, pressing.cue(SoundRole.Press))
        assertNull(pressing.cue(SoundRole.Hover))
        val over = SoundAnswers.build(over = pressing) {}
        assertSame(press, over.cue(SoundRole.Press))
    }

    @Test
    fun `a cue's gain is never negative and its spread stays within a half`() {
        assertFailsWith<IllegalArgumentException> { SoundCue(blip, gain = -1f) }
        assertFailsWith<IllegalArgumentException> { SoundCue(blip, pitchSpread = 0.6f) }
    }

    @Test
    fun `a widget plays the look's cue through the composition's output, at a pitch within the spread, and nothing without one`() {
        val played = ArrayList<Triple<SoundClip, Float, Float>>()
        val out = object : SoundOut {
            override fun play(clip: SoundClip, gain: Float, pan: Float, pitch: Float) {
                played += Triple(clip, gain, pitch)
            }

            override fun loop(clip: SoundClip, gain: Float, pan: Float): SoundLoop = SoundLoop.Silent
        }
        val answers = SoundAnswers.build { cue = { if (it == SoundRole.Letter) SoundCue(blip, gain = 0.3f, pitchSpread = 0.1f) else null } }
        val players = HashMap<String, (Float) -> Unit>()
        composeOnce {
            CompositionLocalProvider(LocalSoundOut provides out, Sound.local provides answers) {
                players["letter"] = rememberSound(SoundRole.Letter)
                players["press"] = rememberSound(SoundRole.Press)
            }
        }
        repeat(50) { players.getValue("letter")(0f) }
        players.getValue("press")(0f)
        assertEquals(50, played.size, "the press the look makes no sound for played nothing")
        assertTrue(played.all { it.first === blip && it.second == 0.3f && it.third in 0.9f..1.1f })
        assertTrue(played.map { it.third }.toSet().size > 1, "the pitch moves from one letter to the next")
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
