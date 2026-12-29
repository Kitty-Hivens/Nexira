package dev.hivens.activity.nx

import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
            val s = words(tag)
            val said = activity(ActivityPhase.Failed(reason)).measure(s)
            assertEquals(s.text("activityPillFailed"), said, "the failure must read as the launcher's own word in $tag")
            assertFalse(said.orEmpty().contains("installer"), "the exception message must not be the sentence in $tag")
        }
    }

    @Test
    fun `a failure with no reason at all still says what happened`() {
        val s = words("ru")
        assertEquals(s.text("activityPillFailed"), activity(ActivityPhase.Failed(null)).measure(s))
    }

    @Test
    fun `a job in flight still counts its work, and names its file before it knows the size`() {
        val s = words("en")
        assertEquals("34 of 97", activity(ActivityPhase.Running(34, 97)).measure(s))
        assertEquals("create.jar", activity(ActivityPhase.Running(0, 0, "create.jar")).measure(s))
    }

    /** A launch getting ready used to read `sync` and `auth` here, whatever the language. */
    @Test
    fun `a job with neither a size nor a file says what is being done`() {
        for (tag in listOf("en", "ru", "de", "ja")) {
            val s = words(tag)
            val said = (ActivityKind.entries - ActivityKind.Other).map { activity(ActivityPhase.Running(0, 0)).copy(kind = it).measure(s) }
            assertEquals(said.size, said.filterNotNull().filterNot { it.startsWith("activityPill") }.toSet().size, "$tag says $said")
        }
        assertNull(activity(ActivityPhase.Running(0, 0)).copy(kind = ActivityKind.Other).measure(words("en")))
    }

    @Test
    fun `an end says how it ended`() {
        val s = words("ru")
        assertEquals("Отменено", activity(ActivityPhase.Cancelled).measure(s))
        assertEquals("Готово", activity(ActivityPhase.Succeeded).measure(s))
    }

    @Test
    fun `the word exists in every language that ships`() {
        for (tag in listOf("en", "ru", "de", "ja")) {
            val said = words(tag).text("activityPillFailed")
            assertTrue(said.isNotBlank() && said != "activityPillFailed", "$tag has no word for a failed job")
        }
    }

    @Test
    fun `the largest work is named whichever began last, and a failure before any`() {
        fun named(vararg phases: ActivityPhase) = worthNaming(phases.map(::activity))?.phase
        val pack = ActivityPhase.Running(90, 100)
        val mod = ActivityPhase.Running(0, 1)
        assertEquals(pack, named(pack, mod))
        assertEquals(mod, named(mod, ActivityPhase.Succeeded), "what is done is no longer news beside what runs")
        assertEquals(mod, named(ActivityPhase.Running(1, 1), mod), "of two equals the newest")
        assertEquals(ActivityPhase.Failed(reason), named(ActivityPhase.Failed(reason), pack))
        assertNull(named())
    }

    /** A second import after one that failed went on unseen behind the failure, as "+1". */
    @Test
    fun `a failure gives way to work begun after it, and is named again once that is over`() {
        val failure = activity(ActivityPhase.Failed(reason)).copy(key = "first", startedAtMillis = 1_000, updatedAtMillis = 2_000)
        val beside = activity(ActivityPhase.Running(1, 900)).copy(key = "beside", startedAtMillis = 1_500, updatedAtMillis = 9_000)
        val second = activity(ActivityPhase.Running(1, 10)).copy(key = "second", startedAtMillis = 3_000, updatedAtMillis = 9_000)
        assertEquals("first", worthNaming(listOf(failure, beside))?.key)
        assertEquals("second", worthNaming(listOf(failure, beside, second))?.key)
        assertEquals("first", worthNaming(listOf(failure, beside, second.copy(phase = ActivityPhase.Succeeded)))?.key)
    }
}
