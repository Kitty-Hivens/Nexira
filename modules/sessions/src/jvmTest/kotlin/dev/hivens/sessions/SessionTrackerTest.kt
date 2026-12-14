package dev.hivens.sessions

import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackSource
import dev.hivens.packs.api.PackView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionTrackerTest {

    private var now = 1_000L
    private val tracker = SessionTracker { now }
    private val library = listOf(PackView(id = "a", name = "Alpha", source = PackSource("Local", "a"), iconUrl = "icon", folder = "a", createdAtEpochSecond = 0))

    @Test
    fun `a game is a session while it runs and while it stops, and not before or after`() {
        assertTrue(tracker.next(mapOf("a" to PackLaunch.Preparing), library).isEmpty())
        assertEquals(setOf("a"), tracker.next(mapOf("a" to PackLaunch.Running), library).keys)
        assertTrue(tracker.next(mapOf("a" to PackLaunch.Stopping), library).getValue("a").stopping)
        assertTrue(tracker.next(mapOf("a" to PackLaunch.Failed), library).isEmpty())
    }

    @Test
    fun `a session keeps the time it was first seen, and a game started again gets a new one`() {
        assertEquals(1_000L, tracker.next(mapOf("a" to PackLaunch.Running), library).getValue("a").startedAtEpochMillis)
        now = 5_000L
        assertEquals(1_000L, tracker.next(mapOf("a" to PackLaunch.Running), library).getValue("a").startedAtEpochMillis)
        val _ = tracker.next(emptyMap(), library)
        assertEquals(5_000L, tracker.next(mapOf("a" to PackLaunch.Running), library).getValue("a").startedAtEpochMillis)
    }

    @Test
    fun `a session is named as the library names its pack, and by its id where the library does not list it`() {
        val sessions = tracker.next(mapOf("a" to PackLaunch.Running, "b" to PackLaunch.Running), library)
        assertEquals("Alpha", sessions.getValue("a").name)
        assertEquals("icon", sessions.getValue("a").iconUrl)
        assertEquals("b", sessions.getValue("b").name)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the source follows the launches as they change`() = runTest(UnconfinedTestDispatcher()) {
        val launches = MutableStateFlow<Map<String, PackLaunch>>(emptyMap())
        val sessions = sessionsOf(launches, MutableStateFlow(library), backgroundScope) { now }
        assertTrue(sessions.value.isEmpty())
        launches.value = mapOf("a" to PackLaunch.Running)
        assertEquals("Alpha", sessions.value.getValue("a").name)
    }
}
