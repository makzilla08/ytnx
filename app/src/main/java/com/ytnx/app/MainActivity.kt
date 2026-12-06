package com.ytnx.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.ytnx.api.InnertubeClient
import com.ytnx.api.YtExtractionException
import com.ytnx.app.ui.AppScreen
import com.ytnx.app.ui.model.CustomTab
import com.ytnx.app.ui.model.SampleCatalog
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.app.ui.theme.YtnxTheme
import com.ytnx.player.PlaybackEngine
import kotlin.concurrent.thread

@OptIn(markerClass = [UnstableApi::class])
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "ytnx"
    }

    private val client by lazy { InnertubeClient() }
    private var engine: PlaybackEngine? = null
    private var attachedPlayerView: PlayerView? = null
    private var onPlaybackEndedCallback: (() -> Unit)? = null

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadHomeAlgorithmFeed(SampleCatalog.defaultTabs)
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
                    onLoadPlayerRelated = { video, mode -> loadPlayerRelated(video, mode) },
                    onSelectTab = { tab -> loadTabFeed(tab) },
                    onRefreshAll = { tabs -> loadHomeAlgorithmFeed(tabs) },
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
                        val eng = engine ?: return@AppScreen
                        if (isPlaying) {
                            eng.player.pause()
                            isPlaying = false
                        } else {
                            eng.player.play()
                            isPlaying = true
                        }
                    },
                    onRegisterPlaybackEnded = { cb -> onPlaybackEndedCallback = cb },
                    bindPlayerView = { view ->
                        if (attachedPlayerView !== view) {
                            attachedPlayerView = view
                            view.player = engine?.player
                        }
                    },
                )
            }
        }
    }

    private fun loadHomeAlgorithmFeed(tabs: List<CustomTab>) {
        isLoadingFeed = true
        thread(name = "yt-home-algo") {
            try {
                val queries = (listOf("ข่าววันนี้ ล่าสุด") + tabs.mapNotNull {
                    it.query.takeIf { q -> q.isNotBlank() }
                }).distinct().take(4)

                val buckets = queries.map { q ->
                    runCatching {
                        client.search(q).map {
                            VideoItem(
                                id = it.id,
                                title = it.title,
                                channel = it.channel,
                                meta = it.meta,
                                duration = it.duration,
                                thumbnailUrl = it.thumbnailUrl,
                            )
                        }
                    }.getOrDefault(emptyList())
                }

                // Interleave results from news + custom interest tabs
                val mixed = mutableListOf<VideoItem>()
                val maxLen = buckets.maxOfOrNull { it.size } ?: 0
                for (i in 0 until maxLen) {
                    for (b in buckets) {
                        if (i < b.size) mixed += b[i]
                    }
                }
                val finalFeed = mixed.distinctBy { it.id }.take(24)
                runOnUiThread {
                    if (finalFeed.isNotEmpty()) feedVideos = finalFeed
                    isLoadingFeed = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "home algo failed", e)
                runOnUiThread { isLoadingFeed = false }
            }
        }
    }

    private fun loadTabFeed(tab: CustomTab) {
        if (tab.query.isBlank()) {
            loadHomeAlgorithmFeed(SampleCatalog.defaultTabs)
            return
        }
        isLoadingFeed = true
        thread(name = "yt-tab-feed") {
            try {
                val items = client.search(tab.query).map {
                    VideoItem(
                        id = it.id,
                        title = it.title,
                        channel = it.channel,
                        meta = it.meta,
                        duration = it.duration,
                        thumbnailUrl = it.thumbnailUrl,
                        tabId = tab.id,
                    )
                }
                runOnUiThread {
                    if (items.isNotEmpty()) feedVideos = items
                    isLoadingFeed = false
                }
            } catch (e: Exception) {
                Log.e(TAG, "tab feed failed", e)
                runOnUiThread { isLoadingFeed = false }
            }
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
                    .map {
                        VideoItem(
                            id = it.id,
                            title = it.title,
                            channel = it.channel,
                            meta = it.meta,
                            duration = it.duration,
                            thumbnailUrl = it.thumbnailUrl,
                        )
                    }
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
                val items = client.search(q).map {
                    VideoItem(
                        id = it.id,
                        title = it.title,
                        channel = it.channel,
                        meta = it.meta,
                        duration = it.duration,
                        thumbnailUrl = it.thumbnailUrl,
                    )
                }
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

    private fun playVideo(video: VideoItem) {
        currentVideo = video
        isLoadingStream = true
        statusMessage = "กำลังเชื่อมต่อสตรีม..."

        thread(name = "yt-fetch") {
            try {
                val result = client.fetch(video.id)
                val playable = result.bestPlayable()
                    ?: throw YtExtractionException("ไม่มีสตรีมเล่นได้")

                runOnUiThread {
                    currentVideo = video.copy(
                        title = result.title,
                        channel = result.author,
                    )
                    statusMessage = "${result.author} · ${if (playable.third) "HLS" else playable.second}"
                    val eng = engine ?: PlaybackEngine(this).also { newEng ->
                        newEng.player.addListener(
                            object : Player.Listener {
                                override fun onPlaybackStateChanged(playbackState: Int) {
                                    if (playbackState == Player.STATE_ENDED) {
                                        onPlaybackEndedCallback?.invoke()
                                    }
                                }
                            },
                        )
                        engine = newEng
                    }
                    attachedPlayerView?.let { it.player = eng.player }
                    if (playable.third) {
                        eng.playHls(playable.first)
                    } else {
                        eng.playProgressive(playable.first, playable.second)
                    }
                    isPlaying = true
                    isLoadingStream = false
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

    override fun onStop() {
        super.onStop()
        if (packageName.endsWith(".tv")) {
            engine?.player?.pause()
            isPlaying = false
        }
    }

    override fun onDestroy() {
        engine?.release()
        engine = null
        super.onDestroy()
    }
}
