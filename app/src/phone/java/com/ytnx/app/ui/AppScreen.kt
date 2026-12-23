package com.ytnx.app.ui

import android.app.Activity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.AspectRatioFrameLayout
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.ytnx.api.VideoComment
import com.ytnx.app.data.HistoryEntry
import com.ytnx.app.data.OfflineDownloader
import com.ytnx.app.data.YtnxSettings
import com.ytnx.app.data.YtnxStore
import com.ytnx.app.i18n.Lang
import com.ytnx.app.i18n.LanguageSection
import com.ytnx.app.i18n.qualityLabel
import com.ytnx.app.ui.model.CustomTab
import com.ytnx.app.ui.model.DownloadState
import com.ytnx.app.ui.model.OfflineItem
import com.ytnx.app.ui.model.PlaylistItem
import com.ytnx.app.ui.model.SampleCatalog
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.app.ui.theme.*

@Composable
fun AppScreen(
    currentVideo: VideoItem?,
    isPlaying: Boolean,
    isLoadingStream: Boolean,
    statusMessage: String?,
    feedVideos: List<VideoItem>,
    isLoadingFeed: Boolean,
    searchResults: List<VideoItem>,
    isSearching: Boolean,
    playerRelatedResults: List<VideoItem>,
    isLoadingPlayerRelated: Boolean,
    channelVideos: List<VideoItem>,
    isLoadingChannel: Boolean,
    channelTitle: String,
    onLoadChannel: (VideoItem) -> Unit,
    comments: List<VideoComment>,
    isLoadingComments: Boolean,
    commentsError: String?,
    commentsHeader: String?,
    hasMoreComments: Boolean,
    history: List<HistoryEntry>,
    settings: YtnxSettings,
    downloads: List<OfflineItem>,
    captions: List<com.ytnx.api.CaptionTrack> = emptyList(),
    selectedCaptionLang: String? = null,
    captionText: String? = null,
    onSelectCaption: (String?) -> Unit = {},
    onLoadPlayerRelated: (VideoItem, String) -> Unit,
    onLoadComments: (String) -> Unit,
    onLoadMoreComments: () -> Unit,
    onRetryComments: () -> Unit,
    onSelectTab: (CustomTab) -> Unit,
    onRefreshTab: (CustomTab) -> Unit,
    onRefreshAll: (List<CustomTab>) -> Unit,
    onSearchQuery: (String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayByIdOrUrl: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onEnsurePlayback: () -> Unit,
    onRegisterPlaybackEnded: (() -> Unit) -> Unit,
    onBindPlayerView: (PlayerView) -> Unit,
    onDetachPlayerView: (PlayerView) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteDownload: (OfflineItem) -> Unit,
    onDeleteDownloads: (Set<String>) -> Unit = {},
    librarySort: com.ytnx.app.ui.model.LibrarySort = com.ytnx.app.ui.model.LibrarySort.DATE,
    librarySortDesc: Boolean = true,
    onLibrarySortChange: (com.ytnx.app.ui.model.LibrarySort, Boolean) -> Unit = { _, _ -> },
    storageBytes: Long,
    onDeleteAllDownloads: () -> Unit,
    onSettingsChange: (YtnxSettings) -> Unit,
    onClearHistory: () -> Unit,
    onDeleteHistory: (String) -> Unit,
) {
    var bottomTab by remember { mutableIntStateOf(0) } // 0=หน้าแรก, 1=การติดตาม, 2=เพลย์ลิสต์, 3=คลัง
    var librarySection by remember { mutableIntStateOf(0) } // 0=ออฟไลน์, 1=ประวัติ
    var tabs by remember { PersistedState(YtnxStore.tabs) { YtnxStore.tabs = it } }
    var selectedTabId by remember { PersistedState(YtnxStore.selectedTabId) { YtnxStore.selectedTabId = it } }
    var subscribedChannels by remember {
        PersistedState(YtnxStore.subscribedChannels) { YtnxStore.subscribedChannels = it }
    }
    var selectedChannelFilter by remember { mutableStateOf<String?>(null) }
    var showAddTabDialog by remember { mutableStateOf(false) }
    var showManageTabsDialog by remember { mutableStateOf(false) }
    var showSearchScreen by remember { mutableStateOf(false) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var openChannel by remember { mutableStateOf<VideoItem?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? Activity

    LaunchedEffect(isFullscreen, showFullPlayer) {
        activity?.requestedOrientation = when {
            // เต็มจอ = หมุนแนวนอนเสมอ (เหมือน YouTube) — ไม่งั้นวิดีโอ 16:9 จะเหลือแถบแคบกลางจอแนวตั้ง
            isFullscreen -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            // หน้าเล่น (ไม่เต็มจอ) ล็อกแนวตั้ง — เลย์เอาต์ยังไม่รองรับ landscape เต็มรูปแบบ
            showFullPlayer -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        // เต็มจอ = ซ่อน status bar/nav bar จริง (เดิมบาร์ยังอยู่ ทำให้เหลือแถบดำ)
        val window = activity?.window ?: return@LaunchedEffect
        if (isFullscreen) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                show(WindowInsetsCompat.Type.systemBars())
            }
            WindowCompat.setDecorFitsSystemWindows(window, true)
        }
    }
    // ออกจากหน้าเล่นทั้งที่ยังเต็มจอ → คืนบาร์ระบบให้หน้าจออื่น
    DisposableEffect(Unit) {
        onDispose {
            val window = activity?.window
            if (window != null && isFullscreen) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
            }
        }
    }
    var playlists by remember { PersistedState(YtnxStore.playlists) { YtnxStore.playlists = it } }
    var playlistTargetVideo by remember { mutableStateOf<VideoItem?>(null) }
    var activeQueue by remember { PersistedState(YtnxStore.sessionQueue) { YtnxStore.sessionQueue = it } }
    var actionMenuVideo by remember { mutableStateOf<VideoItem?>(null) }
    var actionMenuDelete by remember { mutableStateOf<(() -> Unit)?>(null) }
    var actionMenuDeleteLabel by remember { mutableStateOf("") }

    /** เปิดเมนูตัวเลือกของการ์ด — ปุ่ม "ลบ" ต่างกันตามที่มา (ออฟไลน์/ประวัติ) */
    fun openActionMenu(video: VideoItem, deleteLabel: String = "", onDelete: (() -> Unit)? = null) {
        actionMenuVideo = video
        actionMenuDeleteLabel = deleteLabel
        actionMenuDelete = onDelete
    }

    fun openChannelScreen(video: VideoItem) {
        openChannel = video
        showFullPlayer = false
        onLoadChannel(video)
    }

    BackHandler(enabled = openChannel != null) { openChannel = null }

    fun playNextInQueue(video: VideoItem) {
        if (currentVideo == null) {
            onPlayVideo(video)
            showFullPlayer = true
        } else {
            activeQueue = listOf(video) + activeQueue.filterNot { it.id == video.id }
        }
    }

    fun addToQueue(video: VideoItem) {
        if (currentVideo == null) {
            onPlayVideo(video)
            showFullPlayer = true
        } else if (activeQueue.none { it.id == video.id }) {
            activeQueue = activeQueue + video
        }
    }

    fun advanceQueue(): Boolean {
        val next = activeQueue.firstOrNull() ?: return false
        activeQueue = activeQueue.drop(1)
        onPlayVideo(next)
        return true
    }

    // The playback-ended callback lives longer than a single recomposition.
    // Keep it pointed at the latest queue/settings instead of capturing the
    // initially empty queue.
    val latestAdvanceQueue by rememberUpdatedState {
        if (settings.autoplayNext) advanceQueue()
    }

    LaunchedEffect(settings.autoplayNext) {
        onRegisterPlaybackEnded {
            latestAdvanceQueue()
        }
    }

    val selectedTab = remember(tabs, selectedTabId) {
        tabs.firstOrNull { it.id == selectedTabId } ?: tabs.first()
    }

    fun downloadOf(video: VideoItem): OfflineItem? = downloads.firstOrNull { it.video.id == video.id }

    fun startDownload(video: VideoItem) {
        val existing = downloadOf(video)
        if (existing == null || existing.state == DownloadState.FAILED || existing.state == DownloadState.INTERRUPTED) onDownload(video)
    }

    Scaffold(
        containerColor = BgBase,
        bottomBar = {
            if (!isFullscreen) {
                Column {
                    if (currentVideo != null && !showFullPlayer) {
                        MiniPlayerBar(
                            video = currentVideo,
                            isPlaying = isPlaying,
                            onClick = { onEnsurePlayback(); showFullPlayer = true },
                            onTogglePlay = onTogglePlayPause,
                        )
                    }
                    NavigationBar(containerColor = BgSurface, tonalElevation = 0.dp) {
                        NavigationBarItem(
                            selected = bottomTab == 0,
                            onClick = { bottomTab = 0; showFullPlayer = false; openChannel = null },
                            icon = { Icon(Icons.Default.Home, contentDescription = Lang.tl("หน้าแรก", "Home")) },
                            label = { Text(Lang.tl("หน้าแรก", "Home"), fontSize = 9.sp, maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TextPrimary,
                                selectedTextColor = TextPrimary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = BgElevated,
                            ),
                        )
                        NavigationBarItem(
                            selected = bottomTab == 1,
                            onClick = {
                                bottomTab = 1
                                showFullPlayer = false
                                openChannel = null
                                val q = selectedChannelFilter ?: subscribedChannels.firstOrNull().orEmpty()
                                if (q.isNotBlank()) onSearchQuery(q)
                            },
                            icon = { Icon(Icons.Default.Subscriptions, contentDescription = Lang.tl("การติดตาม", "Subscriptions")) },
                            label = { Text(Lang.tl("การติดตาม", "Subscriptions"), fontSize = 9.sp, maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TextPrimary,
                                selectedTextColor = TextPrimary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = BgElevated,
                            ),
                        )
                        NavigationBarItem(
                            selected = bottomTab == 2,
                            onClick = { bottomTab = 2; showFullPlayer = false; openChannel = null },
                            icon = { Icon(Icons.Default.PlaylistPlay, contentDescription = Lang.tl("เพลย์ลิสต์", "Playlists")) },
                            label = { Text(Lang.tl("เพลย์ลิสต์", "Playlists"), fontSize = 9.sp, maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TextPrimary,
                                selectedTextColor = TextPrimary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = BgElevated,
                            ),
                        )
                        NavigationBarItem(
                            selected = bottomTab == 3,
                            onClick = { bottomTab = 3; showFullPlayer = false; openChannel = null },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (downloads.isNotEmpty()) {
                                            Badge(containerColor = AccentRed) {
                                                Text("${downloads.count { it.state == DownloadState.DONE }}", color = TextPrimary)
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.DownloadDone, contentDescription = Lang.tl("คลัง", "Library"))
                                }
                            },
                            label = { Text(Lang.tl("คลัง", "Library"), fontSize = 9.sp, maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TextPrimary,
                                selectedTextColor = TextPrimary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = BgElevated,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (showFullPlayer && currentVideo != null) {
                PhonePlayerScreen(
                    video = currentVideo,
                    isLoading = isLoadingStream,
                    statusMessage = statusMessage,
                    download = downloadOf(currentVideo),
                    isFullscreen = isFullscreen,
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                    queueVideos = activeQueue.ifEmpty { feedVideos }.filterNot { it.id == currentVideo.id },
                    relatedResults = playerRelatedResults,
                    isLoadingRelated = isLoadingPlayerRelated,
                    onLoadRelated = { mode -> onLoadPlayerRelated(currentVideo, mode) },
                    comments = comments,
                    isLoadingComments = isLoadingComments,
                    commentsError = commentsError,
                    commentsHeader = commentsHeader,
                    hasMoreComments = hasMoreComments,
                    onLoadComments = { onLoadComments(currentVideo.id) },
                    onLoadMoreComments = onLoadMoreComments,
                    onRetryComments = onRetryComments,
                    onBack = {
                        isFullscreen = false
                        showFullPlayer = false
                    },
                    onDownload = { startDownload(currentVideo) },
                    onCancelDownload = { onCancelDownload(currentVideo.id) },
                    onAddToPlaylist = { playlistTargetVideo = currentVideo },
                    onSkipNext = { advanceQueue() },
                    onRemoveFromQueue = { id -> activeQueue = activeQueue.filterNot { it.id == id } },
                    onOpenMenu = { openActionMenu(it) },
                    onPlayRelated = { onPlayVideo(it) },
                    onOpenChannel = { openChannelScreen(it) },
                    bindPlayerView = onBindPlayerView,
                    detachPlayerView = onDetachPlayerView,
                    captions = captions,
                    selectedCaptionLang = selectedCaptionLang,
                    captionText = captionText,
                    onSelectCaption = onSelectCaption,
                )
            } else if (openChannel != null) {
                val target = openChannel!!
                PhoneChannelScreen(
                    title = channelTitle.ifBlank { target.channel },
                    videos = channelVideos,
                    isLoading = isLoadingChannel,
                    isSubscribed = target.channel in subscribedChannels,
                    onBack = { openChannel = null },
                    onToggleSubscribe = {
                        subscribedChannels = if (target.channel in subscribedChannels) {
                            subscribedChannels - target.channel
                        } else {
                            subscribedChannels + target.channel
                        }
                    },
                    onRetry = { onLoadChannel(target) },
                    onPlayVideo = {
                        onPlayVideo(it)
                        showFullPlayer = true
                    },
                    onOpenMenu = { openActionMenu(it) },
                    onOpenChannel = { openChannelScreen(it) },
                )
            } else if (showSearchScreen) {
                PhoneSearchScreen(
                    results = searchResults,
                    isSearching = isSearching,
                    onBack = { showSearchScreen = false },
                    onSearch = { q ->
                        // วางลิงก์/videoId = เล่นทันที ไม่งั้นจะค้างอยู่หน้าค้นหาโดยไม่มีอะไรเกิดขึ้น
                        val directId = videoIdFromInput(q)
                        onSearchQuery(q)
                        if (directId != null) {
                            showSearchScreen = false
                            showFullPlayer = true
                        }
                    },
                    onPlayVideo = {
                        onPlayVideo(it)
                        showFullPlayer = true
                    },
                    onDownload = { startDownload(it) },
                    onOpenChannel = { openChannelScreen(it) },
                )
            } else {
                when (bottomTab) {
                    0 -> PhoneHomeScreen(
                        tabs = tabs,
                        selectedTabId = selectedTabId,
                        videos = feedVideos,
                        isLoading = isLoadingFeed,
                        onSelectTab = { tab ->
                            selectedTabId = tab.id
                            if (tab.id == "all") onRefreshAll(tabs) else onSelectTab(tab)
                        },
                        onRefresh = {
                            if (selectedTab.id == "all") onRefreshAll(tabs) else onRefreshTab(selectedTab)
                        },
                        onAddTab = { showAddTabDialog = true },
                        onManageTabs = { showManageTabsDialog = true },
                        onOpenSearch = { showSearchScreen = true },
                        onPlayVideo = {
                            activeQueue = emptyList()
                            onPlayVideo(it)
                            showFullPlayer = true
                        },
                        onDownload = { startDownload(it) },
                        onAddToPlaylist = { playlistTargetVideo = it },
                        onOpenMenu = { openActionMenu(it) },
                        onOpenSettings = { showSettings = true },
                        onOpenChannel = { openChannelScreen(it) },
                    )
                    1 -> PhoneSubscriptionsScreen(
                        channels = subscribedChannels,
                        selectedChannel = selectedChannelFilter,
                        videos = searchResults,
                        isLoading = isSearching,
                        onSelectChannel = { ch ->
                            selectedChannelFilter = ch
                            val q = ch ?: subscribedChannels.firstOrNull().orEmpty()
                            if (q.isNotBlank()) onSearchQuery(q)
                        },
                        onAddChannel = { ch ->
                            if (ch !in subscribedChannels) subscribedChannels = subscribedChannels + ch
                            selectedChannelFilter = ch
                            onSearchQuery(ch)
                        },
                        onPlayVideo = {
                            onPlayVideo(it)
                            showFullPlayer = true
                        },
                        onOpenMenu = { openActionMenu(it) },
                        onOpenChannel = { openChannelScreen(it) },
                    )
                    2 -> PhonePlaylistScreen(
                        playlists = playlists,
                        onPlayPlaylist = { pl ->
                            if (pl.videos.isNotEmpty()) {
                                val first = pl.videos.first()
                                activeQueue = pl.videos.drop(1)
                                onPlayVideo(first)
                                showFullPlayer = true
                            }
                        },
                        onPlayVideo = { pl, v ->
                            activeQueue = pl.videos.dropWhile { it.id != v.id }.drop(1)
                            onPlayVideo(v)
                            showFullPlayer = true
                        },
                        onCreatePlaylist = { name ->
                            playlists = playlists + PlaylistItem("pl_${System.currentTimeMillis()}", name, emptyList())
                        },
                        onRemoveFromPlaylist = { plId, videoId ->
                            playlists = playlists.map { pl ->
                                if (pl.id == plId) pl.copy(videos = pl.videos.filterNot { it.id == videoId }) else pl
                            }
                        },
                    )
                    3 -> PhoneLibraryScreen(
                        section = librarySection,
                        onSectionChange = { librarySection = it },
                        downloads = downloads,
                        history = history,
                        onPlay = {
                            onPlayVideo(it)
                            showFullPlayer = true
                        },
                        onCancelDownload = { onCancelDownload(it) },
                        storageBytes = storageBytes,
                        onDeleteAll = onDeleteAllDownloads,
                        onClearHistory = onClearHistory,
                        onOpenHistoryMenu = { video ->
                            openActionMenu(video, Lang.tl("ลบออกจากประวัติ", "Remove from history")) { onDeleteHistory(video.id) }
                        },
                        onOpenOfflineMenu = { item ->
                            openActionMenu(item.video, Lang.tl("ลบออกจากเครื่อง", "Delete from device")) { onDeleteDownload(item) }
                        },
                        onDeleteDownloads = onDeleteDownloads,
                        sort = librarySort,
                        sortDesc = librarySortDesc,
                        onSortChange = onLibrarySortChange,
                    )
                }
            }
        }
    }

    if (showAddTabDialog) {
        AddCustomTabDialog(
            onDismiss = { showAddTabDialog = false },
            onConfirm = { label, query ->
                val newTab = CustomTab(id = "custom_${System.currentTimeMillis()}", label = label, query = query)
                tabs = tabs + newTab
                selectedTabId = newTab.id
                showAddTabDialog = false
                onSelectTab(newTab)
            },
        )
    }

    if (showManageTabsDialog) {
        ManageTabsDialog(
            tabs = tabs,
            onDismiss = { showManageTabsDialog = false },
            onUpdateTabs = { updated ->
                tabs = updated
                if (tabs.none { it.id == selectedTabId }) {
                    selectedTabId = tabs.first().id
                    onSelectTab(tabs.first())
                }
            },
        )
    }

    if (actionMenuVideo != null) {
        val target = actionMenuVideo!!
        VideoActionDialog(
            video = target,
            onDismiss = {
                actionMenuVideo = null
                actionMenuDelete = null
            },
            onPlayNow = {
                actionMenuVideo = null
                onPlayVideo(target)
                showFullPlayer = true
            },
            onPlayNext = {
                actionMenuVideo = null
                playNextInQueue(target)
            },
            onAddToQueue = {
                actionMenuVideo = null
                addToQueue(target)
            },
            onAddToPlaylist = {
                actionMenuVideo = null
                playlistTargetVideo = target
            },
            onDownload = {
                actionMenuVideo = null
                startDownload(target)
            },
            onOpenChannel = {
                actionMenuVideo = null
                openChannelScreen(target)
            },
            // ต้องมีปุ่มดาวน์โหลดให้กดซ้ำเมื่อ "ล้มเหลว" หรือ "โหลดไม่จบ"
            // (เดิมเช็คแค่ FAILED → รายการ INTERRUPTED ไม่มีปุ่มเลย = กดโหลดต่อไม่ได้)
            showDownload = downloads.none {
                it.video.id == target.id &&
                    it.state != DownloadState.FAILED &&
                    it.state != DownloadState.INTERRUPTED
            },
            retryDownload = downloads.any {
                it.video.id == target.id &&
                    (it.state == DownloadState.FAILED || it.state == DownloadState.INTERRUPTED)
            },
            deleteLabel = actionMenuDeleteLabel,
            onDelete = actionMenuDelete?.let { fn ->
                {
                    fn()
                    actionMenuVideo = null
                    actionMenuDelete = null
                }
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            settings = settings,
            onDismiss = { showSettings = false },
            onSettingsChange = onSettingsChange,
            onConfirm = { updated ->
                onSettingsChange(updated)
                showSettings = false
            },
        )
    }

    if (playlistTargetVideo != null) {
        val target = playlistTargetVideo!!
        AddToPlaylistDialog(
            video = target,
            playlists = playlists,
            onDismiss = { playlistTargetVideo = null },
            onSelectPlaylist = { plId ->
                playlists = playlists.map { pl ->
                    if (pl.id == plId && pl.videos.none { it.id == target.id }) {
                        pl.copy(videos = pl.videos + target)
                    } else pl
                }
                playlistTargetVideo = null
            },
            onCreateAndAdd = { name ->
                val newPl = PlaylistItem("pl_${System.currentTimeMillis()}", name, listOf(target))
                playlists = playlists + newPl
                playlistTargetVideo = null
            },
        )
    }
}

@Composable
private fun PhoneHomeScreen(
    tabs: List<CustomTab>,
    selectedTabId: String,
    videos: List<VideoItem>,
    isLoading: Boolean,
    onSelectTab: (CustomTab) -> Unit,
    onRefresh: () -> Unit,
    onAddTab: () -> Unit,
    onManageTabs: () -> Unit,
    onOpenSearch: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onOpenMenu: (VideoItem) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChannel: (VideoItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = AccentRed, fontWeight = FontWeight.Bold)) { append("yt") }
                    withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Bold)) { append("nx") }
                },
                fontSize = 22.sp,
            )
            Row {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = Lang.tl("รีเฟรช", "Refresh"), tint = TextPrimary)
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = Lang.tl("ค้นหา", "Search"), tint = TextPrimary)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = Lang.tl("ตั้งค่า", "Settings"), tint = TextPrimary)
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            items(tabs, key = { it.id }) { tab ->
                val selected = tab.id == selectedTabId
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) TextPrimary else BgElevated)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) BgBase else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, BorderSubtle, CircleShape)
                        .clickable { onAddTab() }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(Lang.tl("+ แท็บ", "+ Tab"), color = TextPrimary, fontSize = 13.sp)
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, BorderSubtle, CircleShape)
                        .clickable { onManageTabs() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(Lang.tl("จัดการ", "Manage"), color = TextSecondary, fontSize = 13.sp)
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                color = AccentRed,
                trackColor = BgElevated,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }

        if (isLoading && videos.isEmpty()) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(4) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgSurface),
                        )
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .fillMaxWidth(0.75f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(BgSurface),
                        )
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .fillMaxWidth(0.45f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(BgSurface),
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
            items(videos, key = { it.id }) { video ->
                Column(modifier = Modifier.fillMaxWidth().clickable { onPlayVideo(video) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgElevated),
                    ) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xCC000000))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(video.duration, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BgElevated)
                                .clickable { onOpenChannel(video) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(video.channel.take(1).uppercase(), color = AccentRed, fontWeight = FontWeight.Bold)
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(
                                text = video.title,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${video.channel} · ${video.meta}",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 2.dp).clickable { onOpenChannel(video) },
                            )
                        }
                        IconButton(onClick = { onOpenMenu(video) }) {
                            Icon(Icons.Default.MoreVert, contentDescription = Lang.tl("ตัวเลือกเล่น / คิว", "Play options / queue"), tint = TextSecondary)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun PhoneLibraryScreen(
    section: Int,
    onSectionChange: (Int) -> Unit,
    downloads: List<OfflineItem>,
    history: List<HistoryEntry>,
    storageBytes: Long,
    onDeleteAll: () -> Unit,
    onPlay: (VideoItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenOfflineMenu: (OfflineItem) -> Unit,
    onOpenHistoryMenu: (VideoItem) -> Unit,
    onDeleteDownloads: (Set<String>) -> Unit = {},
    sort: com.ytnx.app.ui.model.LibrarySort = com.ytnx.app.ui.model.LibrarySort.DATE,
    sortDesc: Boolean = true,
    onSortChange: (com.ytnx.app.ui.model.LibrarySort, Boolean) -> Unit = { _, _ -> },
) {
    // โหมดเลือกหลายรายการ (แตะ "เลือก" ที่หัวคลัง)
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val collator = remember { java.text.Collator.getInstance(java.util.Locale("th", "TH")) }
    val sortedDownloads = remember(downloads, sort, sortDesc) {
        val bySort = when (sort) {
            com.ytnx.app.ui.model.LibrarySort.DATE -> downloads.sortedBy { it.savedAt }
            com.ytnx.app.ui.model.LibrarySort.SIZE -> downloads.sortedBy { it.bytes }
            com.ytnx.app.ui.model.LibrarySort.NAME ->
                downloads.sortedWith { a, b -> collator.compare(a.video.title, b.video.title) }
        }
        if (sortDesc) bySort.asReversed() else bySort
    }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Lang.tl("คลังของฉัน", "My library"), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (section == 0 && downloads.any { it.state == DownloadState.DONE || it.state == DownloadState.INTERRUPTED }) {
                    TextButton(onClick = {
                        selecting = !selecting
                        if (!selecting) selectedIds = emptySet()
                    }) {
                        Text(
                            if (selecting) Lang.tl("ยกเลิก", "Cancel") else Lang.tl("เลือก", "Select"),
                            color = if (selecting) AccentRed else TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (section == 1 && history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text(Lang.tl("ล้างประวัติ", "Clear history"), color = AccentRed, fontSize = 12.sp)
                    }
                }
            }
        }

        // แถบจัดการตอนอยู่โหมดเลือกหลายรายการ
        if (selecting) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Lang.tl("เลือกแล้ว ${selectedIds.size} รายการ", "${selectedIds.size} selected"),
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val deletable = sortedDownloads.filter {
                        it.state != DownloadState.RUNNING && it.state != DownloadState.QUEUED
                    }
                    TextButton(onClick = {
                        selectedIds = if (selectedIds.size >= deletable.size) {
                            emptySet()
                        } else {
                            deletable.map { it.video.id }.toSet()
                        }
                    }) {
                        Text(
                            if (selectedIds.size >= deletable.size && deletable.isNotEmpty()) Lang.tl("ไม่เลือกเลย", "None") else Lang.tl("ทั้งหมด", "All"),
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    TextButton(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            onDeleteDownloads(selectedIds)
                            selectedIds = emptySet()
                            selecting = false
                        },
                    ) {
                        Text(
                            Lang.tl("ลบ (${selectedIds.size})", "Delete (${selectedIds.size})"),
                            color = if (selectedIds.isEmpty()) TextSecondary else AccentRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (section == 0 && downloads.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Lang.tl("ใช้พื้นที่ ${OfflineDownloader.humanSize(storageBytes)}", "Using ${OfflineDownloader.humanSize(storageBytes)}"),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                TextButton(onClick = onDeleteAll) {
                    Text(Lang.tl("ลบทั้งหมด", "Delete all"), color = AccentRed, fontSize = 12.sp)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
            listOf(Lang.tl("ออฟไลน์", "Offline") to downloads.size, Lang.tl("ประวัติ", "History") to history.size).forEachIndexed { idx, (label, count) ->
                val selected = section == idx
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) TextPrimary else BgElevated)
                        .clickable { onSectionChange(idx) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = if (count > 0) "$label $count" else label,
                        color = if (selected) BgBase else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }

        // จัดเรียง: วันที่ / ชื่อ / ขนาด (แตะซ้ำ = สลับมาก↔น้อย)
        if (section == 0 && downloads.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp),
            ) {
                listOf(
                    com.ytnx.app.ui.model.LibrarySort.DATE to Lang.tl("วันที่", "Date"),
                    com.ytnx.app.ui.model.LibrarySort.NAME to Lang.tl("ชื่อ", "Name"),
                    com.ytnx.app.ui.model.LibrarySort.SIZE to Lang.tl("ขนาด", "Size"),
                ).forEach { (kind, label) ->
                    val active = sort == kind
                    val arrow = if (!active) "" else if (sortDesc) " ↓" else " ↑"
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) AccentRed.copy(alpha = 0.16f) else BgElevated)
                            .clickable {
                                if (active) {
                                    onSortChange(kind, !sortDesc)
                                } else {
                                    // ค่าเริ่มต้นที่คนคาดหวัง: ใหม่สุดก่อน / ใหญ่สุดก่อน / ก→ฮ
                                    onSortChange(kind, kind != com.ytnx.app.ui.model.LibrarySort.NAME)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = label + arrow,
                            color = if (active) Color(0xFFFF6B84) else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        if (section == 0) {
            if (downloads.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        Lang.tl("ยังไม่มีวิดีโอที่ดาวน์โหลด\nกดปุ่ม ⬇ ที่การ์ดหรือหน้าเล่นเพื่อเก็บไว้ออฟไลน์", "No downloaded videos yet\nTap ⬇ on a card or in the player to save it offline"),
                        color = TextSecondary,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(sortedDownloads, key = { it.video.id }) { item ->
                        // QUEUED ก็นับเป็น "กำลังทำอยู่" — ยังยกเลิกได้ และยังไม่ควรกดเล่น
                        val running = item.state == DownloadState.RUNNING || item.state == DownloadState.QUEUED
                        val selectable = !running
                        val isSelected = item.video.id in selectedIds
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) BgElevated else BgSurface)
                                .border(
                                    width = if (isSelected) 1.dp else 0.dp,
                                    color = if (isSelected) AccentRed else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable(enabled = item.state == DownloadState.DONE || (selecting && selectable)) {
                                    if (selecting && selectable) {
                                        selectedIds = if (isSelected) {
                                            selectedIds - item.video.id
                                        } else {
                                            selectedIds + item.video.id
                                        }
                                    } else if (item.state == DownloadState.DONE) {
                                        onPlay(item.video)
                                    }
                                }
                                .padding(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val context = LocalContext.current
                                val thumb = remember(item.video.id, item.state) {
                                    OfflineDownloader.thumbModel(context, item.video.id, item.video.thumbnailUrl)
                                }
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = item.video.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(104.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                                )
                                Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(item.video.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    Text(
                                        text = when (item.state) {
                                            DownloadState.QUEUED -> Lang.tl("อยู่ในคิว — รอให้ไฟล์ที่กำลังโหลดเสร็จก่อน (สูงสุด 2 ไฟล์พร้อมกัน)", "Queued — waits for a free slot (max 2 at a time)")
                                            DownloadState.RUNNING -> Lang.tl("กำลังดาวน์โหลด ${(item.progress * 100).toInt()}% · ${item.sizeLabel}", "Downloading ${(item.progress * 100).toInt()}% · ${item.sizeLabel}")
                                            DownloadState.DONE -> Lang.tl("${item.quality} · ${item.sizeLabel} · พร้อมเล่นออฟไลน์", "${item.quality} · ${item.sizeLabel} · ready offline")
                                            DownloadState.INTERRUPTED -> Lang.tl("โหลดไม่จบ — แตะ ⬇ ที่การ์ดเพื่อโหลดใหม่", "Download incomplete — tap ⬇ on the card to retry")
                                            DownloadState.FAILED -> Lang.tl(
                                                "ล้มเหลว: ${item.error ?: "ไม่ทราบสาเหตุ"}",
                                                "Failed: ${item.error ?: "unknown reason"}",
                                            )
                                        },
                                        color = if (item.state == DownloadState.FAILED || item.state == DownloadState.INTERRUPTED)
                                            Color(0xFFFFB86B) else AccentRed,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                if (selecting && selectable) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (isSelected) Lang.tl("เลือกแล้ว", "Selected") else Lang.tl("ยังไม่เลือก", "Not selected"),
                                        tint = if (isSelected) AccentRed else TextSecondary,
                                    )
                                } else if (running) {
                                    IconButton(onClick = { onCancelDownload(item.video.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = Lang.tl("ยกเลิก", "Cancel"), tint = TextSecondary)
                                    }
                                } else {
                                    IconButton(onClick = { onOpenOfflineMenu(item) }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = Lang.tl("ตัวเลือก", "Options"), tint = TextSecondary)
                                    }
                                }
                            }
                            if (running) {
                                LinearProgressIndicator(
                                    progress = { item.progress },
                                    color = AccentRed,
                                    trackColor = BgElevated,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(4.dp)),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (history.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(Lang.tl("ยังไม่มีประวัติการดู\nเปิดวิดีโอที่ชอบได้เลย", "No watch history yet\nOpen any video you like"), color = TextSecondary)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(history, key = { it.video.id }) { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPlay(entry.video) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                            ) {
                                AsyncImage(
                                    model = OfflineDownloader.historyThumbModel(
                                        LocalContext.current,
                                        entry.video.id,
                                        entry.video.thumbnailUrl,
                                    ),
                                    contentDescription = entry.video.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (entry.durationMs > 0) {
                                    LinearProgressIndicator(
                                        progress = { entry.progress },
                                        color = AccentRed,
                                        trackColor = Color(0x66000000),
                                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(entry.video.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (entry.hasResume) {
                                        Lang.tl("${entry.video.channel} · ดูค้างไว้ ${(entry.progress * 100).toInt()}%", "${entry.video.channel} · ${(entry.progress * 100).toInt()}% watched")
                                    } else {
                                        Lang.tl("${entry.video.channel} · ดูแล้ว", "${entry.video.channel} · watched")
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            IconButton(onClick = { onOpenHistoryMenu(entry.video) }) {
                                Icon(Icons.Default.MoreVert, contentDescription = Lang.tl("ตัวเลือก", "Options"), tint = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    settings: YtnxSettings,
    onDismiss: () -> Unit,
    onSettingsChange: (YtnxSettings) -> Unit,
    onConfirm: (YtnxSettings) -> Unit,
) {
    var draft by remember { mutableStateOf(settings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(Lang.tl("ตั้งค่า", "Settings"), color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // ภาษา: แตะแล้วเปลี่ยนทันที (บันทึกแล้วเก็บถาวรด้วยปุ่มบันทึก)
                LanguageSection(selected = draft.language) { id ->
                    draft = draft.copy(language = id)
                    onSettingsChange(draft)
                }
                Spacer(Modifier.height(10.dp))
                SettingSwitch(Lang.tl("เล่นวิดีโอถัดไปอัตโนมัติ", "Autoplay next video"), draft.autoplayNext) {
                    draft = draft.copy(autoplayNext = it)
                }
                SettingSwitch(Lang.tl("เปิดจอค้างระหว่างเล่น", "Keep the screen on while playing"), draft.keepScreenOn) {
                    draft = draft.copy(keepScreenOn = it)
                }
                SettingSwitch(Lang.tl("บันทึกประวัติการดู", "Save watch history"), draft.saveHistory) {
                    draft = draft.copy(saveHistory = it)
                }
                Spacer(Modifier.height(10.dp))
                Text(Lang.tl("คุณภาพดาวน์โหลด", "Download quality"), color = TextSecondary, fontSize = 12.sp)
                // 5 ตัวเลือก — แบ่ง 2 แถวไม่ให้ล้นจอมือถือ
                YtnxSettings.DOWNLOAD_QUALITIES.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        row.forEach { q ->
                            val selected = draft.downloadQuality == q
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) TextPrimary else BgElevated)
                                    .clickable { draft = draft.copy(downloadQuality = q) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(qualityLabel(q), color = if (selected) BgBase else TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) { Text(Lang.tl("บันทึก", "Save"), color = AccentRed) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.tl("ยกเลิก", "Cancel"), color = TextSecondary) }
        },
    )
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = AccentRed))
    }
}

@Composable
private fun PhonePlayerScreen(
    video: VideoItem,
    isLoading: Boolean,
    statusMessage: String?,
    download: OfflineItem?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    queueVideos: List<VideoItem>,
    relatedResults: List<VideoItem>,
    isLoadingRelated: Boolean,
    onLoadRelated: (String) -> Unit,
    comments: List<VideoComment>,
    isLoadingComments: Boolean,
    commentsError: String?,
    commentsHeader: String?,
    hasMoreComments: Boolean,
    onLoadComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onRetryComments: () -> Unit,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSkipNext: () -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onOpenMenu: (VideoItem) -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    onOpenChannel: (VideoItem) -> Unit,
    bindPlayerView: (PlayerView) -> Unit,
    detachPlayerView: (PlayerView) -> Unit,
    captions: List<com.ytnx.api.CaptionTrack> = emptyList(),
    selectedCaptionLang: String? = null,
    captionText: String? = null,
    onSelectCaption: (String?) -> Unit = {},
) {
    var detailsExpanded by remember { mutableStateOf(false) }
    var relatedTab by remember { mutableIntStateOf(0) } // 0=คิวเล่น, 1=คล้ายกัน, 2=จากช่องนี้, 3=ความคิดเห็น
    val displayList = if (relatedTab == 0) queueVideos else relatedResults
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var showCaptionDialog by remember { mutableStateOf(false) }
    // ภาษาของเครื่องขึ้นก่อน — คลิปหนึ่งมีซับได้ 40-50 ภาษา ถ้าเรียงตาม YouTube จะหาของไทยยาก
    val orderedCaptions = remember(captions) {
        val dev = java.util.Locale.getDefault().language
        val (first, rest) = captions.partition { it.languageCode.substringBefore('-') == dev }
        first + rest
    }

    // เปิดแท็บความคิดเห็นแล้วค่อยโหลด (ไม่กินเน็ตถ้าไม่ดู)
    LaunchedEffect(video.id, relatedTab) {
        if (relatedTab == 3) onLoadComments()
    }

    // ถอด surface ก่อน view ถูกทำลาย กัน MediaCodec พังตอนออกจากหน้าเล่น
    DisposableEffect(Unit) {
        onDispose { playerView?.let(detachPlayerView) }
    }

    // เต็มจอ = ขยายภาพเต็มขอบจอ (เหมือน YouTube) ไม่ปล่อยแถบดำซ้าย/ขวา
    LaunchedEffect(isFullscreen, playerView) {
        playerView?.resizeMode = if (isFullscreen) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(BgBase)) {
        Box(
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            },
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        controllerShowTimeoutMs = 2500
                    }.also { playerView = it }
                },
                update = { bindPlayerView(it) },
                modifier = Modifier.fillMaxSize(),
            )
            // ซับไตเติลวาดเอง (Compose) — คุมขนาด/การตัดบรรทัด/ตำแหน่งได้ 100%
            // วางกึ่งกลางจอและยกขึ้นจากขอบล่างเสมอ ไม่ให้ตกขอบ
            captionText?.takeIf { it.isNotBlank() }?.let { text ->
                Text(
                    text = text,
                    color = Color.White,
                    // เต็มจอ (จอใหญ่) ใช้ 20sp · แนวตั้ง 16sp — เดิมเล็กเกินจนอ่านไม่ออก
                    fontSize = if (isFullscreen) 20.sp else 16.sp,
                    lineHeight = if (isFullscreen) 27.sp else 22.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.9f), blurRadius = 8f),
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        // ระยะเหนือขอบล่าง = 1.5 เท่าของความสูงฟอนต์ (16sp→24dp, 20sp→30dp)
                        .padding(bottom = if (isFullscreen) 30.dp else 24.dp),
                )
            }
            // Top bar overlay kept away from bottom seekbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { if (isFullscreen) onToggleFullscreen() else onBack() },
                    modifier = Modifier.clip(CircleShape).background(Color(0x66000000)),
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = Lang.tl("ย่อ", "Collapse"), tint = TextPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (captions.isNotEmpty()) {
                        val chipBg = if (selectedCaptionLang != null) AccentRed else Color(0x66000000)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(chipBg)
                                .clickable { showCaptionDialog = true }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = selectedCaptionLang?.uppercase() ?: "CC",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.clip(CircleShape).background(Color(0x66000000)),
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = Lang.tl("เต็มจอ", "Fullscreen"),
                            tint = TextPrimary,
                        )
                    }
                }
            }
            if (showCaptionDialog) {
                AlertDialog(
                    onDismissRequest = { showCaptionDialog = false },
                    containerColor = BgElevated,
                    titleContentColor = TextPrimary,
                    textContentColor = TextPrimary,
                    title = { Text(Lang.tl("เลือกภาษาซับไตเติล", "Subtitles"), fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selectedCaptionLang == null) BgSurface else Color.Transparent)
                                    .clickable {
                                        onSelectCaption(null)
                                        showCaptionDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = Lang.tl("ปิดซับไตเติล", "Off"),
                                    color = if (selectedCaptionLang == null) AccentRed else TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (selectedCaptionLang == null) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                            orderedCaptions.forEach { cap ->
                                val active = selectedCaptionLang == cap.languageCode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) BgSurface else Color.Transparent)
                                        .clickable {
                                            onSelectCaption(cap.languageCode)
                                            showCaptionDialog = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (cap.isAutoGenerated && !cap.label.contains("auto", true)) {
                                            "${cap.label} (Auto)"
                                        } else {
                                            cap.label
                                        },
                                        color = if (active) AccentRed else TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showCaptionDialog = false }) {
                            Text(Lang.tl("ปิด", "Close"), color = TextSecondary)
                        }
                    },
                )
            }
            val notice = statusMessage
            val showNotice = notice != null &&
                (notice.startsWith("✗") || notice.startsWith("⏳"))
            if (isLoading) {
                CircularProgressIndicator(color = AccentRed, modifier = Modifier.align(Alignment.Center))
            } else if (showNotice) {
                Text(
                    text = notice!!.removePrefix("⏳ "),
                    color = TextPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        if (!isFullscreen) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { detailsExpanded = !detailsExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = video.title,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (detailsExpanded) 4 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (detailsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = Lang.tl("รายละเอียด", "Details"),
                        tint = TextSecondary,
                    )
                }

                if (detailsExpanded) {
                    Text(
                        text = statusMessage ?: "${video.channel} · ${video.meta}",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp).clickable { onOpenChannel(video) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                        val dl = download
                        val running = dl?.state == DownloadState.RUNNING || dl?.state == DownloadState.QUEUED
                        val done = dl?.state == DownloadState.DONE
                        val downloadLabel = when {
                            dl == null -> Lang.tl("⬇ ดาวน์โหลด", "⬇ Download")
                            dl.state == DownloadState.QUEUED -> Lang.tl("⏳ รอคิว", "⏳ Queued")
                            running -> "⏳ ${(dl.progress * 100).toInt()}% · ${dl.sizeLabel}"
                            done -> Lang.tl("✓ ออฟไลน์แล้ว ${dl.quality}", "✓ Saved offline ${dl.quality}")
                            else -> Lang.tl("↻ ลองดาวน์โหลดใหม่", "↻ Retry download")
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (done) BgElevated else AccentRed.copy(alpha = 0.18f))
                                .border(1.dp, if (done) BorderSubtle else AccentRed.copy(alpha = 0.5f), CircleShape)
                                .clickable(enabled = !done) { if (running) onCancelDownload() else onDownload() }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = downloadLabel,
                                color = if (done) TextPrimary else Color(0xFFFF6B84),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(BgElevated)
                                .clickable { onAddToPlaylist() }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(Lang.tl("+ เพลย์ลิสต์", "+ Playlist"), color = TextPrimary, fontSize = 11.sp)
                        }
                        Box(
                            modifier = Modifier.clip(CircleShape).background(BgElevated).padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("HD 1080p", color = TextPrimary, fontSize = 11.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(Lang.tl("คิวเล่น", "Queue"), Lang.tl("คล้ายกัน", "Related"), Lang.tl("ช่องนี้", "This channel"), Lang.tl("คอมเมนต์", "Comments")).forEachIndexed { idx, label ->
                            val selected = relatedTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (selected) TextPrimary else BgElevated)
                                    .clickable {
                                        relatedTab = idx
                                        if (idx == 1) onLoadRelated("similar")
                                        if (idx == 2) onLoadRelated("channel")
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) BgBase else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (relatedTab == 0 && queueVideos.isNotEmpty()) {
                        TextButton(onClick = onSkipNext, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text(Lang.tl("⏭ ข้าม", "⏭ Skip"), color = AccentRed, fontSize = 12.sp)
                        }
                    }
                }

                if (relatedTab == 3) {
                    CommentsList(
                        comments = comments,
                        isLoading = isLoadingComments,
                        error = commentsError,
                        headerLabel = commentsHeader,
                        hasMore = hasMoreComments,
                        onLoadMore = onLoadMoreComments,
                        onRetry = onRetryComments,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    if (relatedTab != 0 && isLoadingRelated) {
                        LinearProgressIndicator(
                            color = AccentRed,
                            trackColor = BgElevated,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        )
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        items(displayList, key = { it.id }) { next ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onPlayRelated(next) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = next.thumbnailUrl,
                                    contentDescription = next.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(116.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                                )
                                Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(next.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(next.channel, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp).clickable { onOpenChannel(next) })
                                }
                                IconButton(onClick = { onOpenMenu(next) }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = Lang.tl("ตัวเลือก", "Options"), tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentsList(
    comments: List<VideoComment>,
    isLoading: Boolean,
    error: String?,
    headerLabel: String?,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        comments.isEmpty() && isLoading -> Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentRed, modifier = Modifier.size(28.dp))
        }

        comments.isEmpty() -> Column(
            modifier = modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = error ?: Lang.tl("ยังไม่มีความคิดเห็น", "No comments yet"),
                color = TextSecondary,
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            if (error != null) {
                TextButton(onClick = onRetry) { Text(Lang.tl("ลองใหม่", "Retry"), color = AccentRed, fontSize = 13.sp) }
            }
        }

        else -> LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Text(
                    text = headerLabel?.takeIf { it.isNotBlank() } ?: Lang.tl("${comments.size} ความคิดเห็น", "${comments.size} comments"),
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            items(comments, key = { it.id }) { comment ->
                CommentRow(comment)
            }
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    when {
                        isLoading -> CircularProgressIndicator(color = AccentRed, modifier = Modifier.size(22.dp))
                        hasMore -> TextButton(onClick = onLoadMore) {
                            Text(Lang.tl("ดูความคิดเห็นเพิ่มเติม", "More comments"), color = AccentRed, fontSize = 13.sp)
                        }
                        else -> Text(Lang.tl("แสดงความคิดเห็นครบแล้ว", "All comments shown"), color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: VideoComment) {
    Row(modifier = Modifier.fillMaxWidth()) {
        if (comment.avatarUrl.isNotBlank()) {
            AsyncImage(
                model = comment.avatarUrl,
                contentDescription = comment.author,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(32.dp).clip(CircleShape).background(BgElevated),
            )
        } else {
            Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(BgElevated))
        }
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.author,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (comment.publishedLabel.isNotBlank()) {
                    Text(
                        text = " · ${comment.publishedLabel}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = comment.text,
                color = TextPrimary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
            if (comment.likeLabel.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 5.dp),
                ) {
                    Icon(
                        Icons.Default.ThumbUp,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = comment.likeLabel,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    video: VideoItem,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlay: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgElevated)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.width(56.dp).height(32.dp).clip(RoundedCornerShape(6.dp)),
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(video.title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(video.channel, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
        }
        IconButton(onClick = onTogglePlay) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = Lang.tl("เล่น/หยุด", "Play/Pause"),
                tint = TextPrimary,
            )
        }
    }
}

@Composable
private fun AddCustomTabDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var label by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(Lang.tl("เพิ่มแท็บความสนใจ", "Add interest tab"), color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text(Lang.tl("ชื่อแท็บ (เช่น ข่าวบอล)", "Tab name (e.g. Football news)")) }, singleLine = true)
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(Lang.tl("คีย์เวิร์ด (ว่างไว้ = ใช้ชื่อแท็บ)", "Keywords (blank = use tab name)")) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (label.isNotBlank()) {
                    val effectiveQuery = query.trim().ifBlank { label.trim() }
                    onConfirm(label.trim(), effectiveQuery)
                }
            }) {
                Text(Lang.tl("เพิ่ม", "Add"), color = AccentRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.tl("ยกเลิก", "Cancel"), color = TextSecondary) }
        },
    )
}

@Composable
private fun PhoneSearchScreen(
    results: List<VideoItem>,
    isSearching: Boolean,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onDownload: (VideoItem) -> Unit,
    onOpenChannel: (VideoItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().background(BgBase)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = Lang.tl("กลับ", "Back"), tint = TextPrimary)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        Lang.tl("ค้นหา หรือวางลิงก์ YouTube", "Search or paste a YouTube link"),
                        color = TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch(query) }),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { if (query.isNotBlank()) onSearch(query) }) {
                Icon(Icons.Default.Search, contentDescription = Lang.tl("ค้นหา", "Search"), tint = AccentRed)
            }
        }

        if (isSearching) {
            LinearProgressIndicator(color = AccentRed, trackColor = BgElevated, modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(results, key = { it.id }) { video ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BgSurface)
                        .clickable { onPlayVideo(video) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(130.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                    )
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(video.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${video.channel} · ${video.duration}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp).clickable { onOpenChannel(video) })
                    }
                    IconButton(onClick = { onDownload(video) }) {
                        Icon(Icons.Default.Download, contentDescription = Lang.tl("ดาวน์โหลด", "Download"), tint = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageTabsDialog(
    tabs: List<CustomTab>,
    onDismiss: () -> Unit,
    onUpdateTabs: (List<CustomTab>) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(Lang.tl("จัดการแท็บความสนใจ", "Manage interest tabs"), color = TextPrimary) },
        text = {
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScrollBar(scrollState),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(BgElevated)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tab.label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                if (tab.query.isNotBlank()) {
                                    Text(tab.query, color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                            if (index > 1) {
                                IconButton(onClick = {
                                    val mutable = tabs.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index - 1, item)
                                    onUpdateTabs(mutable)
                                }) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = Lang.tl("ขึ้น", "Move up"), tint = TextPrimary)
                                }
                            }
                            if (index > 0 && index < tabs.lastIndex) {
                                IconButton(onClick = {
                                    val mutable = tabs.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index + 1, item)
                                    onUpdateTabs(mutable)
                                }) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = Lang.tl("ลง", "Move down"), tint = TextPrimary)
                                }
                            }
                            if (tab.id != "all") {
                                IconButton(onClick = {
                                    onUpdateTabs(tabs.filterNot { it.id == tab.id })
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = Lang.tl("ลบ", "Delete"), tint = AccentRed)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.tl("เสร็จสิ้น", "Done"), color = AccentRed) }
        },
    )
}

/** วาดแถบเลื่อนแนวตั้งแบบบางด้านขวา — แสดงเฉพาะเมื่อเนื้อหายาวเกินกรอบที่มองเห็น */
private fun Modifier.verticalScrollBar(scrollState: ScrollState): Modifier = drawWithContent {
    drawContent()
    if (scrollState.maxValue <= 0) return@drawWithContent
    val viewport = scrollState.viewportSize.toFloat()
    val content = viewport + scrollState.maxValue
    if (content <= 0f) return@drawWithContent
    val thumbHeight = size.height * (viewport / content).coerceIn(0.08f, 1f)
    val progress = (scrollState.value.toFloat() / scrollState.maxValue).coerceIn(0f, 1f)
    val barWidth = 3.dp.toPx()
    drawRoundRect(
        color = TextSecondary.copy(alpha = 0.55f),
        topLeft = Offset(size.width - barWidth, (size.height - thumbHeight) * progress),
        size = Size(barWidth, thumbHeight),
        cornerRadius = CornerRadius(barWidth / 2f),
    )
}

@Composable
private fun PhoneChannelScreen(
    title: String,
    videos: List<VideoItem>,
    isLoading: Boolean,
    isSubscribed: Boolean,
    onBack: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onRetry: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenMenu: (VideoItem) -> Unit,
    onOpenChannel: (VideoItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().background(BgBase)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = Lang.tl("กลับ", "Back"), tint = TextPrimary)
            }
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(BgElevated),
                contentAlignment = Alignment.Center,
            ) {
                Text(title.take(1).uppercase(), color = AccentRed, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (isLoading) Lang.tl("กำลังโหลดวิดีโอของช่อง…", "Loading channel videos…") else Lang.tl("${videos.size} วิดีโอ", "${videos.size} videos"),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSubscribed) BgElevated else AccentRed)
                    .clickable { onToggleSubscribe() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = if (isSubscribed) Lang.tl("ติดตามอยู่ ✓", "Subscribed ✓") else Lang.tl("+ ติดตาม", "+ Subscribe"),
                    color = if (isSubscribed) TextSecondary else TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (isLoading) {
            LinearProgressIndicator(color = AccentRed, trackColor = BgElevated, modifier = Modifier.fillMaxWidth())
        }

        if (!isLoading && videos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Lang.tl("โหลดวิดีโอของช่องนี้ไม่ได้", "Couldn't load this channel's videos"), color = TextSecondary)
                    TextButton(onClick = onRetry) {
                        Text(Lang.tl("ลองใหม่", "Retry"), color = AccentRed, fontSize = 13.sp)
                    }
                }
            }
        } else {
            LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(videos, key = { video -> video.id }) { video ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPlayVideo(video) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                    )
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(video.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${video.channel} · ${video.duration}",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 3.dp).clickable { onOpenChannel(video) },
                        )
                        if (video.meta.isNotBlank()) {
                            Text(video.meta, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    IconButton(onClick = { onOpenMenu(video) }) {
                        Icon(Icons.Default.MoreVert, contentDescription = Lang.tl("ตัวเลือก", "Options"), tint = TextSecondary)
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun PhoneSubscriptionsScreen(
    channels: List<String>,
    selectedChannel: String?,
    videos: List<VideoItem>,
    isLoading: Boolean,
    onSelectChannel: (String?) -> Unit,
    onAddChannel: (String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenMenu: (VideoItem) -> Unit,
    onOpenChannel: (VideoItem) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var newChannel by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Lang.tl("การติดตาม", "Subscriptions"), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { showAdd = true }) {
                Text(Lang.tl("+ ช่อง", "+ Channel"), color = AccentRed, fontWeight = FontWeight.SemiBold)
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp),
        ) {
            item {
                val selected = selectedChannel == null
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) TextPrimary else BgElevated)
                        .clickable { onSelectChannel(null) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(Lang.tl("ทั้งหมด", "All"), color = if (selected) BgBase else TextSecondary, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
            items(channels, key = { it }) { ch ->
                val selected = selectedChannel == ch
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) TextPrimary else BgElevated)
                        .clickable { onSelectChannel(ch) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(ch, color = if (selected) BgBase else TextSecondary, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(color = AccentRed, trackColor = BgElevated, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(videos, key = { it.id }) { video ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPlayVideo(video) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                    )
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(video.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${video.channel} · ${video.duration}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp).clickable { onOpenChannel(video) })
                    }
                    IconButton(onClick = { onOpenMenu(video) }) {
                        Icon(Icons.Default.MoreVert, contentDescription = Lang.tl("ตัวเลือก", "Options"), tint = TextSecondary)
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = BgSurface,
            title = { Text(Lang.tl("ติดตามช่องเพิ่ม", "Subscribe to a channel"), color = TextPrimary) },
            text = {
                OutlinedTextField(value = newChannel, onValueChange = { newChannel = it }, label = { Text(Lang.tl("ชื่อช่อง YouTube", "YouTube channel name")) }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newChannel.isNotBlank()) {
                        onAddChannel(newChannel.trim())
                        newChannel = ""
                        showAdd = false
                    }
                }) { Text(Lang.tl("ติดตาม", "Subscribe"), color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text(Lang.tl("ยกเลิก", "Cancel"), color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun PhonePlaylistScreen(
    playlists: List<PlaylistItem>,
    onPlayPlaylist: (PlaylistItem) -> Unit,
    onPlayVideo: (PlaylistItem, VideoItem) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Lang.tl("เพลย์ลิสต์", "Playlists"), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { showCreate = true }) {
                Text(Lang.tl("+ สร้างใหม่", "+ New"), color = AccentRed, fontWeight = FontWeight.SemiBold)
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(playlists, key = { it.id }) { pl ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BgSurface)
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(pl.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(Lang.tl("${pl.videos.size} วิดีโอ", "${pl.videos.size} videos"), color = TextSecondary, fontSize = 12.sp)
                        }
                        if (pl.videos.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AccentRed)
                                    .clickable { onPlayPlaylist(pl) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(Lang.tl("▶ เล่นทั้งหมด", "▶ Play all"), color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    pl.videos.forEach { v ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .clickable { onPlayVideo(pl, v) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = v.thumbnailUrl,
                                contentDescription = v.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.width(88.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)),
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(v.title, color = TextPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(v.channel, color = TextSecondary, fontSize = 11.sp)
                            }
                            IconButton(onClick = { onRemoveFromPlaylist(pl.id, v.id) }) {
                                Icon(Icons.Default.Close, contentDescription = Lang.tl("นำออก", "Remove"), tint = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = BgSurface,
            title = { Text(Lang.tl("สร้างเพลย์ลิสต์ใหม่", "New playlist"), color = TextPrimary) },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text(Lang.tl("ชื่อเพลย์ลิสต์", "Playlist name")) }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) {
                        onCreatePlaylist(newName.trim())
                        newName = ""
                        showCreate = false
                    }
                }) { Text(Lang.tl("สร้าง", "Create"), color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text(Lang.tl("ยกเลิก", "Cancel"), color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun VideoActionDialog(
    video: VideoItem,
    onDismiss: () -> Unit,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onOpenChannel: () -> Unit,
    /** คลิปที่ดาวน์โหลดไว้แล้วไม่ต้องโชว์ปุ่มดาวน์โหลดซ้ำ */
    showDownload: Boolean = true,
    /** true = มีไฟล์เดิมที่ล้มเหลว/โหลดไม่จบ → ใช้คำว่า "ดาวน์โหลดใหม่" */
    retryDownload: Boolean = false,
    /** ปุ่มลบ — แสดงเฉพาะตอนเปิดเมนูจากคลัง (ออฟไลน์/ประวัติ) */
    deleteLabel: String = "",
    onDelete: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(video.title, color = TextPrimary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionMenuRow(Lang.tl("▶  เล่นทันที", "▶  Play now"), onPlayNow)
                ActionMenuRow(Lang.tl("⏭  เล่นถัดไป (ต่อจากที่กำลังเล่น)", "⏭  Play next (after the current one)"), onPlayNext)
                ActionMenuRow(Lang.tl("➕  เพิ่มเข้าคิวเล่น", "➕  Add to queue"), onAddToQueue)
                ActionMenuRow(Lang.tl("📺  ดูช่อง ${video.channel}", "📺  Channel: ${video.channel}"), onOpenChannel)
                ActionMenuRow(Lang.tl("📋  เพิ่มในเพลย์ลิสต์", "📋  Add to playlist"), onAddToPlaylist)
                if (showDownload) {
                    ActionMenuRow(
                        if (retryDownload) {
                            Lang.tl("⬇  ดาวน์โหลดใหม่ (เริ่มจากต้น)", "⬇  Download again (from the start)")
                        } else {
                            Lang.tl("⬇  ดาวน์โหลดไว้ออฟไลน์", "⬇  Download for offline")
                        },
                        onDownload,
                    )
                }
                if (onDelete != null && deleteLabel.isNotBlank()) {
                    ActionMenuRow("🗑  $deleteLabel", onDelete)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.tl("ปิด", "Close"), color = TextSecondary) }
        },
    )
}

@Composable
private fun ActionMenuRow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(BgElevated)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AddToPlaylistDialog(
    video: VideoItem,
    playlists: List<PlaylistItem>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(Lang.tl("เพิ่มในเพลย์ลิสต์", "Add to playlist"), color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(video.title, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                playlists.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(BgElevated)
                            .clickable { onSelectPlaylist(pl.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(pl.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("${pl.videos.size}", color = TextSecondary, fontSize = 12.sp)
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(Lang.tl("หรือสร้างเพลย์ลิสต์ใหม่", "or create a new playlist")) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (newName.isNotBlank()) onCreateAndAdd(newName.trim()) else onDismiss()
            }) {
                Text(if (newName.isNotBlank()) Lang.tl("สร้างและเพิ่ม", "Create and add") else Lang.tl("ปิด", "Close"), color = AccentRed)
            }
        },
    )
}
private fun videoIdFromInput(raw: String): String? {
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
