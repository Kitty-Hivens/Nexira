package dev.hivens.pack.page.settings

import dev.hivens.jvm.JvmConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class ArgsChangeTest {

    @Test
    fun `what is written is told apart from what the pack has`() {
        val change = argsChange("-Dmine=1  -XX:+UseG1GC", listOf("-XX:+UseZGC", "-Dmine=1"))
        assertEquals(listOf("-XX:+UseZGC"), change.added)
        assertEquals(listOf("-XX:+UseG1GC"), change.dropped)
    }

    @Test
    fun `the builder opened and applied as it is changes nothing`() {
        for (stored in listOf("", "-Dmine=1 -XX:+UseG1GC -XX:MaxGCPauseMillis=30")) {
            val change = argsChange(stored, JvmConfig.fromArgs(stored).toArgs())
            assertEquals(emptyList(), change.added + change.dropped, stored)
        }
    }
}
