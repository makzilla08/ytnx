package com.ytnx.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.SubtitleExtractor
import androidx.media3.extractor.text.webvtt.WebvttParser
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.ParsingLoadable
import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * ตัวสร้าง MediaSource ของ ytnx — กรอง HLS ที่เป็น VP9/AV1 ออก เหลือ AVC
 *
 * ทำไม: YouTube ส่ง HLS หลาย variant (avc1 + vp09 + av01) มาใน master เดียว
 * ExoPlayer จะเลือกตาม bandwidth โดยไม่สนใจว่า decoder ของเครื่องรับได้จริงหรือไม่
 * บน MediaTek (Infinix X6532) เจอ `MediaCodecVideoRenderer error ... video/x-vnd.on2.vp9`
 * → DECODING_FAILED กลางเรื่อง (ทดสอบจริง 11 ธ.ค. 2026)
 *
 * วิธี: ห่อ playlist parser แล้วตัด variant ที่ codecs เป็น vp8/vp09/av01 ออก
 * ถ้าตัดหมด (คลิปที่มีแต่ VP9) จะคืนของเดิมทั้งก้อน ไม่ให้เล่นไม่ได้เลย
 *
 * พร้อมกันนั้นก็ตัดเสียงพากย์อัตโนมัติ (auto-dub) ออกจาก master ด้วย — YouTube ตั้ง
 * DEFAULT=NO ให้ทุกแทร็ก แล้วตัวเล่นจะหยิบตัวแรก (อังกฤษ) แทนต้นฉบับ (ดู [HlsAudioTracks])
 *
 * คำบรรยาย (side-loaded .vtt) ต่อท้ายด้วย [MergingMediaSource] — ดู [subtitleSource]
 */
@OptIn(markerClass = [UnstableApi::class])
class YtnxMediaSourceFactory(private val context: Context) : MediaSource.Factory {

    private val delegate = DefaultMediaSourceFactory(context)
    private val hls: HlsMediaSource.Factory =
        HlsMediaSource.Factory(DefaultDataSource.Factory(context))
            .setPlaylistParserFactory(AvcOnlyPlaylistParserFactory())

    /**
     * ตัวโหลดไฟล์คำบรรยาย — YouTube timedtext ไม่ชอบ UA ของ ExoPlayer
     * จึงส่ง UA แบบเบราว์เซอร์ไป (ทดสอบจาก PC: ได้ 200 + `WEBVTT` เมื่อใส่ UA ที่ดูเป็นแอปจริง)
     */
    private val subtitleHttpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
        )
        .setAllowCrossProtocolRedirects(true)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val mime = mediaItem.localConfiguration?.mimeType
        val uri = mediaItem.localConfiguration?.uri?.toString().orEmpty()
        val looksHls = mime == MimeTypes.APPLICATION_M3U8 || uri.contains(".m3u8", ignoreCase = true)
        val baseSource = if (looksHls) hls.createMediaSource(mediaItem) else delegate.createMediaSource(mediaItem)
        val subs = mediaItem.localConfiguration?.subtitleConfigurations.orEmpty()
        if (subs.isEmpty()) return baseSource
        val subSources = subs.map { subtitleSource(it) }
        return MergingMediaSource(baseSource, *subSources.toTypedArray())
    }

    /**
     * แหล่งซับแบบ side-loaded: ProgressiveMediaSource ที่มี extractor ตัวเดียว
     *
     * ทำไมไม่ใช้ SingleSampleMediaSource: media3 1.5 ปิด legacy decoding แล้ว
     * (เจอจริง: `Legacy decoding is disabled, can't handle text/vtt samples
     * (expected application/x-media3-cues)`) และ SingleSampleMediaSource ไม่มีช่องให้ใส่
     * SubtitleParser → ต้องประกอบเอง: [SubtitleExtractor] แปลง VTT เป็น cue
     * ที่ TextRenderer อ่านได้ แล้วจึงเอาไป merge กับแหล่งวิดีโอ
     */
    private fun subtitleSource(sub: MediaItem.SubtitleConfiguration): MediaSource {
        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.TEXT_VTT)
            .setLanguage(sub.language)
            .setLabel(sub.label)
            .setId(sub.id ?: sub.uri.toString())
            .build()
        val extractors = ExtractorsFactory { arrayOf(SubtitleExtractor(WebvttParser(), format)) }
        return ProgressiveMediaSource
            .Factory(DefaultDataSource.Factory(context, subtitleHttpFactory), extractors)
            .createMediaSource(MediaItem.Builder().setUri(sub.uri).build())
    }

    override fun getSupportedTypes(): IntArray = delegate.supportedTypes

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider,
    ): MediaSource.Factory {
        delegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): MediaSource.Factory {
        delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }
}

/**
 * ห่อ parser ของ Media3: อ่าน master playlist แล้วเหลือเฉพาะ variant ที่เป็น AVC
 * (variant ที่ไม่ระบุ codecs = ปล่อยไว้)
 */
@OptIn(markerClass = [UnstableApi::class])
internal class AvcOnlyPlaylistParserFactory(
    private val base: HlsPlaylistParserFactory = DefaultHlsPlaylistParserFactory(),
) : HlsPlaylistParserFactory {

    override fun createPlaylistParser(): ParsingLoadable.Parser<HlsPlaylist> =
        FilteringParser(base.createPlaylistParser())

    override fun createPlaylistParser(
        multivariantPlaylist: HlsMultivariantPlaylist,
        mediaPlaylist: HlsMediaPlaylist?,
    ): ParsingLoadable.Parser<HlsPlaylist> =
        FilteringParser(base.createPlaylistParser(multivariantPlaylist, mediaPlaylist))

    private class FilteringParser(
        private val delegate: ParsingLoadable.Parser<HlsPlaylist>,
    ) : ParsingLoadable.Parser<HlsPlaylist> {

        override fun parse(uri: Uri, inputStream: InputStream): HlsPlaylist {
            // อ่านเป็นข้อความก่อน เพื่อตัดแทร็กเสียงพากย์ออกจาก master ได้ตรง ๆ
            // (Media3 HLS ไม่เปิดเผย YT-EXT-XTAGS ใน HlsMultivariantPlaylist)
            val text = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val filteredText = HlsAudioTracks.withoutDubbed(text)
            if (filteredText != text) {
                android.util.Log.d(
                    "ytnx",
                    "ตัดเสียงพากย์อัตโนมัติ — เหลือ " +
                        HlsAudioTracks.audiosIn(filteredText).joinToString { "${it.language}/${it.name}" },
                )
            }
            val playlist = delegate.parse(
                uri,
                ByteArrayInputStream(filteredText.toByteArray(Charsets.UTF_8)),
            )
            if (playlist !is HlsMultivariantPlaylist) return playlist
            val kept = playlist.variants.filter { isPlayableCodec(it.format.codecs) }
            // ตัดหมด หรือไม่ได้ตัดอะไรเลย → คืนของเดิม (ไม่แตะ)
            if (kept.isEmpty() || kept.size == playlist.variants.size) return playlist
            return HlsMultivariantPlaylist(
                playlist.baseUri,
                playlist.tags,
                kept,
                playlist.videos,
                playlist.audios,
                playlist.subtitles,
                playlist.closedCaptions,
                playlist.muxedAudioFormat,
                playlist.muxedCaptionFormats,
                playlist.hasIndependentSegments,
                playlist.variableDefinitions,
                playlist.sessionKeyDrmInitData,
            )
        }

        /** AVC = ใช้ HW decoder ที่เสถียรบนเครื่องนี้ */
        private fun isPlayableCodec(codecs: String?): Boolean {
            if (codecs.isNullOrBlank()) return true
            val lower = codecs.lowercase()
            val isVp = lower.contains("vp09") || lower.contains("vp9") ||
                lower.contains("vp08") || lower.contains("vp8")
            val isAv1 = lower.contains("av01")
            return !isVp && !isAv1
        }
    }
}
