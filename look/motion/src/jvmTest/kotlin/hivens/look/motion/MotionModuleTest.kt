package hivens.look.motion

import hivens.look.motion.api.Motion
import hivens.look.motion.api.MotionApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MotionModuleTest {

    @Test
    fun `the module brings the motion axis under its API's id, named in every language it ships`() {
        assertEquals(MotionApi.ID, MotionModule.id)
        assertEquals(listOf<Any>(Motion), MotionModule.contributions)
        assertEquals(mapOf(MotionApi.ID to MotionApi.VERSION), MotionModule.provides)
        assertEquals(mapOf(MotionApi.ID to setOf("hivens.look.motion.api")), MotionModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), MotionModule.strings.tables.keys)
        assertTrue(MotionModule.strings.tables.values.all { Motion.label in it }, "the axis is named in every language the module ships")
    }
}
