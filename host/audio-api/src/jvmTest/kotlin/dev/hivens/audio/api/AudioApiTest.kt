package dev.hivens.audio.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class AudioApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.audioApi")) { "the build did not pass nexira.audioApi" }
        assertEquals(AudioApi.VERSION, ApiVersion.parse(stamped))
    }

    /** The id is what a manifest names, so it is held here rather than left to a reading of the source. */
    @Test
    fun `the api is named by the id a manifest uses`() {
        assertEquals("nexira.audio", AudioApi.ID)
    }

    /**
     * The contract finds its provider itself, and this module's own class path carries none, so what
     * it finds is the contract's own empty answer rather than a null for every caller to branch on.
     */
    @Test
    fun `with no provider on the class path the output found is the empty one`() {
        assertSame(AudioOutput.None, AudioOutput.found)
    }

    /**
     * A build with no provider still has something to hand a decoder, and what it hands answers the
     * contract's own "open your own line" rather than making every call site branch.
     */
    @Test
    fun `the empty output opens nothing, whatever is asked of it`() {
        for (role in AudioRole.entries) {
            for (latency in AudioLatency.entries) {
                assertNull(AudioOutput.None.open(AudioStream(role, latency)))
                assertNull(AudioOutput.None.open(AudioStream(role, latency, "a track")))
            }
        }
    }

    /** A caller that chooses neither depth nor name gets the picture's depth and says nothing. */
    @Test
    fun `what a stream does not say is the picture's depth and no name`() {
        val want = AudioStream(AudioRole.Video)
        assertEquals(AudioLatency.Balanced, want.latency)
        assertNull(want.name)
    }

    /** What a caller asks for reaches the provider as it was given, since a person reads the name. */
    @Test
    fun `the whole request reaches the provider`() {
        var asked: AudioStream? = null
        val output = AudioOutput { want -> asked = want; null }
        assertNull(output.open(AudioStream(AudioRole.Interface, AudioLatency.Low, "Обновление")))
        assertEquals(AudioStream(AudioRole.Interface, AudioLatency.Low, "Обновление"), asked)
    }

    /**
     * The desktop reads the role as policy, so every kind of sound the launcher makes has to be
     * expressible. A video announcing itself as music is paused by a key meant for the music player.
     */
    @Test
    fun `every kind of sound the launcher makes has a role`() {
        assertEquals(
            setOf(AudioRole.Music, AudioRole.Video, AudioRole.Interface, AudioRole.Notification),
            AudioRole.entries.toSet(),
        )
    }

    @Test
    fun `a provider that cannot tell never says an output is lost`() {
        var said = 0
        AudioOutput { null }.onLost { said++ }.close()
        assertEquals(0, said)
    }
}
