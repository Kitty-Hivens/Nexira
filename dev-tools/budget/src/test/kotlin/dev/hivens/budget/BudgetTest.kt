package dev.hivens.budget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BudgetTest {
    private val budget = Budget(frames = 1.0, processor = 2.0, memory = 400)

    private fun over(cost: Cost) = budget.judge(cost).filterNot { it.holds }.map { it.what }

    @Test
    fun `what is at the limit still holds`() = assertTrue(over(Cost(1.0, 2.0, 400)).isEmpty())

    @Test
    fun `each cost is held to its own limit`() {
        assertEquals(listOf("Frames a second"), over(Cost(60.0, 2.0, 400)))
        assertEquals(listOf("Processor, % of a core"), over(Cost(1.0, 33.0, 400)))
        assertEquals(listOf("Memory, MB"), over(Cost(1.0, 2.0, 401)))
    }

    @Test
    fun `memory nobody could read does not pass`() = assertEquals(listOf("Memory, MB"), over(Cost(0.0, 0.0, null)))
}
