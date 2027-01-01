package dev.steadyon.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The only content pack in version 1.
 *
 * Never add packs for alcohol, opioids or benzodiazepines without clinical review: stopping these suddenly can be
 * dangerous, and an app must not encourage it.
 */
object SmokingPack {
    const val ID = "smoking"
    const val QUITLINE = "18007848669"
    const val CDC_URL = "https://www.cdc.gov/tobacco/campaign/tips/quit-smoking/index.html"
    const val SMOKEFREE_URL = "https://smokefree.gov"

    /** Average US price of a pack with all taxes, and of a disposable vape. Sources and dates are in docs/CONTENT_SOURCES.md. */
    const val PACK_PRICE_USD = "10.15"
    const val VAPE_PRICE_USD = "14.07"

    /** Stored IDs never change. Only the wording may. */
    val triggers: Map<String, StringResource> = linkedMapOf(
        "coffee" to Res.string.trigger_coffee,
        "meal" to Res.string.trigger_meal,
        "stress" to Res.string.trigger_stress,
        "boredom" to Res.string.trigger_boredom,
        "driving" to Res.string.trigger_driving,
        "social" to Res.string.trigger_social,
        "drinks" to Res.string.trigger_drinks,
        "waking" to Res.string.trigger_waking,
        "low" to Res.string.trigger_low,
        "nearby" to Res.string.trigger_nearby,
    )
}

/** Whether the person vapes rather than smokes. Only the wording and the cost questions differ. */
val LocalVaping = staticCompositionLocalOf { false }

/** The longest the watch accepts, see MAX_TRIGGER_LENGTH in the protocol. */
const val MAX_OWN_TRIGGER = 40

/** Triggers in the person's own words, used before. */
val LocalOwnTriggers = staticCompositionLocalOf { emptyList<String>() }

@Composable
fun words(smoking: StringResource, vaping: StringResource, vararg values: Any): String =
    stringResource(if (LocalVaping.current) vaping else smoking, *values)

/** An unknown ID is the person's own words, or comes from a newer version. */
@Composable
fun triggerName(id: String): String =
    if (id == "nearby") words(Res.string.trigger_nearby, Res.string.trigger_nearby_vape) else SmokingPack.triggers[id]?.let { stringResource(it) } ?: id
