package dev.hivens.pack.ui.kit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A loader is named by the module that brings it, and nothing here guesses at a name. */
class LoaderNamesTest {

    private val names = LoaderNames(linkedMapOf("unheard" to "UnHeard Of"))

    @Test
    fun `a loader nobody here has heard of writes its own name, whatever case a record spells it in`() {
        assertEquals("UnHeard Of", names["unheard"])
        assertEquals("UnHeard Of", names["Unheard"])
        assertTrue("unheard" in names)
    }

    @Test
    fun `one that is not brought in is shown by its id`() {
        assertEquals("neoforge", names["neoforge"])
        assertFalse("neoforge" in names)
    }

    @Test
    fun `what a catalogue lists among the loaders and no module brings has a name still`() {
        assertEquals("OptiFine", names["optifine"])
        assertFalse("optifine" in names)
    }
}
