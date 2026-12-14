package com.ytnx.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.ytnx.api.VideoComment
import com.ytnx.app.data.HistoryEntry
import com.ytnx.app.data.OfflineDownloader
import com.ytnx.app.data.YtnxSettings
import com.ytnx.app.data.YtnxStore
import com.ytnx.app.i18n.Lang
import com.ytnx.app.i18n.LanguageSection
import com.ytnx.app.ui.model.CustomTab
import com.ytnx.app.ui.model.DownloadState
import com.ytnx.app.ui.model.OfflineItem
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.app.ui.theme.*

/**
 * ทีวี UI — sidebar ซ้ายแบบ SmartTube (โฟกัส D-pad ง่าย) + กริดเนื้อหาด้านขวา
 *
 * หมายเหตุประสิทธิภาพ: ใช้ Box+border แทน Card ที่มีแอนิเมชัน และไม่ใช้ progress bar
 * แบบไม่จำกัดเวลา (ตัวการทำให้ทีวีรุ่นเล็กกระตุก)
 */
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
    comments: List<VideoComment>,
    isLoadingComments: Boolean,
    commentsError: String?,
    commentsHeader: String?,
    hasMoreComments: Boolean,
    history: List<HistoryEntry>,
    settings: YtnxSettings,
    downloads: List<OfflineItem>,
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
    storageBytes: Long,
    onDeleteAllDownloads: () -> Unit,
    onSettingsChange: (YtnxSettings) -> Unit,
    onClearHistory: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    // หน้า channel ใช้เฉพาะมือถือ — ทีวีรับไว้ให้ลายเซ็นตรงกับ phone (ยังไม่แสดงผล)
    channelVideos: List<VideoItem> = emptyList(),
    isLoadingChannel: Boolean = false,
    channelTitle: String = "",
    onLoadChannel: (VideoItem) -> Unit = {},
) {
    var tabs by remember { PersistedState(YtnxStore.tabs) { YtnxStore.tabs = it } }
    var selectedTabId by remember { PersistedState(YtnxStore.selectedTabId) { YtnxStore.selectedTabId = it } }
    var section by remember { mutableIntStateOf(0) } // 0 = ฟีด/แท็บ, 1 = ประวัติ, 2 = ดาวน์โหลด
    var sidebarVisible by remember { mutableStateOf(false) }
    val sidebarFocus = remember { FocusRequester() }
    var focusedCardIndex by remember { mutableIntStateOf(0) }
    var showPlayer by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showAddTab by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showRelatedOverlay by remember { mutableStateOf(false) }
    var activeQueue by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }

    fun playWithQueue(video: VideoItem, sourceList: List<VideoItem>) {
        val idx = sourceList.indexOfFirst { it.id == video.id }
        activeQueue = if (idx >= 0 && idx + 1 < sourceList.size) {
            sourceList.subList(idx + 1, sourceList.size)
        } else {
            sourceList.filterNot { it.id == video.id }
        }
        onPlayVideo(video)
        showPlayer = true
    }

    LaunchedEffect(settings.autoplayNext) {
        onRegisterPlaybackEnded {
            if (!settings.autoplayNext) return@onRegisterPlaybackEnded
            val next = activeQueue.firstOrNull() ?: return@onRegisterPlaybackEnded
            activeQueue = activeQueue.drop(1)
            onPlayVideo(next)
        }
    }

    BackHandler(enabled = showPlayer) { if (isPlaying) onTogglePlayPause(); showPlayer = false }
    BackHandler(enabled = !showPlayer && (section != 0 || selectedTabId != "all" || showSearch)) {
        showSearch = false
        section = 0
        selectedTabId = "all"
        onRefreshAll(tabs)
    }

    if (showPlayer && currentVideo != null) {
        DisposableEffect(Unit) {
            onDispose { playerView?.let(onDetachPlayerView) }
        }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black).onKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
                if (!showRelatedOverlay && playerRelatedResults.isNotEmpty()) {
                    showRelatedOverlay = true
                    true
                } else {
                    showRelatedOverlay = false
                    true
                }
            } else if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                if (showRelatedOverlay) {
                    showRelatedOverlay = false
                    true
                } else false
            } else false
        }) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        controllerShowTimeoutMs = 4000
                        keepScreenOn = true
                    }.also { playerView = it }
                },
                update = { onBindPlayerView(it) },
                modifier = Modifier.fillMaxSize(),
            )
            if (showRelatedOverlay && playerRelatedResults.isNotEmpty()) {
                RelatedOverlay(
                    relatedVideos = playerRelatedResults,
                    onSelect = { video ->
                        playWithQueue(video, playerRelatedResults)
                        showRelatedOverlay = false
                    },
                    onDismiss = { showRelatedOverlay = false },
                )
            }
            if (isLoadingStream) {
                Text(
                    text = statusMessage ?: Lang.tl("กำลังโหลด...", "Loading..."),
                    color = TextPrimary,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center).background(Color(0x99000000)).padding(14.dp),
                )
            } else if (statusMessage?.startsWith("✗") == true) {
                Text(
                    text = statusMessage,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.Center).background(Color(0xCC000000)).padding(16.dp),
                )
            }
        }
        return
    }

    Row(modifier = Modifier.fillMaxSize().background(BgBase).onKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
            if (!sidebarVisible && focusedCardIndex == 0) { sidebarVisible = true; true }
            else if (sidebarVisible) { runCatching { sidebarFocus.requestFocus() }; true }
            else { false }
        } else if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) {
            sidebarVisible = false; false
        } else if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
            if (!showRelatedOverlay && playerRelatedResults.isNotEmpty()) {
                showRelatedOverlay = true
                true
            } else {
                showRelatedOverlay = false
                true
            }
        } else if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
            if (showRelatedOverlay) {
                showRelatedOverlay = false
                true
            } else false
        } else false
    }) {
        // Sidebar: collapsed shows only logo
        TvSidebar(
            tabs = tabs,
            selectedTabId = selectedTabId,
            section = section,
            onSelectHome = {
                sidebarVisible = false
                showSearch = false
                section = 0
                selectedTabId = "all"
                onRefreshAll(tabs)
            },
            onSelectTab = { tab ->
                sidebarVisible = false
                showSearch = false
                section = 0
                selectedTabId = tab.id
                onSelectTab(tab)
            },
            onSelectHistory = {
                sidebarVisible = false
                showSearch = false
                section = 1
            },
            onSelectDownloads = {
                sidebarVisible = false
                showSearch = false
                section = 2
            },
            onSelectSearch = {
                sidebarVisible = false
                showSearch = true
                section = 0
            },
            onSelectSettings = { sidebarVisible = false; showSettings = true },
            onAddTab = { sidebarVisible = false; showAddTab = true },
            collapsed = !sidebarVisible,
            focusRequester = sidebarFocus,
        )

        Column(modifier = Modifier.fillMaxSize().padding(start = (if (sidebarVisible) 232.dp else 48.dp) + 8.dp, top = 20.dp, end = 32.dp, bottom = 18.dp)) {
            Text(
                text = when {
                    showSearch -> Lang.tl("ค้นหา", "Search")
                    section == 1 -> Lang.tl("ประวัติการดู", "Watch history")
                    section == 2 -> Lang.tl("ดาวน์โหลดออฟไลน์", "Offline downloads")
                    else -> tabs.firstOrNull { it.id == selectedTabId }?.label ?: Lang.tl("หน้าแรก", "Home")
                },
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp),
            )

            if (showSearch) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(Lang.tl("พิมพ์คำค้นหา แล้วกดค้นหา", "Type a query and press search")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TvButton(Lang.tl("ค้นหา", "Search"), primary = true) { if (searchQuery.isNotBlank()) onSearchQuery(searchQuery) }
                }
                if (isSearching) {
                    Text(Lang.tl("กำลังค้นหา…", "Searching…"), color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
                }
                TvGrid(
                    videos = searchResults,
                    onSelect = { playWithQueue(it, searchResults) },
                    emptyText = if (isSearching) "" else Lang.tl("ยังไม่มีผลลัพธ์ — พิมพ์คำแล้วกดค้นหา", "No results yet — type a query and press search"),
                )
            } else if (section == 1) {
                val items = history.map { it.video }
                TvGrid(
                    videos = items,
                    onSelect = { playWithQueue(it, items) },
                    subtitle = { v ->
                        val entry = history.firstOrNull { it.video.id == v.id }
                        when {
                            entry == null -> null
                            entry.hasResume -> Lang.tl("ดูค้างไว้ ${(entry.progress * 100).toInt()}%", "${(entry.progress * 100).toInt()}% watched")
                            else -> Lang.tl("ดูแล้ว", "Watched")
                        }
                    },
                    emptyText = Lang.tl("ยังไม่มีประวัติการดู", "No watch history yet"),
                    actionLabel = { v -> if (history.any { it.video.id == v.id }) Lang.tl("ลบออกจากประวัติ", "Remove from history") else null },
                    onAction = { v -> onDeleteHistory(v.id) },
                )
            } else if (section == 2) {
                val done = downloads.filter { it.state == DownloadState.DONE }
                TvGrid(
                    videos = done.map { it.video },
                    onSelect = { playWithQueue(it, done.map { d -> d.video }) },
                    subtitle = { v ->
                        downloads.firstOrNull { it.video.id == v.id }?.let { "${it.quality} · ${it.sizeLabel}" }
                    },
                    emptyText = Lang.tl("ยังไม่มีวิดีโอออฟไลน์ — กดดาวน์โหลดจากมือถือก่อน", "No offline videos yet — download from the phone first"),
                    actionLabel = { Lang.tl("ลบไฟล์", "Delete file") },
                    onAction = { v -> downloads.firstOrNull { it.video.id == v.id }?.let(onDeleteDownload) },
                )
            } else {
                if (isLoadingFeed) {
                    Text(Lang.tl("กำลังโหลด…", "Loading…"), color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
                }
                TvGrid(
                    videos = feedVideos,
                    onSelect = { playWithQueue(it, feedVideos) },
                    emptyText = if (isLoadingFeed) "" else Lang.tl("ไม่พบคลิปในแท็บนี้ — ลองรีเฟรชหรือเปลี่ยนแท็บ", "No videos in this tab — try refreshing or pick another tab"),
                    
                )
            }
        }
    }

    if (showAddTab) {
        var label by remember { mutableStateOf("") }
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTab = false },
            containerColor = BgSurface,
            title = { Text(Lang.tl("เพิ่มแท็บความสนใจ", "Add interest tab"), color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text(Lang.tl("ชื่อแท็บ", "Tab name")) }, singleLine = true)
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(Lang.tl("คีย์เวิร์ด (ว่าง = ใช้ชื่อแท็บ)", "Keywords (blank = tab name)")) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (label.isNotBlank()) {
                        val effectiveQuery = query.trim().ifBlank { label.trim() }
                        val newTab = CustomTab("tv_${System.currentTimeMillis()}", label.trim(), effectiveQuery)
                        tabs = tabs + newTab
                        selectedTabId = newTab.id
                        showAddTab = false
                        onSelectTab(newTab)
                    }
                }) { Text(Lang.tl("เพิ่ม", "Add"), color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTab = false }) { Text(Lang.tl("ยกเลิก", "Cancel"), color = TextSecondary) }
            },
        )
    }

    if (showSettings) {
        var draft by remember { mutableStateOf(settings) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = BgSurface,
            title = { Text(Lang.tl("ตั้งค่า", "Settings"), color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    LanguageSection(selected = draft.language) { id ->
                        draft = draft.copy(language = id)
                        onSettingsChange(draft)
                    }
                    TvSettingSwitch(Lang.tl("เล่นวิดีโอถัดไปอัตโนมัติ", "Autoplay next video"), draft.autoplayNext) {
                        draft = draft.copy(autoplayNext = it)
                    }
                    TvSettingSwitch(Lang.tl("เปิดจอค้างระหว่างเล่น", "Keep the screen on while playing"), draft.keepScreenOn) {
                        draft = draft.copy(keepScreenOn = it)
                    }
                    TvSettingSwitch(Lang.tl("บันทึกประวัติการดู", "Save watch history"), draft.saveHistory) {
                        draft = draft.copy(saveHistory = it)
                    }
                    if (history.isNotEmpty()) {
                        TextButton(onClick = { onClearHistory() }) { Text(Lang.tl("ล้างประวัติทั้งหมด", "Clear all history"), color = AccentRed) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSettingsChange(draft)
                    showSettings = false
                }) { Text(Lang.tl("บันทึก", "Save"), color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) { Text(Lang.tl("ปิด", "Close"), color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun TvSettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(end = 14.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = TextPrimary, checkedTrackColor = AccentRed),
        )
    }
}

@Composable
private fun TvSidebar(
    tabs: List<CustomTab>,
    selectedTabId: String,
    section: Int,
    onSelectHome: () -> Unit,
    onSelectTab: (CustomTab) -> Unit,
    onSelectHistory: () -> Unit,
    onSelectDownloads: () -> Unit,
    onSelectSearch: () -> Unit,
    onSelectSettings: () -> Unit,
    onAddTab: () -> Unit,
    collapsed: Boolean = false,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    Column(
        modifier = Modifier
            .focusRequester(focusRequester)
            .width(if (collapsed) 48.dp else 232.dp)
            .fillMaxHeight()
            .background(BgSurface)
            .padding(horizontal = if (collapsed) 0.dp else 14.dp, vertical = 22.dp),
    ) {
        if (collapsed) {
            // Only logo
            Text(
                text = "ytnx",
                color = AccentRed,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, bottom = 16.dp)
                    .align(Alignment.CenterHorizontally),
            )
        } else {
            Text(
                text = "ytnx",
                color = AccentRed,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
            )

            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                item {
                    SidebarItem(Lang.tl("🔍  ค้นหา", "🔍  Search"), selected = false, onClick = onSelectSearch)
                }
                item { SidebarDivider() }
                item {
                    SidebarItem(
                        label = Lang.tl("หน้าแรก", "Home"),
                        selected = section == 0 && selectedTabId == "all",
                        onClick = onSelectHome,
                    )
                }
                items(tabs.filterNot { it.id == "all" }, key = { it.id }) { tab ->
                    SidebarItem(
                        label = tab.label,
                        selected = section == 0 && selectedTabId == tab.id,
                        onClick = { onSelectTab(tab) },
                    )
                }
                item {
                    SidebarItem(Lang.tl("+ แท็บใหม่", "+ New tab"), selected = false, onClick = onAddTab, dim = true)
                }
            }

            // ส่วนท้ายตรึงไว้ — การ์ดแท็บเยอะแค่ไหนก็ยังเข้าถึงได้ด้วย D-pad
            SidebarDivider()
            SidebarItem(Lang.tl("🕘  ประวัติ", "🕘  History"), selected = section == 1, onClick = onSelectHistory)
            SidebarItem(Lang.tl("⬇  ดาวน์โหลด", "⬇  Downloads"), selected = section == 2, onClick = onSelectDownloads)
            SidebarItem(Lang.tl("⚙  ตั้งค่า", "⚙  Settings"), selected = false, onClick = onSelectSettings)
        }
    }
}

@Composable
private fun SidebarDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 6.dp)
            .height(1.dp)
            .background(BorderSubtle),
    )
}

@Composable
private fun SidebarItem(label: String, selected: Boolean, dim: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val background = when {
        focused -> BgElevated
        selected -> BgElevated.copy(alpha = 0.65f)
        else -> Color.Transparent
    }
    val textColor = when {
        focused -> TextPrimary
        selected -> TextPrimary
        dim -> TextSecondary
        else -> TextSecondary
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .border(
                width = 2.dp,
                color = if (focused) AccentRed else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (primary) AccentRed else if (focused) BgElevated else BgSurface)
            .border(2.dp, if (focused) TextPrimary else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Text(label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TvGrid(
    videos: List<VideoItem>,
    onSelect: (VideoItem) -> Unit,
    emptyText: String = "",
    subtitle: (VideoItem) -> String? = { null },
    actionLabel: (VideoItem) -> String? = { null },
    onAction: (VideoItem) -> Unit = {},
) {
    if (videos.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (emptyText.isNotEmpty()) Text(emptyText, color = TextSecondary, fontSize = 15.sp)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(videos, key = { it.id }) { video ->
            TvVideoCard(
                video = video,
                subtitle = subtitle(video),
                actionLabel = actionLabel(video),
                onClick = { onSelect(video) },
                onAction = { onAction(video) },
            )
        }
    }
}









@Composable
private fun TvVideoCard(
    video: VideoItem,
    subtitle: String?,
    actionLabel: String?,
    onClick: () -> Unit,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) BgSurface else BgElevated)
            .border(2.dp, if (focused) AccentRed else Color.Transparent, RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(9.dp),
    ) {
        AsyncImage(
            model = OfflineDownloader.thumbModel(LocalContext.current, video.id, video.thumbnailUrl),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
        )
        Text(
            text = video.title,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = subtitle ?: "${video.channel} · ${video.duration}",
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        if (focused && actionLabel != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                Text(actionLabel, color = AccentRed, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun RelatedOverlay(
    relatedVideos: List<VideoItem>,
    onSelect: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(LocalConfiguration.current.screenHeightDp.dp / 3)
            .background(Color(0xCC000000))
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(Lang.tl("เนื้อหาเพิ่มเติม", "More content"), color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(relatedVideos.take(10), key = { it.id }) { video ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .padding(vertical = 4.dp, horizontal = 8.dp)
                        .clickable { onSelect(video) }
                        .clip(RoundedCornerShape(8.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp, 54.dp).clip(RoundedCornerShape(6.dp))
                    )
                    Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(video.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${video.channel} · ${video.duration}", color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

