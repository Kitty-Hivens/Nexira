package dev.hivens.catalogue.kit

import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.SkipReason
import kotlin.test.Test
import kotlin.test.assertEquals

class InstallProblemTest {
    @Test
    fun `a refused install is offered as it was, and only one that went wrong is offered again`() {
        InstallRefusal.entries.forEach { assertEquals(CardPhase.Offered, InstallProblem.Refused(it).phase, "$it") }
        listOf(InstallProblem.NoBuild, InstallProblem.NotLanded, InstallProblem.LeftOut(SkipReason.NameTaken), InstallProblem.SourceCannotInstall)
            .forEach { assertEquals(CardPhase.Failed, it.phase, "$it") }
    }
}
