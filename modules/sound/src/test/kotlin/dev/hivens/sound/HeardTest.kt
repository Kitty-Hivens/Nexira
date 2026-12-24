package dev.hivens.sound

import dev.hivens.sound.api.SoundClip
import dev.hivens.sound.api.SoundSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When the sounds are heard, and how loud. */
@OptIn(ExperimentalCoroutinesApi::class)
class HeardTest {
    private val mixer = SoundMixer({ null }, preferredRate = 48_000, threaded = false)
    private val settings = MutableStateFlow(SoundSettings())
    private val playing = MutableStateFlow(false)
    private val music = MutableStateFlow(false)
    private val flat = SoundClip.mono(48_000, FloatArray(4_800) { 0.5f })

    /** How loud a sound started now comes out. */
    private fun loudness(): Float {
        mixer.settle()
        mixer.play(flat)
        val out = FloatArray(2 * 4_800)
        val _ = mixer.render(out, 4_800)
        return out.maxOf(::abs)
    }

    @Test
    fun `nothing is heard until it is asked for, and then at the volume set`() = runTest(UnconfinedTestDispatcher()) {
        val heard = heard(mixer, settings, playing, music, backgroundScope)
        assertFalse(heard.value)
        assertEquals(0f, loudness())
        settings.value = SoundSettings(enabled = true, volume = 0.5f)
        assertTrue(heard.value)
        assertEquals(0.25f, loudness(), 0.01f)
        settings.value = SoundSettings(enabled = true, volume = 0f)
        assertFalse(heard.value)
    }

    @Test
    fun `a game silences them and music puts them under itself`() = runTest(UnconfinedTestDispatcher()) {
        settings.value = SoundSettings(enabled = true, volume = 1f)
        val heard = heard(mixer, settings, playing, music, backgroundScope)
        assertTrue(heard.value, "right from the first read")
        music.value = true
        assertTrue(heard.value)
        assertEquals(0.5f * UNDER_MUSIC, loudness(), 0.01f)
        music.value = false
        playing.value = true
        assertFalse(heard.value)
        assertEquals(0f, loudness())
        playing.value = false
        assertEquals(0.5f, loudness(), 0.01f)
    }
}
