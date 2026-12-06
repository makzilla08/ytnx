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
     * เลือกสตรีมที่จะเล่น (M0): HLS ก่อน (ครบ audio+video ไม่ต้อง merge) > muxed ดีสุด > video-only ดีสุด
     * @return Triple(url, mimeType, isHls) หรือ null ถ้าไม่มีอะไรเล่นได้
     */
    fun bestPlayable(): Triple<String, String, Boolean>? {
        hlsUrl?.let { return Triple(it, "application/x-mpegURL", true) }
        muxed.maxByOrNull { it.bitrate }?.let { return Triple(it.url, it.mimeType, false) }
        videoOnly.sortedWith(compareByDescending<StreamFormat> { it.height }.thenByDescending { it.bitrate })
            .firstOrNull()?.let { return Triple(it.url, it.mimeType, false) }
        return null
    }
}

class YtExtractionException(message: String, cause: Throwable? = null) : Exception(message, cause)
