package dev.hivens.ui.utils

import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.PickedFile
import dev.hivens.widget.api.pickFiles
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The window waits for its dialogs on its own scope, and the caller that asked still owns the wait: leaving the page
 * cancels the dialog's wait, as it did when the dialog ran in the caller's coroutine.
 */
class FilePickAnswerTest {

    /** A dialog that stays open until it is cancelled, and says when it was. */
    private class OpenDialog {
        val opened = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val open: suspend (FileRequest) -> Result<List<PickedFile>> = {
            opened.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
    }

    private class Named(override val name: String) : PickedFile {
        override val extension: String get() = name.substringAfterLast('.', "")
        override val path: String? get() = null
        override fun openStream(): InputStream = InputStream.nullInputStream()
    }

    @Test
    fun `a cancelled caller cancels the dialog the window waits on`() = runTest {
        val window = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))
        val dialog = OpenDialog()
        val caller = async(start = CoroutineStart.UNDISPATCHED) { pickFiles({ window.answer(it, dialog.open) }, FileRequest()) }
        withTimeout(5_000) { dialog.opened.await() }

        caller.cancel()

        withTimeout(5_000) { dialog.cancelled.await() }
        assertTrue(window.coroutineContext[Job]!!.isActive, "the window lives on, only its dialog went")
        window.cancel()
    }

    @Test
    fun `the window going answers the caller with nothing`() = runTest {
        val window = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))
        val dialog = OpenDialog()
        val caller = async(start = CoroutineStart.UNDISPATCHED) { pickFiles({ window.answer(it, dialog.open) }, FileRequest()) }
        withTimeout(5_000) { dialog.opened.await() }

        window.cancel()

        assertEquals(emptyList(), caller.await().getOrThrow(), "a dialog the window took back reads as a cancel")
        assertTrue(dialog.cancelled.isCompleted)
    }

    @Test
    fun `what the dialog picks reaches the caller`() = runTest {
        val window = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))
        val file = Named("pack.mrpack")
        val answer = pickFiles({ window.answer(it) { Result.success(listOf(file)) } }, FileRequest())
        assertEquals(listOf<PickedFile>(file), answer.getOrThrow())
        window.cancel()
    }
}
