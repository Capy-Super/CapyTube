package app.capytube.ui

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** The languages the Capy apps speak. "" follows the phone. Each is written in its own language. */
private val Languages = listOf("" to null, "en" to "English", "vi" to "Tiếng Việt")

/**
 * Picks the app's language over the phone's, through Android's own per-app setting, so it is
 * also what the phone's settings show for the app. Android restarts the screen in the new language.
 */
@Composable
fun LanguagePicker(title: String, auto: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locales = remember { context.getSystemService(LocaleManager::class.java) }
    val current = remember { locales.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty() }
    Column(modifier.padding(16.dp, 12.dp, 16.dp, 12.dp)) {
        Text(title, Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
        Segmented(Languages.map { it.second ?: auto }, Languages.indexOfFirst { it.first == current }.coerceAtLeast(0), { i ->
            val tag = Languages[i].first
            locales.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        })
    }
}
