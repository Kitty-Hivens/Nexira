package dev.hivens.audio.libsound

import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.audio.api.AudioApi
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.libsound.LatencyProfile
import dev.hivens.libsound.MediaRole
import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What the provider says about itself, which is what a loader reads before it loads anything. */
class AudioLibsoundModuleTest {

    @Test
    fun `it answers the audio api at the version the contract declares`() {
        assertEquals(mapOf(AudioApi.ID to AudioApi.VERSION), AudioLibsoundModule.provides)
    }

    /**
     * The version in the artifact's manifest is written by the build, and the one the contract
     * declares is in the source. A provider that answers a version it was not built against is a
     * refusal at load time with nothing to read, so the two are held equal here.
     */
    @Test
    fun `the manifest version and the contract agree`() {
        val stamped = requireNotNull(System.getProperty("nexira.audioApi")) { "the build did not pass nexira.audioApi" }
        assertEquals(AudioApi.VERSION, ApiVersion.parse(stamped))
    }

    /** The contract finds the implementation itself, so the module hands nothing over by any other road. */
    @Test
    fun `it carries no contribution, because the contract finds its implementation`() {
        assertTrue(AudioLibsoundModule.contributions.isEmpty(), "no key, no service, nothing for an application to wire")
        assertEquals(setOf(AppInformationApi.ID), AudioLibsoundModule.requires.keys, "it needs whose streams these are, and nothing else")
        assertTrue(AudioLibsoundModule.contributionKinds.isEmpty(), "it takes nothing from other modules")
    }

    /**
     * What a caller of the contract gets when this module is on the class path: this implementation,
     * found through its registration, with nothing in between that an application had to set up.
     */
    @Test
    fun `the contract finds this provider when it is on the class path`() {
        assertIs<LibsoundOutput>(AudioOutput.found)
    }

    @Test
    fun `it is named in every language the launcher ships`() {
        assertEquals(setOf("en", "ru", "de", "ja"), AudioLibsoundModule.strings.tables.keys)
        assertTrue(
            AudioLibsoundModule.strings.tables.values.all { AudioLibsoundModule.name in it },
            "the module is named in every language it ships",
        )
    }

    /**
     * The launcher says how deep a stream may buffer in its own words, and this is where that
     * becomes libsound's. Exhaustive on purpose: a depth added to the contract should stop the
     * compiler here rather than fall through to whatever the backend defaults to.
     */
    @Test
    fun `every depth the contract names maps onto one of libsound's`() {
        val output = LibsoundOutput()
        assertEquals(LatencyProfile.LOW, output.profileOf(AudioLatency.Low))
        assertEquals(LatencyProfile.BALANCED, output.profileOf(AudioLatency.Balanced))
        assertEquals(LatencyProfile.RELAXED, output.profileOf(AudioLatency.Relaxed))
        assertEquals(3, AudioLatency.entries.size, "a new depth needs a line above and one in profileOf")
    }

    /**
     * The desktop acts on the role rather than displaying it, so every kind of sound the launcher makes has to
     * reach the server as itself. Exhaustive on purpose: a role added to the contract should stop the compiler
     * here rather than arrive as whatever the mapping falls through to.
     */
    @Test
    fun `every role the contract names maps onto one of libsound's`() {
        val output = LibsoundOutput()
        assertEquals(MediaRole.MUSIC, output.roleOf(AudioRole.Music))
        assertEquals(MediaRole.VIDEO, output.roleOf(AudioRole.Video))
        assertEquals(MediaRole.EVENT, output.roleOf(AudioRole.Interface))
        assertEquals(MediaRole.NOTIFICATION, output.roleOf(AudioRole.Notification))
        assertEquals(4, AudioRole.entries.size, "a new role needs a line above and one in roleOf")
    }
}
