package dev.steadyon.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

private class License(val title: String, val paragraphs: List<String>)

/** Written by scripts/licenses.py: "#### Title", then the text. */
@Composable
private fun licenses(): List<License> = produceState(emptyList<License>()) {
    value = Res.readBytes("files/licenses.txt").decodeToString().removePrefix("#### ").split("\n#### ").map {
        License(it.substringBefore('\n'), it.substringAfter('\n').trim().split("\n\n"))
    }
}.value

@Composable
fun LicensesPage(open: (String) -> Unit, onBack: () -> Unit) {
    val all = licenses()
    Page(stringResource(Res.string.licenses_title), onBack) {
        Text(stringResource(Res.string.licenses_note))
        Column { all.forEachIndexed { index, license -> ListRow(license.title) { open("${Routes.LICENSE}/$index") } } }
    }
}

/** Some texts have over 100,000 characters, so only the visible part is drawn. */
@Composable
fun LicensePage(index: Int, onBack: () -> Unit) {
    val license = licenses().getOrNull(index)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TextButton(onBack, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(Res.string.back)) }
        if (license != null) LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { Heading(license.title) }
            items(license.paragraphs) { Text(it) }
        }
    }
}
