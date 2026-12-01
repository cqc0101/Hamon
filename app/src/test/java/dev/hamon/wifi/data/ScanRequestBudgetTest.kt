package dev.hamon.wifi.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanRequestBudgetTest {
    @Test fun requestsAreSpacedAndSurviveForegroundRestarts() {
        val budget = ScanRequestBudget()
        assertEquals(0L, budget.waitMillis(0))
        budget.recordAttempt(0)
        assertEquals(35_000L, budget.waitMillis(0))
        assertEquals(34_000L, budget.waitMillis(1_000))
        assertEquals(0L, budget.waitMillis(35_000))
        budget.recordAttempt(35_000)
        budget.recordAttempt(70_000)
        budget.recordAttempt(105_000)
        assertEquals(20_000L, budget.waitMillis(120_000))
        assertEquals(0L, budget.waitMillis(140_000))
        assertEquals(0L, budget.waitMillis(300_000))
    }
}
