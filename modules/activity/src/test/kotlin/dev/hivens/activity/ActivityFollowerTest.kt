package dev.hivens.activity

import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityReport
import dev.hivens.activity.api.ActivitySource
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every module's work is on the board for as long as the module is brought in. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityFollowerTest {

    private class Source(override val id: String) : ActivitySource {
        override val label: String = id
        override val key: SourceKey<List<ActivityReport>> = SourceKey("$id.key")
    }

    private fun running(key: String) = ActivityReport(key, ActivityKind.Other, key, ActivityPhase.Running(1, 2))

    private val lists = HashMap<String, MutableStateFlow<List<ActivityReport>>>()
    private val taken = MutableStateFlow<List<TakenContribution<ModuleContribution>>>(emptyList())

    private fun TestScope.followed(): ActivityBoard = ActivityBoard(backgroundScope).also { board ->
        ActivityFollower(taken, board, backgroundScope) { key -> lists[key.id] }.start()
        runCurrent()
    }

    private fun ActivityBoard.titles() = activities.value.map { it.title }

    @Test
    fun `the work of every module is one list, and leaves with its module`() = runTest {
        val packs = Source("packs")
        val worlds = Source("worlds")
        lists["packs.key"] = MutableStateFlow(listOf(running("install")))
        lists["worlds.key"] = MutableStateFlow(listOf(running("backup")))
        taken.value = listOf(TakenContribution("m.packs", packs), TakenContribution("m.worlds", worlds))
        val board = followed()
        assertEquals(setOf("install", "backup"), board.titles().toSet())

        taken.value = listOf(TakenContribution("m.packs", packs))
        runCurrent()
        assertEquals(listOf("install"), board.titles())

        lists.getValue("worlds.key").value = listOf(running("late"))
        runCurrent()
        assertEquals(listOf("install"), board.titles(), "a module that left is not listened to")
    }

    @Test
    fun `a module loaded again is read again`() = runTest {
        lists["packs.key"] = MutableStateFlow(listOf(running("old")))
        taken.value = listOf(TakenContribution("m.packs", Source("packs")))
        val board = followed()

        lists["packs.key"] = MutableStateFlow(listOf(running("new")))
        taken.value = listOf(TakenContribution("m.packs", Source("packs")))
        runCurrent()

        assertEquals(listOf("new"), board.titles())
    }

    @Test
    fun `a source nothing answers leaves the others alone`() = runTest {
        lists["packs.key"] = MutableStateFlow(listOf(running("install")))
        taken.value = listOf(TakenContribution("m.broken", Source("broken")), TakenContribution("m.packs", Source("packs")))

        assertEquals(listOf("install"), followed().titles())
    }
}
