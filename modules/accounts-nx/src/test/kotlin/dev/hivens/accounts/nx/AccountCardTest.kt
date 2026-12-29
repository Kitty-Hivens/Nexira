package dev.hivens.accounts.nx

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the card lists and where it stands. */
class AccountCardTest {

    private val providers = listOf(ProviderView("microsoft", "Microsoft", ProviderView.DEVICE_CODE), ProviderView("smartycraft", "SmartyCraft", ProviderView.PASSWORD))
    private fun account(provider: String, name: String) = AccountView(provider, accountId = "id-$name", name = name, uuid = "id-$name")

    @Test
    fun `each provider has its first account chosen, and choosing another moves no row`() {
        val zed = account("smartycraft", "Zed")
        val ann = account("smartycraft", "ann")
        val steve = account("microsoft", "Steve")
        val before = byProvider(listOf(zed, steve, ann), providers)
        assertEquals(listOf("microsoft", "smartycraft"), before.map { it.providerKey }, "in the order the providers are offered")
        assertEquals(listOf(steve, zed), before.map { it.chosen })

        val after = byProvider(listOf(ann, steve, zed), providers)
        assertEquals(before.map { it.accounts }, after.map { it.accounts })
        assertEquals(ann, after.last().chosen)
    }

    @Test
    fun `an account of a provider this build does not offer is listed last`() {
        val far = account("elsewhere", "Far")
        assertEquals(listOf("smartycraft", "elsewhere"), byProvider(listOf(far, account("smartycraft", "Zed")), providers).map { it.providerKey })
    }

    @Test
    fun `a provider with no form here is not offered`() {
        val elsewhere = ProviderView("elsewhere", "Elsewhere", ProviderView.PASSWORD)
        val others = listOf(ProviderView("name-only", "A name", ProviderView.OFFLINE), elsewhere, ProviderView("later", "Later", "a way of later"))
        assertEquals(providers + elsewhere, ways(providers + others), "a form is by the way of signing in and not by whose it is")
    }

    @Test
    fun `a stage is neither black nor glaring, whatever the skin`() {
        for (colour in listOf(Color.Black, Color.White, Color(0xFF2FA3A8))) for (light in listOf(0.16f, 0.34f)) {
            val ground = staged(colour, light)
            assertTrue(ground.luminance() in 0.005f..0.5f, "$colour brought to $light: $ground")
        }
    }

    @Test
    fun `a session is an account's by its uuid, or by its name where there is none`() {
        val steve = account("microsoft", "Steve")
        assertTrue(steve.isOf(SessionView("Renamed", "id-Steve", "microsoft", offline = false)))
        assertFalse(steve.isOf(SessionView("Steve", "id-Steve", "smartycraft", offline = false)))
        assertTrue(AccountView("smartycraft", "Zed", "Zed", "").isOf(SessionView("Zed", "", "smartycraft", offline = false)))
    }

    @Test
    fun `the card stands beside the rail, inside the window, and unfolds from the button`() {
        val origin = mutableStateOf(TransformOrigin.Center)
        val place = BesideAnchor(8, origin)
        fun at(anchor: IntRect, card: IntSize) = place.calculatePosition(anchor, IntSize(1000, 600), LayoutDirection.Ltr, card)

        assertEquals(IntOffset(72, 100), at(IntRect(0, 100, 64, 154), IntSize(300, 400)))
        assertEquals(0f, origin.value.pivotFractionX)
        assertEquals(IntOffset(72, 192), at(IntRect(0, 500, 64, 554), IntSize(300, 400)), "up as far as it takes to fit")
        assertEquals(IntOffset(628, 100), at(IntRect(936, 100, 1000, 154), IntSize(300, 400)), "to the left of a rail on the right")
        assertEquals(1f, origin.value.pivotFractionX)
        assertEquals(IntOffset(42, 100), at(IntRect(0, 100, 64, 154), IntSize(950, 400)), "over a rail that leaves no room on either side")
        assertEquals(8, at(IntRect(0, 100, 64, 154), IntSize(300, 900)).y, "a card taller than the window starts at its top")
    }
}
