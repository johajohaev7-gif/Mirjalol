package uz.mirjalol.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPolicyTest {
    @Test fun readIsAllowed() {
        assertEquals(PermissionDecision.Allowed, PermissionPolicy.evaluate(ActionRequest("weather.get", RiskLevel.READ, "ob-havo")))
    }

    @Test fun realTradeNeedsStrongConfirmation() {
        val d = PermissionPolicy.evaluate(ActionRequest("trading.place_order", RiskLevel.CRITICAL, "BTC sotib olish 100$"))
        assertTrue(d is PermissionDecision.NeedsConfirmation)
        assertEquals(ConfirmationRule.CONFIRM_WITH_AUTH, (d as PermissionDecision.NeedsConfirmation).rule)
    }

    @Test fun externalChangeNeedsConfirmation() {
        val d = PermissionPolicy.evaluate(ActionRequest("shop.update_price", RiskLevel.EXTERNAL_CHANGE, "narx"))
        assertEquals(ConfirmationRule.CONFIRM_ONCE, (d as PermissionDecision.NeedsConfirmation).rule)
    }
}
