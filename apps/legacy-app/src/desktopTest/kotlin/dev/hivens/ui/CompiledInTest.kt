package dev.hivens.ui

import dev.hivens.test.stopThenDelete
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.flowSource
import dev.hivens.services.ScopeLevel
import dev.hivens.ui.widgets.modules.HOST_ID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a module that opens another's contribution hears of that module: in, with all its keys, or not. */
@Tag("integration")
class CompiledInTest {

    private val dir: Path = Files.createTempDirectory("compiled-in")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    private val shelf = SourceKey<Int>("test.shelf.level", ScopeLevel.App)
    private val own = SourceKey<Int>("test.squatter.own", ScopeLevel.App)

    private class Answers(override val id: String, private val key: SourceKey<Int>, private val value: Int) : KeyContribution {
        override val label: String = id
        override fun declare(keys: ModuleKeys) = keys.source(key) { flowSource(MutableStateFlow(value)) }
    }

    private class Module(override val id: String, override val contributions: List<ModuleContribution>) : CompiledModule {
        override val name: String = id
    }

    @Test
    fun `every module of the build is in from the start, and one it does not carry is not`() {
        ModuleAppLevel(dir, listOf(Module("test.shelf", listOf(Answers("shelf", shelf, 1)))), scope).use { shell ->
            assertEquals(1, shell.value(shelf))
            assertTrue(shell.bringIn.bringIn("test.shelf"))
            assertTrue(shell.bringIn.bringIn(HOST_ID), "the host is in, with what it offers")
            assertFalse(shell.bringIn.bringIn("someone.jar"))
        }
    }

    @Test
    fun `a module refused a key another holds is answered as not in, and keeps the keys that went in`() {
        val squatter = Module("test.squatter", listOf(Answers("own", own, 2), Answers("taken", shelf, -1)))
        ModuleAppLevel(dir, listOf(Module("test.shelf", listOf(Answers("shelf", shelf, 1))), squatter), scope).use { shell ->
            assertFalse(shell.bringIn.bringIn("test.squatter"))
            assertEquals(2, shell.value(own))
            assertEquals(1, shell.value(shelf), "the first to declare it keeps it")
            assertTrue(shell.bringIn.bringIn("test.shelf"))
        }
    }
}
