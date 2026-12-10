package com.ytnx.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * เจ้าของ ExoPlayer ตัวเดียวของแอป ทำงานเป็น foreground media service
 *
 * ทำไมต้องมี service: ถ้า player อยู่ใน Activity เมื่อ process ถูกฆ่า/ผู้ใช้ปิดงาน
 * เสียงจะหยุดและไม่มี notification ให้ควบคุม — MediaSessionService ทำให้เล่นเบื้องหลังต่อได้
 * และ Android เก็บ process ไว้ระหว่างเล่น (foreground service)
 */
@OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        30_000,   // minBufferMs: เก็บไว้ 30 วิก่อนเริ่มเล่น
                        120_000,  // maxBufferMs
                        10_000,   // bufferForPlaybackMs: เล่นต่อตอนมี 10 วิ (เดิม 1.5)
                        15_000,   // bufferForPlaybackAfterRebufferMs: หลังค้าง ให้สะสม 15 วิก่อนเล่นต่อ
                    )
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .build()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent().setClassName(packageName, MAIN_ACTIVITY_CLASS)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** ปัดแอปออกจาก recents ระหว่างเล่น → เล่นต่อ; ถ้าหยุดอยู่แล้วค่อยปิด service */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private companion object {
        const val MAIN_ACTIVITY_CLASS = "com.ytnx.app.MainActivity"
    }
}
