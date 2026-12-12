package app.capytube.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capytube.Notice
import app.capytube.R
import app.capytube.data.local.Switch
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** The bar at the bottom: one piece of glass that holds the tabs and, above them, the mini player. */
val TabsHeight = 62.dp
val DockMargin = 14.dp
val DockCorner = 31.dp

@Composable
fun AppRoot(state: AppState, full: Boolean, pip: Boolean, onFullscreen: (Boolean) -> Unit) {
    val bars = WindowInsets.systemBars.asPaddingValues()
    val gap = bars.calculateBottomPadding().coerceAtLeast(12.dp)
    val watching = state.watching
    val saved = rememberSaveableStateHolder()
    val window = MaterialTheme.colorScheme.background
    // Everything drawn inside is what the glass on top of it sees.
    val page = rememberLayerBackdrop { drawRect(window); drawContent() }
    val details = rememberLayerBackdrop { drawRect(window); drawContent() }

    BackHandler(full) { onFullscreen(false) }
    BackHandler(state.stack.size > 1 && !state.expanded && !full && state.menu == null, state::back)
    LaunchedEffect(state.player.currentId) { state.player.currentId?.let(state::onPlayerMoved) }
    LaunchedEffect(state.player.hasEnded) { if (state.player.hasEnded) state.onEnded() }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(Modifier.fillMaxSize().background(window)) {
            if (!pip && !full) {
                val top = state.stack.last()
                val padding = PaddingValues(
                    top = bars.calculateTopPadding(), bottom = TabsHeight + gap + 14.dp + if (watching != null) MiniHeight else 0.dp,
                )
                Box(Modifier.fillMaxSize().layerBackdrop(page)) {
                    AnimatedContent(
                        top,
                        transitionSpec = {
                            // New pages come from the right, going back returns them there.
                            val sign = if (state.stack.any { it.id == initialState.id }) 1 else -1
                            val slide = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 380f)
                            (fadeIn(spring(stiffness = 500f)) + slideInHorizontally(slide) { sign * it / 6 }) togetherWith
                                (fadeOut(spring(stiffness = 700f)) + slideOutHorizontally(slide) { -sign * it / 10 })
                        },
                        contentKey = { it.id },
                        label = "screen",
                    ) { screen ->
                        saved.SaveableStateProvider(screen.id) { ScreenContent(screen, state, padding) }
                    }
                    // The page fades out under the clock instead of being cut off.
                    if (top !is Screen.Shorts) Box(
                        Modifier.fillMaxWidth().height(bars.calculateTopPadding() + 14.dp)
                            .background(Brush.verticalGradient(0.6f to window.copy(.95f), 1f to window.copy(0f))),
                    )
                }
                AnimatedVisibility(
                    top.isInner(), Modifier.padding(top = bars.calculateTopPadding() + 6.dp, start = 14.dp),
                    enter = fadeIn() + scaleIn(bouncy(), 0.6f), exit = fadeOut() + scaleOut(targetScale = 0.6f),
                ) { GlassButton(Icons.Previous, stringResource(R.string.back), page, onClick = state::back) }
                Dock(state, page, Modifier.align(Alignment.BottomCenter).padding(start = DockMargin, end = DockMargin, bottom = gap))
            }
            if (watching != null) WatchSheet(watching, state, details, full, pip, TabsHeight + gap, onFullscreen)
            if (!pip) {
                VideoMenu(state, if (state.expanded) details else page)
                Notices(state, Modifier.align(Alignment.TopCenter).padding(top = bars.calculateTopPadding() + 8.dp))
            }
        }
    }
}

private fun Screen.isInner() = when (this) {
    is Screen.Channel, is Screen.Playlist, is Screen.Mine, is Screen.Settings, is Screen.Blocked, is Screen.WebSignIn -> true
    is Screen.Home, is Screen.Shorts, is Screen.Following, is Screen.Search, is Screen.Library -> false
}

@Composable
private fun ScreenContent(screen: Screen, state: AppState, padding: PaddingValues) = when (screen) {
    is Screen.Home -> HomeScreen(screen, state, padding)
    is Screen.Shorts -> ShortsScreen(screen, state, padding)
    is Screen.Following -> FollowingScreen(screen, state, padding)
    is Screen.Search -> SearchScreen(screen, state, padding)
    is Screen.Channel -> ChannelScreen(screen, state, padding)
    is Screen.Playlist -> PlaylistScreen(screen, state, padding)
    is Screen.Mine -> MineScreen(screen, state, padding)
    is Screen.Library -> LibraryScreen(state, padding)
    is Screen.Settings -> SettingsScreen(state, padding)
    is Screen.Blocked -> BlockedScreen(state, padding)
    is Screen.WebSignIn -> WebSignInScreen(state, padding)
}

private class Tab(val icon: ImageVector, val chosen: ImageVector, val label: Int, val open: () -> Unit, val owns: (Screen) -> Boolean)

@Composable
private fun Dock(state: AppState, page: Backdrop, modifier: Modifier) {
    val switches by state.app.settings.switches.collectAsStateWithLifecycle()
    val hideShorts = switches.getValue(Switch.HideShorts)
    val tabs = remember(hideShorts) {
        listOfNotNull(
            Tab(Icons.Home, Icons.HomeSolid, R.string.home, state::openHome) { it is Screen.Home },
            if (hideShorts) null else Tab(Icons.Shorts, Icons.ShortsSolid, R.string.shorts, state::openShorts) { it is Screen.Shorts },
            Tab(Icons.Following, Icons.FollowingSolid, R.string.following_tab, state::openFollowing) { it is Screen.Following },
            Tab(Icons.Library, Icons.LibrarySolid, R.string.library, state::openLibrary) { it is Screen.Library },
            Tab(Icons.Search, Icons.SearchSolid, R.string.search, state::openSearch) { it is Screen.Search },
        )
    }
    val root = state.stack.getOrNull(1) ?: state.stack.first()
    val selected = tabs.indexOfFirst { it.owns(root) }.coerceAtLeast(0)
    val player by animateDpAsState(if (state.watching != null) MiniHeight else 0.dp, spring(0.82f, 380f), label = "dock")
    val dark = isSystemInDarkTheme()

    Box(modifier.fillMaxWidth().height(TabsHeight + player.coerceAtLeast(0.dp)).glass(page, RoundedRectangle(DockCorner), opacity = 0.7f)) {
        if (player > 4.dp) HorizontalDivider(
            Modifier.align(Alignment.BottomCenter).padding(start = 20.dp, end = 20.dp, bottom = TabsHeight), 0.5.dp, MaterialTheme.colorScheme.outlineVariant,
        )
        BoxWithConstraints(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(TabsHeight).padding(5.dp)) {
            val width = maxWidth / tabs.size
            val x by animateDpAsState(width * selected, bouncy(), label = "tab")
            Box(
                Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(width).fillMaxHeight()
                    .background(if (dark) Color.White.copy(.13f) else Color.White.copy(.75f), Pill),
            )
            Row { tabs.forEachIndexed { i, tab -> DockTab(tab, i == selected, Modifier.width(width)) } }
        }
    }
}

@Composable
private fun DockTab(tab: Tab, selected: Boolean, modifier: Modifier) {
    val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground, label = "tabColor")
    val scale by animateFloatAsState(if (selected) 1f else 0.94f, bouncy(), label = "tabScale")
    Column(
        modifier.fillMaxHeight().selectable(selected, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = tab.open)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Crossfade(selected, label = "tabIcon") { Icon(if (it) tab.chosen else tab.icon, null, Modifier.size(23.dp), color) }
        Text(stringResource(tab.label), Modifier.padding(top = 2.dp), color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Short messages that come and go by themselves. */
@Composable
private fun Notices(state: AppState, modifier: Modifier) {
    var text by remember { mutableIntStateOf(R.string.skipped_sponsor) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        state.app.notices.collectLatest {
            text = when (it) {
                is Notice.Skipped -> when (it.category) {
                    "selfpromo" -> R.string.skipped_selfpromo
                    "interaction" -> R.string.skipped_interaction
                    else -> R.string.skipped_sponsor
                }
                Notice.DailyLimit -> R.string.daily_limit_reached
                is Notice.Text -> it.id
            }
            visible = true
            delay(if (it == Notice.DailyLimit) 8000 else 2600)
            visible = false
        }
    }
    AnimatedVisibility(
        visible, modifier,
        enter = fadeIn() + slideInVertically(bouncy()) { -it } + scaleIn(bouncy(), 0.8f), exit = fadeOut() + slideOutVertically { -it / 2 },
    ) {
        Text(
            stringResource(text), Modifier.background(Color(0xE61C1C1F), Pill).padding(20.dp, 11.dp), Color.White,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
