package com.ytnx.app.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.ytnx.app.ui.model.CustomTab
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
    onLoadPlayerRelated: (VideoItem, String) -> Unit,
    onSelectTab: (CustomTab) -> Unit,
    onRefreshAll: (List<CustomTab>) -> Unit,
    onSearchQuery: (String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayByIdOrUrl: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onRegisterPlaybackEnded: (() -> Unit) -> Unit,
    bindPlayerView: (PlayerView) -> Unit,
) {
    var bottomTab by remember { mutableIntStateOf(0) } // 0=หน้าแรก, 1=การติดตาม, 2=เพลย์ลิสต์, 3=คลัง(ออฟไลน์)
    var tabs by remember { mutableStateOf(SampleCatalog.defaultTabs) }
    var selectedTabId by remember { mutableStateOf("all") }
    var subscribedChannels by remember { mutableStateOf(listOf("Blender Foundation", "Lofi Girl")) }
    var selectedChannelFilter by remember { mutableStateOf<String?>(null) }
    var showAddTabDialog by remember { mutableStateOf(false) }
    var showManageTabsDialog by remember { mutableStateOf(false) }
    var showSearchScreen by remember { mutableStateOf(false) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? Activity

    LaunchedEffect(isFullscreen) {
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    var offlineItems by remember { mutableStateOf(listOf<OfflineItem>()) }
    var playlists by remember {
        mutableStateOf(
            listOf(
                PlaylistItem("fav", "รายการโปรด", emptyList()),
                PlaylistItem("later", "ดูภายหลัง", emptyList()),
            ),
        )
    }
    var playlistTargetVideo by remember { mutableStateOf<VideoItem?>(null) }
    var activeQueue by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var actionMenuVideo by remember { mutableStateOf<VideoItem?>(null) }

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

    fun advanceQueue() {
        val next = activeQueue.firstOrNull() ?: return
        activeQueue = activeQueue.drop(1)
        onPlayVideo(next)
    }

    LaunchedEffect(Unit) {
        onRegisterPlaybackEnded { advanceQueue() }
    }

    val selectedTab = remember(tabs, selectedTabId) {
        tabs.firstOrNull { it.id == selectedTabId } ?: tabs.first()
    }

    fun queueDownload(video: VideoItem) {
        if (offlineItems.none { it.video.id == video.id }) {
            offlineItems = listOf(OfflineItem(video, "720p", "42 MB", 1f)) + offlineItems
        }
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
                            onClick = { showFullPlayer = true },
                            onTogglePlay = onTogglePlayPause,
                        )
                    }
                    NavigationBar(containerColor = BgSurface, tonalElevation = 0.dp) {
                        NavigationBarItem(
                            selected = bottomTab == 0,
                            onClick = { bottomTab = 0; showFullPlayer = false },
                            icon = { Icon(Icons.Default.Home, contentDescription = "หน้าแรก") },
                            label = { Text("หน้าแรก", fontSize = 10.sp) },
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
                                val q = selectedChannelFilter ?: subscribedChannels.firstOrNull().orEmpty()
                                if (q.isNotBlank()) onSearchQuery(q)
                            },
                            icon = { Icon(Icons.Default.Subscriptions, contentDescription = "การติดตาม") },
                            label = { Text("การติดตาม", fontSize = 10.sp) },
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
                            onClick = { bottomTab = 2; showFullPlayer = false },
                            icon = { Icon(Icons.Default.PlaylistPlay, contentDescription = "เพลย์ลิสต์") },
                            label = { Text("เพลย์ลิสต์", fontSize = 10.sp) },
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
                            onClick = { bottomTab = 3; showFullPlayer = false },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (offlineItems.isNotEmpty()) {
                                            Badge(containerColor = AccentRed) {
                                                Text("${offlineItems.size}", color = TextPrimary)
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.DownloadDone, contentDescription = "คลัง")
                                }
                            },
                            label = { Text("คลัง", fontSize = 10.sp) },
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
                    isDownloaded = offlineItems.any { it.video.id == currentVideo.id },
                    isFullscreen = isFullscreen,
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                    queueVideos = activeQueue.ifEmpty { feedVideos }.filterNot { it.id == currentVideo.id },
                    relatedResults = playerRelatedResults,
                    isLoadingRelated = isLoadingPlayerRelated,
                    onLoadRelated = { mode -> onLoadPlayerRelated(currentVideo, mode) },
                    onBack = {
                        isFullscreen = false
                        showFullPlayer = false
                    },
                    onDownload = { queueDownload(currentVideo) },
                    onAddToPlaylist = { playlistTargetVideo = currentVideo },
                    onSkipNext = { advanceQueue() },
                    onRemoveFromQueue = { id -> activeQueue = activeQueue.filterNot { it.id == id } },
                    onOpenMenu = { actionMenuVideo = it },
                    onPlayRelated = { onPlayVideo(it) },
                    bindPlayerView = bindPlayerView,
                )
            } else if (showSearchScreen) {
                PhoneSearchScreen(
                    results = searchResults,
                    isSearching = isSearching,
                    onBack = { showSearchScreen = false },
                    onSearch = onSearchQuery,
                    onPlayVideo = {
                        onPlayVideo(it)
                        showFullPlayer = true
                    },
                    onDownload = { queueDownload(it) },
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
                            if (selectedTab.id == "all") onRefreshAll(tabs) else onSelectTab(selectedTab)
                        },
                        onAddTab = { showAddTabDialog = true },
                        onManageTabs = { showManageTabsDialog = true },
                        onOpenSearch = { showSearchScreen = true },
                        onPlayVideo = {
                            activeQueue = emptyList()
                            onPlayVideo(it)
                            showFullPlayer = true
                        },
                        onDownload = { queueDownload(it) },
                        onAddToPlaylist = { playlistTargetVideo = it },
                        onOpenMenu = { actionMenuVideo = it },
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
                        onOpenMenu = { actionMenuVideo = it },
                    )
                    2 -> PhonePlaylistScreen(
                        playlists = playlists,
                        onPlayPlaylist = { pl ->
                            if (pl.videos.isNotEmpty()) {
                                activeQueue = pl.videos
                                onPlayVideo(pl.videos.first())
                                showFullPlayer = true
                            }
                        },
                        onPlayVideo = { pl, v ->
                            activeQueue = pl.videos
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
                    3 -> PhoneOfflineScreen(
                        items = offlineItems,
                        onPlay = {
                            onPlayVideo(it)
                            showFullPlayer = true
                        },
                        onRemove = { id -> offlineItems = offlineItems.filterNot { it.video.id == id } },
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
            onDismiss = { actionMenuVideo = null },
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
                queueDownload(target)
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
                    Icon(Icons.Default.Refresh, contentDescription = "รีเฟรช", tint = TextPrimary)
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = "ค้นหา", tint = TextPrimary)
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
                    Text("+ แท็บ", color = TextPrimary, fontSize = 13.sp)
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
                    Text("จัดการ", color = TextSecondary, fontSize = 13.sp)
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
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(BgElevated),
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
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        IconButton(onClick = { onOpenMenu(video) }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "ตัวเลือกเล่น / คิว", tint = TextSecondary)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun PhoneOfflineScreen(
    items: List<OfflineItem>,
    onPlay: (VideoItem) -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("วิดีโอออฟไลน์", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("เล่นได้ทันทีแม้ไม่มีอินเทอร์เน็ต", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 16.dp))

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("ยังไม่มีวิดีโอที่ดาวน์โหลด\nกดปุ่ม ⬇ ที่การ์ดหรือหน้าเล่นเพื่อเก็บไว้ออฟไลน์", color = TextSecondary)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.video.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgSurface)
                            .clickable { onPlay(item.video) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = item.video.thumbnailUrl,
                            contentDescription = item.video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                        )
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(item.video.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            Text("${item.quality} · ${item.sizeLabel}", color = AccentRed, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        IconButton(onClick = { onRemove(item.video.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "ลบ", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhonePlayerScreen(
    video: VideoItem,
    isLoading: Boolean,
    statusMessage: String?,
    isDownloaded: Boolean,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    queueVideos: List<VideoItem>,
    relatedResults: List<VideoItem>,
    isLoadingRelated: Boolean,
    onLoadRelated: (String) -> Unit,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSkipNext: () -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onOpenMenu: (VideoItem) -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    bindPlayerView: (PlayerView) -> Unit,
) {
    var detailsExpanded by remember { mutableStateOf(false) }
    var relatedTab by remember { mutableIntStateOf(0) } // 0=คิวเล่น, 1=คล้ายกัน, 2=จากช่องนี้
    val displayList = if (relatedTab == 0) queueVideos else relatedResults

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
                    }
                },
                update = { bindPlayerView(it) },
                modifier = Modifier.fillMaxSize(),
            )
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
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "ย่อ", tint = TextPrimary)
                }
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.clip(CircleShape).background(Color(0x66000000)),
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = "เต็มจอ",
                        tint = TextPrimary,
                    )
                }
            }
            if (isLoading) {
                CircularProgressIndicator(color = AccentRed, modifier = Modifier.align(Alignment.Center))
            } else if (statusMessage?.startsWith("✗") == true) {
                Text(
                    text = statusMessage,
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
                        contentDescription = "รายละเอียด",
                        tint = TextSecondary,
                    )
                }

                if (detailsExpanded) {
                    Text(
                        text = statusMessage ?: "${video.channel} · ${video.meta}",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isDownloaded) BgElevated else AccentRed.copy(alpha = 0.18f))
                                .border(1.dp, if (isDownloaded) BorderSubtle else AccentRed.copy(alpha = 0.5f), CircleShape)
                                .clickable { onDownload() }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (isDownloaded) "✓ ออฟไลน์แล้ว" else "⬇ ดาวน์โหลด",
                                color = if (isDownloaded) TextPrimary else Color(0xFFFF6B84),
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
                            Text("+ เพลย์ลิสต์", color = TextPrimary, fontSize = 11.sp)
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("คิวเล่น", "คล้ายกัน", "จากช่องนี้").forEachIndexed { idx, label ->
                            val selected = relatedTab == idx
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) TextPrimary else BgElevated)
                                    .clickable {
                                        relatedTab = idx
                                        if (idx == 1) onLoadRelated("similar")
                                        if (idx == 2) onLoadRelated("channel")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) BgBase else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                    if (relatedTab == 0 && queueVideos.isNotEmpty()) {
                        TextButton(onClick = onSkipNext, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("⏭ ข้าม", color = AccentRed, fontSize = 12.sp)
                        }
                    }
                }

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
                                Text(next.channel, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                            IconButton(onClick = { onOpenMenu(next) }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "ตัวเลือก", tint = TextSecondary)
                            }
                        }
                    }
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
                contentDescription = "เล่น/หยุด",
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
        title = { Text("เพิ่มแท็บความสนใจ", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("ชื่อแท็บ (เช่น ข่าวบอล)") }, singleLine = true)
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("คีย์เวิร์ด (ว่างไว้ = ใช้ชื่อแท็บ)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (label.isNotBlank()) {
                    val effectiveQuery = query.trim().ifBlank { label.trim() }
                    onConfirm(label.trim(), effectiveQuery)
                }
            }) {
                Text("เพิ่ม", color = AccentRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก", color = TextSecondary) }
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
) {
    var query by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().background(BgBase)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "กลับ", tint = TextPrimary)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ค้นหาด้วยคำ หรือวางลิงก์ YouTube", color = TextSecondary, fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { if (query.isNotBlank()) onSearch(query) }) {
                Icon(Icons.Default.Search, contentDescription = "ค้นหา", tint = AccentRed)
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
                        Text("${video.channel} · ${video.duration}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    IconButton(onClick = { onDownload(video) }) {
                        Icon(Icons.Default.Download, contentDescription = "ดาวน์โหลด", tint = TextSecondary)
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
        title = { Text("จัดการแท็บความสนใจ", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "ขึ้น", tint = TextPrimary)
                            }
                        }
                        if (index > 0 && index < tabs.lastIndex) {
                            IconButton(onClick = {
                                val mutable = tabs.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index + 1, item)
                                onUpdateTabs(mutable)
                            }) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "ลง", tint = TextPrimary)
                            }
                        }
                        if (tab.id != "all") {
                            IconButton(onClick = {
                                onUpdateTabs(tabs.filterNot { it.id == tab.id })
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "ลบ", tint = AccentRed)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("เสร็จสิ้น", color = AccentRed) }
        },
    )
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
) {
    var showAdd by remember { mutableStateOf(false) }
    var newChannel by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("การติดตาม", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { showAdd = true }) {
                Text("+ ช่อง", color = AccentRed, fontWeight = FontWeight.SemiBold)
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
                    Text("ทั้งหมด", color = if (selected) BgBase else TextSecondary, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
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
                        Text("${video.channel} · ${video.duration}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                    IconButton(onClick = { onOpenMenu(video) }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "ตัวเลือก", tint = TextSecondary)
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = BgSurface,
            title = { Text("ติดตามช่องเพิ่ม", color = TextPrimary) },
            text = {
                OutlinedTextField(value = newChannel, onValueChange = { newChannel = it }, label = { Text("ชื่อช่อง YouTube") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newChannel.isNotBlank()) {
                        onAddChannel(newChannel.trim())
                        newChannel = ""
                        showAdd = false
                    }
                }) { Text("ติดตาม", color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("ยกเลิก", color = TextSecondary) }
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
            Text("เพลย์ลิสต์", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { showCreate = true }) {
                Text("+ สร้างใหม่", color = AccentRed, fontWeight = FontWeight.SemiBold)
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
                            Text("${pl.videos.size} วิดีโอ", color = TextSecondary, fontSize = 12.sp)
                        }
                        if (pl.videos.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AccentRed)
                                    .clickable { onPlayPlaylist(pl) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text("▶ เล่นทั้งหมด", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                Icon(Icons.Default.Close, contentDescription = "นำออก", tint = TextSecondary)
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
            title = { Text("สร้างเพลย์ลิสต์ใหม่", color = TextPrimary) },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("ชื่อเพลย์ลิสต์") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) {
                        onCreatePlaylist(newName.trim())
                        newName = ""
                        showCreate = false
                    }
                }) { Text("สร้าง", color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("ยกเลิก", color = TextSecondary) }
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
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(video.title, color = TextPrimary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionMenuRow("▶  เล่นทันที", onPlayNow)
                ActionMenuRow("⏭  เล่นถัดไป (ต่อจากที่กำลังเล่น)", onPlayNext)
                ActionMenuRow("➕  เพิ่มเข้าคิวเล่น", onAddToQueue)
                ActionMenuRow("📋  เพิ่มในเพลย์ลิสต์", onAddToPlaylist)
                ActionMenuRow("⬇  ดาวน์โหลดไว้ออฟไลน์", onDownload)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ปิด", color = TextSecondary) }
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
        title = { Text("เพิ่มในเพลย์ลิสต์", color = TextPrimary) },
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
                    label = { Text("หรือสร้างเพลย์ลิสต์ใหม่") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (newName.isNotBlank()) onCreateAndAdd(newName.trim()) else onDismiss()
            }) {
                Text(if (newName.isNotBlank()) "สร้างและเพิ่ม" else "ปิด", color = AccentRed)
            }
        },
    )
}
