package app.capytube.data.local

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import app.capytube.data.ChannelItem
import app.capytube.data.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "followed")
data class Followed(
    @PrimaryKey val url: String,
    val name: String,
    val avatar: String?,
    val followedAt: Long = System.currentTimeMillis(),
) {
    fun toItem() = ChannelItem(url, name, avatar)
}

@Serializable
@Entity(tableName = "history")
data class Watched(
    @PrimaryKey val id: String,
    val title: String,
    val channel: String,
    val channelUrl: String?,
    val thumbnail: String,
    val durationSec: Long,
    val positionMs: Long,
    val watchedAt: Long,
) {
    fun toItem() = VideoItem(id, title, channel, channelUrl, thumbnail = thumbnail, durationSec = durationSec)
}

/** A video on one of the user's own lists. [list] is one of the names in [Saved.Companion]. */
@Serializable
@Entity(tableName = "saved", primaryKeys = ["list", "id"])
data class Saved(
    val list: String,
    val id: String,
    val title: String,
    val channel: String,
    val channelUrl: String?,
    val thumbnail: String,
    val durationSec: Long,
    val addedAt: Long = System.currentTimeMillis(),
) {
    fun toItem() = VideoItem(id, title, channel, channelUrl, thumbnail = thumbnail, durationSec = durationSec)

    companion object {
        const val LATER = "later"
        const val LIKED = "liked"
        const val DISLIKED = "disliked"
        const val DOWNLOADED = "downloaded"

        /** Put before the name the user gave a playlist. */
        const val PLAYLIST = "pl:"

        fun of(list: String, v: VideoItem) = Saved(list, v.id, v.title, v.channel, v.channelUrl, v.thumbnail, v.durationSec)
    }
}

/** [name] starts with "pl:". */
data class ListSize(val name: String, val count: Int) {
    val title get() = name.removePrefix(Saved.PLAYLIST)
}

/** Something the user does not want to see: a channel (by address) or a word in a title. */
@Serializable
@Entity(tableName = "blocked")
data class Blocked(@PrimaryKey val value: String, val label: String, val isChannel: Boolean)

/** An account action that could not be sent yet. */
@Entity(tableName = "pending")
data class Pending(@PrimaryKey(autoGenerate = true) val id: Long = 0, val kind: String, val target: String)

/** What the user chose the last time they watched this channel. */
@Serializable
@Entity(tableName = "channel_prefs")
data class ChannelPrefs(
    @PrimaryKey val url: String,
    val speed: Float = 1f,
    /** 0 leaves the choice to the player. */
    val height: Int = 0,
    /** Language of the subtitles, or null for none. */
    val captions: String? = null,
)

@Dao
interface LocalDao {
    @Query("SELECT * FROM followed ORDER BY followedAt DESC") fun followed(): Flow<List<Followed>>
    @Query("SELECT EXISTS(SELECT 1 FROM followed WHERE url = :url)") fun isFollowed(url: String): Flow<Boolean>
    @Upsert suspend fun follow(channel: Followed)
    @Upsert suspend fun followAll(channels: List<Followed>)
    @Query("DELETE FROM followed WHERE url = :url") suspend fun unfollow(url: String)

    @Query("SELECT * FROM history ORDER BY watchedAt DESC LIMIT 500") fun history(): Flow<List<Watched>>
    @Query("SELECT * FROM history WHERE id = :id") suspend fun watched(id: String): Watched?
    @Upsert suspend fun saveWatched(video: Watched)
    @Upsert suspend fun saveAllWatched(videos: List<Watched>)
    @Query("DELETE FROM history") suspend fun clearHistory()
    @Query("DELETE FROM history WHERE id = :id") suspend fun forget(id: String)

    @Query("SELECT * FROM saved WHERE list = :list ORDER BY addedAt DESC") fun saved(list: String): Flow<List<Saved>>
    /** The playlists the user made. One exists as long as there is something in it. */
    @Query("SELECT list AS name, COUNT(*) AS count FROM saved WHERE list LIKE 'pl:%' GROUP BY list ORDER BY list") fun playlists(): Flow<List<ListSize>>
    @Query("DELETE FROM saved WHERE list = :list") suspend fun dropList(list: String)
    @Query("SELECT * FROM saved WHERE id = :id") fun listsOf(id: String): Flow<List<Saved>>
    @Query("SELECT * FROM saved WHERE list = :list AND id = :id") suspend fun savedOne(list: String, id: String): Saved?
    @Query("SELECT * FROM saved WHERE list != 'downloaded'") suspend fun allSaved(): List<Saved>
    @Upsert suspend fun save(video: Saved)
    @Upsert suspend fun saveAll(videos: List<Saved>)
    @Query("DELETE FROM saved WHERE list = :list AND id = :id") suspend fun unsave(list: String, id: String)

    @Query("SELECT * FROM blocked ORDER BY label") fun blocked(): Flow<List<Blocked>>
    @Upsert suspend fun block(item: Blocked)
    @Upsert suspend fun blockAll(items: List<Blocked>)
    @Query("DELETE FROM blocked WHERE value = :value") suspend fun unblock(value: String)

    @Query("SELECT * FROM pending ORDER BY id") suspend fun pending(): List<Pending>
    @Upsert suspend fun enqueue(action: Pending)
    @Query("DELETE FROM pending WHERE id = :id") suspend fun sent(id: Long)
    @Query("DELETE FROM pending") suspend fun clearPending()

    @Query("SELECT * FROM channel_prefs WHERE url = :url") suspend fun prefs(url: String): ChannelPrefs?
    @Query("SELECT * FROM channel_prefs") suspend fun allPrefs(): List<ChannelPrefs>
    @Upsert suspend fun setPrefs(prefs: ChannelPrefs)
    @Upsert suspend fun setAllPrefs(prefs: List<ChannelPrefs>)
}

@Database(
    entities = [Followed::class, Watched::class, Saved::class, Blocked::class, Pending::class, ChannelPrefs::class],
    version = 2, autoMigrations = [AutoMigration(1, 2)],
)
abstract class Db : RoomDatabase() {
    abstract fun dao(): LocalDao
}
