package app.capytube.data.local

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

private val Context.store by preferencesDataStore("settings")

private val KEEP_CONTROLS = setOf("", "unknown", "google", "samsung", "sony", "motorola", "nothing", "fairphone", "hmd global", "asus")

/** The switches of the settings page. Saved by [key], so renaming a property is safe. */
enum class Switch(val key: String, val default: Boolean) {
    SponsorBlock("sponsor_block", true),
    Glass("glass", true),
    Dislikes("dislikes", true),
    HonestTitles("dearrow", false),
    HideShorts("hide_shorts", false),
    HideWatched("hide_watched", false),
    Autoplay("autoplay", true),
    RememberChannel("remember_channel", true),
    SkipSilence("skip_silence", false),
    EvenVolume("even_volume", false),
    AutoDownload("auto_download", false),
    NewVideos("new_videos", false),
    TranslateCaptions("translate_captions", false),
    Incognito("incognito", false),
    PureBlack("pure_black", false),
    HideComments("hide_comments", false),
    HideRelated("hide_related", false),
    CaptionsAlways("captions_always", false),
    ExitFullscreenAtEnd("exit_fullscreen_end", false),
    /** On by default where makers are known to hide Android's own media controls behind their own. */
    OwnCard("own_card", Build.MANUFACTURER.orEmpty().lowercase() !in KEEP_CONTROLS),
}

/** Settings that are one of a few numbers. Tapping the row goes to the next of [options]. */
enum class Choice(val key: String, val default: Int, val options: List<Int>) {
    /** 0 Home, 1 Shorts, 2 Following, 3 Library. */
    StartPage("start_page", 0, listOf(0, 1, 2, 3)),
    /** Seconds that a double tap and the skip buttons go back or ahead. */
    SeekStep("seek_step", 10, listOf(5, 10, 15, 30)),
    /** Percent of normal speed every video starts at. */
    Speed("default_speed", 100, listOf(75, 100, 125, 150, 175, 200)),
}

class Settings(private val context: Context, scope: CoroutineScope) {
    private val data = context.store.data

    /** All switches at once, always readable without waiting. */
    val switches: StateFlow<Map<Switch, Boolean>> = data.map(::read).stateIn(scope, SharingStarted.Eagerly, Switch.entries.associateWith { it.default })

    private fun read(p: Preferences) = Switch.entries.associateWith { p[booleanPreferencesKey(it.key)] ?: it.default }

    fun isOn(switch: Switch): Boolean = switches.value.getValue(switch)
    suspend fun set(switch: Switch, on: Boolean) = write(booleanPreferencesKey(switch.key), on)

    val choices: StateFlow<Map<Choice, Int>> = data.map { p -> Choice.entries.associateWith { p[intPreferencesKey(it.key)] ?: it.default } }
        .stateIn(scope, SharingStarted.Eagerly, Choice.entries.associateWith { it.default })
    fun value(choice: Choice): Int = choices.value.getValue(choice)
    /** Read from disk, for the moments before [choices] has been loaded. */
    suspend fun read(choice: Choice): Int = data.first()[intPreferencesKey(choice.key)] ?: choice.default
    suspend fun next(choice: Choice) {
        val now = read(choice)
        write(intPreferencesKey(choice.key), choice.options[(choice.options.indexOf(now) + 1) % choice.options.size])
    }

    suspend fun clearSearches() = editSearches { emptyList() }

    /** The quality to start every video with, by its short side. 0 leaves it to the player. */
    val quality: Flow<Int> = data.map { it[QUALITY] ?: 0 }
    suspend fun setQuality(height: Int) = write(QUALITY, height)

    /** Bits per second the connection gave last time. Knowing it, a video can start sharp. */
    suspend fun speed(wifi: Boolean): Long? = data.first()[if (wifi) SPEED_WIFI else SPEED_MOBILE]
    suspend fun setSpeed(wifi: Boolean, bits: Long) = write(if (wifi) SPEED_WIFI else SPEED_MOBILE, bits)

    /** Minutes a day after which the app suggests a break. 0 means never. */
    val dailyLimit: Flow<Int> = data.map { it[DAILY_LIMIT] ?: 0 }
    suspend fun setDailyLimit(minutes: Int) = write(DAILY_LIMIT, minutes)

    /** Adds watching time and returns the seconds watched today. */
    suspend fun addWatched(seconds: Int): Int {
        val today = LocalDate.now().toEpochDay()
        val after = context.store.edit {
            val before = if (it[WATCH_DAY] == today) it[WATCH_SECONDS] ?: 0 else 0
            it[WATCH_DAY] = today
            it[WATCH_SECONDS] = before + seconds
        }
        return after[WATCH_SECONDS] ?: 0
    }

    /** Newest first. */
    val searches: Flow<List<String>> = data.map { it[SEARCHES]?.split('\n').orEmpty().filter(String::isNotEmpty) }
    suspend fun addSearch(text: String) = editSearches { listOf(text) + (it - text) }
    suspend fun removeSearch(text: String) = editSearches { it - text }
    private suspend fun editSearches(change: (List<String>) -> List<String>) {
        context.store.edit { it[SEARCHES] = change(it[SEARCHES]?.split('\n').orEmpty()).take(15).joinToString("\n") }
    }

    /** One of UiModeManager's MODE_NIGHT values. Android itself remembers and applies it. */
    val night: Flow<Int> = data.map { it[NIGHT] ?: UiModeManager.MODE_NIGHT_AUTO }
    suspend fun setNight(mode: Int) {
        write(NIGHT, mode)
        // Android 11 has no such setting; MainActivity lays the choice over the screen instead.
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    }

    suspend fun account(): String? = data.first()[ACCOUNT]
    suspend fun setAccount(name: String?) {
        context.store.edit {
            it.remove(TOKEN)
            it.remove(TOKEN_UNTIL)
            if (name == null) it.remove(ACCOUNT) else it[ACCOUNT] = name
        }
    }

    /** Encrypted before it gets here, see Vault. */
    suspend fun token(): Pair<String, Long>? = data.first().let { p -> p[TOKEN]?.let { it to (p[TOKEN_UNTIL] ?: 0) } }
    suspend fun setToken(sealed: String, until: Long) {
        context.store.edit { it[TOKEN] = sealed; it[TOKEN_UNTIL] = until }
    }

    /** True only the first time. */
    suspend fun firstAskForNotifications(): Boolean = (data.first()[NOTIFICATIONS_ASKED] == null).also { if (it) write(NOTIFICATIONS_ASKED, true) }

    suspend fun accountMuted() = data.first()[ACCOUNT_MUTED] ?: false
    suspend fun setAccountMuted(on: Boolean) = write(ACCOUNT_MUTED, on)


    suspend fun batteryHintShown() = data.first()[BATTERY_HINT] ?: 0L
    suspend fun setBatteryHintShown(at: Long) = write(BATTERY_HINT, at)

    private suspend fun <T> write(key: Preferences.Key<T>, value: T) {
        context.store.edit { it[key] = value }
    }

    private companion object {
        val SEARCHES = stringPreferencesKey("searches")
        val NIGHT = intPreferencesKey("night")
        val DAILY_LIMIT = intPreferencesKey("daily_limit")
        val WATCH_DAY = longPreferencesKey("watch_day")
        val WATCH_SECONDS = intPreferencesKey("watch_seconds")
        val ACCOUNT = stringPreferencesKey("account")
        val QUALITY = intPreferencesKey("quality")
        val SPEED_WIFI = longPreferencesKey("speed_wifi")
        val SPEED_MOBILE = longPreferencesKey("speed_mobile")
        val NOTIFICATIONS_ASKED = booleanPreferencesKey("notifications_asked")
        val TOKEN = stringPreferencesKey("token")
        val TOKEN_UNTIL = longPreferencesKey("token_until")
        val ACCOUNT_MUTED = booleanPreferencesKey("account_muted")
        val BATTERY_HINT = longPreferencesKey("battery_hint")
    }
}
