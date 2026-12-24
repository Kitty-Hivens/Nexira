package dev.hivens.system.info

import dev.hivens.clipboard.api.Clipboard
import dev.hivens.opener.api.Opener
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.ModuleKeysResult
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.registerModuleKeys
import dev.hivens.services.ContributedServices
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.system.api.SystemKeys
import java.nio.file.Files
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

/** What the system does for a module, and what it refuses. */
@OptIn(HostApi::class)
class SystemDoorsTest {

    private val opened = ArrayList<String>()

    private inner class Desktop(override val opensFiles: Boolean = true) : Opener {
        override fun open(url: String) {
            opened += url
        }
    }

    /** An app whose system is [opener] and [clipboard]. */
    private fun app(opener: Opener?, clipboard: (() -> Clipboard?)? = null): LevelScope {
        val sources = SourceRegistry()
        val commands = CommandRegistry()
        val result = registerModuleKeys("nexira.system.info", { SystemDoors({ opener }, clipboard) }, sources, commands, ContributedServices())
        assertFalse(result is ModuleKeysResult.Refused, "$result")
        return LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands)
    }

    @Test
    fun `an http(s) address is opened, and any other is refused whoever asked`() {
        val open = assertNotNull(app(Desktop()).findCommand(SystemKeys.OpenUrl))
        for (url in listOf("https://modrinth.com/mod/sodium", "file:///etc/passwd", "http://example.org", "smb://share/x", "javascript:alert(1)", "")) open.run(url)
        assertEquals(listOf("https://modrinth.com/mod/sodium", "http://example.org"), opened)
    }

    @Test
    fun `a folder is made before it is opened`() {
        val folder = Files.createTempDirectory("doors").resolve("crash-reports")
        assertNotNull(app(Desktop()).findCommand(SystemKeys.OpenFolder)).run(folder.toString())
        assertTrue(folder.exists())
        assertEquals(listOf(folder.toUri().toString()), opened)
    }

    @Test
    fun `what the system cannot do is not answered`() {
        val phone = app(Desktop(opensFiles = false))
        assertNotNull(phone.findCommand(SystemKeys.OpenUrl))
        assertNull(phone.findCommand(SystemKeys.OpenFolder), "a phone's other applications cannot see the launcher's folders")
        assertNull(phone.findCommand(SystemKeys.OpenFile))
        assertNull(phone.findCommand(SystemKeys.CopyText), "nothing here holds a clipboard")
        assertNull(app(null).findCommand(SystemKeys.OpenUrl))
    }
}
