package dev.hivens.ui.utils

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Pins the single entry point into the native file dialogs.
 *
 * A picker opened straight off FileKit gets no owner window, and an ownerless
 * dialog on Windows can open behind a maximized launcher: a button that looks
 * dead, with nothing in the log to say the dialog ever ran. The failure is
 * invisible in review because the call reads perfectly fine on its own. What is
 * wrong is the settings it does not pass. So the rule is structural: every call
 * site asks the window through [dev.hivens.widget.api.WindowKeys.PickFiles], and only
 * the host's side in [dev.hivens.ui.utils.pick] opens FileKit's dialogs, with the
 * owner supplied and a failed dialog turned into a logged failure.
 */
class FilePickerCallSitesTest {

    private val sourceRoots = listOf("desktopMain", "jvmSharedMain", "androidMain").map { File("src/$it/kotlin") }
    private val sharedRoot = File("src/jvmSharedMain/kotlin")
    private val helper = "dev/hivens/ui/utils/FilePickers.kt"

    /** The host's side is one declaration with a platform implementation per host, so the sanctioned sites are all three files. */
    private val sanctioned = setOf(
        helper,
        "dev/hivens/ui/utils/FilePickers.desktop.kt",
        "dev/hivens/ui/utils/FilePickers.android.kt",
    )

    /** Where the window answers [dev.hivens.widget.api.WindowKeys.PickFiles], the one caller of the host's side. */
    private val windowHost = "dev/hivens/ui/host/HostedWindow.kt"

    /** Paths are compared with `/` so the helper is excluded on Windows too, where [File.path] separates with `\`. */
    private fun sources(): Sequence<Pair<String, File>> =
        sourceRoots.asSequence().filter { it.isDirectory }.flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .map { it.relativeTo(root).invariantSeparatorsPath to it }
        }

    private fun sourcesOutsideHelper(): Sequence<Pair<String, File>> =
        sources().filterNot { (path, _) -> path in sanctioned }

    private val fileKitPicker = Regex("""\bopen(File|Directory)Picker\b""")

    @Test
    fun `the picker helper is where the sources live`() {
        assertTrue(
            sharedRoot.isDirectory,
            "expected the shared sources at ${sharedRoot.absolutePath}, this test reads them as text",
        )
        assertTrue(File(sharedRoot, helper).isFile, "$helper is the only sanctioned FileKit call site")
        assertTrue(
            "WindowKeys.PickFiles" in File(sharedRoot, windowHost).readText(),
            "$windowHost is expected to answer WindowKeys.PickFiles for every window it hosts",
        )
    }

    @Test
    fun `no screen opens a file picker without the window`() {
        val offenders = sourcesOutsideHelper()
            .filter { (_, file) -> fileKitPicker.containsMatchIn(file.readText()) }
            .map { (path, _) -> path }
            .toList()

        assertEquals(
            emptyList(),
            offenders,
            "these call FileKit's openFilePicker or openDirectoryPicker directly, so their dialog has no owner " +
                "window and no failure log: ask the window through WindowKeys.PickFiles and pickFiles instead",
        )
    }

    @Test
    fun `the host's side is reached only through the window`() {
        val hostSide = Regex("""\bimport dev\.hivens\.ui\.utils\.(pick|rememberFileDialogOwner|FileDialogOwner|FileDialogSettings)\b""")
        val offenders = sourcesOutsideHelper()
            .filterNot { (path, _) -> path == windowHost }
            .filter { (_, file) -> hostSide.containsMatchIn(file.readText()) }
            .map { (path, _) -> path }
            .toList()

        assertEquals(
            emptyList(),
            offenders,
            "these reach the host's dialog code past the window: fire WindowKeys.PickFiles through pickFiles " +
                "so the dialog is owned by the window the widget is drawn in",
        )
    }

    @Test
    fun `dialog settings are not hand-built outside the helper`() {
        val offenders = sourcesOutsideHelper()
            .filter { (_, file) -> "FileKitDialogSettings(" in file.readText() }
            .map { (path, _) -> path }
            .toList()

        assertEquals(
            emptyList(),
            offenders,
            "a hand-built FileKitDialogSettings leaves parentWindow null: ask the window through " +
                "WindowKeys.PickFiles so the dialog is owned by the launcher window",
        )
    }
}
