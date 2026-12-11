package com.ytnx.api

/**
 * ผลลัพธ์จากการเรียก Innertube `/player` ด้วย client VISIONOS
 *
 * กฎเหล็ก: ห้ามมี field หรือ code path ใดอ่านข้อมูลโฆษณา
 * (adPlacements / adSlots / playerAds / adBreak) เด็ดขาด — "ไม่มีโฆษณา = ข้อมูลที่เราไม่เคยอ่าน"
 */
data class StreamFormat(
    val url: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val itag: Int,
)

data class PlayerResult(
    val videoId: String,
    val title: String,
    val author: String,
    val durationSec: Long,
    val hlsUrl: String?,
    val dashUrl: String?,
    val muxed: List<StreamFormat>,
    val videoOnly: List<StreamFormat>,
    val audioOnly: List<StreamFormat>,
) {
    /**
     * เลือกสตรีมที่จะเล่น: HLS (กรอง AVC แล้วที่ MediaSourceFactory) > muxed AVC > video-only AVC > อื่น ๆ
     * เลี่ยง VP9/AV1 ก่อน เพราะ HW decoder บน MediaTek (Infinix X6532) ค้าง/พังกลางเรื่อง
     * (logcat 11 ธ.ค. 2026: MediaCodecVideoRenderer error ... video/x-vnd.on2.vp9)
     * @return Triple(url, mimeType, isHls) หรือ null ถ้าไม่มีอะไรเล่นได้
     */
    fun bestPlayable(): Triple<String, String, Boolean>? {
        // 1. HLS — MediaSourceFactory จะตัด variant ที่เป็น VP9/AV1 ให้อัตโนมัติ
        hlsUrl?.let { return Triple(it, "application/x-mpegURL", true) }

        // 2. muxed ที่เป็น AVC (มีทั้งภาพ+เสียงในไฟล์เดียว)
        muxed.filter { it.isAvc() }.maxByOrNull { it.bitrate }
            ?.let { return Triple(it.url, it.baseMime(), false) }

        // 3. video-only AVC ความละเอียดสูงสุด
        videoOnly.filter { it.isAvc() }
            .maxWithOrNull(compareBy<StreamFormat> { it.height }.thenBy { it.bitrate })
            ?.let { return Triple(it.url, it.baseMime(), false) }

        // 4. Fallback: ไม่มี AVC เลย → ใช้ที่ดีที่สุดเท่าที่มี (VP9/AV1)
        muxed.maxByOrNull { it.bitrate }?.let { return Triple(it.url, it.baseMime(), false) }
        videoOnly.maxWithOrNull(compareBy<StreamFormat> { it.height }.thenBy { it.bitrate })
            ?.let { return Triple(it.url, it.baseMime(), false) }
        return null
    }

    private fun StreamFormat.isAvc(): Boolean = mimeType.contains("avc", ignoreCase = true)

    private fun StreamFormat.baseMime(): String = mimeType.substringBefore(";").trim()
}

class YtExtractionException(message: String, cause: Throwable? = null) : Exception(message, cause)
