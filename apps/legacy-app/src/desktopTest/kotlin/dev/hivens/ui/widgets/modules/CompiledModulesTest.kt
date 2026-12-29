package dev.hivens.ui.widgets.modules

import dev.hivens.module.api.CompiledModule
import java.io.File
import java.lang.classfile.ClassFile
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the build is made of, as the class path says it. */
class CompiledModulesTest {

    /** A module that does not name itself is not in the launcher, and nothing else would say so. */
    @Test
    fun `every module on the class path has named itself`() {
        val contract = CompiledModule::class.java.name.replace('.', '/')
        val there = System.getProperty("java.class.path").split(File.pathSeparator).map(::File)
            .filter { it.isFile && it.extension == "jar" && "/build/libs/" in it.invariantSeparatorsPath }
            .flatMap { jar ->
                ZipFile(jar).use { zip ->
                    zip.entries().asSequence().filter { it.name.endsWith("Module.class") || it.name.endsWith("Controls.class") }
                        .map { ClassFile.of().parse(zip.getInputStream(it).readBytes()) }
                        .filter { read -> read.interfaces().any { it.asInternalName() == contract } && read.fields().any { it.fieldName().equalsString("INSTANCE") } }
                        .map { it.thisClass().asInternalName().replace('/', '.') }.toList()
                }
            }
        assertTrue(there.size > 100, "only ${there.size} modules were found to compare with")
        assertEquals(there.toSortedSet(), CompiledModules.map { it.javaClass.name }.toSortedSet())
    }

    @Test
    fun `they come by their ids, whatever the order of the class path, and no id is taken twice`() {
        val ids = CompiledModules.map { it.id }
        assertEquals(ids.sorted(), ids)
        assertEquals(ids.distinct(), ids)
    }
}
