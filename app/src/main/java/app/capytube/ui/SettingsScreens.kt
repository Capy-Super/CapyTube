package app.capytube.ui

import android.Manifest
import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.UiModeManager
import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.BuildConfig
import app.capytube.Notice
import app.capytube.R
import app.capytube.data.Updater
import app.capytube.data.attempt
import app.capytube.data.auth.Account
import app.capytube.data.auth.MicroG
import app.capytube.data.innertube.HttpError
import app.capytube.data.innertube.InnerTube
import app.capytube.data.local.Switch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
fun SettingsScreen(state: AppState, padding: PaddingValues) {
    val app = state.app
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val switches by app.settings.switches.collectAsStateWithLifecycle()
    val limit by app.settings.dailyLimit.collectAsStateWithLifecycle(0)
    var askClear by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun Toggle(s: Switch, icon: ImageVector, title: Int, detail: Int? = null, onChange: (Boolean) -> Unit = {}) =
        SwitchRow(icon, stringResource(title), detail?.let { stringResource(it) }, switches.getValue(s)) { on ->
            scope.launch { app.settings.set(s, on) }
            onChange(on)
        }

    val allowNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch { app.settings.set(Switch.NewVideos, false) }
    }

    if (askClear) AlertDialog(
        onDismissRequest = { askClear = false }, shape = GroupShape, containerColor = colors.surfaceContainerHigh,
        text = { Text(stringResource(R.string.clear_history_ask), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
        confirmButton = { TextButton({ askClear = false; app.background.launch { app.dao.clearHistory() } }) { Text(stringResource(R.string.clear), color = colors.error) } },
        dismissButton = { TextButton({ askClear = false }) { Text(stringResource(R.string.cancel)) } },
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = padding.calculateTopPadding() + 56.dp, bottom = padding.calculateBottomPadding()),
    ) {
        item { LargeTitle(stringResource(R.string.settings)) }
        item { Label(R.string.account) }
        item { AccountGroup(state) }

        item { Label(R.string.playback) }
        item {
            Group {
                Toggle(Switch.SponsorBlock, Icons.Skip, R.string.sponsorblock, R.string.sponsorblock_about)
                RowDivider()
                val quality by app.settings.quality.collectAsStateWithLifecycle(0)
                val choices = listOf(0, 720, 1080, 1440, 2160)
                SettingRow(
                    Icons.Tune, stringResource(R.string.default_quality),
                    Modifier.pressable(scale = 0.98f) { scope.launch { app.settings.setQuality(choices[(choices.indexOf(quality) + 1) % choices.size]) } },
                    stringResource(R.string.daily_limit_about),
                ) { Text(if (quality == 0) stringResource(R.string.auto) else "${quality}p", Modifier.padding(end = 6.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                RowDivider()
                Toggle(Switch.Autoplay, Icons.Play, R.string.autoplay)
                RowDivider()
                Toggle(Switch.RememberChannel, Icons.Pin, R.string.remember_channel, R.string.remember_channel_about)
                RowDivider()
                Toggle(Switch.SkipSilence, Icons.Sound, R.string.skip_silence)
                RowDivider()
                Toggle(Switch.EvenVolume, Icons.Headphones, R.string.even_volume, R.string.even_volume_about)
                RowDivider()
                Toggle(Switch.TranslateCaptions, Icons.Translate, R.string.translate_captions, R.string.translate_captions_about)
            }
        }

        item { Label(R.string.content) }
        item {
            Group {
                Toggle(Switch.HideShorts, Icons.Shorts, R.string.hide_shorts)
                RowDivider()
                Toggle(Switch.HideWatched, Icons.History, R.string.hide_watched)
                RowDivider()
                Toggle(Switch.Dislikes, Icons.Like, R.string.show_dislikes, R.string.show_dislikes_about)
                RowDivider()
                Toggle(Switch.HonestTitles, Icons.Captions, R.string.honest_titles, R.string.honest_titles_about)
                RowDivider()
                SettingRow(Icons.Block, stringResource(R.string.blocked), Modifier.pressable(scale = 0.98f, onClick = state::openBlocked)) { Arrow() }
                RowDivider()
                // One tap goes to the next step, so no separate page is needed for five choices.
                val steps = listOf(0, 30, 60, 120, 180)
                SettingRow(
                    Icons.Moon, stringResource(R.string.daily_limit),
                    Modifier.pressable(scale = 0.98f) { scope.launch { app.settings.setDailyLimit(steps[(steps.indexOf(limit) + 1) % steps.size]) } },
                    stringResource(R.string.daily_limit_about),
                ) { Text(if (limit == 0) stringResource(R.string.off) else stringResource(R.string.minutes, limit), color = colors.onSurfaceVariant) }
            }
        }

        item { Label(R.string.downloads_and_news) }
        item {
            Group {
                Toggle(Switch.AutoDownload, Icons.Download, R.string.auto_download, R.string.auto_download_about)
                RowDivider()
                Toggle(Switch.NewVideos, Icons.Bell, R.string.new_videos, R.string.new_videos_about) { if (it) allowNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
                RowDivider()
                Toggle(Switch.OwnCard, Icons.Headphones, R.string.own_card, R.string.own_card_about)
                RowDivider()
                val context = LocalContext.current
                SettingRow(
                    Icons.Lock, stringResource(R.string.lock_screen_controls),
                    Modifier.pressable(scale = 0.98f) {
                        attempt { context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                    },
                    stringResource(R.string.lock_screen_controls_about),
                ) { Arrow() }
            }
        }

        item { Label(R.string.data) }
        item {
            Group(Modifier.padding(bottom = 10.dp)) { Toggle(Switch.Incognito, Icons.Ghost, R.string.incognito, R.string.incognito_about) }
        }
        item { BackupGroup(state) { askClear = true } }

        item { Label(R.string.app) }
        item {
            Group {
                val night by app.settings.night.collectAsStateWithLifecycle(UiModeManager.MODE_NIGHT_AUTO)
                val modes = listOf(UiModeManager.MODE_NIGHT_AUTO, UiModeManager.MODE_NIGHT_NO, UiModeManager.MODE_NIGHT_YES)
                Column(Modifier.padding(16.dp, 14.dp, 16.dp, 10.dp)) {
                    Segmented(listOf(stringResource(R.string.theme_auto), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)), modes.indexOf(night).coerceAtLeast(0), { scope.launch { app.settings.setNight(modes[it]) } })
                }
                RowDivider(0.dp)
                Toggle(Switch.Glass, Icons.Drop, R.string.glass, R.string.glass_about)
                RowDivider()
                UpdateRow(state)
                RowDivider()
                SettingRow(Icons.Code, stringResource(R.string.source_code), Modifier.pressable(scale = 0.98f) { uri.openUri("https://github.com/${BuildConfig.REPOSITORY}") }, "GPL-3.0") { Arrow() }
            }
        }
        item {
            Text(
                stringResource(R.string.disclaimer), Modifier.padding(24.dp, 18.dp), colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Label(text: Int) = Text(
    stringResource(text), Modifier.padding(30.dp, 22.dp, 20.dp, 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall,
)

@Composable
private fun Arrow() = Icon(Icons.Next, null, Modifier.size(19.dp), MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun AccountGroup(state: AppState) {
    val account = state.app.account
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) ?: return@rememberLauncherForActivityResult
        scope.launch { if (account.signInWithMicroG(name)) state.onAccountChanged() }
    }
    var trust by rememberSaveable { mutableStateOf(false) }
    if (trust) AlertDialog(
        onDismissRequest = { trust = false }, shape = GroupShape, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        text = { Text(stringResource(R.string.microg_unofficial_ask), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) },
        confirmButton = { TextButton({ trust = false; account.microG.trusted = true; choose.launch(account.microG.chooseAccount()) }) { Text(stringResource(R.string.microg_use)) } },
        dismissButton = { TextButton({ trust = false; uri.openUri(MicroG.DOWNLOAD) }) { Text(stringResource(R.string.microg_get)) } },
    )
    Column {
        Group {
            when (val who = account.state) {
                Account.State.SignedOut -> {
                    val install = remember { account.microG.install() }
                    val detail = when (install) {
                        MicroG.Install.Ready -> R.string.microg_ready
                        MicroG.Install.Missing -> R.string.microg_missing
                        MicroG.Install.Unofficial -> R.string.microg_unofficial
                    }
                    SettingRow(
                        Icons.Person, stringResource(R.string.sign_in_microg),
                        Modifier.pressable(scale = 0.98f) {
                            when (install) {
                                MicroG.Install.Ready -> choose.launch(account.microG.chooseAccount())
                                MicroG.Install.Unofficial -> trust = true
                                MicroG.Install.Missing -> uri.openUri(MicroG.DOWNLOAD)
                            }
                        },
                        stringResource(detail),
                    ) { Arrow() }
                    RowDivider()
                    SettingRow(
                        Icons.Globe, stringResource(R.string.sign_in_web), Modifier.pressable(scale = 0.98f, onClick = state::openWebSignIn),
                        stringResource(R.string.sign_in_web_about),
                    ) { Arrow() }
                }
                else -> {
                    val name = (who as? Account.State.MicroG)?.name ?: (who as? Account.State.Web)?.name?.ifEmpty { null } ?: stringResource(R.string.signed_in_web)
                    SettingRow(Icons.Person, name, detail = stringResource(if (account.problem == null) R.string.signed_in else R.string.signed_in_broken))
                    RowDivider()
                    AccountCheck(state)
                    RowDivider()
                    SettingRow(
                        Icons.Close, stringResource(R.string.sign_out),
                        Modifier.pressable(scale = 0.98f) { scope.launch { account.signOut(); state.app.dao.clearPending(); state.onAccountChanged() } },
                        titleColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        AccountProblem(state)
        Text(stringResource(R.string.account_risk), Modifier.padding(30.dp, 10.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/** Asks for each part of the account once and says what came back, so that a failure has a name. */
@Composable
private fun AccountCheck(state: AppState) {
    val scope = rememberCoroutineScope()
    val words = LocalResources.current
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val steps = listOf(
        R.string.check_home to InnerTube.HOME, R.string.following_tab to InnerTube.SUBSCRIPTIONS, R.string.history to InnerTube.HISTORY,
        R.string.watch_later to InnerTube.LATER, R.string.liked to InnerTube.LIKED, R.string.my_playlists to InnerTube.PLAYLISTS,
    )
    fun run() {
        if (busy) return
        busy = true
        results = emptyList()
        scope.launch {
            val found = if (state.app.account.auth() == null) listOf(words.getString(R.string.check_no_access, (state.app.account.problem as? Account.Problem.Refused)?.reason ?: "–"))
            else steps.map { (name, id) ->
                val answer = attempt { state.app.innerTube.feed(id) }
                val text = answer.fold(
                    { page -> words.getString(R.string.check_items, page.items.size) + if (page.items.isEmpty()) page.unknown.take(4).joinToString(prefix = " (", postfix = ")") else "" },
                    { if ((it as? HttpError)?.code == 401) words.getString(R.string.check_stranger) else it.message ?: it.javaClass.simpleName },
                )
                "${words.getString(name)}: $text".also { results += it }
            }
            results = if (state.app.account.auth() == null) found else found + attempt { state.app.innerTube.subscriptions().size }.fold(
                { "${words.getString(R.string.check_channels)}: ${words.getString(R.string.check_items, it)}" }, { "${words.getString(R.string.check_channels)}: ${it.message}" },
            )
            busy = false
        }
    }
    SettingRow(Icons.Refresh, stringResource(R.string.check_account), Modifier.pressable(scale = 0.98f, onClick = ::run), results.joinToString("\n").ifEmpty { stringResource(R.string.check_account_about) }) { Arrow() }
}

/** What to do when the account cannot be reached. A card in the page, never in the way of anything. */
@Composable
fun AccountProblem(state: AppState) {
    val account = state.app.account
    val problem = account.problem ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        scope.launch { if (account.auth() != null) state.onAccountChanged() }
    }
    val text = when (problem) {
        Account.Problem.Blocked -> R.string.problem_blocked
        is Account.Problem.Ask -> R.string.problem_ask
        is Account.Problem.Refused -> R.string.problem_refused
        Account.Problem.WebExpired -> R.string.problem_web
    }
    val reason = (problem as? Account.Problem.Refused)?.reason?.let { " ($it)" }.orEmpty()
    HintCard(Icons.Person, stringResource(text) + reason, { scope.launch { account.dismissProblem() } }) {
        when (problem) {
            is Account.Problem.Ask -> PillButton(stringResource(R.string.go_on), filled = true) { confirm.launch(problem.screen) }
            Account.Problem.Blocked -> PillButton(stringResource(R.string.open_microg_settings), filled = true) { openAppSettings(context, MicroG.PACKAGE) }
            is Account.Problem.Refused, Account.Problem.WebExpired -> Unit
        }
        PillButton(stringResource(R.string.sign_in_web), onClick = state::openWebSignIn)
    }
}

fun openAppSettings(context: android.content.Context, packageName: String) {
    attempt { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) }
}

/** An explanation with buttons that can be closed. */
@Composable
fun HintCard(icon: ImageVector, text: String, onClose: () -> Unit, buttons: @Composable () -> Unit) {
    Group(Modifier.padding(vertical = 10.dp)) {
        Column(Modifier.padding(16.dp, 14.dp, 8.dp, 14.dp), Arrangement.spacedBy(12.dp)) {
            Row {
                Icon(icon, null, Modifier.padding(top = 2.dp).size(22.dp), MaterialTheme.colorScheme.primary)
                Text(text, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium)
                IconAction(Icons.Close, stringResource(R.string.close), Modifier.size(32.dp), 18.dp, MaterialTheme.colorScheme.onSurfaceVariant, onClose)
            }
            Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

@Composable
private fun BackupGroup(state: AppState, onClear: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun say(text: Int) { state.app.notices.tryEmit(Notice.Text(text)) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) scope.launch {
            attempt {
                val text = state.app.backup.export()
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(file, "wt")!!.use { it.write(text.toByteArray()) } }
            }.onSuccess { say(R.string.backup_done) }.onFailure { say(R.string.backup_failed) }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch {
            attempt {
                val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(file)!!.use { it.readBytes().decodeToString() } }
                state.app.backup.import(text)
            }.onSuccess { say(R.string.restore_done) }.onFailure { say(R.string.restore_failed) }
        }
    }
    Group {
        SettingRow(Icons.Share, stringResource(R.string.backup), Modifier.pressable(scale = 0.98f) { save.launch("capytube.json") }, stringResource(R.string.backup_about)) { Arrow() }
        RowDivider()
        SettingRow(Icons.Download, stringResource(R.string.restore), Modifier.pressable(scale = 0.98f) { load.launch(arrayOf("application/json", "application/octet-stream")) }, stringResource(R.string.restore_about)) { Arrow() }
        RowDivider()
        SettingRow(Icons.Delete, stringResource(R.string.clear_history), Modifier.pressable(scale = 0.98f, onClick = onClear), titleColor = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun UpdateRow(state: AppState) {
    val scope = rememberCoroutineScope()
    val updater = state.app.updater
    val now = updater.state
    val detail = when (now) {
        Updater.State.Idle -> stringResource(R.string.version, BuildConfig.VERSION_NAME)
        Updater.State.Checking -> stringResource(R.string.update_checking)
        Updater.State.UpToDate -> stringResource(R.string.update_none, BuildConfig.VERSION_NAME)
        is Updater.State.Available -> stringResource(R.string.update_available, now.release.version)
        is Updater.State.Downloading -> stringResource(R.string.downloading, (now.progress * 100).toInt())
        is Updater.State.Failed -> stringResource(R.string.update_failed)
    }
    SettingRow(
        Icons.Refresh, stringResource(R.string.update),
        Modifier.pressable(scale = 0.98f) { state.viewScope.launch { if (now is Updater.State.Available) updater.install(now.release) else updater.check(quiet = false) } },
        detail,
    ) { Arrow() }
}

/** Shown on the home page when GitHub has a newer version. */
@Composable
fun UpdateCard(state: AppState) {
    val updater = state.app.updater
    val scope = rememberCoroutineScope()
    when (val now = updater.state) {
        is Updater.State.Available -> HintCard(Icons.Refresh, stringResource(R.string.update_available, now.release.version), { scope.launch { updater.later(now.release) } }) {
            PillButton(stringResource(R.string.update_install), filled = true) { state.viewScope.launch { updater.install(now.release) } }
        }
        is Updater.State.Downloading -> HintCard(Icons.Download, stringResource(R.string.downloading, (now.progress * 100).toInt()), {}) {}
        else -> Unit
    }
}

/** Channels and words that stay out of every list. */
@Composable
fun BlockedScreen(state: AppState, padding: PaddingValues) {
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val blocked by remember { state.app.dao.blocked() }.collectAsStateWithLifecycle(emptyList())
    var word by rememberSaveable { mutableStateOf("") }
    fun add() { if (word.isNotBlank()) scope.launch { state.app.actions.blockWord(word); word = "" } }

    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(top = padding.calculateTopPadding() + 56.dp, bottom = padding.calculateBottomPadding()),
    ) {
        item { LargeTitle(stringResource(R.string.blocked)) }
        item {
            Field(word, { word = it }, stringResource(R.string.block_word), Modifier.padding(16.dp, 0.dp, 16.dp, 14.dp), ::add) {
                if (word.isNotBlank()) IconAction(Icons.Check, stringResource(R.string.add), size = 21.dp, tint = colors.primary, onClick = ::add)
            }
        }
        if (blocked.isEmpty()) item { Message(stringResource(R.string.empty_blocked)) }
        items(blocked, key = { it.value }) { item ->
            Group(Modifier.padding(bottom = 8.dp)) {
                SettingRow(if (item.isChannel) Icons.Person else Icons.Captions, item.label) {
                    IconAction(Icons.Close, stringResource(R.string.remove), size = 19.dp, tint = colors.onSurfaceVariant) { scope.launch { state.app.dao.unblock(item.value) } }
                }
            }
        }
    }
}

/** A rounded text field with room for a button at the end. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit, end: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(48.dp).background(colors.surfaceVariant, Pill).padding(start = 18.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value, onChange, Modifier.weight(1f), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { onDone() },
            decorationBox = { field ->
                if (value.isEmpty()) OneLine(hint, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                field()
            },
        )
        end()
    }
}

/**
 * Google's own sign-in page. The password is typed there and never passes through our code; what
 * we keep is the website's session, in the browser component's own store.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebSignInScreen(state: AppState, padding: PaddingValues) {
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() + 60.dp, bottom = padding.calculateBottomPadding()).imePadding()) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    // The page already ends above the keyboard, so the browser need not make room for it too.
                    ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) { loading = true }
                        override fun onPageFinished(view: WebView, url: String) {
                            loading = false
                            if (!url.startsWith(Account.ORIGIN) && !url.startsWith("https://m.youtube.com")) return
                            scope.launch {
                                // Several pages may finish one after the other.
                                if (!done && state.app.account.signedInOnWeb() && !done) {
                                    done = true
                                    state.back()
                                    state.onAccountChanged()
                                }
                            }
                        }
                    }
                    loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26next%3D%252F")
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.destroy() },
        )
        if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}
