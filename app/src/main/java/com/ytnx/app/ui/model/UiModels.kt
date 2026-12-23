package com.ytnx.app.ui.model

data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val meta: String,
    val duration: String,
    val thumbnailUrl: String,
    val tabId: String = "all",
    val progress: Float = 0f,
    /** browseId ของช่อง (UC...) — ว่างได้สำหรับแคช/ประวัติเก่า จะ resolve จากชื่อช่องตอนเปิดหน้า channel */
    val channelId: String = "",
)

data class CustomTab(
    val id: String,
    val label: String,
    val query: String,
)

/** QUEUED = อยู่ในคิว รอไฟล์ที่กำลังโหลดอยู่เสร็จ (โหลดพร้อมกันสูงสุด 2 ไฟล์) */
enum class DownloadState { QUEUED, RUNNING, DONE, FAILED, INTERRUPTED }

data class OfflineItem(
    val video: VideoItem,
    val quality: String,
    val sizeLabel: String,
    val progress: Float = 1f,
    /** โฟลเดอร์ภายใน filesDir/offline — null = ยังโหลดไม่จบ */
    val folder: String? = null,
    val state: DownloadState = DownloadState.DONE,
    val error: String? = null,
    /** ขนาดจริงบนดิสก์ (ไบต์) — ใช้วัดพื้นที่และจัดเรียงตามขนาด */
    val bytes: Long = 0L,
    /** เวลาที่โหลดเสร็จ (ms) — ใช้จัดเรียงตามวันที่ · 0 = ไม่รู้ (ไฟล์รุ่นเก่า) */
    val savedAt: Long = 0L,
)

/** วิธีจัดเรียงในคลังออฟไลน์ */
enum class LibrarySort { DATE, NAME, SIZE }

data class PlaylistItem(
    val id: String,
    val name: String,
    val videos: List<VideoItem> = emptyList(),
)

object SampleCatalog {
    val defaultTabs = listOf(
        CustomTab("all", "ยอดนิยม", ""),
        CustomTab("news", "ข่าว", "ข่าววันนี้ ล่าสุด"),
        CustomTab("music", "เพลง", "เพลงฮิต ฟังสบาย"),
        CustomTab("sports", "กีฬา", "ไฮไลท์กีฬา ฟุตบอล"),
        CustomTab("tech", "เทคโนโลยี", "รีวิวเทคโนโลยี ไอที"),
        CustomTab("social", "Social", "กระแสดราม่า ความคิดเห็น ล่าสุด"),
        CustomTab("ent", "บันเทิง", "ซีรี่ส์แนวตั้ง สปอยล์อนิเมะ สปอยล์หนัง"),
    )

    val videos = listOf(
        VideoItem(
            id = "jNQXAC9IVRw",
            title = "Me at the zoo (ต้นฉบับ YouTube คลิปแรก)",
            channel = "jawed",
            meta = "340M วิว · 19 ปีที่แล้ว",
            duration = "00:19",
            thumbnailUrl = "https://i.ytimg.com/vi/jNQXAC9IVRw/hqdefault.jpg",
            tabId = "all",
            progress = 0.7f,
        ),
        VideoItem(
            id = "aqz-KE-bpKQ",
            title = "Big Buck Bunny 60fps 4K — Open Movie",
            channel = "Blender Foundation",
            meta = "18M วิว · 6 ปีที่แล้ว",
            duration = "10:34",
            thumbnailUrl = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
            tabId = "nature",
            progress = 0.25f,
        ),
        VideoItem(
            id = "YE7VzlLtp-4",
            title = "Big Buck Bunny — 4K HDR Showcase",
            channel = "Blender Studio",
            meta = "9.2M วิว · 4 ปีที่แล้ว",
            duration = "09:56",
            thumbnailUrl = "https://i.ytimg.com/vi/YE7VzlLtp-4/hqdefault.jpg",
            tabId = "ai",
        ),
        VideoItem(
            id = "jfKfPfyJRdk",
            title = "lofi hip hop radio — beats to relax/study to",
            channel = "Lofi Girl",
            meta = "Live · 28K กำลังดู",
            duration = "LIVE",
            thumbnailUrl = "https://i.ytimg.com/vi/jfKfPfyJRdk/hqdefault.jpg",
            tabId = "music",
        ),
    )
}
