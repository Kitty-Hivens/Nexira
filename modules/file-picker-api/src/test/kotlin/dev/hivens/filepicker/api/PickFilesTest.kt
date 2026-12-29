package dev.hivens.filepicker.api

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** How a caller's wait in [pickFiles] reaches the window that answers it. */
class PickFilesTest {

    /** A window's pick command that holds the request and counts how often the caller stopped waiting. */
    private class FakeWindow {
        var request: FilePick? = null
        var cancelled = 0
        val command: (FilePick) -> Unit = { pick ->
            request = pick
            pick.onCancel { cancelled++ }
        }
    }

    private class Named(override val name: String) : PickedFile {
        override val extension: String get() = name.substringAfterLast('.', "")
        override val path: String? get() = null
        override fun openStream(): InputStream = InputStream.nullInputStream()
    }

    @Test
    fun `a cancelled caller cancels the window's wait`() = runTest {
        val window = FakeWindow()
        val caller = async(start = CoroutineStart.UNDISPATCHED) { pickFiles(window.command, FileRequest()) }
        assertNotNull(window.request, "the window got the request")
        assertEquals(0, window.cancelled)

        caller.cancel()

        assertEquals(1, window.cancelled, "the window heard that the caller stopped waiting, once")
    }

    @Test
    fun `an answered caller never reads as cancelled`() = runTest {
        val window = FakeWindow()
        val caller = async(start = CoroutineStart.UNDISPATCHED) { pickFiles(window.command, FileRequest()) }
        val file = Named("pack.mrpack")
        assertNotNull(window.request).answer(Result.success(listOf(file)))

        assertEquals(listOf<PickedFile>(file), caller.await().getOrThrow())
        assertEquals(0, window.cancelled)
    }

    @Test
    fun `a window that hears late is told at once`() {
        val pick = FilePick(FileRequest()) { }
        pick.cancel()
        var cancelled = 0
        pick.onCancel { cancelled++ }
        assertEquals(1, cancelled, "a caller that left before the window listened still reaches it")
        pick.cancel()
        assertEquals(1, cancelled, "a second cancel runs nothing again")
    }

    @Test
    fun `an answer after the caller left goes nowhere`() = runTest {
        val window = FakeWindow()
        val caller = async(start = CoroutineStart.UNDISPATCHED) { pickFiles(window.command, FileRequest()) }
        caller.cancel()
        assertNotNull(window.request).answer(Result.success(emptyList()))
        assertTrue(caller.isCancelled)
    }
}
