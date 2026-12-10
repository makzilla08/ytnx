package com.ytnx.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import com.ytnx.api.InnertubeClient
import com.ytnx.api.InnertubeClient.SearchSort
import com.ytnx.api.CommentsResult
import com.ytnx.api.VideoComment
import com.ytnx.api.YtExtractionException
import com.ytnx.app.data.DownloadCancelled
import com.ytnx.app.data.HistoryEntry
import com.ytnx.app.data.OfflineDownloader
import com.ytnx.app.data.YtnxSettings
import com.ytnx.app.data.YtnxStore
import com.ytnx.app.ui.AppScreen
import com.ytnx.app.ui.model.CustomTab
import com.ytnx.app.ui.model.DownloadState
import com.ytnx.app.ui.model.OfflineItem
import com.ytnx.app.ui.model.SampleCatalog
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.app.ui.theme.YtnxTheme
import com.ytnx.player.PlaybackService
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@OptIn(markerClass = [UnstableApi::class])
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "ytnx"
        private const val HISTORY_TICK_MS = 10_000L
        private const val RESUME_MIN_MS = 5_000L

        /** ฟีดเก่ากว่านี้ = ดึงใหม่เมื่อถูกเรียก (สลับแท็บ/กลับเข้าแอป) */
        private const val FEED_TTL_MS = 30 * 60 * 1000L

        /** หน้าแรก: ข่าวอยู่ทุกครั้ง + ความสนใจ (คำค้นจากแท็บ) หมุนทีละ 2 แท็บต่อการรีเฟรช */
        private const val HOME_NEWS_QUERY = "ข่าววันนี้ ล่าสุด"
        private const val HOME_INTERESTS_PER_REFRESH = 2

        /** แท็บทั่วไปผสม 3 มุมมอง: ล่าสุด + ตรงเรื่อง + ยอดนิยม */
        private val FEED_SORTS = listOf(SearchSort.NEWEST, SearchSort.RELEVANCE, SearchSort.POPULAR)

        /** จำนวนคลิปสูงสุดต่อฟีด (หลังรวมและ dedupe) */
        private const val FEED_MAX_ITEMS = 30

        /** จำนวนคลิปสูงสุดจากช่องเดียวกัน ต่อฟีด — กันฟีดซ้ำช่องเดียว */
        private const val FEED_MAX_PER_CHANNEL = 2
    }

    private val client by lazy { InnertubeClient() }
    private val mainHandler = Handler(Looper.getMainLooper())

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var boundView: PlayerView? = null
    private var onPlaybackEndedCallback: (() -> Unit)? = null
    private var retriedForVideo: String? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* ไม่ให้ก็เล่นได้ แค่ไม่มี notification */ }

    private var currentVideo by mutableStateOf<VideoItem?>(null)
    private var isPlaying by mutableStateOf(false)
    private var isLoadingStream by mutableStateOf(false)
    private var statusMessage by mutableStateOf<String?>(null)

    private var feedVideos by mutableStateOf<List<VideoItem>>(emptyList())
    private var isLoadingFeed by mutableStateOf(false)
    private var searchResults by mutableStateOf<List<VideoItem>>(emptyList())
    private var isSearching by mutableStateOf(false)
    private var playerRelatedResults by mutableStateOf<List<VideoItem>>(emptyList())
    private var isLoadingPlayerRelated by mutableStateOf(false)
    private var channelVideos by mutableStateOf<List<VideoItem>>(emptyList())
    private var isLoadingChannel by mutableStateOf(false)
    private var channelTitle by mutableStateOf("")
    private var channelRequestId = 0

    // ความคิดเห็นใต้ตัวเล่น
    private var comments by mutableStateOf<List<VideoComment>>(emptyList())
    private var isLoadingComments by mutableStateOf(false)
    private var commentsError by mutableStateOf<String?>(null)
    private var commentsHeader by mutableStateOf<String?>(null)
    private var hasMoreComments by mutableStateOf(false)
    private var commentsVideoId: String? = null
    private var commentsNextToken: String? = null
    private var commentsRequestId = 0

    private var history by mutableStateOf<List<HistoryEntry>>(emptyList())
    private var settings by mutableStateOf(YtnxSettings())
    private var downloads by mutableStateOf<List<OfflineItem>>(emptyList())
    private var storageBytes by mutableStateOf(0L)

    private val downloadJobs = HashMap<String, AtomicBoolean>()

    private data class FeedEntry(val savedAt: Long, val videos: List<VideoItem>)

    private val feedCache = java.util.concurrent.ConcurrentHashMap<String, FeedEntry>()
    private var homeRotation = 0
    private var feedRequestId = 0
    private var inFlightFeedKey: String? = null
    private var firstResume = true

    private var stallRetries = 0
    private var pendingPlayback: (() -> Unit)? = null

    /** สตรีมค้าง (buffer ค้างเกิน 15 วิ) → ต่อใหม่เอง ไม่ต้องให้ผู้ใช้กดเอง */
    private val stallWatchdog = object : Runnable {
        override fun run() {
            val player = controller ?: return
            if (player.playbackState != Player.STATE_BUFFERING) return
            val video = currentVideo ?: return
            if (stallRetries >= 3) {
                statusMessage = "✗ สตรีมค้างนาน — ลองรีเฟรชหรือเปลี่ยนคุณภาพ"
                isLoadingStream = false
                return
            }
            stallRetries++
            statusMessage = "สตรีมค้าง กำลังเชื่อมต่อใหม่… ($stallRetries/3)"
            playVideo(video, resumeFromHistory = true)
        }
    }

    private val historyTicker = object : Runnable {
        override fun run() {
            saveHistorySnapshot()
            mainHandler.postDelayed(this, HISTORY_TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        YtnxStore.init(this)
        if (packageName.endsWith(".tv")) {
            // กันทีวีเข้า screensaver แล้วจอดำระหว่างดู/เลือกคลิป
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                // ถ้าจอทีวีหลับอยู่ (เช่นเปิดแอปผ่านการค้นหาเสียง) ให้ตื่นขึ้นมาทันที
                setTurnScreenOn(true)
            }
        }
        thread(name = "yt-offline-cleanup") {
            runCatching { OfflineDownloader.cleanupOrphans(this) }
        }
        settings = YtnxStore.settings
        history = YtnxStore.history
        downloads = YtnxStore.downloads.mapNotNull { item ->
            if (OfflineDownloader.isDownloaded(this, item.video.id)) {
                item.copy(state = DownloadState.DONE, progress = 1f, error = null)
            } else if (item.state == DownloadState.INTERRUPTED) {
                item
            } else {
                null
            }
        }
        // รายการที่โหลดค้าง: เก็บไว้ให้เห็น + กดโหลดใหม่ได้ แทนที่จะหายเงียบ ๆ
        YtnxStore.downloads = downloads
        storageBytes = OfflineDownloader.totalBytes(this)
        // เปิดแอปใหม่: ให้มินิเพลเยอร์ถือคลิปล่าสุดไว้ กดเล่นแล้วไปต่อจากตำแหน่งเดิม
        if (currentVideo == null) currentVideo = history.firstOrNull()?.video

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        connectPlayer()

        loadSelectedTabFeed()
        mainHandler.postDelayed(historyTicker, HISTORY_TICK_MS)

        setContent {
            YtnxTheme {
                AppScreen(
                    currentVideo = currentVideo,
                    isPlaying = isPlaying,
                    isLoadingStream = isLoadingStream,
                    statusMessage = statusMessage,
                    feedVideos = feedVideos,
                    isLoadingFeed = isLoadingFeed,
                    searchResults = searchResults,
                    isSearching = isSearching,
                    playerRelatedResults = playerRelatedResults,
                    isLoadingPlayerRelated = isLoadingPlayerRelated,
                    channelVideos = channelVideos,
                    isLoadingChannel = isLoadingChannel,
                    channelTitle = channelTitle,
                    onLoadChannel = { video -> loadChannelVideos(video) },
                    comments = comments,
                    isLoadingComments = isLoadingComments,
                    commentsError = commentsError,
                    commentsHeader = commentsHeader,
                    hasMoreComments = hasMoreComments,
                    onLoadComments = { videoId -> loadComments(videoId) },
                    onLoadMoreComments = { currentVideo?.id?.let { loadMoreComments(it) } },
                    onRetryComments = { currentVideo?.id?.let { loadComments(it, force = true) } },
                    history = history,
                    settings = settings,
                    downloads = downloads,
                    onLoadPlayerRelated = { video, mode -> loadPlayerRelated(video, mode) },
                    onSelectTab = { tab -> loadTabFeed(tab) },
                    onRefreshTab = { tab -> loadTabFeed(tab, force = true) },
                    onRefreshAll = { tabs -> loadHomeAlgorithmFeed(tabs, force = true) },
                    onSearchQuery = { query -> performSearch(query) },
                    onPlayVideo = { video -> playVideo(video) },
                    onPlayByIdOrUrl = { raw ->
                        val id = extractVideoId(raw)
                        if (id != null) {
                            playVideo(
                                VideoItem(
                                    id = id,
                                    title = "กำลังโหลด ($id)...",
                                    channel = "YouTube",
                                    meta = "",
                                    duration = "",
                                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                ),
                            )
                        } else {
                            statusMessage = "✗ videoId ไม่ถูกต้อง"
                        }
                    },
                    onTogglePlayPause = {
                        val c = controller ?: return@AppScreen
                        if (c.currentMediaItem == null) {
                            currentVideo?.let { playVideo(it, resumeFromHistory = true) }
                        } else if (c.isPlaying) {
                            c.pause()
                        } else {
                            c.play()
                        }
                        saveHistorySnapshot()
                    },
                    onEnsurePlayback = {
                        // เปิดแอปใหม่แล้วกดมินิเพลเยอร์: player ยังไม่มี media → เริ่มเล่นคลิปล่าสุดต่อจากเดิม
                        if (controller?.currentMediaItem == null) {
                            currentVideo?.let { playVideo(it, resumeFromHistory = true) }
                        }
                    },
                    onRegisterPlaybackEnded = { cb -> onPlaybackEndedCallback = cb },
                    onBindPlayerView = { view -> bindPlayerView(view) },
                    onDetachPlayerView = { view -> detachPlayerView(view) },
                    onDownload = { video -> startDownload(video) },
                    onCancelDownload = { id ->
                        downloadJobs[id]?.set(true)
                    },
                    onDeleteDownload = { item ->
                        OfflineDownloader.delete(this, item.video.id)
                        downloads = downloads.filterNot { it.video.id == item.video.id }
                        YtnxStore.downloads = downloads
                        storageBytes = OfflineDownloader.totalBytes(this)
                    },
                    storageBytes = storageBytes,
                    onDeleteAllDownloads = {
                        downloads.filter { it.state != DownloadState.RUNNING }.forEach {
                            OfflineDownloader.delete(this, it.video.id)
                        }
                        downloads = downloads.filter { it.state == DownloadState.RUNNING }
                        YtnxStore.downloads = downloads
                        storageBytes = OfflineDownloader.totalBytes(this)
                    },
                    onSettingsChange = { updated ->
                        settings = updated
                        YtnxStore.settings = updated
                        boundView?.keepScreenOn = updated.keepScreenOn
                    },
                    onClearHistory = {
                        history = emptyList()
                        YtnxStore.clearHistory()
                    },
                    onDeleteHistory = { videoId ->
                        history = history.filterNot { it.video.id == videoId }
                        YtnxStore.history = history
                    },
                )
            }
        }
    }

    // ---------------- player (MediaSessionService) ----------------

    private fun connectPlayer() {
        val token = SessionToken(this, android.content.ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(playerListener)
            boundView?.player = c
            isPlaying = c.isPlaying
            if (c.currentMediaItem != null) {
                val id = c.currentMediaItem?.mediaId ?: ""
                if (id.isNotBlank()) {
                    currentVideo = history.firstOrNull { it.video.id == id }?.video
                        ?: currentVideo
                }
            }
            c.playWhenReady = c.playWhenReady
            pendingPlayback?.invoke()
        }, ContextCompat.getMainExecutor(this))
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> isLoadingStream = false
                Player.STATE_ENDED -> {
                    isPlaying = false
                    saveHistorySnapshot()
                    onPlaybackEndedCallback?.invoke()
                }
            }
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (!playing) saveHistorySnapshot()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "player error: ${error.errorCodeName}", error)
            val video = currentVideo ?: return

            // แยก error ที่ retry ได้ vs ไม่ได้ — ใช้ errorCodeName string compare กัน typo
            val errorName = error.errorCodeName
            val isRecoverable = when {
                errorName.contains("IO", ignoreCase = true) || errorName.contains("NETWORK", ignoreCase = true) -> true
                errorName.contains("BEHIND_LIVE_WINDOW", ignoreCase = true) -> true
                errorName.contains("READ_POSITION", ignoreCase = true) -> true
                error.cause != null && error.cause is java.io.IOException -> true
                else -> false
            }

            if (isRecoverable && retriedForVideo != video.id) {
                retriedForVideo = video.id
                statusMessage = "สัญญาณไม่ดี กำลังลองใหม่…"
                mainHandler.postDelayed({ playVideo(video, resumeFromHistory = true) }, 800)
            } else if (isRecoverable && stallRetries < 3) {
                // ใช้ stall watchdog logic แทน
                mainHandler.postDelayed(stallWatchdog, 500)
            } else {
                isPlaying = false
                isLoadingStream = false
                statusMessage = "✗ เล่นไม่ได้: ${error.errorCodeName}"
            }
        }
    }

    private fun bindPlayerView(view: PlayerView) {
        boundView = view
        view.keepScreenOn = settings.keepScreenOn
        val player = controller ?: return
        if (view.player !== player) view.player = player
    }

    /**
     * ถอด surface ก่อน view ถูกทำลาย — กัน MediaCodec บนบางเครื่องพังตอนสลับจอ
     * (อาการ: IllegalStateException "index N is not owned by client")
     */
    private fun detachPlayerView(view: PlayerView) {
        if (boundView === view) boundView = null
        if (view.player != null) view.player = null
    }

    // ---------------- history ----------------

    private fun saveHistorySnapshot() {
        if (!settings.saveHistory) return
        val video = currentVideo ?: return
        val player = controller ?: return
        if (video.id.isBlank()) return
        val position = player.currentPosition.coerceAtLeast(0)
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        if (position < 1_000 && duration == 0L) return
        val entry = HistoryEntry(
            video = video,
            watchedAt = System.currentTimeMillis(),
            positionMs = position,
            durationMs = duration,
        )
        history = (listOf(entry) + history.filterNot { it.video.id == video.id }).take(200)
        YtnxStore.recordHistory(video, position, duration)
        // เก็บรูปปกไว้ด้วย เพื่อให้รายการประวัติยังดูรู้เรื่องตอนไม่มีเน็ต
        if (!OfflineDownloader.historyThumbFile(this, video.id).isFile) {
            thread(name = "yt-thumb") {
                runCatching {
                    OfflineDownloader.cacheHistoryThumb(this, video.id, video.thumbnailUrl)
                }
            }
        }
    }

    private fun resumePositionFor(videoId: String): Long {
        if (!settings.saveHistory) return 0L
        val entry = history.firstOrNull { it.video.id == videoId } ?: return 0L
        return if (entry.hasResume) entry.positionMs else 0L
    }

    // ---------------- feed ----------------

    private fun isFresh(entry: FeedEntry): Boolean =
        System.currentTimeMillis() - entry.savedAt < FEED_TTL_MS

    /**
     * สลับรายการจากหลาย bucket ทีละอัน (อันดับ 1 ของทุก bucket มาก่อน) + dedupe
     * พร้อมจำกัดคลิปจากช่องเดิมไม่เกิน 2 ต่อฟีด — กันฟีดกลายเป็นช่องเดียวซ้ำ ๆ
     * ถ้ายังไม่ครบ (แท็บแคบ/มีช่องเดียว) เติมรอบสองโดยไม่จำกัดช่อง
     */
    private fun interleaveDiverse(
        buckets: List<List<VideoItem>>,
        limit: Int,
        maxPerChannel: Int = FEED_MAX_PER_CHANNEL,
    ): List<VideoItem> {
        val out = mutableListOf<VideoItem>()
        val seen = HashSet<String>()
        val perChannel = HashMap<String, Int>()

        fun pass(cap: Int) {
            val maxLen = buckets.maxOfOrNull { it.size } ?: 0
            for (i in 0 until maxLen) {
                for (bucket in buckets) {
                    if (out.size >= limit) return
                    val video = bucket.getOrNull(i) ?: continue
                    if (!seen.add(video.id)) continue
                    val key = video.channel.ifBlank { video.id }
                    val used = perChannel[key] ?: 0
                    if (cap > 0 && used >= cap) {
                        seen.remove(video.id) // ให้รอบสองพิจารณาคลิปนี้ใหม่
                        continue
                    }
                    perChannel[key] = used + 1
                    out += video
                }
            }
        }

        pass(maxPerChannel)
        if (out.size < limit) pass(maxPerChannel + 2)
        if (out.size < limit) pass(0)
        return out
    }

    /**
     * ผสมผลค้นหา 3 มุมมองของคำค้นเดียวกัน — ล่าสุด + ตรงเรื่อง + ยอดนิยม
     * เดิมใช้แค่ "ล่าสุดวันนี้" ทำให้แท็บเฉพาะทางบางแท็บได้คลิปเดียว
     */
    private fun mixedQueryVideos(
        query: String,
        tabId: String = "all",
        sorts: List<SearchSort> = FEED_SORTS,
    ): List<VideoItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val buckets = sorts.map { sort ->
            java.util.concurrent.CompletableFuture.supplyAsync {
                runCatching {
                    client.search(q, sort, useCache = false).map { it.toVideoItem(tabId) }
                }.getOrDefault(emptyList())
            }
        }.map { future ->
            runCatching { future.get(25, java.util.concurrent.TimeUnit.SECONDS) }
                .getOrDefault(emptyList())
        }
        return interleaveDiverse(buckets, FEED_MAX_ITEMS)
    }

    /**
     * หน้าแรก (แท็บ "ยอดนิยม") = ข่าว + ความสนใจของผู้ใช้ · เอาเฉพาะล่าสุด
     * ข่าวอยู่ทุกครั้ง ที่เหลือหมุนทีละ 2 แท็บต่อการรีเฟรช — เนื้อหาไม่ซ้ำเดิมทุกครั้ง
     */
    private fun loadHomeAlgorithmFeed(tabs: List<CustomTab>, force: Boolean = false) {
        val requestId = ++feedRequestId
        val cacheKey = "home:v2:" + tabs.joinToString(",") { it.id }
        val cached = feedCache[cacheKey]
        if (!force && cached != null && isFresh(cached)) {
            feedVideos = cached.videos
            isLoadingFeed = false
            return
        }

        // โชว์ของเดิมทันที (ถ้ามี) แล้วดึงใหม่เบื้องหลัง — เปิดแอปไม่ต้องรอเน็ต
        val disk = if (cached == null) YtnxStore.readFeedCache(cacheKey) else null
        val shown = cached?.videos ?: disk?.videos.orEmpty()
        if (shown.isNotEmpty()) {
            if (cached == null) feedCache[cacheKey] = FeedEntry(disk?.savedAt ?: 0L, shown)
            feedVideos = shown
            isLoadingFeed = false
        } else {
            isLoadingFeed = true
        }

        // ความสนใจ = คำค้นของแท็บผู้ใช้ (ยกเว้นแท็บข่าว เพราะข่าวถูกใส่แยกอยู่แล้ว)
        val interests = tabs
            .filter { it.id != "all" && it.id != "news" && it.query.isNotBlank() }
            .map { it.query.trim() }
            .distinct()
        val picked = if (interests.isEmpty()) {
            emptyList()
        } else {
            // กระจายแท็บที่หยิบ (เช่น หยิบครึ่งแรก+ครึ่งหลัง) — กันได้สองแท็บหมวดใกล้กันจนฟีดซ้ำ
            val stride = (interests.size / 2).coerceAtLeast(1)
            (0 until minOf(HOME_INTERESTS_PER_REFRESH, interests.size))
                .map { interests[(homeRotation + it * stride) % interests.size] }
        }
        if (interests.isNotEmpty()) homeRotation = (homeRotation + 1) % interests.size
        val queries = (listOf(HOME_NEWS_QUERY) + picked).distinct()

        // ฟีดชุดนี้กำลังโหลดอยู่แล้ว — ไม่ยิงซ้ำเวลาผู้ใช้กดรัว ๆ
        if (!force && inFlightFeedKey?.startsWith("$cacheKey#") == true) return
        val feedToken = "$cacheKey#$requestId"
        inFlightFeedKey = feedToken

        thread(name = "yt-home-algo") {
            try {
                // ยิงพร้อมกันทุกคำค้น — ครึ่งเวลาของการโหลดทีละคำ (ทีวีรู้สึกเร็วขึ้นชัด)
                val buckets = queries.map { q ->
                    java.util.concurrent.CompletableFuture.supplyAsync {
                        runCatching {
                            client.search(q, SearchSort.NEWEST, useCache = false).map { it.toVideoItem() }
                        }.getOrDefault(emptyList())
                    }
                }.map { future ->
                    runCatching { future.get(25, java.util.concurrent.TimeUnit.SECONDS) }
                        .getOrDefault(emptyList())
                }

                // สลับข่าว/ความสนใจทีละคลิป + จำกัดช่องซ้ำ — หน้าแรกมีทั้งสองสายและหลากหลาย
                val finalFeed = interleaveDiverse(buckets, FEED_MAX_ITEMS)
                if (finalFeed.isNotEmpty()) {
                    feedCache[cacheKey] = FeedEntry(System.currentTimeMillis(), finalFeed)
                    YtnxStore.writeFeedCache(cacheKey, finalFeed)
                }
                runOnUiThread {
                    if (inFlightFeedKey == feedToken) inFlightFeedKey = null
                    if (requestId != feedRequestId) return@runOnUiThread
                    if (finalFeed.isNotEmpty()) feedVideos = finalFeed
                    isLoadingFeed = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "home algo failed", e)
                runOnUiThread {
                    if (inFlightFeedKey == feedToken) inFlightFeedKey = null
                    if (requestId == feedRequestId) isLoadingFeed = false
                }
            }
        }
    }

    /**
     * โหลดฟีดของแท็บ
     * @param force true = ดึงใหม่ทันทีจากปุ่มรีเฟรช (ข้ามการกันยิงซ้ำ)
     * @param alwaysRefresh true = เปิดแท็บซ้ำให้รีเฟรชเบื้องหลังเสมอ (โชว์แคชก่อนแล้วค่อยอัปเดต)
     *                      false = ใช้ TTL 30 นาที (ใช้ตอนกลับเข้าแอป ไม่เปลืองเน็ตทุกครั้ง)
     */
    private fun loadTabFeed(tab: CustomTab, force: Boolean = false, alwaysRefresh: Boolean = true) {
        if (tab.query.isBlank()) {
            loadHomeAlgorithmFeed(YtnxStore.tabs, force || alwaysRefresh)
            return
        }
        val cacheKey = "tab:v2:${tab.id}"
        val cached = feedCache[cacheKey]
        val fresh = cached != null && isFresh(cached)
        if (!force && !alwaysRefresh && fresh) {
            feedVideos = cached.videos
            isLoadingFeed = false
            return
        }

        // โชว์แคชของแท็บนี้ทันทีก่อน แล้วค่อยดึงใหม่เบื้องหลัง (stale-while-revalidate)
        val disk = if (cached == null) YtnxStore.readFeedCache(cacheKey) else null
        val shown = cached?.videos ?: disk?.videos.orEmpty()
        if (shown.isNotEmpty()) {
            if (cached == null) feedCache[cacheKey] = FeedEntry(disk?.savedAt ?: 0L, shown)
            feedVideos = shown
            isLoadingFeed = false
        } else {
            isLoadingFeed = true
        }

        // แท็บนี้กำลังโหลดอยู่แล้ว — ไม่ยิงซ้ำ (กดรัว ๆ ไม่เปลืองเน็ต)
        if (!force && inFlightFeedKey?.startsWith("$cacheKey#") == true) return
        val requestId = ++feedRequestId
        val feedToken = "$cacheKey#$requestId"
        inFlightFeedKey = feedToken
        thread(name = "yt-tab-feed") {
            try {
                // แท็บทั่วไป = ล่าสุด + ตรงเรื่อง + ยอดนิยม ผสมกัน
                val items = mixedQueryVideos(tab.query, tab.id)
                if (items.isNotEmpty()) {
                    feedCache[cacheKey] = FeedEntry(System.currentTimeMillis(), items)
                    YtnxStore.writeFeedCache(cacheKey, items)
                }
                runOnUiThread {
                    if (inFlightFeedKey == feedToken) inFlightFeedKey = null
                    if (requestId != feedRequestId) return@runOnUiThread
                    if (items.isNotEmpty()) feedVideos = items
                    isLoadingFeed = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "tab feed failed", e)
                runOnUiThread {
                    if (inFlightFeedKey == feedToken) inFlightFeedKey = null
                    if (requestId == feedRequestId) isLoadingFeed = false
                }
            }
        }
    }

    /**
     * เปิดแอป/กลับเข้าแอป = โหลดแท็บที่ผู้ใช้เลือกไว้ (ไม่ใช่หน้าแรกเสมอ)
     * ใช้ TTL 30 นาทีตัดสินว่าจะยิงเน็ตใหม่ไหม — ต่างจากการกดเปิดแท็บซ้ำที่รีเฟรชเสมอ
     */
    private fun loadSelectedTabFeed() {
        val tab = YtnxStore.tabs.firstOrNull { it.id == YtnxStore.selectedTabId }
        if (tab == null || tab.query.isBlank()) {
            loadHomeAlgorithmFeed(YtnxStore.tabs)
        } else {
            loadTabFeed(tab, alwaysRefresh = false)
        }
    }

    private fun loadPlayerRelated(video: VideoItem, mode: String) {
        val q = if (mode == "channel") video.channel else video.title.take(35)
        if (q.isBlank()) return
        isLoadingPlayerRelated = true
        thread(name = "yt-player-related") {
            try {
                val items = client.search(q)
                    .filterNot { it.id == video.id }
                    .map { it.toVideoItem() }
                runOnUiThread {
                    playerRelatedResults = items
                    isLoadingPlayerRelated = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "player related failed", e)
                runOnUiThread { isLoadingPlayerRelated = false }
            }
        }
    }

    // ---------------- ความคิดเห็น ----------------

    /** โหลดหน้าแรกของความคิดเห็น (ถ้าโหลดของคลิปนี้ไว้แล้วจะไม่ยิงซ้ำ) */
    private fun loadComments(videoId: String, force: Boolean = false) {
        if (videoId.isBlank() || isLoadingComments) return
        if (!force && commentsVideoId == videoId && comments.isNotEmpty()) return
        val requestId = ++commentsRequestId
        commentsVideoId = videoId
        commentsNextToken = null
        hasMoreComments = false
        commentsError = null
        isLoadingComments = true
        if (force) comments = emptyList()
        thread(name = "yt-comments-$videoId") {
            val result = runCatching { client.comments(videoId) }
                .getOrElse { CommentsResult.Failure }
            runOnUiThread {
                if (requestId != commentsRequestId || commentsVideoId != videoId) return@runOnUiThread
                isLoadingComments = false
                when (result) {
                    is CommentsResult.Page -> {
                        comments = result.value.comments
                        commentsNextToken = result.value.next
                        hasMoreComments = result.value.next != null
                        commentsHeader = result.value.headerLabel
                        commentsError = null
                    }
                    CommentsResult.Disabled -> {
                        comments = emptyList()
                        commentsHeader = null
                        commentsError = "เจ้าของวิดีโอปิดความคิดเห็นไว้"
                    }
                    CommentsResult.Unavailable -> {
                        comments = emptyList()
                        commentsHeader = null
                        commentsError = "วิดีโอนี้ไม่มีความคิดเห็นให้แสดง"
                    }
                    CommentsResult.Failure -> {
                        commentsError = "โหลดความคิดเห็นไม่สำเร็จ — ตรวจเน็ตแล้วลองใหม่"
                    }
                }
            }
        }
    }

    /** โหลดความคิดเห็นหน้าถัดไปต่อท้าย */
    private fun loadMoreComments(videoId: String) {
        val token = commentsNextToken ?: return
        if (videoId.isBlank() || isLoadingComments || commentsVideoId != videoId) return
        val requestId = commentsRequestId
        isLoadingComments = true
        thread(name = "yt-comments-more-$videoId") {
            val result = runCatching { client.comments(videoId, token) }
                .getOrElse { CommentsResult.Failure }
            runOnUiThread {
                if (requestId != commentsRequestId || commentsVideoId != videoId) return@runOnUiThread
                isLoadingComments = false
                when (result) {
                    is CommentsResult.Page -> {
                        val seen = comments.mapTo(HashSet()) { it.id }
                        comments = comments + result.value.comments.filterNot { it.id in seen }
                        commentsNextToken = result.value.next
                        hasMoreComments = result.value.next != null
                        commentsError = null
                    }
                    else -> commentsError = "โหลดความคิดเห็นเพิ่มไม่สำเร็จ"
                }
            }
        }
    }

    private fun performSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val directId = extractVideoId(q)
        if (directId != null && (q.length == 11 || q.contains("youtu"))) {
            playVideo(
                VideoItem(
                    id = directId,
                    title = "กำลังโหลด ($directId)...",
                    channel = "YouTube",
                    meta = "",
                    duration = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/$directId/hqdefault.jpg",
                ),
            )
            return
        }
        isSearching = true
        thread(name = "yt-search") {
            try {
                val items = client.search(q).map { it.toVideoItem() }
                runOnUiThread {
                    searchResults = items
                    isSearching = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "search failed", e)
                runOnUiThread { isSearching = false }
            }
        }
    }

    // ---------------- playback ----------------

    private fun playVideo(video: VideoItem, resumeFromHistory: Boolean = true) {
        currentVideo = video
        isLoadingStream = true
        statusMessage = "กำลังเชื่อมต่อสตรีม..."
        if (retriedForVideo != video.id) retriedForVideo = null
        // คลิปใหม่ = ความคิดเห็นชุดใหม่ (ล้างของเก่า กันโชว์ผิดคลิป)
        if (commentsVideoId != video.id) {
            commentsRequestId++
            commentsVideoId = null
            comments = emptyList()
            commentsError = null
            commentsHeader = null
            commentsNextToken = null
            hasMoreComments = false
            isLoadingComments = false
        }

        thread(name = "yt-fetch") {
            try {
                val local = OfflineDownloader.masterFile(this, video.id)
                if (local.isFile) {
                    val uri = local.toURI().toString()
                    runOnUiThread {
                        val resume = if (resumeFromHistory) resumePositionFor(video.id) else 0L
                        startPlayback(video, uri, isHls = true, label = "ออฟไลน์", resumeMs = resume)
                    }
                    return@thread
                }

                val result = client.fetch(video.id)
                val playable = result.bestPlayable()
                    ?: throw YtExtractionException("ไม่มีสตรีมเล่นได้")
                val merged = video.copy(
                    title = result.title.ifBlank { video.title },
                    channel = result.author.ifBlank { video.channel },
                )
                runOnUiThread {
                    currentVideo = merged
                    val resume = if (resumeFromHistory) resumePositionFor(video.id) else 0L
                    startPlayback(
                        merged,
                        playable.first,
                        isHls = playable.third,
                        label = if (playable.third) "HLS" else playable.second,
                        resumeMs = resume,
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "fetch failed", e)
                runOnUiThread {
                    statusMessage = "✗ ${e.message ?: e::class.java.simpleName}"
                    isLoadingStream = false
                }
            }
        }
    }

    private fun startPlayback(video: VideoItem, uri: String, isHls: Boolean, label: String, resumeMs: Long) {
        val c = controller
        if (c == null) {
            pendingPlayback = { startPlayback(video, uri, isHls, label, resumeMs) }
            return
        }
        pendingPlayback = null
        boundView?.player = c
        val item = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(video.id)
            .apply { if (isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        c.setMediaItem(item)
        c.prepare()
        if (resumeMs > RESUME_MIN_MS) {
            c.seekTo(resumeMs)
            statusMessage = "$label · ดูต่อจาก ${formatTime(resumeMs)}"
        } else {
            statusMessage = "$label · ${video.channel}"
        }
        c.play()
        isPlaying = true
        isLoadingStream = false
        saveHistorySnapshot()
    }

    private fun formatTime(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    // ---------------- downloads ----------------

    private fun startDownload(video: VideoItem) {
        if (downloads.any { it.video.id == video.id && it.state != DownloadState.FAILED && it.state != DownloadState.INTERRUPTED }) return
        val cancel = AtomicBoolean(false)
        downloadJobs[video.id] = cancel
        downloads = listOf(
            OfflineItem(
                video = video,
                quality = settings.downloadQuality,
                sizeLabel = "0 MB",
                progress = 0f,
                folder = video.id,
                state = DownloadState.RUNNING,
            ),
        ) + downloads.filterNot { it.video.id == video.id }
        YtnxStore.downloads = downloads

        thread(name = "yt-download-${video.id}") {
            try {
                val result = client.fetch(video.id)
                val hls = result.hlsUrl
                    ?: throw YtExtractionException("วิดีโอนี้ไม่มีสตรีม HLS ให้ดาวน์โหลด")
                val merged = video.copy(
                    title = result.title.ifBlank { video.title },
                    channel = result.author.ifBlank { video.channel },
                )
                var lastUpdate = 0L
                val dl = OfflineDownloader.download(
                    context = this,
                    video = merged,
                    hlsUrl = hls,
                    maxWidth = when (settings.downloadQuality) {
                        "480p" -> 854
                        "1080p" -> 1920
                        else -> 1280
                    },
                    cancelled = cancel,
                ) { progress, text ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate > 300 || progress >= 1f) {
                        lastUpdate = now
                        runOnUiThread {
                            downloads = downloads.map {
                                if (it.video.id == video.id) {
                                    it.copy(progress = progress, sizeLabel = text, video = merged)
                                } else it
                            }
                            YtnxStore.downloads = downloads
                        }
                    }
                }
                runOnUiThread {
                    downloads = downloads.map {
                        if (it.video.id == video.id) {
                            it.copy(
                                video = merged,
                                quality = dl.quality,
                                sizeLabel = OfflineDownloader.humanSize(dl.bytes),
                                progress = 1f,
                                folder = dl.folder,
                                state = DownloadState.DONE,
                                error = null,
                            )
                        } else it
                    }
                    YtnxStore.downloads = downloads
                    storageBytes = OfflineDownloader.totalBytes(this)
                }
            } catch (e: DownloadCancelled) {
                runOnUiThread {
                    OfflineDownloader.delete(this, video.id)
                    downloads = downloads.filterNot { it.video.id == video.id }
                    YtnxStore.downloads = downloads
                }
            } catch (e: Exception) {
                Log.e(TAG, "download failed", e)
                runOnUiThread {
                    downloads = downloads.map {
                        if (it.video.id == video.id) {
                            it.copy(
                                state = DownloadState.FAILED,
                                error = e.message ?: e::class.java.simpleName,
                            )
                        } else it
                    }
                    OfflineDownloader.delete(this, video.id)
                    YtnxStore.downloads = downloads
                }
            } finally {
                downloadJobs.remove(video.id)
            }
        }
    }

    // ---------------- misc ----------------

    private fun InnertubeClient.SearchResultItem.toVideoItem(tabId: String = "all") = VideoItem(
        id = id,
        title = title,
        channel = channel,
        meta = meta,
        duration = duration,
        thumbnailUrl = thumbnailUrl,
        tabId = tabId,
        channelId = channelId,
    )

    /**
     * โหลดวิดีโอของช่องจากคลิปที่แตะ (หน้า channel บนมือถือ)
     * มี channelId (browseId) อยู่แล้ว = ยิง browse ตรง · ไม่มี (แคช/ประวัติเก่า)
     * = ค้นชื่อช่องแล้วเอา browseId จากผลแรกที่ชื่อช่องตรงเป๊ะ (ไม่เจอจึงเอาผลแรกที่มี id)
     */
    private fun loadChannelVideos(video: VideoItem) {
        val name = video.channel.trim()
        if (name.isBlank() && video.channelId.isBlank()) return
        val requestId = ++channelRequestId
        channelTitle = name
        channelVideos = emptyList()
        isLoadingChannel = true
        thread(name = "yt-channel") {
            try {
                val browseId = video.channelId.ifBlank {
                    val found = client.search(name)
                    found.firstOrNull { it.channelId.isNotBlank() && it.channel.equals(name, ignoreCase = true) }?.channelId
                        ?: found.firstOrNull { it.channelId.isNotBlank() }?.channelId
                        ?: ""
                }
                val items = if (browseId.isNotBlank()) {
                    client.channelVideos(browseId, name).map { it.toVideoItem() }
                } else {
                    emptyList()
                }
                runOnUiThread {
                    if (requestId != channelRequestId) return@runOnUiThread
                    channelVideos = items
                    isLoadingChannel = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "channel videos failed", e)
                runOnUiThread {
                    if (requestId != channelRequestId) return@runOnUiThread
                    channelVideos = emptyList()
                    isLoadingChannel = false
                }
            }
        }
    }

    private fun extractVideoId(raw: String): String? {
        val s = raw.trim()
        if (s.matches(Regex("[A-Za-z0-9_-]{11}"))) return s
        val patterns = listOf(
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""shorts/([A-Za-z0-9_-]{11})"""),
            Regex("""embed/([A-Za-z0-9_-]{11})"""),
        )
        for (p in patterns) {
            p.find(s)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    override fun onResume() {
        super.onResume()
        // กลับเข้าแอปหลังพักไว้นาน: แคชเกิน TTL จะดึงใหม่ให้เอง (แคชยังสด = ไม่ยิงเน็ต)
        if (firstResume) {
            firstResume = false
            return
        }
        // กลับเข้าแอป: เปิดแท็บเดิมที่มีแคช TTL ตัดสิน (ต่างจากการกดเปิดแท็บซ้ำที่รีเฟรชเสมอ)
        loadSelectedTabFeed()
    }

    override fun onStop() {
        super.onStop()
        saveHistorySnapshot()
        // ทีวี: หยุดเล่นเมื่อออกจากแอป/เปลี่ยนหน้า (ไม่เล่นเบื้องหลัง)
        // มือถือ: ปล่อยให้ service เล่นเบื้องหลังต่อ
        if (packageName.endsWith(".tv")) {
            runCatching {
                controller?.pause()
                isPlaying = false
            }
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(historyTicker)
        controller?.removeListener(playerListener)
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controller = null
        controllerFuture = null
        super.onDestroy()
    }
}
