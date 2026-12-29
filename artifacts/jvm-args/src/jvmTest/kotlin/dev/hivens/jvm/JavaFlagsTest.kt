package dev.hivens.jvm

import kotlin.test.Test
import kotlin.test.assertEquals

class JavaFlagsTest {

    private fun refused(javaMajor: Int, args: String) = JavaFlags.refusedBy(javaMajor, args.split(' '))

    @Test
    fun `the generations of ZGC are named to 21, 22 and 23 alone`() {
        val typed = "-XX:+UseZGC -XX:+ZGenerational -Xmx4G"
        for (major in listOf(17, 24, 25, 27)) assertEquals(listOf("-XX:+ZGenerational"), refused(major, typed), "Java $major")
        for (major in 21..23) assertEquals(emptyList(), refused(major, typed), "Java $major")
        assertEquals(listOf("-XX:-ZGenerational"), refused(25, "-XX:-ZGenerational"), "switched off it is the same option")
    }

    @Test
    fun `Java 8 has neither collector and no archive of an application`() {
        assertEquals(listOf("-XX:+UseZGC", "-XX:+ZGenerational"), refused(8, "-XX:+UseZGC -XX:+ZGenerational"))
        assertEquals(
            listOf("-XX:+UseShenandoahGC", "-XX:ShenandoahGCHeuristics=compact"),
            refused(8, "-XX:+UnlockExperimentalVMOptions -XX:+UseShenandoahGC -XX:ShenandoahGCHeuristics=compact"),
        )
        assertEquals(listOf("-XX:+UseShenandoahGC"), refused(8, "-XX:+UseShenandoahGC -XX:+UseZGC").filter(JavaFlags::variesByBuild), "some builds of it have this one alone")
        assertEquals(listOf("-XX:ArchiveClassesAtExit=/a.jsa"), refused(8, "-XX:ArchiveClassesAtExit=/a.jsa"))
        assertEquals(listOf("-XX:SharedArchiveFile=/a.jsa"), refused(8, "-XX:SharedArchiveFile=/a.jsa"))
        assertEquals(emptyList(), refused(8, "-XX:+UnlockDiagnosticVMOptions -XX:SharedArchiveFile=/a.jsa"), "there it is a diagnostic option")
    }

    @Test
    fun `an option of no known Java is refused, and one not on the list is left to the person`() {
        assertEquals(listOf("-XX:+AutoSharedArchiveAtExit"), refused(25, "-XX:+AutoSharedArchiveAtExit"))
        assertEquals(emptyList(), refused(8, "-XX:+SomeNewThing -Dx=UseZGC -XX:MaxGCPauseMillis=50"))
    }

    @Test
    fun `every preset starts on the Javas it is offered for`() {
        for (preset in JvmArgsPresets.all) for (major in listOf(8, 17, 21, 25).filter { it >= preset.minJavaVersion }) {
            assertEquals(emptyList(), JavaFlags.refusedBy(major, preset.config.toArgs(major)), "${preset.id} on Java $major")
        }
    }
}
