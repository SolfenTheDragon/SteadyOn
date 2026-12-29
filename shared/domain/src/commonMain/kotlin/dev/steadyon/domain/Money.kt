package dev.steadyon.domain

import kotlin.math.abs
import kotlin.math.roundToLong

/** [prefix] is what goes before an amount. [cents] is false where prices have no smaller unit in daily use. */
data class Currency(val code: String, val prefix: String, val cents: Boolean = true)

/** US dollar first, then by code. */
val currencies: List<Currency> = listOf(
    Currency("USD", "$"),
    Currency("AED", "AED "), Currency("ARS", "AR$"), Currency("AUD", "A$"), Currency("BRL", "R$"), Currency("CAD", "CA$"),
    Currency("CHF", "CHF "), Currency("CLP", "CLP$", cents = false), Currency("CNY", "CN¥"), Currency("COP", "COL$", cents = false),
    Currency("CZK", "CZK "), Currency("DKK", "DKK "), Currency("EGP", "EGP "), Currency("EUR", "€"), Currency("GBP", "£"),
    Currency("HKD", "HK$"), Currency("HUF", "HUF ", cents = false), Currency("IDR", "Rp", cents = false), Currency("ILS", "₪"),
    Currency("INR", "₹"), Currency("JPY", "¥", cents = false), Currency("KRW", "₩", cents = false), Currency("MXN", "MX$"),
    Currency("MYR", "RM"), Currency("NGN", "₦"), Currency("NOK", "NOK "), Currency("NZD", "NZ$"), Currency("PHP", "₱"),
    Currency("PKR", "Rs "), Currency("PLN", "PLN "), Currency("RON", "RON "), Currency("SAR", "SAR "), Currency("SEK", "SEK "),
    Currency("SGD", "S$"), Currency("THB", "฿"), Currency("TRY", "₺"), Currency("TWD", "NT$", cents = false), Currency("UAH", "₴"),
    Currency("VND", "₫", cents = false), Currency("ZAR", "R"),
)

private fun currency(code: String) = currencies.firstOrNull { it.code == code } ?: Currency(code, "$code ")

private fun grouped(whole: Long): String = whole.toString().reversed().chunked(3).joinToString(",").reversed()

fun formatMoney(micros: Long, code: String): String {
    val currency = currency(code)
    if (!currency.cents) return currency.prefix + grouped((abs(micros) / 1_000_000.0).roundToLong())
    val cents = (abs(micros) / 10_000.0).roundToLong()
    return "${currency.prefix}${grouped(cents / 100)}.${(cents % 100).toString().padStart(2, '0')}"
}

/** Whole units, rounded down, for the Today screen. Small amounts keep their cents. */
fun formatMoneyShort(micros: Long, code: String): String {
    val currency = currency(code)
    return if (currency.cents && micros < 10_000_000) formatMoney(micros, code) else currency.prefix + grouped(micros / 1_000_000)
}
