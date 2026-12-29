package dev.hivens.pack.ui.kit

import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOperationView
import dev.hivens.packs.api.SourceOperation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What is done to a pack reads in the person's language, in every language that ships, and never as a key. */
class PackOperationTextTest {
    private val refusals = listOf(null, *SourceOperation.entries.toTypedArray()).map { OperationStatus.SourceRefused("Shelf", it) }
    private val said = refusals + listOf(
        OperationStatus.Running(1, 4, "a.jar"), OperationStatus.Done("7"), OperationStatus.Repaired(9, 1), OperationStatus.Repaired(9, 1, listOf("b.jar")),
        OperationStatus.Failed("disk full"), OperationStatus.Refused(InstanceWork.Update), OperationStatus.GameRunning, OperationStatus.PreviewStale,
        OperationStatus.Incomplete,
    )

    @Test
    fun `every outcome reads in every shipped language, each its own way`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val s = kitStrings(language)
            PackOperationKind.entries.forEach { kind ->
                val texts = said.map { checkNotNull(PackOperationView(kind, it).text(s)) { "$language $kind $it" } }
                texts.forEach { assertFalse(it.startsWith("pack"), "$language has the text and not the key: $it") }
                assertEquals(texts.size, texts.toSet().size, "$language says each its own way")
            }
            refusals.forEach { assertTrue("Shelf" in PackOperationView(PackOperationKind.Update, it).text(s).orEmpty(), language) }
        }
    }

    @Test
    fun `an operation with nothing to say says nothing`() {
        val s = kitStrings("en")
        listOf(OperationStatus.Running(0, 0), OperationStatus.Done(), OperationStatus.Cancelled).forEach {
            assertEquals(null, PackOperationView(PackOperationKind.Check, it).text(s))
        }
    }
}
