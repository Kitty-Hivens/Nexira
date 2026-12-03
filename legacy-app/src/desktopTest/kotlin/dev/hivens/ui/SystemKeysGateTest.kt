package dev.hivens.ui

import dev.hivens.widget.api.SystemKeys
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A link fired through the host's [SystemKeys.OpenUrl] reaches the browser only where it is http(s), whoever fired it:
 * an address from a third party's description, a sign-in provider or a news feed may name a local file or a share.
 */
class SystemKeysGateTest {

    private val opened = ArrayList<String>()
    private val commands = uiCommandRegistry({}, {}, {}, browse = { opened += it })

    @Test
    fun `an http(s) link opens`() {
        commands.dispatch(SystemKeys.OpenUrl, "https://modrinth.com/mod/sodium")
        commands.dispatch(SystemKeys.OpenUrl, "http://example.org")
        assertEquals(listOf("https://modrinth.com/mod/sodium", "http://example.org"), opened)
    }

    @Test
    fun `any other address is refused`() {
        listOf("file:///etc/passwd", "smb://share/x", "javascript:alert(1)", "not a link", "").forEach {
            commands.dispatch(SystemKeys.OpenUrl, it)
        }
        assertEquals(emptyList(), opened)
    }
}
