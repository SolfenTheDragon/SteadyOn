package dev.steadyon.ui

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import dev.steadyon.domain.Habit
import dev.steadyon.domain.VAPE_UNIT
import dev.steadyon.domain.currencies
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the person typed. [covers] is the cigarettes in a pack, or the days one vape lasts. */
data class Amounts(
    val vaping: Boolean = false,
    val perDay: String = "",
    val price: String = SmokingPack.PACK_PRICE_USD,
    val covers: String = "20",
    val currency: String = "USD",
) {
    val valid: Boolean get() = listOf(perDay, price, covers).all { it.isBlank() || parseAmount(it) != null }
    val answered: Boolean get() = if (vaping) covers.isNotBlank() else perDay.isNotBlank()

    val unit: String get() = if (vaping) VAPE_UNIT else "cigarette"
    val baseline: Double? get() = if (vaping) 1.0.takeIf { costPerUnit != null } else parseAmount(perDay)
    val costPerUnit: Long?
        get() {
            val total = parseAmount(price) ?: return null
            val parts = parseAmount(covers)?.takeIf { it > 0 } ?: return null
            return (total / parts * 1_000_000).toLong()
        }

    val usesAverage: Boolean get() = price.isNotEmpty() && price == average(vaping, currency)

    /** A pack price means nothing for a vape, so changing product always starts from the average. */
    fun withVaping(on: Boolean): Amounts =
        if (on == vaping) this else copy(vaping = on, price = average(on, currency), covers = if (on) "" else "20")

    /** A price typed in another currency would be wrong by a lot, so it is cleared, not converted. */
    fun withCurrency(code: String): Amounts =
        if (code == currency) this else copy(currency = code, price = average(vaping, code))

    fun cleared(): Amounts = Amounts(vaping = vaping, currency = currency, price = average(vaping, currency), covers = if (vaping) "" else "20")

    companion object {
        /** Known only for the US. Elsewhere the person fills it in. */
        fun average(vaping: Boolean, currency: String): String = when {
            currency != "USD" -> ""
            vaping -> SmokingPack.VAPE_PRICE_USD
            else -> SmokingPack.PACK_PRICE_USD
        }

        fun of(habit: Habit, settings: Map<String, String>): Amounts {
            val start = Amounts(
                habit.vaping, if (habit.vaping) "" else habit.baselineUnitsPerDay?.let(::formatAmount).orEmpty(),
                average(habit.vaping, habit.currency), if (habit.vaping) "" else "20", habit.currency,
            )
            val cost = habit.costPerUnitMicros ?: return start
            val saved = start.copy(price = settings[Settings.PRICE].orEmpty(), covers = settings[Settings.PRICE_COVERS].orEmpty())
            if (saved.costPerUnit == cost) return saved
            // Set up before the typed price was kept, or restored from a file.
            val covers = if (habit.vaping) 1 else 20
            val cents = (cost * covers + 5_000) / 10_000
            return start.copy(price = "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}", covers = covers.toString())
        }

        val Saver = listSaver<Amounts, Any>(
            { listOf(it.vaping, it.perDay, it.price, it.covers, it.currency) },
            { Amounts(it[0] as Boolean, it[1] as String, it[2] as String, it[3] as String, it[4] as String) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductChoices(vaping: Boolean, onChoose: (Boolean) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(stringResource(Res.string.product_cigarettes), !vaping) { onChoose(false) }
        Choice(stringResource(Res.string.product_vapes), vaping) { onChoose(true) }
    }

@Composable
fun AmountFields(amounts: Amounts, onChange: (Amounts) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val averageNote = stringResource(if (amounts.vaping) Res.string.price_average_vape else Res.string.price_average).takeIf { amounts.usesAverage }
    if (!amounts.vaping) NumberField(amounts.perDay, stringResource(Res.string.usual_per_day)) { onChange(amounts.copy(perDay = it)) }
    NumberField(
        amounts.price, stringResource(if (amounts.vaping) Res.string.vape_price else Res.string.pack_price, amounts.currency), averageNote,
    ) { onChange(amounts.copy(price = it)) }
    NumberField(amounts.covers, stringResource(if (amounts.vaping) Res.string.vape_days else Res.string.pack_size)) { onChange(amounts.copy(covers = it)) }
    QuietButton(stringResource(Res.string.currency_button, amounts.currency), Modifier.fillMaxWidth()) { choosing = true }
    if (choosing) AlertDialog(
        { choosing = false },
        title = { Text(stringResource(Res.string.currency_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // US dollar first, then by the name people read.
                val named = currencies.map { it to stringResource(currencyNames.getValue(it.code)) }
                (named.take(1) + named.drop(1).sortedBy { it.second }).forEach { (currency, name) ->
                    OptionRow(name, currency.code, currency.code == amounts.currency) {
                        onChange(amounts.withCurrency(currency.code))
                        choosing = false
                    }
                }
            }
        },
        confirmButton = { TextButton({ choosing = false }) { Text(stringResource(Res.string.cancel)) } },
    )
}

private val currencyNames: Map<String, StringResource> = mapOf(
    "USD" to Res.string.currency_usd,
    "AED" to Res.string.currency_aed,
    "ARS" to Res.string.currency_ars,
    "AUD" to Res.string.currency_aud,
    "BRL" to Res.string.currency_brl,
    "CAD" to Res.string.currency_cad,
    "CHF" to Res.string.currency_chf,
    "CLP" to Res.string.currency_clp,
    "CNY" to Res.string.currency_cny,
    "COP" to Res.string.currency_cop,
    "CZK" to Res.string.currency_czk,
    "DKK" to Res.string.currency_dkk,
    "EGP" to Res.string.currency_egp,
    "EUR" to Res.string.currency_eur,
    "GBP" to Res.string.currency_gbp,
    "HKD" to Res.string.currency_hkd,
    "HUF" to Res.string.currency_huf,
    "IDR" to Res.string.currency_idr,
    "ILS" to Res.string.currency_ils,
    "INR" to Res.string.currency_inr,
    "JPY" to Res.string.currency_jpy,
    "KRW" to Res.string.currency_krw,
    "MXN" to Res.string.currency_mxn,
    "MYR" to Res.string.currency_myr,
    "NGN" to Res.string.currency_ngn,
    "NOK" to Res.string.currency_nok,
    "NZD" to Res.string.currency_nzd,
    "PHP" to Res.string.currency_php,
    "PKR" to Res.string.currency_pkr,
    "PLN" to Res.string.currency_pln,
    "RON" to Res.string.currency_ron,
    "SAR" to Res.string.currency_sar,
    "SEK" to Res.string.currency_sek,
    "SGD" to Res.string.currency_sgd,
    "THB" to Res.string.currency_thb,
    "TRY" to Res.string.currency_try,
    "TWD" to Res.string.currency_twd,
    "UAH" to Res.string.currency_uah,
    "VND" to Res.string.currency_vnd,
    "ZAR" to Res.string.currency_zar,
)
