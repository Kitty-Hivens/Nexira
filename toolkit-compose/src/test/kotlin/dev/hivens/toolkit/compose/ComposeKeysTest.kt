package dev.hivens.toolkit.compose

import androidx.compose.ui.input.key.Key
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tables, read without a window.
 *
 * Worth a test of its own because a key table is where a silent mistake lives: a wrong entry draws nothing, throws
 * nothing and is only found by somebody pressing that key and nothing happening.
 */
class ComposeKeysTest {

    /** A key the platform names and the table forgot would arrive as a letter nobody pressed. */
    @Test
    fun `every key the platform names has a Compose key, and only Unknown is unknown`() {
        val wrong = PlatformKey.entries.filter { it != PlatformKey.Unknown && composeKey(it) == Key.Unknown }
        assertTrue(wrong.isEmpty(), "these keys fall through to Unknown: $wrong")
        assertEquals(Key.Unknown, composeKey(PlatformKey.Unknown))
    }

    /** Two platform keys mapping to one Compose key would make one of them act as the other. */
    @Test
    fun `no two keys land on the same Compose key, apart from the modifier sides`() {
        val mapped = PlatformKey.entries.filter { it != PlatformKey.Unknown }.map { composeKey(it) }
        assertEquals(mapped.size, mapped.toSet().size, "two platform keys share a Compose key")
    }

    @Test
    fun `the letters and the digits are themselves and not each other`() {
        assertEquals(Key.A, composeKey(PlatformKey.A))
        assertEquals(Key.Z, composeKey(PlatformKey.Z))
        assertEquals(Key.Zero, composeKey(PlatformKey.Digit0))
        assertEquals(Key.Nine, composeKey(PlatformKey.Digit9))
    }

    /** Middle is Compose's Tertiary, which is the one name in the table that is not the same word. */
    @Test
    fun `every pointer button has a Compose button`() {
        val mapped = PointerButton.entries.map { composeButton(it) }
        assertEquals(mapped.size, mapped.toSet().size, "two buttons share a Compose button")
    }
}
