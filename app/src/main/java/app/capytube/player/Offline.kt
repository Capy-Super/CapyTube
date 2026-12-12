package app.capytube.player

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import app.capytube.App
import app.capytube.R
import app.capytube.data.VideoItem
import app.capytube.data.attempt
import app.capytube.data.local.Saved
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Where the player and the downloader get their bytes, and the videos kept on the phone. */
@OptIn(UnstableApi::class)
class Offline(private val app: App) {
    private val database = StandaloneDatabaseProvider(app)
    private val cache by lazy { SimpleCache(File(app.filesDir, "downloads"), NoOpCacheEvictor(), database) }

    /**
     * Addresses change every time, so what is stored is filed under "video/track", which we put in
     * the address ourselves and take out again before anything is sent. Up to 0.2.0 the whole
     * address was used by mistake; what was stored that way is still found.
     */
    private val keys = CacheKeyFactory { spec ->
        val address = spec.key ?: spec.uri.toString()
        val mark = spec.uri.takeIf { it.isHierarchical }?.getQueryParameter(MARK)
        if (mark == null || cache.getCachedSpans(address).isNotEmpty()) address else mark
    }

    /**
     * "capy://dash/ID" is looked up when it is opened. After an error, preparing again is therefore
     * enough to get fresh addresses and go on from the same position.
     */
    private val online: DataSource.Factory = ResolvingDataSource.Factory(DefaultDataSource.Factory(app, OkHttpDataSource.Factory(app.http))) { spec ->
        when {
            spec.uri.scheme == SCHEME -> spec.withUri(manifest(spec.uri.lastPathSegment!!))
            spec.uri.isHierarchical && spec.uri.getQueryParameter(MARK) != null ->
                spec.withUri(spec.uri.toString().replace(Regex("&$MARK=[^&#]*"), "").toUri())
            else -> spec
        }
    }

    /** Uses what was downloaded and goes online for the rest. Never stores anything by itself. */
    val playing: DataSource.Factory = DataSource.Factory { reading.createDataSource() }
    private val reading by lazy {
        CacheDataSource.Factory().setCache(cache).setCacheKeyFactory(keys).setUpstreamDataSourceFactory(online)
            .setCacheWriteDataSinkFactory(null).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
    private val writing by lazy { CacheDataSource.Factory().setCache(cache).setCacheKeyFactory(keys).setUpstreamDataSourceFactory(online) }

    private fun manifest(id: String): Uri {
        val playable = try {
            runBlocking { app.resolver.playable(id) }
        } catch (e: ExtractionException) {
            throw IOException(e)
        }
        return when (playable) {
            is Playable.Dash -> "data:application/dash+xml;base64,${Base64.encodeToString(playable.manifest.toByteArray(), Base64.NO_WRAP)}"
            is Playable.Hls -> playable.url
        }.toUri()
    }

    val manager: DownloadManager by lazy {
        // The shorter constructor would put a second cache in between, which files things its own way.
        DownloadManager(app, DefaultDownloadIndex(database), DefaultDownloaderFactory(writing, Executors.newFixedThreadPool(4))).apply {
            maxParallelDownloads = 2
            addListener(object : DownloadManager.Listener {
                override fun onDownloadChanged(m: DownloadManager, download: Download, e: Exception?) {
                    if (download.state == Download.STATE_FAILED) retry(download)
                    publish()
                }
                override fun onDownloadRemoved(m: DownloadManager, download: Download) = publish()
            })
        }
    }

    private val states = MutableStateFlow<Map<String, Float>>(emptyMap())

    /** By video id: how much is done, 1 when finished, -1 when it failed. */
    val progress: StateFlow<Map<String, Float>> = states

    private val retried = HashSet<String>()

    /** The addresses in a stored manifest expire. Fetch a new one and keep every part already there. */
    private fun retry(download: Download) {
        val id = download.request.id
        if (!retried.add(id)) return
        app.background.launch {
            app.resolver.invalidate(id)
            withContext(Dispatchers.IO) { attempt { cache.removeResource(download.request.uri.toString()) } }
            withContext(Dispatchers.Main) { DownloadService.sendAddDownload(app, Downloads::class.java, download.request, false) }
        }
    }

    /** Reads what is on the phone. Call once, then follow [progress]. */
    suspend fun start() {
        withContext(Dispatchers.IO) { readIndex() }
        while (true) {
            if (manager.currentDownloads.isNotEmpty()) publish()
            delay(700)
        }
    }

    private fun publish() {
        app.background.launch(Dispatchers.IO) { readIndex() }
    }

    private fun readIndex() {
        val live = manager.currentDownloads.associateBy { it.request.id }
        val all = HashMap<String, Float>()
        manager.downloadIndex.getDownloads().use { cursor ->
            while (cursor.moveToNext()) {
                val d = live[cursor.download.request.id] ?: cursor.download
                all[d.request.id] = when (d.state) {
                    Download.STATE_COMPLETED -> 1f
                    Download.STATE_FAILED -> -1f
                    Download.STATE_REMOVING -> continue
                    else -> (d.percentDownloaded / 100f).coerceIn(0f, 0.99f)
                }
            }
        }
        states.value = all
    }

    /** The finished download as something to play, or null. */
    suspend fun item(id: String): MediaItem? = withContext(Dispatchers.IO) {
        manager.downloadIndex.getDownload(id)?.takeIf { it.state == Download.STATE_COMPLETED }?.request?.toMediaItem()
    }

    /** [height] 0 keeps only the sound. */
    suspend fun download(video: VideoItem, height: Int, onlyOnWifi: Boolean = false) {
        val selection = DefaultTrackSelector.Parameters.Builder().apply {
            if (height > 0) setMaxVideoSize(Int.MAX_VALUE, height) else setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            // Plays in hardware nearly everywhere and is half the size of H.264.
            setPreferredVideoMimeTypes(MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264)
            // One quality, the best allowed. Otherwise every quality is downloaded, to switch between.
            setForceHighestSupportedBitrate(true)
        }.build()
        val item = MediaItem.Builder().setMediaId(video.id).setUri(address(video.id, false)).setMimeType(MimeTypes.APPLICATION_MPD).build()
        val request: DownloadRequest = withContext(Dispatchers.Main) {
            val helper = DownloadHelper.Factory().setDataSourceFactory(writing).setRenderersFactory(DefaultRenderersFactory(app))
                .setTrackSelectionParameters(selection).create(item).prepared()
            try { helper.getDownloadRequest(video.id, null) } finally { helper.release() }
        }
        app.dao.save(Saved.of(Saved.DOWNLOADED, video))
        retried -= video.id
        withContext(Dispatchers.Main) {
            manager.requirements = Requirements(if (onlyOnWifi) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
            DownloadService.sendAddDownload(app, Downloads::class.java, request, true)
        }
    }

    suspend fun remove(id: String) {
        app.dao.unsave(Saved.DOWNLOADED, id)
        withContext(Dispatchers.Main) { DownloadService.sendRemoveDownload(app, Downloads::class.java, id, false) }
    }

    suspend fun saveToPhone(video: VideoItem) = withContext(Dispatchers.IO) { exportDownload(app, cache, video.id, video.title) }

    private suspend fun DownloadHelper.prepared(): DownloadHelper = suspendCancellableCoroutine { next ->
        prepare(object : DownloadHelper.Callback {
            override fun onPrepared(helper: DownloadHelper, tracksInfoAvailable: Boolean) = next.resume(helper)
            override fun onPrepareError(helper: DownloadHelper, e: IOException) { helper.release(); next.resumeWithException(e) }
        })
        next.invokeOnCancellation { release() }
    }

    companion object {
        const val SCHEME = "capy"
        const val MARK = "capytrack"

        fun address(id: String, hls: Boolean): Uri = Uri.Builder().scheme(SCHEME).authority(if (hls) "hls" else "dash").appendPath(id).build()
    }
}

/** Keeps downloads going while the app is closed. Android shows its progress notification. */
@OptIn(UnstableApi::class)
class Downloads : DownloadService(NOTIFICATION, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, CHANNEL, R.string.downloads, 0) {
    private val notifications by lazy { DownloadNotificationHelper(this, CHANNEL) }

    override fun getDownloadManager(): DownloadManager = (application as App).offline.manager
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: List<Download>, notMetRequirements: Int): Notification =
        notifications.buildProgressNotification(this, R.drawable.ic_notification, null, null, downloads, notMetRequirements)

    private companion object {
        const val NOTIFICATION = 2001
        const val CHANNEL = "downloads"
    }
}
