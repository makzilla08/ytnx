package com.ytnx.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource

/**
 * ตัวหุ้ม Media3 ExoPlayer สำหรับ M0 — เล่น HLS (จาก VISIONOS) หรือ progressive mp4
 * ไม่มี code path โฆษณา: เล่นเฉพาะสตรีมที่ [com.ytnx.api.PlayerResult] คืนมาเท่านั้น
 */
@OptIn(markerClass = [UnstableApi::class])
class PlaybackEngine(context: Context) {

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private val dataSourceFactory = DefaultDataSource.Factory(context)

    /** เล่น HLS manifest (ครบทั้ง audio+video — ตัวเลือกหลักของ M0) */
    fun playHls(uri: String) {
        val source = HlsMediaSource.Factory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri(uri))
        playSource(source)
    }

    /** เล่น progressive (mp4/webm muxed หรือ video-only) */
    fun playProgressive(uri: String, mimeType: String?) {
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setMimeType(normalizeMime(mimeType))
            .build()
        val source = ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(mediaItem)
        playSource(source)
    }

    private fun playSource(source: androidx.media3.exoplayer.source.MediaSource) {
        player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
    }

    private fun normalizeMime(mime: String?): String? {
        val base = mime?.substringBefore(";")?.trim().orEmpty()
        return when {
            base.isEmpty() -> null
            base == "video/mp4" || base.startsWith("video/mp4") -> MimeTypes.VIDEO_MP4
            base.startsWith("video/webm") -> MimeTypes.VIDEO_WEBM
            base.startsWith("audio/mp4") -> MimeTypes.AUDIO_MP4
            base.startsWith("audio/webm") -> MimeTypes.AUDIO_WEBM
            else -> base
        }
    }

    fun release() {
        player.release()
    }
}
