package app.capytube.ui

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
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

/** Before Android 13 there is no per-app language: the choice is kept here instead. */
private fun Context.ownLanguage() = getSharedPreferences("language", Context.MODE_PRIVATE)

/**
 * For an activity's attachBaseContext: before Android 13, the screen speaks the language picked in
 * the app. Android 13 and later do this themselves.
 */
fun Context.inAppLanguage(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val tag = ownLanguage().getString("tag", "").orEmpty()
    if (tag.isEmpty()) return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tag)) })
}

/**
 * Picks the app's language over the phone's, through Android's own per-app setting, so it is
 * also what the phone's settings show for the app. Android restarts the screen in the new language.
 */
@Composable
fun LanguagePicker(title: String, auto: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val current = remember {
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty()
        } else context.ownLanguage().getString("tag", "").orEmpty()
    }
    Column(modifier.padding(16.dp, 12.dp, 16.dp, 12.dp)) {
        Text(title, Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
        Segmented(Languages.map { it.second ?: auto }, Languages.indexOfFirst { it.first == current }.coerceAtLeast(0), { i ->
            val tag = Languages[i].first
            if (Build.VERSION.SDK_INT >= 33) {
                context.getSystemService(LocaleManager::class.java).applicationLocales =
                    if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            } else {
                context.ownLanguage().edit().putString("tag", tag).commit()
                context.activity()?.recreate()
            }
        })
    }
}

private tailrec fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()
