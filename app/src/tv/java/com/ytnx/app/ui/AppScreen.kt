package com.ytnx.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.*
import coil3.compose.AsyncImage
import com.ytnx.app.ui.model.CustomTab
import com.ytnx.app.ui.model.SampleCatalog
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.app.ui.theme.*

@OptIn(ExperimentalTvMaterial3Api::class)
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
    var tabs by remember { mutableStateOf(SampleCatalog.defaultTabs) }
    var selectedTabId by remember { mutableStateOf("all") }
    var showPlayer by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showAddTab by remember { mutableStateOf(false) }
    var activeQueue by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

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

    LaunchedEffect(Unit) {
        onRegisterPlaybackEnded {
            val next = activeQueue.firstOrNull()
            if (next != null) {
                activeQueue = activeQueue.drop(1)
                onPlayVideo(next)
            }
        }
    }

    BackHandler(enabled = showPlayer || showSearch) {
        if (showPlayer) showPlayer = false
        else if (showSearch) showSearch = false
    }

    if (showPlayer && currentVideo != null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        controllerShowTimeoutMs = 3000
                    }
                },
                update = { bindPlayerView(it) },
                modifier = Modifier.fillMaxSize(),
            )
            if (isLoadingStream) {
                Text(
                    text = statusMessage ?: "กำลังโหลด...",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center).background(Color(0x99000000)).padding(14.dp),
                )
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(BgBase).padding(horizontal = 32.dp, vertical = 22.dp)) {
        // Top Navigation Bar (D-pad friendly)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                item {
                    Button(
                        onClick = { showSearch = !showSearch },
                        colors = ButtonDefaults.colors(containerColor = if (showSearch) AccentRed else BgElevated),
                    ) {
                        Text("🔍 ค้นหา", fontSize = 14.sp)
                    }
                }
                items(tabs, key = { it.id }) { tab ->
                    val selected = !showSearch && tab.id == selectedTabId
                    Button(
                        onClick = {
                            showSearch = false
                            selectedTabId = tab.id
                            if (tab.id == "all") onRefreshAll(tabs) else onSelectTab(tab)
                        },
                        colors = ButtonDefaults.colors(
                            containerColor = if (selected) TextPrimary else BgElevated,
                            contentColor = if (selected) BgBase else TextPrimary,
                        ),
                    ) {
                        Text(tab.label, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                item {
                    Button(
                        onClick = { showAddTab = true },
                        colors = ButtonDefaults.colors(containerColor = BgSurface),
                    ) {
                        Text("+ แท็บ", fontSize = 14.sp)
                    }
                }
            }
            Text("ytnx TV", color = AccentRed, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp))
        }

        if (showSearch) {
            var query by remember { mutableStateOf("") }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("พิมพ์คำค้นหา หรือวางลิงก์ YouTube") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { if (query.isNotBlank()) onSearchQuery(query) }) {
                    Text("ค้นหา")
                }
            }
            if (isSearching) {
                LinearProgressIndicator(color = AccentRed, trackColor = BgElevated, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            }
            TvVideoGrid(videos = searchResults, onSelect = { playWithQueue(it, searchResults) })
        } else {
            if (isLoadingFeed) {
                LinearProgressIndicator(color = AccentRed, trackColor = BgElevated, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            }
            TvVideoGrid(videos = feedVideos, onSelect = { playWithQueue(it, feedVideos) })
        }
    }

    if (showAddTab) {
        var label by remember { mutableStateOf("") }
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTab = false },
            containerColor = BgSurface,
            title = { Text("เพิ่มแท็บความสนใจ", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("ชื่อแท็บ") }, singleLine = true)
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("คีย์เวิร์ด (ว่าง = ใช้ชื่อแท็บ)") }, singleLine = true)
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
                }) { Text("เพิ่ม", color = AccentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTab = false }) { Text("ยกเลิก", color = TextSecondary) }
            },
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvVideoGrid(videos: List<VideoItem>, onSelect: (VideoItem) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(videos, key = { it.id }) { video ->
            Card(
                onClick = { onSelect(video) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.background(BgElevated).padding(10.dp)) {
                    AsyncImage(
                        model = video.thumbnailUrl,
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
                        text = "${video.channel} · ${video.duration}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}
