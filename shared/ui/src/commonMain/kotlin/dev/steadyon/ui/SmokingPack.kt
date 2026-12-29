package dev.steadyon.ui

import androidx.compose.runtime.Composable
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
    )
}

/** An unknown ID is the person's own words, or comes from a newer version. */
@Composable
fun triggerName(id: String): String = SmokingPack.triggers[id]?.let { stringResource(it) } ?: id
