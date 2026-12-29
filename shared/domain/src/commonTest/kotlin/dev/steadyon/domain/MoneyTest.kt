package dev.steadyon.domain

import dev.steadyon.domain.EventKind.Use
import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyTest {
    @Test
    fun usesEachCurrencysOwnForm() {
        assertEquals("$10.15", formatMoney(10_150_000, "USD"))
        assertEquals("£1,234.50", formatMoney(1_234_500_000, "GBP"))
        assertEquals("¥580", formatMoney(580_000_000, "JPY"))
        assertEquals("XYZ 2.00", formatMoney(2_000_000, "XYZ"))
    }

    @Test
    fun shortFormNeverRoundsUp() {
        assertEquals("$9.99", formatMoneyShort(9_990_000, "USD"))
        assertEquals("$24", formatMoneyShort(24_990_000, "USD"))
        assertEquals("₫1,250,000", formatMoneyShort(1_250_000_900_000, "VND"))
        assertEquals("¥5", formatMoneyShort(5_900_000, "JPY"))
    }

    @Test
    fun codesAreUnique() = assertEquals(currencies.size, currencies.map { it.code }.toSet().size)

    /** A $15 vape that lasts 5 days costs $3 a day, and a day with any vaping saves nothing. */
    @Test
    fun vapingSavingsCountDaysNotTimes() {
        val h = habit("2026-01-01", perDay = 1.0, cost = 3_000_000).copy(unit = VAPE_UNIT, currency = "EUR")
        assertEquals(Savings.Saved(12_000_000, "EUR"), stats(h, "2026-01-05T00:00").savings)
        val sameDay = arrayOf(event(Use, "2026-01-02T09:00"), event(Use, "2026-01-02T15:00"), event(Use, "2026-01-02T21:00"))
        assertEquals(Savings.Saved(9_000_000, "EUR"), stats(h, "2026-01-05T00:00", *sameDay).savings)
    }

    @Test
    fun cuttingDownOnVapingHasNoUsualCount() {
        val h = habit("2026-01-01", Goal.CutDown, perDay = 1.0, cost = 3_000_000).copy(unit = VAPE_UNIT)
        assertEquals(CutDownProgress(2.0, null, 0.0), stats(h, "2026-01-03T12:00", event(Use, "2026-01-01T09:00"), event(Use, "2026-01-02T09:00")).cutDown)
    }
}
