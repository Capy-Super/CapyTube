package app.capytube.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.capytube.R
import app.capytube.data.ChannelItem
import app.capytube.data.PlaylistItem
import app.capytube.data.VideoItem
import coil3.compose.AsyncImage
import com.kyant.shapes.RoundedRectangle

private val HeroShape = RoundedRectangle(26.dp)
private val SmallShape = RoundedRectangle(12.dp)

@Composable
fun Avatar(url: String?, size: Dp) {
    AsyncImage(
        url, null, Modifier.size(size).clip(Pill).background(MaterialTheme.colorScheme.surfaceVariant).hairline(Pill),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun Picture(url: String?, shape: Shape, modifier: Modifier, badge: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier.aspectRatio(16 / 9f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).hairline(shape)) {
        AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        badge()
    }
}

@Composable
private fun BoxScope.Badge(text: String, color: Color = Color.Black.copy(alpha = .62f), ink: Color = Color.White) {
    Text(
        text, Modifier.align(Alignment.BottomEnd).padding(8.dp).background(color, RoundedRectangle(7.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = ink, style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun BoxScope.LengthBadge(video: VideoItem) {
    when {
        video.isLive -> Badge(stringResource(R.string.live), Tangerine, Color(0xFF3A2008))
        video.durationSec > 0 -> Badge(clockTime(video.durationSec * 1000))
    }
    val seen = LocalSeen.current[video.id] ?: return
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.5.dp).background(Color.White.copy(.35f))) {
        Box(Modifier.fillMaxWidth(seen.coerceAtLeast(0.02f)).height(3.5.dp).background(Tangerine))
    }
}

/** By video id, how much of it was watched. */
val LocalSeen = compositionLocalOf<Map<String, Float>> { emptyMap() }

@Composable
private fun Meta(text: String, modifier: Modifier = Modifier, lines: Int = 2) =
    Text(text, modifier, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = lines, overflow = TextOverflow.Ellipsis)

/** The first video of a page: taller, with the words on the picture. */
@Composable
fun HeroCard(video: VideoItem, title: String, onHold: () -> Unit, onClick: () -> Unit) {
    Box(
        Modifier.padding(16.dp, 4.dp, 16.dp, 18.dp).pressable(0.975f, onHold, onClick)
            .shadow(18.dp, HeroShape, ambientColor = Color.Black.copy(.18f), spotColor = Color.Black.copy(.3f))
            .fillMaxWidth().aspectRatio(1.12f).clip(HeroShape).background(MaterialTheme.colorScheme.surface),
    ) {
        AsyncImage(video.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color.Black.copy(.82f))))
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                video.meta(), Modifier.padding(top = 5.dp), Color.White.copy(.78f),
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun VideoCard(video: VideoItem, title: String, onChannel: () -> Unit, onHold: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().pressable(0.98f, onHold, onClick).padding(16.dp, 0.dp, 16.dp, 22.dp)) {
        Picture(video.thumbnail, CardShape, Modifier.fillMaxWidth()) { LengthBadge(video) }
        Row(Modifier.padding(top = 11.dp)) {
            if (video.channelAvatar != null) {
                Box(Modifier.pressable(scale = 0.9f, onClick = onChannel)) { Avatar(video.channelAvatar, 36.dp) }
                Spacer(Modifier.width(11.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Meta(video.meta(), Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
fun VideoRow(video: VideoItem, note: String? = null, onHold: () -> Unit = {}, title: String = video.title, onClick: () -> Unit) =
    MediaRow(video.thumbnail, title, note ?: video.meta(), onHold, onClick) { LengthBadge(video) }

@Composable
fun Cover(url: String?, modifier: Modifier) = Picture(url, SmallShape, modifier)

@Composable
fun PlaylistRow(playlist: PlaylistItem, onClick: () -> Unit) = MediaRow(playlist.thumbnail, playlist.title, playlist.channel.orEmpty(), null, onClick) {
    if (playlist.count >= 0) Badge(stringResource(R.string.videos_count, compact(playlist.count)))
}

@Composable
private fun MediaRow(picture: String?, title: String, meta: String, onHold: (() -> Unit)?, onClick: () -> Unit, badge: @Composable BoxScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(0.98f, onHold, onClick).padding(16.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Picture(picture, SmallShape, Modifier.width(148.dp), badge)
        Column(Modifier.padding(start = 13.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Meta(meta, Modifier.padding(top = 3.dp))
        }
    }
}

/**
 * Who is signed in: the account's picture, name and handle on a warm glass card, and how the
 * account is connected.
 */
@Composable
fun ProfileCard(state: AppState, modifier: Modifier = Modifier) {
    val account = state.app.account
    val who = account.state
    if (who == app.capytube.data.auth.Account.State.SignedOut) return
    val profile = state.profile
    val colors = MaterialTheme.colorScheme
    val name = profile?.name ?: (who as? app.capytube.data.auth.Account.State.MicroG)?.name ?: (who as? app.capytube.data.auth.Account.State.Web)?.name?.ifEmpty { null }
        ?: stringResource(R.string.signed_in_web)
    val email = (who as? app.capytube.data.auth.Account.State.MicroG)?.name?.takeIf { it != name }
    Row(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(GroupShape)
            .background(Brush.linearGradient(listOf(Tangerine.copy(alpha = .42f), colors.primaryContainer.copy(alpha = .55f))))
            .hairline(GroupShape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp).clip(Pill).background(colors.surfaceVariant), Alignment.Center) {
            if (profile?.photo != null) Avatar(profile.photo, 64.dp)
            else Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = colors.primary)
        }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            OneLine(name, style = MaterialTheme.typography.titleLarge)
            listOfNotNull(profile?.handle, email).forEach { OneLine(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
            Text(
                stringResource(
                    when {
                        account.problem != null -> R.string.signed_in_broken
                        who is app.capytube.data.auth.Account.State.MicroG -> R.string.profile_via_capycro
                        else -> R.string.profile_via_web
                    },
                ),
                Modifier.padding(top = 4.dp), if (account.problem != null) colors.error else colors.primary, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** A playlist side by side with others, its size on the picture. */
@Composable
fun PlaylistCard(playlist: PlaylistItem, onClick: () -> Unit) {
    Column(Modifier.width(188.dp).pressable(onClick = onClick)) {
        Picture(playlist.thumbnail, CardShape, Modifier.fillMaxWidth()) {
            if (playlist.count >= 0) Badge(stringResource(R.string.videos_count, compact(playlist.count)))
        }
        Text(playlist.title, Modifier.padding(top = 9.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        playlist.channel?.takeIf { it.isNotEmpty() }?.let { Meta(it, lines = 1) }
    }
}

/** Grey cards where playlists will be. */
@Composable
fun CardsSkeleton() {
    val alpha by rememberInfiniteTransition(label = "cards").animateFloat(1f, 0.45f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "alpha")
    val fill = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(Modifier.padding(horizontal = 16.dp).graphicsLayer { this.alpha = alpha }, Arrangement.spacedBy(14.dp)) {
        repeat(3) {
            Column(Modifier.width(188.dp), Arrangement.spacedBy(9.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).background(fill, CardShape))
                Box(Modifier.fillMaxWidth(.8f).height(14.dp).background(fill, Pill))
            }
        }
    }
}

/** A video that was left halfway, with a line that shows how far. */
@Composable
fun ResumeCard(video: VideoItem, progress: Float, onHold: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.width(220.dp).pressable(onHold = onHold, onClick = onClick)) {
        Picture(video.thumbnail, CardShape, Modifier.fillMaxWidth()) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp).height(4.dp).clip(Pill).background(Color.White.copy(.4f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(4.dp).background(Tangerine))
            }
        }
        OneLine(video.title, Modifier.padding(top = 9.dp), MaterialTheme.typography.titleSmall)
        Meta(video.channel, lines = 1)
    }
}

@Composable
fun ChannelRow(channel: ChannelItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(scale = 0.98f, onClick = onClick).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(channel.avatar, 60.dp)
        Column(Modifier.padding(start = 15.dp)) {
            OneLine(channel.name, style = MaterialTheme.typography.titleMedium)
            if (channel.subscribers >= 0) Meta(stringResource(R.string.subscribers, compact(channel.subscribers)))
        }
    }
}

@Composable
fun VideoItem.meta(): String = listOfNotNull(
    channel.ifEmpty { null },
    if (views >= 0) stringResource(R.string.views, compact(views)) else null,
    published,
).joinToString(" · ")

/** Grey shapes where the first videos will be, so the page does not jump when they arrive. */
@Composable
fun FeedSkeleton() {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(1f, 0.45f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "alpha")
    val fill = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(Modifier.graphicsLayer { this.alpha = alpha }) {
        repeat(3) {
            Column(Modifier.padding(16.dp, 0.dp, 16.dp, 22.dp), Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).background(fill, CardShape))
                Box(Modifier.fillMaxWidth(.8f).height(15.dp).background(fill, Pill))
                Box(Modifier.fillMaxWidth(.5f).height(12.dp).background(fill, Pill))
            }
        }
    }
}
