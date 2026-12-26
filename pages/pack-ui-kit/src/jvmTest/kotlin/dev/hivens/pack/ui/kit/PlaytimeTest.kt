package dev.hivens.pack.ui.kit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaytimeTest {

    @Test
    fun `time played keeps its minutes, under an hour and over it`() {
        assertNull(kitStrings("en").playtime(59))
        assertEquals("42 min", kitStrings("en").playtime(42 * 60))
        assertEquals("2 h", kitStrings("en").playtime(2 * 3600 + 30))
        assertEquals("1 ч 59 мин", kitStrings("ru").playtime(3600 + 59 * 60))
    }
}
