package dev.hivens.ui.activity

import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.ui.i18n.NexiraStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What the pill's measure zone says, which is the one place a phase turns into
 * words. The zone used to print [ActivityPhase.Failed.reason] as the sentence,
 * and that reason is an exception message: a player on a Russian interface read
 * `neoforge for Minecraft 1.21.1 is installed by its official installer, which
 * this device cannot run` under a Russian title. The contract calls the reason
 * machine text for the frontend to speak in its own voice, so this pins that the
 * voice is the string table's and in the language the rest of the screen is in.
 */
class ActivityPillWordsTest {

    private fun activity(phase: ActivityPhase) = Activity(
        key = "install:Create",
        kind = ActivityKind.Install,
        title = "Create",
        iconUrl = null,
        phase = phase,
        startedAtMillis = 0,
        updatedAtMillis = 0,
    )

    private val reason = "neoforge for Minecraft 1.21.1 is installed by its official installer"

    @Test
    fun `a failure is said in the launcher's own words, in the interface's language`() {
        for (tag in listOf("en", "ru", "de", "ja")) {
            val s = NexiraStrings.shipped(tag)
            val said = activity(ActivityPhase.Failed(reason)).measure(s)
            assertEquals(s.text("activityPillFailed"), said, "the failure must read as the launcher's own word in $tag")
            assertFalse(said.orEmpty().contains("installer"), "the exception message must not be the sentence in $tag")
        }
    }

    @Test
    fun `a failure with no reason at all still says what happened`() {
        val s = NexiraStrings.shipped("ru")
        assertEquals(s.text("activityPillFailed"), activity(ActivityPhase.Failed(null)).measure(s))
    }

    @Test
    fun `a job in flight still counts its work, and names its file before it knows the size`() {
        val s = NexiraStrings.shipped("en")
        assertEquals("34 of 97", activity(ActivityPhase.Running(34, 97)).measure(s))
        assertEquals("create.jar", activity(ActivityPhase.Running(0, 0, "create.jar")).measure(s))
    }

    @Test
    fun `the word exists in every language that ships`() {
        for (tag in listOf("en", "ru", "de", "ja")) {
            val said = NexiraStrings.shipped(tag).text("activityPillFailed")
            assertTrue(said.isNotBlank() && said != "activityPillFailed", "$tag has no word for a failed job")
        }
    }
}
