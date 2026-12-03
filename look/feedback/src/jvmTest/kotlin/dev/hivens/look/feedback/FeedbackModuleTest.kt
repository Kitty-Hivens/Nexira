package dev.hivens.look.feedback

import dev.hivens.look.feedback.api.Feedback
import dev.hivens.look.feedback.api.FeedbackApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedbackModuleTest {

    @Test
    fun `the module brings the feedback axis under its API's id, named in every language it ships`() {
        assertEquals(FeedbackApi.ID, FeedbackModule.id)
        assertEquals(listOf<Any>(Feedback), FeedbackModule.contributions)
        assertEquals(mapOf(FeedbackApi.ID to FeedbackApi.VERSION), FeedbackModule.provides)
        assertEquals(mapOf(FeedbackApi.ID to setOf("dev.hivens.look.feedback.api")), FeedbackModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), FeedbackModule.strings.tables.keys)
        assertTrue(FeedbackModule.strings.tables.values.all { Feedback.label in it }, "the axis is named in every language the module ships")
    }
}
