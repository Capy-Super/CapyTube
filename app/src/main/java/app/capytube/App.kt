package app.capytube

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.media.MediaCodecList
import androidx.room.Room
import app.capytube.data.AdBlock
import app.capytube.data.Captions
import app.capytube.data.Community
import app.capytube.data.SponsorBlock
import app.capytube.data.Updater
import app.capytube.data.attempt
import app.capytube.data.auth.Account
import app.capytube.data.extractor.OkHttpDownloader
import app.capytube.data.extractor.YouTubeRepository
import app.capytube.data.extractor.best
import app.capytube.data.innertube.InnerTube
import app.capytube.data.local.Backup
import app.capytube.data.local.Db
import app.capytube.data.local.FeedCache
import app.capytube.data.local.Settings
import app.capytube.data.local.Switch
import app.capytube.data.local.Watched
import app.capytube.data.thumbnailOf
import app.capytube.player.BackupSource
import app.capytube.player.Offline
import app.capytube.player.StreamResolver
import app.capytube.player.Tuning
import app.capytube.player.Tv
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.crossfade
import coil3.size.Dimension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.File
import java.util.Locale

/** A short message that appears over whatever is on screen. */
sealed interface Notice {
    data class Skipped(val category: String) : Notice
    data object DailyLimit : Notice
    data class Text(val id: Int) : Notice
}

/**
 * YouTube's lists name covers of 480 pixels and less, which look blurred across a whole screen. For
 * a large place this asks for the 1280 pixel one first, which only very old videos do not have.
 */
internal object SharpCovers : Interceptor {
    private val cover = Regex("https://i\\d?\\.ytimg\\.com/vi(?:_webp)?/([\\w-]{11})/(?:(?:hq|mq|sd|maxres)?default|hq720)\\.")

    fun sharp(address: String, width: Int): String? =
        if (width <= 500) null else cover.find(address)?.let { "https://i.ytimg.com/vi/${it.groupValues[1]}/hq720.jpg" }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val better = sharp(chain.request.data.toString(), (chain.size.width as? Dimension.Pixels)?.px ?: 0) ?: return chain.proceed()
        val found = chain.withRequest(chain.request.newBuilder().data(better).build()).proceed()
        return if (found is SuccessResult) found else chain.proceed()
    }
}

/** Holds the few objects that live as long as the app. */
class App : Application(), SingletonImageLoader.Factory {
    /** For small writes that must finish even if the screen that started them is gone. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http by lazy { OkHttpClient.Builder().addInterceptor(AdBlock).build() }
    val settings by lazy { Settings(this, background) }
    val dao by lazy { Room.databaseBuilder(this, Db::class.java, "capytube.db").build().dao() }
    val homeCache by lazy { FeedCache(File(filesDir, "home.json")) }

    val account by lazy { Account(this, settings, http) }
    val innerTube by lazy { InnerTube(http, account) }
    val youtube by lazy { YouTubeRepository(innerTube) }
    val actions by lazy { Actions(dao, innerTube, account) }
    val resolver by lazy { StreamResolver(youtube::streamInfo, { BackupSource.read(innerTube.player(it), ::hasHardwareDecoder) }, ::hasHardwareDecoder) }
    val offline by lazy { Offline(this) }
    val tuning = Tuning()
    val tv by lazy { Tv(this) }

    val sponsorBlock by lazy { SponsorBlock(http) }
    val community by lazy { Community(http) }
    val captions by lazy { Captions(http) }
    val updater by lazy { Updater(this, http, settings) }
    val backup by lazy { Backup(dao, settings) }

    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 4)

    override fun onCreate() {
        super.onCreate()
        val locale = Locale.getDefault()
        NewPipe.init(
            OkHttpDownloader(http),
            Localization(locale.language, locale.country),
            ContentCountry(locale.country.ifEmpty { "US" }),
        )
        background.launch { account.restore() }
        background.launch { offline.start() }
        background.launch {
            settings.switches.map { it.getValue(Switch.NewVideos) }.distinctUntilChanged().collect { NewVideosWorker.schedule(this@App, it) }
        }
    }

    suspend fun saveProgress(id: String, positionMs: Long) {
        if (settings.isOn(Switch.Incognito)) return
        val known = dao.watched(id)
        if (known != null) return dao.saveWatched(known.copy(positionMs = positionMs, watchedAt = System.currentTimeMillis()))
        val info = attempt { resolver.info(id) }.getOrNull() ?: return
        dao.saveWatched(
            Watched(
                id, info.name, info.uploaderName.orEmpty(), info.uploaderUrl,
                info.thumbnails.best(480) ?: thumbnailOf(id), info.duration, positionMs, System.currentTimeMillis(),
            ),
        )
    }

    /**
     * True if the system ended the app while it was playing and the user has not been told about
     * that occasion yet. The only reason this app ever mentions battery settings.
     */
    suspend fun wasCutOff(): Boolean {
        val last = getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull() ?: return false
        val bySystem = last.reason in setOf(
            ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_OTHER,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, ApplicationExitInfo.REASON_FREEZER,
        )
        if (!bySystem || !PLAYING.contentEquals(last.processStateSummary) || settings.batteryHintShown() != 0L) return false
        settings.setBatteryHintShown(last.timestamp)
        return true
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components { add(SharpCovers); add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        .crossfade(150)
        .build()

    private val hardwareTypes by lazy {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { !it.isEncoder && it.isHardwareAccelerated }
            .flatMapTo(HashSet()) { it.supportedTypes.map(String::lowercase) }
    }

    private fun hasHardwareDecoder(mime: String) = mime in hardwareTypes

    companion object {
        val PLAYING = "playing".toByteArray()
    }
}
