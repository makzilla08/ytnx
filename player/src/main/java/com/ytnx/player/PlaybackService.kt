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
            .setMediaSourceFactory(YtnxMediaSourceFactory(this))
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
                        20_000,   // minBufferMs: เก็บล่วงหน้า 20 วิ (มือถือเน็ตไม่นิ่ง — ไม่ต้องเผื่อไกลเกิน)
                        90_000,   // maxBufferMs
                        2_500,    // bufferForPlaybackMs: เริ่มเล่นเมื่อมี 2.5 วิ (เดิม 10 = ผู้ใช้รู้สึกว่าค้าง)
                        4_000,    // bufferForPlaybackAfterRebufferMs: หลังค้าง สะสม 4 วิแล้วเล่นต่อ (เดิม 15)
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
