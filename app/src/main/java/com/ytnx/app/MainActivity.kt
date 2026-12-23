package com.ytnx.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import com.ytnx.app.i18n.Lang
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

        /** สตรีมค้าง (BUFFERING) นานเกินนี้ = เริ่มกู้เอง (เดิมประกาศไว้แต่ไม่เคยถูกเรียก) */
        private const val STALL_TIMEOUT_MS = 10_000L

        /** กู้ได้สูงสุดกี่ครั้งต่อการเล่นหนึ่งครั้ง ก่อนยอมแพ้และบอกผู้ใช้ */
        private const val MAX_RECOVER_ATTEMPTS = 4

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

    /** เขียนประวัติลงดิสก์ทีละงาน (กันเขียนทับกัน/สลับลำดับ) นอก main thread */
    private val historyWriter = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "yt-history-write").apply { isDaemon = true }
    }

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
    private var isLoadingFeed by mutableStateOf(true) // เริ่มด้วย skeleton — ฟีดจะมาแทนเมื่อแคช/เน็ตตอบ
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
    private var availableCaptions by mutableStateOf<List<com.ytnx.api.CaptionTrack>>(emptyList())
    private var selectedCaptionLang by mutableStateOf<String?>(null)
    /** cue ของภาษาที่เลือก + บรรทัดที่ต้องแสดงตอนนี้ (วาดเองใน Compose) */
    private var captionCues by mutableStateOf<List<com.ytnx.api.CaptionCue>>(emptyList())
    private var captionText by mutableStateOf<String?>(null)


    private val downloadJobs = HashMap<String, AtomicBoolean>()

    /** การจัดเรียงในคลัง (จำข้ามการเปิดแอป) */
    private var librarySort by mutableStateOf(com.ytnx.app.ui.model.LibrarySort.DATE)
    private var librarySortDesc by mutableStateOf(true)

    private data class FeedEntry(val savedAt: Long, val videos: List<VideoItem>)

    private val feedCache = java.util.concurrent.ConcurrentHashMap<String, FeedEntry>()
    private var homeRotation = 0
    private var feedRequestId = 0
    private var inFlightFeedKey: String? = null
    private var firstResume = true

    private var stallRetries = 0
    private var decodeRetries = 0
    private var pendingPlayback: (() -> Unit)? = null

    /** สตรีมที่ดึงได้ล่าสุดของคลิปที่กำลังเล่น — ใช้ re-prepare โดยไม่ต้องยิงเน็ตใหม่ */
    private var cachedStream: Triple<String, String, Boolean>? = null
    private var cachedStreamVideoId: String? = null

    /** งานที่จะทำเมื่อเน็ตกลับมา (ตั้งไว้ตอนเจอ error ที่รอสัญญาณได้) */
    private var retryOnNetwork: (() -> Unit)? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var wasOnline = true

    private val connectivity: ConnectivityManager?
        get() = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private fun isOnline(): Boolean {
        val cm = connectivity ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** เน็ตกลับมา → เล่นต่อเองทันที (ไม่ต้องให้ผู้ใช้กด) */
    private fun startNetworkWatch() {
        if (networkCallback != null) return
        val cm = connectivity ?: return
        wasOnline = isOnline()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val cameBack = !wasOnline
                wasOnline = true
                if (!cameBack) return
                mainHandler.post {
                    stallRetries = 0
                    val retry = retryOnNetwork
                    retryOnNetwork = null
                    if (retry != null) {
                        statusMessage = Lang.tl("⏳ เน็ตกลับมาแล้ว กำลังเล่นต่อ…", "⏳ Network is back — resuming…")
                        retry()
                    }
                }
            }

            override fun onLost(network: Network) {
                if (isOnline()) return
                wasOnline = false
                mainHandler.post {
                    if (controller?.playbackState == Player.STATE_BUFFERING) {
                        statusMessage = Lang.tl("⏳ ขาดการเชื่อมต่อ — จะเล่นต่อให้เมื่อเน็ตกลับมา", "⏳ No connection — will resume when the network returns")
                    }
                }
            }
        }
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                callback,
            )
            networkCallback = callback
        }
    }

    private fun stopNetworkWatch() {
        networkCallback?.let { cb -> runCatching { connectivity?.unregisterNetworkCallback(cb) } }
        networkCallback = null
    }

    private fun scheduleStallCheck() {
        mainHandler.removeCallbacks(stallWatchdog)
        mainHandler.postDelayed(stallWatchdog, STALL_TIMEOUT_MS)
    }

    private fun cancelStallCheck() {
        mainHandler.removeCallbacks(stallWatchdog)
    }

    /** สตรีมค้าง (BUFFERING) นานเกิน STALL_TIMEOUT_MS → กู้เองโดยไม่ต้องให้ผู้ใช้กด */
    private val stallWatchdog = object : Runnable {
        override fun run() {
            val player = controller ?: return
            if (player.playbackState != Player.STATE_BUFFERING) return
            val video = currentVideo ?: return
            if (!isOnline()) {
                statusMessage = Lang.tl("⏳ ขาดการเชื่อมต่อ — จะเล่นต่อให้เมื่อเน็ตกลับมา", "⏳ No connection — will resume when the network returns")
                retryOnNetwork = { recoverPlayback(video) }
                return
            }
            if (stallRetries >= MAX_RECOVER_ATTEMPTS) {
                isLoadingStream = false
                statusMessage = Lang.tl("✗ เน็ตช้าเกินไป — แตะเล่นอีกครั้งภายหลัง", "✗ Network too slow — tap play again later")
                return
            }
            stallRetries++
            statusMessage = Lang.tl("⏳ สตรีมค้าง กำลังเชื่อมต่อใหม่… ($stallRetries/$MAX_RECOVER_ATTEMPTS)", "⏳ Stream stalled — reconnecting… ($stallRetries/$MAX_RECOVER_ATTEMPTS)")
            recoverPlayback(video)
        }
    }

    private val CAPTION_TICK_MS = 250L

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
        librarySort = YtnxStore.librarySort
        librarySortDesc = YtnxStore.librarySortDesc
        // ภาษา UI: ตั้งก่อน compose ครั้งแรก — "system" = ตามภาษาเครื่อง
        Lang.apply(settings.language)
        history = YtnxStore.history
        // ตรวจไฟล์ offline + เดินดูรายการ = งาน I/O หนัก → ทำหลังเฟรมแรก ไม่ให้ค้างเปิดแอป
        // แบ่งเป็น 2 จังหวะ: (1) เช็คแค่ master.m3u8 ต่อคลิป (50 ไฟล์) แล้วโชว์คลังทันที
        //                   (2) ค่อยวัดพื้นที่จริงเบื้องหลัง — การเดินไฟล์ 150k ไฟล์ใช้ ~9 วินาที
        //                       (วัดจริง 15 ธ.ค. 2026) เดิมมันบล็อกการโชว์คลัง = "เปิดแอปแล้วคลังช้ามาก"
        thread(name = "yt-downloads-scan") {
            val mapped = runCatching {
                YtnxStore.downloads.mapNotNull { item ->
                    if (OfflineDownloader.isDownloaded(this, item.video.id)) {
                        item.copy(
                            state = DownloadState.DONE,
                            progress = 1f,
                            error = null,
                            // ไฟล์รุ่นเก่าไม่มีวันที่บันทึกไว้ → ใช้เวลาที่ไฟล์ถูกเขียน (ถูกและพอเชื่อได้)
                            savedAt = item.savedAt.takeIf { it > 0L }
                                ?: OfflineDownloader.savedAtMillis(this, item.video.id),
                        )
                    } else if (item.state == DownloadState.INTERRUPTED || item.state == DownloadState.QUEUED) {
                        // คิวที่ค้างจากรอบก่อน (process ถูกฆ่า) = ยังไม่เริ่มโหลด → ให้กดโหลดใหม่
                        item.copy(state = DownloadState.INTERRUPTED, progress = 0f)
                    } else {
                        null
                    }
                }
            }.getOrDefault(emptyList())
            runOnUiThread {
                // รายการที่โหลดค้าง: เก็บไว้ให้เห็น + กดโหลดใหม่ได้ แทนที่จะหายเงียบ ๆ
                YtnxStore.downloads = mapped
                downloads = mapped
                storageBytes = runCatching { OfflineDownloader.cachedBytes(this) }.getOrDefault(0L)
            }
            // รายการเก่ายังไม่มีขนาดจริง → เดินไฟล์ครั้งเดียว เติมทีละคลิป (ทำครั้งเดียวแล้วจำไว้)
            if (mapped.any { it.bytes <= 0L }) {
                val scan = runCatching { OfflineDownloader.scanStorage(this) }.getOrNull()
                if (scan != null) {
                    OfflineDownloader.storeBytes(this, scan.totalBytes)
                    val filled = mapped.map { it.copy(bytes = scan.perVideo[it.video.id] ?: it.bytes) }
                    runOnUiThread {
                        YtnxStore.downloads = filled
                        // เติมขนาดเข้าลิสต์ที่ UI ถืออยู่ตรง ๆ (รายการอาจถูกแก้ระหว่างเดินไฟล์)
                        downloads = downloads.map { cur ->
                            cur.copy(bytes = scan.perVideo[cur.video.id] ?: cur.bytes)
                        }
                        storageBytes = scan.totalBytes
                    }
                }
            } else {
                // วัดพื้นที่: ใช้แคชก่อน — เดินไฟล์จริงเฉพาะเมื่อเพิ่งดาวน์โหลด/ลบ
                val bytes = runCatching { OfflineDownloader.refreshBytesIfNeeded(this) }.getOrDefault(0L)
                runOnUiThread { storageBytes = bytes }
            }
        }
        // เปิดแอปใหม่: ให้มินิเพลเยอร์ถือคลิปล่าสุดไว้ กดเล่นแล้วไปต่อจากตำแหน่งเดิม
        if (currentVideo == null) currentVideo = history.firstOrNull()?.video

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        connectPlayer()
        startNetworkWatch()

        // เริ่มโหลดฟีดหลังเฟรมแรกวาดเสร็จ — อย่าแย่ง main thread กับ composition แรก
        window.decorView.post { loadSelectedTabFeed() }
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
                    captions = availableCaptions,
                    selectedCaptionLang = selectedCaptionLang,
                    captionText = captionText,
                    onSelectCaption = ::selectCaption,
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
                                    title = Lang.tl("กำลังโหลด ($id)...", "Loading ($id)…"),
                                    channel = "YouTube",
                                    meta = "",
                                    duration = "",
                                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                ),
                            )
                        } else {
                            statusMessage = Lang.tl("✗ videoId ไม่ถูกต้อง", "✗ Invalid videoId")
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
                    onCancelDownload = { id -> cancelDownload(id) },
                    onDeleteDownload = { item -> removeDownloads(setOf(item.video.id)) },
                    onDeleteDownloads = { ids -> removeDownloads(ids) },
                    librarySort = librarySort,
                    librarySortDesc = librarySortDesc,
                    onLibrarySortChange = { sort, desc ->
                        librarySort = sort
                        librarySortDesc = desc
                        YtnxStore.librarySort = sort
                        YtnxStore.librarySortDesc = desc
                    },
                    storageBytes = storageBytes,
                    onDeleteAllDownloads = {
                        // ล้างคิวที่ยังไม่เริ่มด้วย ไม่งั้นรายการที่รออยู่จะค้างในลิสต์
                        synchronized(downloadQueue) { downloadQueue.clear() }
                        val ids = downloads.filter { it.state != DownloadState.RUNNING }
                            .map { it.video.id }
                            .toSet()
                        downloads = downloads.filter { it.state == DownloadState.RUNNING }
                        YtnxStore.downloads = downloads
                        deleteOfflineInBackground(ids)
                    },
                    onSettingsChange = { updated ->
                        settings = updated
                        YtnxStore.settings = updated
                        // เปลี่ยนภาษา = เปลี่ยน state ที่ UI อ่านอยู่ → ทั้งแอปเปลี่ยนตามทันที
                        Lang.apply(updated.language)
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
                Player.STATE_BUFFERING -> scheduleStallCheck()
                Player.STATE_READY -> {
                    isLoadingStream = false
                    cancelStallCheck()
                    // เล่นได้ปกติแล้ว = ล้างตัวนับการกู้ เพื่อให้กู้ใหม่ได้ถ้าค้างอีก
                    stallRetries = 0
                    decodeRetries = 0
                    retriedForVideo = null
                    retryOnNetwork = null
                }
                Player.STATE_ENDED -> {
                    isPlaying = false
                    cancelStallCheck()
                    saveHistorySnapshot()
                    onPlaybackEndedCallback?.invoke()
                }
            }
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (playing) {
                cancelStallCheck()
                stallRetries = 0
                retryOnNetwork = null
                // เล่นได้แล้ว เคลียร์ข้อความ "รอ/กำลังกู้" ออกจากจอ
                if (statusMessage?.startsWith("⏳") == true) statusMessage = null
            } else {
                saveHistorySnapshot()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "player error: ${error.errorCodeName}", error)
            val video = currentVideo ?: return

            // decoder พังกลางเรื่อง (เจอบน MediaTek + VP9) → สร้าง codec ใหม่ก่อน 1 ครั้ง
            if (isDecoderProblem(error) && decodeRetries < 2) {
                decodeRetries++
                isLoadingStream = false
                statusMessage = Lang.tl("⏳ ตัวเล่นวิดีโอสะดุด กำลังเริ่มใหม่…", "⏳ Player glitched — restarting…")
                mainHandler.postDelayed({ recoverPlayback(video) }, 400)
                return
            }

            // เน็ตหลุด/ช้า = รอสัญญาณกลับมาแล้วเล่นต่อเอง (ไม่ยิงเน็ตซ้ำ pointless)
            if (isNetworkProblem(error) && !isOnline()) {
                isLoadingStream = false
                statusMessage = Lang.tl("⏳ ขาดการเชื่อมต่อ — จะเล่นต่อให้เมื่อเน็ตกลับมา", "⏳ No connection — will resume when the network returns")
                retryOnNetwork = { recoverPlayback(video) }
                cancelStallCheck()
                return
            }

            val sameVideo = retriedForVideo == video.id
            if (isNetworkProblem(error) && !sameVideo) {
                retriedForVideo = video.id
                isLoadingStream = false
                statusMessage = Lang.tl("⏳ สัญญาณไม่ดี กำลังลองใหม่…", "⏳ Weak signal — retrying…")
                mainHandler.postDelayed({ recoverPlayback(video) }, 1_000)
                return
            }

            if (isNetworkProblem(error) && stallRetries < MAX_RECOVER_ATTEMPTS) {
                mainHandler.postDelayed(stallWatchdog, 1_500)
                return
            }

            isPlaying = false
            isLoadingStream = false
            cancelStallCheck()
            statusMessage = "✗ ${friendlyError(error)}"
        }
    }

    private fun isDecoderProblem(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        -> true

        else -> false
    }

    private fun isNetworkProblem(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_TIMEOUT,
        -> true

        else -> false
    }

    /** ข้อความสั้น ๆ ภาษาไทยสำหรับผู้ใช้ — รายละเอียดจริงอยู่ใน logcat */
    private fun friendlyError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        -> Lang.tl("ลิงก์วิดีโอหมดอายุ — กดเล่นอีกครั้ง", "Video link expired — tap play again")
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_TIMEOUT,
        -> Lang.tl("เน็ตไม่เสถียร — กดเล่นอีกครั้งเมื่อสัญญาณดี", "Unstable network — tap play again when the signal is better")
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        -> Lang.tl("เครื่องเล่นวิดีโอนี้ไม่ได้", "This device can't play this video")
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> Lang.tl("หลุดจากไลฟ์สด — กำลังกลับไปจุดล่าสุด", "Fell behind the live edge — returning to the latest point")
        // แสดงรหัส error เฉพาะ build ที่ debuggable — เอาไว้รู้สาเหตุจริงเวลาเจอ "เล่นไม่ได้"
        else -> if (isDebuggable()) {
            Lang.tl("เล่นไม่ได้ชั่วคราว (${error.errorCodeName})", "Temporarily unable to play (${error.errorCodeName})")
        } else {
            Lang.tl("เล่นไม่ได้ชั่วคราว", "Temporarily unable to play")
        }
    }

    private fun isDebuggable(): Boolean =
        (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /**
     * กู้การเล่น: ใช้ URL เดิมที่เพิ่งดึงมา (re-prepare ที่ตำแหน่งเดิม) ก่อน — ไม่ต้องยิงเน็ตใหม่
     * ค่อยดึง player response ใหม่เฉพาะเมื่อไม่มี URL เดิม หรือ error เป็นแบบลิงก์หมดอายุ
     */
    private fun recoverPlayback(video: VideoItem) {
        val player = controller
        val cached = cachedStream
        if (player != null && cached != null && cachedStreamVideoId == video.id) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            val item = MediaItem.Builder()
                .setUri(cached.first)
                .setMediaId(video.id)
                .apply { if (cached.third) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
            player.setMediaItem(item)
            player.prepare()
            if (pos > 0L) player.seekTo(pos)
            player.play()
            isLoadingStream = false
            scheduleStallCheck()
            return
        }
        playVideo(video, resumeFromHistory = true, resumeAtMs = player?.currentPosition)
    }

    private fun bindPlayerView(view: PlayerView) {
        boundView = view
        view.keepScreenOn = settings.keepScreenOn
        // ซับวาดเองใน Compose (CaptionOverlay) — ปิดของ media3 ไม่ให้ซ้อนกัน
        view.subtitleView?.visibility = android.view.View.GONE
        val player = controller ?: return
        if (view.player !== player) view.player = player
    }

    private fun buildMediaItem(video: VideoItem, uri: String, isHls: Boolean): MediaItem =
        MediaItem.Builder()
            .setUri(uri)
            .setMediaId(video.id)
            .apply { if (isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()

    /** เลือกภาษาซับ → ดึง cue ของภาษานั้น (null = ปิดซับ) */
    private fun selectCaption(lang: String?) {
        if (lang == selectedCaptionLang) return
        selectedCaptionLang = lang
        captionText = null
        captionCues = emptyList()
        if (lang == null) {
            cancelCaptionTicker()
            return
        }
        val track = availableCaptions.firstOrNull { it.languageCode == lang } ?: return
        loadCaptionCues(track)
    }

    /** ดึง cue ใน background แล้วเริ่มตัวเลื่อนเวลาเพื่ออัปเดตบรรทัดซับ */
    private fun loadCaptionCues(track: com.ytnx.api.CaptionTrack) {
        val videoId = currentVideo?.id
        thread(name = "yt-captions") {
            val cues = runCatching { client.fetchCaptionCues(track) }.getOrElse {
                Log.e(TAG, "captions failed: ${it.message}")
                emptyList()
            }
            runOnUiThread {
                // ผู้ใช้อาจเปลี่ยนคลิป/ภาษาระหว่างรอ
                if (currentVideo?.id != videoId || selectedCaptionLang != track.languageCode) return@runOnUiThread
                captionCues = cues
                captionText = null
                if (cues.isEmpty()) {
                    cancelCaptionTicker()
                    statusMessage = Lang.tl("คลิปนี้ไม่มีคำบรรยายภาษานี้", "No captions in that language")
                } else {
                    startCaptionTicker()
                }
            }
        }
    }

    private fun startCaptionTicker() {
        mainHandler.removeCallbacks(captionTicker)
        mainHandler.post(captionTicker)
    }

    private fun cancelCaptionTicker() {
        mainHandler.removeCallbacks(captionTicker)
        captionText = null
    }

    private val captionTicker = object : Runnable {
        override fun run() {
            if (captionCues.isEmpty()) return
            val position = controller?.currentPosition ?: 0L
            val text = com.ytnx.api.CaptionCues.textAt(captionCues, position)
            if (text != captionText) captionText = text
            mainHandler.postDelayed(this, CAPTION_TICK_MS)
        }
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
        // เขียน JSON ทั้งก้อนทุก 10 วิ (history ≤200 รายการ) — ทำบน main = jank ตอนเล่น
        historyWriter.execute { runCatching { YtnxStore.recordHistory(video, position, duration) } }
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
        if (cached != null) {
            feedVideos = cached.videos
            isLoadingFeed = false
        } else {
            isLoadingFeed = true
            // อ่านแคชจากดิสก์ใน background — parse JSON 30 คลิปบน main thread คือส่วนหนึ่งของอาการเปิดแอปช้า
            thread(name = "yt-feed-cache") {
                val disk = YtnxStore.readFeedCache(cacheKey)
                if (disk.videos.isEmpty()) return@thread
                runOnUiThread {
                    if (requestId != feedRequestId) return@runOnUiThread
                    if (feedCache[cacheKey] == null) feedCache[cacheKey] = FeedEntry(disk.savedAt, disk.videos)
                    if (feedVideos.isEmpty()) feedVideos = disk.videos
                    isLoadingFeed = false
                }
            }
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

        // แท็บนี้กำลังโหลดอยู่แล้ว — ไม่ยิงซ้ำ (กดรัว ๆ ไม่เปลืองเน็ต)
        if (!force && inFlightFeedKey?.startsWith("$cacheKey#") == true) return
        val requestId = ++feedRequestId
        val feedToken = "$cacheKey#$requestId"

        // โชว์แคชของแท็บนี้ก่อน แล้วค่อยดึงใหม่เบื้องหลัง (stale-while-revalidate)
        if (cached != null) {
            feedVideos = cached.videos
            isLoadingFeed = false
        } else {
            isLoadingFeed = true
            thread(name = "yt-feed-cache") {
                val disk = YtnxStore.readFeedCache(cacheKey)
                if (disk.videos.isEmpty()) return@thread
                runOnUiThread {
                    if (requestId != feedRequestId) return@runOnUiThread
                    if (feedCache[cacheKey] == null) feedCache[cacheKey] = FeedEntry(disk.savedAt, disk.videos)
                    if (feedVideos.isEmpty()) feedVideos = disk.videos
                    isLoadingFeed = false
                }
            }
        }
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
                        commentsError = Lang.tl("เจ้าของวิดีโอปิดความคิดเห็นไว้", "Comments are turned off by the video owner")
                    }
                    CommentsResult.Unavailable -> {
                        comments = emptyList()
                        commentsHeader = null
                        commentsError = Lang.tl("วิดีโอนี้ไม่มีความคิดเห็นให้แสดง", "This video has no comments to show")
                    }
                    CommentsResult.Failure -> {
                        commentsError = Lang.tl("โหลดความคิดเห็นไม่สำเร็จ — ตรวจเน็ตแล้วลองใหม่", "Couldn't load comments — check the connection and try again")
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
                    else -> commentsError = Lang.tl("โหลดความคิดเห็นเพิ่มไม่สำเร็จ", "Couldn't load more comments")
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
                    title = Lang.tl("กำลังโหลด ($directId)...", "Loading ($directId)…"),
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

    private fun playVideo(
        video: VideoItem,
        resumeFromHistory: Boolean = true,
        /** ตำแหน่งเริ่มเล่น (มิลลิวินาที) — ใช้ตอนกู้การเล่นให้ต่อจากจุดที่ค้างอยู่ */
        resumeAtMs: Long? = null,
    ) {
        currentVideo = video
        isLoadingStream = true
        statusMessage = Lang.tl("กำลังเชื่อมต่อสตรีม...", "Connecting to the stream…")
        // ล้างรายการซับของคลิปก่อนหน้า — กันเปิดชีตแล้วเห็นภาษาของคลิปเก่า
        availableCaptions = emptyList()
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
                        val resume = resumeAtMs ?: if (resumeFromHistory) resumePositionFor(video.id) else 0L
                        startPlayback(video, uri, isHls = true, label = Lang.tl("ออฟไลน์", "Offline"), resumeMs = resume)
                    }
                    return@thread
                }

                val result = client.fetch(video.id)
                val playable = result.bestPlayable()
                    ?: throw YtExtractionException(Lang.tl("ไม่มีสตรีมเล่นได้", "No playable stream"))
                val merged = video.copy(
                    title = result.title.ifBlank { video.title },
                    channel = result.author.ifBlank { video.channel },
                )
                runOnUiThread {
                    currentVideo = merged
                    cachedStream = playable
                    cachedStreamVideoId = video.id
                    availableCaptions = result.captions
                    // จำภาษาที่เคยเลือกไว้ — คลิปถัดไปเปิดซับภาษาเดิมให้อัตโนมัติ
                    val wanted = selectedCaptionLang
                    if (wanted != null) {
                        availableCaptions.firstOrNull { it.languageCode == wanted }
                            ?.let { loadCaptionCues(it) }
                    }
                    val resume = resumeAtMs ?: if (resumeFromHistory) resumePositionFor(video.id) else 0L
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
                    isLoadingStream = false
                    val offline = !isOnline()
                    statusMessage = if (offline) {
                        retryOnNetwork = { playVideo(video, resumeFromHistory, resumeAtMs) }
                        Lang.tl("✗ ขาดการเชื่อมต่อ — จะเล่นต่อให้เมื่อเน็ตกลับมา", "✗ No connection — will resume when the network returns")
                    } else {
                        "✗ ${friendlyFetchError(e)}"
                    }
                }
            }
        }
    }

    private fun friendlyFetchError(e: Exception): String {
        val text = e.message.orEmpty()
        return when {
            text.contains("Unable to resolve host", true) ||
                text.contains("Failed to connect", true) ||
                e is java.net.UnknownHostException ||
                e is java.io.IOException && !text.contains("HTTP", true) ->
                Lang.tl("ขาดการเชื่อมต่อ — แตะเล่นอีกครั้งเมื่อเน็ตกลับมา", "No connection — tap play again when the network returns")

            text.contains("HTTP 403", true) -> Lang.tl("ลิงก์วิดีโอหมดอายุ — กดเล่นอีกครั้ง", "Video link expired — tap play again")
            text.contains("status=", true) && text.contains("LOGIN", true) -> Lang.tl("คลิปนี้ต้องเข้าสู่ระบบจึงจะเล่นได้", "This video requires you to sign in")
            text.contains("status=", true) && text.contains("UNPLAYABLE", true) -> Lang.tl("คลิปนี้ไม่ให้เล่นจากแอป", "This video can't be played from this app")
            else -> Lang.tl("โหลดสตรีมไม่สำเร็จ — กดเล่นอีกครั้ง", "Couldn't load the stream — tap play again")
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
        c.setMediaItem(buildMediaItem(video, uri, isHls))
        captionText = null
        c.prepare()
        if (resumeMs > RESUME_MIN_MS) {
            c.seekTo(resumeMs)
            statusMessage = Lang.tl("$label · ดูต่อจาก ${formatTime(resumeMs)}", "$label · resume at ${formatTime(resumeMs)}")
        } else {
            statusMessage = "$label · ${video.channel}"
        }
        c.play()
        isPlaying = true
        isLoadingStream = false
        // เริ่มนับเวลาไว้ ถ้าค้างเกิน STALL_TIMEOUT_MS จะกู้เองโดยไม่ต้องให้ผู้ใช้กด
        scheduleStallCheck()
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

    /**
     * ลบไฟล์ออฟไลน์ + วัดพื้นที่ใหม่ใน background thread
     * (ลบ segment หลายร้อยไฟล์บน main thread = ANR: "Input dispatching timed out" 12 ธ.ค. 2026)
     */
    private fun deleteOfflineInBackground(ids: Set<String>) {
        if (ids.isEmpty()) return
        thread(name = "yt-offline-delete") {
            ids.forEach { id -> runCatching { OfflineDownloader.delete(this, id) } }
            OfflineDownloader.invalidateBytes(this)
            val bytes = runCatching { OfflineDownloader.refreshBytesIfNeeded(this) }.getOrDefault(0L)
            runOnUiThread { storageBytes = bytes }
        }
    }

    /**
     * ลบรายการออฟไลน์ (เลือกได้หลายรายการ) — เอาออกจากลิสต์ทันที แล้วลบไฟล์เบื้องหลัง
     * ไฟล์หลายร้อย segment ต่อคลิป = งาน I/O หนัก ห้ามทำบน main thread
     */
    private fun removeDownloads(ids: Set<String>) {
        if (ids.isEmpty()) return
        synchronized(downloadQueue) { downloadQueue.removeAll { it.id in ids } }
        ids.forEach { id -> downloadJobs[id]?.set(true) }
        downloads = downloads.filterNot { it.video.id in ids }
        YtnxStore.downloads = downloads
        deleteOfflineInBackground(ids)
    }

    /**
     * วัดพื้นที่ไฟล์ออฟไลน์ใน background แล้วอัปเดต UI
     * ห้ามเรียกตรง ๆ บน main thread: มี segment หลายหมื่นไฟล์ → ANR "Input dispatching timed out"
     * (เจอจริงบน Infinix 13 ธ.ค. 2026 หลังดาวน์โหลดเสร็จ/กดลบในคลัง)
     */
    private fun refreshStorageBytes() {
        OfflineDownloader.invalidateBytes(this)
        thread(name = "yt-offline-size") {
            val bytes = runCatching { OfflineDownloader.refreshBytesIfNeeded(this) }.getOrDefault(0L)
            runOnUiThread { storageBytes = bytes }
        }
    }

    /** โหลดพร้อมกันได้สูงสุดกี่ไฟล์ — เกินกว่านี้เน็ต/ดิสก์แย่งกันจนทุกไฟล์ช้ากว่าที่ควร */
    private val MAX_PARALLEL_DOWNLOADS = 2

    /** คิวรอเริ่ม (มากกว่า [MAX_PARALLEL_DOWNLOADS] = เข้าคิวก่อน) */
    private val downloadQueue = ArrayDeque<VideoItem>()

    /** จำนวนไฟล์ที่กำลังโหลดอยู่จริง */
    private var activeDownloads = 0

    private fun startDownload(video: VideoItem) {
        if (downloads.any { it.video.id == video.id && it.state != DownloadState.FAILED && it.state != DownloadState.INTERRUPTED }) return
        downloads = listOf(
            OfflineItem(
                video = video,
                quality = settings.downloadQuality,
                sizeLabel = Lang.tl("รอคิว", "Queued"),
                progress = 0f,
                folder = video.id,
                state = DownloadState.QUEUED,
            ),
        ) + downloads.filterNot { it.video.id == video.id }
        YtnxStore.downloads = downloads
        synchronized(downloadQueue) { downloadQueue.addLast(video) }
        dispatchDownloads()
    }

    /**
     * เริ่มไฟล์ถัดไปจากคิวเท่าที่มีช่องว่าง (สูงสุด [MAX_PARALLEL_DOWNLOADS]) — เรียกจาก main thread
     * ทุกครั้งที่มีไฟล์จบ/ล้ม จะปล่อยช่องแล้วเรียกฟังก์ชันนี้อีกครั้ง
     */
    private fun dispatchDownloads() {
        while (true) {
            val next = synchronized(downloadQueue) {
                if (activeDownloads >= MAX_PARALLEL_DOWNLOADS) return
                val item = downloadQueue.removeFirstOrNull() ?: return
                activeDownloads++
                item
            }
            runDownload(next)
        }
    }

    private fun cancelDownload(id: String) {
        val job = downloadJobs[id]
        if (job != null) {
            job.set(true)
            return
        }
        // ยังไม่เริ่มโหลด (อยู่ในคิว): เอาออกจากคิวแล้วลบรายการทิ้ง
        synchronized(downloadQueue) { downloadQueue.removeAll { it.id == id } }
        downloads = downloads.filterNot { it.video.id == id }
        YtnxStore.downloads = downloads
    }

    private fun runDownload(video: VideoItem) {
        val cancel = AtomicBoolean(false)
        downloadJobs[video.id] = cancel
        Log.i(TAG, "download start ${video.id} — กำลังโหลด ${activeDownloads}/$MAX_PARALLEL_DOWNLOADS · รอคิว ${downloadQueue.size}")
        runOnUiThread {
            downloads = downloads.map {
                if (it.video.id == video.id) it.copy(state = DownloadState.RUNNING, progress = 0f) else it
            }
            YtnxStore.downloads = downloads
        }

        thread(name = "yt-download-${video.id}") {
            try {
                val result = client.fetch(video.id)
                val hls = result.hlsUrl
                    ?: throw YtExtractionException(Lang.tl("วิดีโอนี้ไม่มีสตรีม HLS ให้ดาวน์โหลด", "This video has no HLS stream to download"))
                val merged = video.copy(
                    title = result.title.ifBlank { video.title },
                    channel = result.author.ifBlank { video.channel },
                )
                var lastUpdate = 0L
                val quality = settings.downloadQuality
                val dl = OfflineDownloader.download(
                    context = this,
                    video = merged,
                    hlsUrl = hls,
                    maxWidth = when (quality) {
                        "360p" -> 640
                        "480p" -> 854
                        "720p" -> 1280
                        "1080p" -> 1920
                        else -> 640
                    },
                    audioOnly = quality == YtnxSettings.AUDIO_ONLY,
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
                                bytes = dl.bytes,
                                savedAt = System.currentTimeMillis(),
                            )
                        } else it
                    }
                    YtnxStore.downloads = downloads
                    refreshStorageBytes()
                }
            } catch (e: DownloadCancelled) {
                runOnUiThread {
                    downloads = downloads.filterNot { it.video.id == video.id }
                    YtnxStore.downloads = downloads
                }
                deleteOfflineInBackground(setOf(video.id))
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
                    YtnxStore.downloads = downloads
                }
                deleteOfflineInBackground(setOf(video.id))
            } finally {
                downloadJobs.remove(video.id)
                synchronized(downloadQueue) { activeDownloads-- }
                Log.i(TAG, "download end ${video.id} — กำลังโหลด $activeDownloads/$MAX_PARALLEL_DOWNLOADS · รอคิว ${downloadQueue.size}")
                runOnUiThread { dispatchDownloads() }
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
        cancelStallCheck()
        stopNetworkWatch()
        controller?.removeListener(playerListener)
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controller = null
        controllerFuture = null
        super.onDestroy()
    }
}
