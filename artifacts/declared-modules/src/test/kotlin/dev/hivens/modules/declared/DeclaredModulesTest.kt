package dev.hivens.modules.declared

import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import java.util.Collections
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

object LateModule : CompiledModule {
    override val id = "test.late"
    override val name = id
    override val contributions: List<ModuleContribution> = emptyList()
}

object EarlyModule : CompiledModule {
    override val id = "test.early"
    override val name = id
    override val contributions: List<ModuleContribution> = emptyList()
}

class DeclaredModulesTest {

    /** A class path where one file for each of [files] holds its lines. */
    private fun declaring(vararg files: List<String>): ClassLoader {
        val there = files.map { lines ->
            createTempDirectory("declared").resolve(DeclaredModules.FILE).apply { parent.createDirectories() }.also { it.writeText(lines.joinToString("\n", postfix = "\n\n")) }
        }
        return object : ClassLoader(javaClass.classLoader) {
            override fun getResources(name: String) = Collections.enumeration(there.map { it.toUri().toURL() })
        }
    }

    @Test
    fun `they come by their ids, whatever the order of the class path, and one named twice is one`() {
        val late = LateModule.javaClass.name
        assertEquals(listOf(EarlyModule, LateModule), DeclaredModules.of(declaring(listOf(late, late), listOf(EarlyModule.javaClass.name), listOf(late))))
    }

    @Test
    fun `one that is not there stops the start by its name`() {
        assertTrue("gone.Module" in assertFailsWith<ClassNotFoundException> { DeclaredModules.of(declaring(listOf("gone.Module"))) }.message.orEmpty())
    }
}
