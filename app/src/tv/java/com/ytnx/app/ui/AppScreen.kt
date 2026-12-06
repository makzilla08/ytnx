package com.ytnx.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Card
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.ytnx.app.ui.model.SampleCatalog
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.app.ui.theme.AccentRed
import com.ytnx.app.ui.theme.BgBase
import com.ytnx.app.ui.theme.BgElevated
import com.ytnx.app.ui.theme.TextPrimary
import com.ytnx.app.ui.theme.TextSecondary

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
    onSelectTab: (com.ytnx.app.ui.model.CustomTab) -> Unit,
    onRefreshAll: (List<com.ytnx.app.ui.model.CustomTab>) -> Unit,
    onSearchQuery: (String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayByIdOrUrl: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onRegisterPlaybackEnded: (() -> Unit) -> Unit,
    bindPlayerView: (PlayerView) -> Unit,
) {
    var showPlayer by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(BgBase).padding(28.dp)) {
        if (showPlayer && currentVideo != null) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { useController = true } },
                update = { bindPlayerView(it) },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ytnx TV", color = AccentRed, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("กด OK เพื่อเล่นทันที (ไร้โฆษณา)", color = TextSecondary, fontSize = 14.sp)
                }

                Text("แนะนำสำหรับคุณ", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(SampleCatalog.videos, key = { it.id }) { video ->
                        Card(
                            onClick = {
                                onPlayVideo(video)
                                showPlayer = true
                            },
                            modifier = Modifier.width(260.dp),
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
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                Text(video.channel, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
