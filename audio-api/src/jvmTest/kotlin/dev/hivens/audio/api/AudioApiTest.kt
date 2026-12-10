package dev.hivens.audio.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
     * The connection behind the output is the process's, so a second window or a second player must
     * read the same one rather than open another row in the mixer.
     */
    @Test
    fun `the output lives at the application's level`() {
        assertEquals(ScopeLevel.App, AudioKeys.Output.level)
        assertEquals("audio.output", AudioKeys.Output.id)
    }

    /**
     * A build with no provider still has something to hand a decoder, and what it hands answers the
     * contract's own "open your own line" rather than making every call site branch.
     */
    @Test
    fun `the empty output opens nothing at every depth`() {
        assertNull(AudioOutput.None.sink())
        for (latency in AudioLatency.entries) {
            assertNull(AudioOutput.None.sink(latency))
            assertNull(AudioOutput.None.sink(latency, "a track"))
        }
    }

    /** The convenience overloads are what a caller that chooses neither gets, and they are the picture's. */
    @Test
    fun `the default depth is the one a picture wants and the default stream says nothing`() {
        var asked: AudioLatency? = null
        var named: String? = "unset"
        val output = AudioOutput { latency, name -> asked = latency; named = name; null }

        assertNull(output.sink())
        assertEquals(AudioLatency.Balanced, asked)
        assertNull(named)

        named = "unset"
        assertNull(output.sink(AudioLatency.Relaxed))
        assertEquals(AudioLatency.Relaxed, asked)
        assertNull(named)
    }

    /** What a stream says it is playing reaches the provider as it was given, since a person reads it. */
    @Test
    fun `the name a caller gives reaches the provider`() {
        var named: String? = null
        val output = AudioOutput { _, name -> named = name; null }
        assertNull(output.sink(AudioLatency.Low, "Обновление"))
        assertEquals("Обновление", named)
    }
}
