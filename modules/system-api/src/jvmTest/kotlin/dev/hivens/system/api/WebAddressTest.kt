package dev.hivens.system.api

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Links reaching the platform opener come out of pack descriptions and mod
 * metadata, so the label a user clicks and the target it carries are written by
 * someone else.
 */
class WebAddressTest {

    @Test
    fun `ordinary web links open`() {
        assertTrue(isWebAddress("https://modrinth.com/mod/sodium"))
        assertTrue(isWebAddress("http://example.com/page?q=1#frag"))
        // Scheme comparison is case-insensitive per RFC 3986.
        assertTrue(isWebAddress("HTTPS://example.com"))
    }

    @Test
    fun `a local file is not opened`() {
        assertFalse(isWebAddress("file:///home/user/.ssh/id_rsa"))
        assertFalse(isWebAddress("file:///etc/passwd"))
    }

    @Test
    fun `schemes the platform would hand to some other application are refused`() {
        // Each of these has a registered handler on a normal desktop, and none
        // of them is what a link in a mod description is for.
        assertFalse(isWebAddress("smb://server/share"))
        assertFalse(isWebAddress("javascript:alert(1)"))
        assertFalse(isWebAddress("data:text/html,<script>1</script>"))
        assertFalse(isWebAddress("mailto:someone@example.com"))
        assertFalse(isWebAddress("ssh://host"))
    }

    @Test
    fun `text that is not a URL at all is refused`() {
        assertFalse(isWebAddress(""))
        assertFalse(isWebAddress("   "))
        assertFalse(isWebAddress("modrinth.com/mod/sodium"), "no scheme means nothing decides the handler")
        assertFalse(isWebAddress("not a url"))
    }
}
