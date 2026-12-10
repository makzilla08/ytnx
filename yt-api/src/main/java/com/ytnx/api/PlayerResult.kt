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
     * เลือกสตรีมที่จะเล่น: HLS ก่อน > muxed H.264 > video-only H.264
     * ข้าม VP9 (video/x-vnd.on2.vp9) เพราะ HW decoder บน MediaTek ค้างบ่อย (Error 0x80000000)
     * @return Triple(url, mimeType, isHls) หรือ null ถ้าไม่มีอะไรเล่นได้
     */
    fun bestPlayable(): Triple<String, String, Boolean>? {
        // 1. HLS (มักเป็น H.264 แล้ว ไม่ต้องแยก audio/video)
        hlsUrl?.let { return Triple(it, "application/x-mpegURL", true) }

        // 2. muxed H.264 เท่านั้น — กรอง VP9 ออก
        val h264Muxed = muxed.filter { it.mimeType.contains("avc") || it.mimeType.contains("mp4") && !it.mimeType.contains("vp9") }
        h264Muxed.maxByOrNull { it.bitrate }?.let { return Triple(it.url, it.mimeType, false) }

        // 3. video-only H.264
        val h264VideoOnly = videoOnly.filter { it.mimeType.contains("avc") || it.mimeType.contains("mp4") && !it.mimeType.contains("vp9") }
        h264VideoOnly.sortedWith(compareByDescending<StreamFormat> { it.height }.thenByDescending { it.bitrate })
            .firstOrNull()?.let { return Triple(it.url, it.mimeType, false) }

        // 4. Fallback: ถ้ามีแต่ VP9 ให้ลองเล่นดู (บางเครื่องเล่นได้)
        muxed.maxByOrNull { it.bitrate }?.let { return Triple(it.url, it.mimeType, false) }
        videoOnly.sortedWith(compareByDescending<StreamFormat> { it.height }.thenByDescending { it.bitrate })
            .firstOrNull()?.let { return Triple(it.url, it.mimeType, false) }

        return null
    }
}

class YtExtractionException(message: String, cause: Throwable? = null) : Exception(message, cause)
