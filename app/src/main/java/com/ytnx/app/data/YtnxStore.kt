package com.ytnx.app.data

import android.content.Context
import android.content.SharedPreferences
import com.ytnx.app.ui.model.CustomTab
import com.ytnx.app.ui.model.DownloadState
import com.ytnx.app.ui.model.LibrarySort
import com.ytnx.app.ui.model.OfflineItem
import com.ytnx.app.ui.model.PlaylistItem
import com.ytnx.app.ui.model.SampleCatalog
import com.ytnx.app.ui.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

/** รายการประวัติ — เก็บตำแหน่งที่ดูค้างไว้เพื่อเล่นต่อ */
data class HistoryEntry(
    val video: VideoItem,
    val watchedAt: Long,
    val positionMs: Long,
    val durationMs: Long,
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val hasResume: Boolean
        get() = durationMs > 0 && positionMs > 5_000 && progress < 0.95f
}

data class YtnxSettings(
    val autoplayNext: Boolean = true,
    val keepScreenOn: Boolean = true,
    val saveHistory: Boolean = true,
    val downloadQuality: String = DEFAULT_DOWNLOAD_QUALITY,
    /** "system" | "th" | "en" — ภาษาของ UI (ดู com.ytnx.app.ui.i18n.AppLanguage) */
    val language: String = "system",
) {
    companion object {
        /** ดาวน์โหลดเฉพาะเสียง (ไม่เก็บภาพ) — ประหยัดพื้นที่/เน็ต */
        const val AUDIO_ONLY = "เสียงเท่านั้น"
        const val DEFAULT_DOWNLOAD_QUALITY = "360p"
        val DOWNLOAD_QUALITIES = listOf(AUDIO_ONLY, "360p", "480p", "720p", "1080p")
    }
}

/**
 * ที่เก็บสถานะถาวรของแอป (SharedPreferences + JSON)
 *
 * เก็บ: แท็บความสนใจ, ช่องที่ติดตาม, เพลย์ลิสต์, ไฟล์ออฟไลน์, ประวัติการดู + ตำแหน่งเล่นค้าง, ตั้งค่า
 * ทุก getter อ่านจาก prefs ตรง ๆ (เร็ว) — setter เขียนทันที จึงรอดแม้ process ถูกฆ่า
 */
object YtnxStore {

    private const val FILE = "ytnx_store_v1"
    private const val KEY_TABS = "tabs_json"
    private const val KEY_SELECTED_TAB = "selected_tab"
    private const val KEY_CHANNELS = "channels_json"
    private const val KEY_PLAYLISTS = "playlists_json"
    private const val KEY_DOWNLOADS = "downloads_json"
    private const val KEY_HISTORY = "history_json"
    private const val KEY_QUEUE = "session_queue_json"
    private const val KEY_AUTOPLAY = "settings_autoplay"
    private const val KEY_KEEP_SCREEN = "settings_keep_screen"
    private const val KEY_SAVE_HISTORY = "settings_save_history"
    private const val KEY_DOWNLOAD_QUALITY = "settings_download_quality"
    private const val KEY_QUALITY_DEFAULT_V2 = "settings_quality_default_v2"
    private const val KEY_LANGUAGE = "settings_language"
    private const val KEY_LIB_SORT = "library_sort"
    private const val KEY_LIB_SORT_DESC = "library_sort_desc"

    private const val HISTORY_LIMIT = 200
    private val lock = Any()

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        if (prefs != null) return
        appContext = context.applicationContext
        prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        // 13 ธ.ค. 2026: ค่าเริ่มต้นคุณภาพดาวน์โหลดเปลี่ยน 720p → 360p (ประหยัดเน็ต/พื้นที่)
        // ทำครั้งเดียวต่อเครื่อง — หลังจากนี้ผู้ใช้เลือกเองได้ตามปกติ
        val p = prefs ?: return
        if (!p.getBoolean(KEY_QUALITY_DEFAULT_V2, false)) {
            p.edit()
                .putString(KEY_DOWNLOAD_QUALITY, YtnxSettings.DEFAULT_DOWNLOAD_QUALITY)
                .putBoolean(KEY_QUALITY_DEFAULT_V2, true)
                .apply()
        }
    }

    private fun p(): SharedPreferences =
        prefs ?: throw IllegalStateException("YtnxStore.init() ยังไม่ถูกเรียก")

    // ---------- แท็บความสนใจ ----------

    var tabs: List<CustomTab>
        get() = runCatching {
            parseArray(p().getString(KEY_TABS, null)) { o ->
                CustomTab(o.getString("id"), o.getString("label"), o.optString("query"))
            }.ifEmpty { SampleCatalog.defaultTabs }
        }.getOrDefault(SampleCatalog.defaultTabs)
        set(value) {
            p().edit().putString(KEY_TABS, toJson(value) { tab ->
                JSONObject()
                    .put("id", tab.id)
                    .put("label", tab.label)
                    .put("query", tab.query)
            }).apply()
        }

    var selectedTabId: String
        get() = p().getString(KEY_SELECTED_TAB, "all") ?: "all"
        set(value) = p().edit().putString(KEY_SELECTED_TAB, value).apply()

    // ---------- ช่องที่ติดตาม ----------

    var subscribedChannels: List<String>
        get() = runCatching {
            val raw = p().getString(KEY_CHANNELS, null) ?: return@runCatching defaultChannels
            val arr = JSONArray(raw)
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(defaultChannels)
        set(value) = p().edit().putString(KEY_CHANNELS, JSONArray(value).toString()).apply()

    private val defaultChannels = listOf("Blender Foundation", "Lofi Girl")

    // ---------- เพลย์ลิสต์ ----------

    var playlists: List<PlaylistItem>
        get() = runCatching {
            parseArray(p().getString(KEY_PLAYLISTS, null)) { o ->
                PlaylistItem(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    videos = o.optJSONArray("videos").let { arr ->
                        if (arr == null) emptyList()
                        else List(arr.length()) { videoFromJson(arr.getJSONObject(it)) }
                    },
                )
            }.ifEmpty { defaultPlaylists }
        }.getOrDefault(defaultPlaylists)
        set(value) {
            p().edit().putString(KEY_PLAYLISTS, toJson(value) { pl ->
                JSONObject()
                    .put("id", pl.id)
                    .put("name", pl.name)
                    .put("videos", JSONArray().apply { pl.videos.forEach { put(videoToJson(it)) } })
            }).apply()
        }

    private val defaultPlaylists = listOf(
        PlaylistItem("fav", "รายการโปรด", emptyList()),
        PlaylistItem("later", "ดูภายหลัง", emptyList()),
    )

    // ---------- ไฟล์ออฟไลน์ ----------

    var downloads: List<OfflineItem>
        get() = runCatching {
            parseArray(p().getString(KEY_DOWNLOADS, null)) { o ->
                val state = when (o.optString("state", "DONE")) {
                    "DONE" -> DownloadState.DONE
                    "INTERRUPTED" -> DownloadState.INTERRUPTED
                    else -> DownloadState.INTERRUPTED
                }
                OfflineItem(
                    video = videoFromJson(o.getJSONObject("video")),
                    quality = o.optString("quality", ""),
                    sizeLabel = o.optString("size", ""),
                    progress = if (state == DownloadState.DONE) 1f else o.optDouble("progress", 0.0).toFloat(),
                    folder = o.optString("folder", null),
                    state = state,
                    error = if (state == DownloadState.INTERRUPTED) "โหลดไม่จบ — ปิดแอประหว่างดาวน์โหลด" else null,
                    bytes = o.optLong("bytes", 0L),
                    savedAt = o.optLong("savedAt", 0L),
                )
            }
        }.getOrDefault(emptyList())
        set(value) {
            p().edit().putString(
                KEY_DOWNLOADS,
                toJson(value.filter { it.state != DownloadState.FAILED && it.folder != null }) { item ->
                    JSONObject()
                        .put("video", videoToJson(item.video))
                        .put("quality", item.quality)
                        .put("size", item.sizeLabel)
                        .put("folder", item.folder)
                        .put("state", item.state.name)
                        .put("progress", item.progress.toDouble())
                        .put("bytes", item.bytes)
                        .put("savedAt", item.savedAt)
                },
            ).apply()
        }

    // ---------- การจัดเรียงในคลัง ----------

    var librarySort: LibrarySort
        get() = runCatching {
            LibrarySort.valueOf(p().getString(KEY_LIB_SORT, LibrarySort.DATE.name) ?: LibrarySort.DATE.name)
        }.getOrDefault(LibrarySort.DATE)
        set(value) = p().edit().putString(KEY_LIB_SORT, value.name).apply()

    var librarySortDesc: Boolean
        get() = p().getBoolean(KEY_LIB_SORT_DESC, true)
        set(value) = p().edit().putBoolean(KEY_LIB_SORT_DESC, value).apply()

    // ---------- คิวเล่น ----------

    var sessionQueue: List<VideoItem>
        get() = runCatching {
            parseArray(p().getString(KEY_QUEUE, null)) { videoFromJson(it) }
        }.getOrDefault(emptyList())
        set(value) {
            p().edit().putString(KEY_QUEUE, toJson(value) { videoToJson(it) }).apply()
        }

    // ---------- ประวัติ ----------

    var history: List<HistoryEntry>
        get() = runCatching {
            parseArray(p().getString(KEY_HISTORY, null)) { o ->
                HistoryEntry(
                    video = videoFromJson(o.getJSONObject("video")),
                    watchedAt = o.optLong("at"),
                    positionMs = o.optLong("pos"),
                    durationMs = o.optLong("dur"),
                )
            }
        }.getOrDefault(emptyList())
        set(value) {
            p().edit().putString(
                KEY_HISTORY,
                toJson(value.take(HISTORY_LIMIT)) { h ->
                    JSONObject()
                        .put("video", videoToJson(h.video))
                        .put("at", h.watchedAt)
                        .put("pos", h.positionMs)
                        .put("dur", h.durationMs)
                },
            ).apply()
        }

    /** เพิ่ม/อัปเดตประวัติของวิดีโอนี้ (ตัวล่าสุดอยู่บนสุด) */
    fun recordHistory(video: VideoItem, positionMs: Long, durationMs: Long) {
        synchronized(lock) {
            val current = history.filterNot { it.video.id == video.id }
            val entry = HistoryEntry(
                video = video,
                watchedAt = System.currentTimeMillis(),
                positionMs = positionMs.coerceAtLeast(0),
                durationMs = durationMs.coerceAtLeast(0),
            )
            history = listOf(entry) + current
        }
    }

    fun historyFor(videoId: String): HistoryEntry? = history.firstOrNull { it.video.id == videoId }

    fun clearHistory() {
        history = emptyList()
    }

    // ---------- ตั้งค่า ----------

    var settings: YtnxSettings
        get() = YtnxSettings(
            autoplayNext = p().getBoolean(KEY_AUTOPLAY, true),
            keepScreenOn = p().getBoolean(KEY_KEEP_SCREEN, true),
            saveHistory = p().getBoolean(KEY_SAVE_HISTORY, true),
            downloadQuality = p().getString(KEY_DOWNLOAD_QUALITY, YtnxSettings.DEFAULT_DOWNLOAD_QUALITY)
                ?: YtnxSettings.DEFAULT_DOWNLOAD_QUALITY,
            language = p().getString(KEY_LANGUAGE, "system") ?: "system",
        )
        set(value) {
            p().edit()
                .putBoolean(KEY_AUTOPLAY, value.autoplayNext)
                .putBoolean(KEY_KEEP_SCREEN, value.keepScreenOn)
                .putBoolean(KEY_SAVE_HISTORY, value.saveHistory)
                .putString(KEY_DOWNLOAD_QUALITY, value.downloadQuality)
                .putString(KEY_LANGUAGE, value.language)
                .apply()
        }

    // ---------- แคชฟีดบนดิสก์ (เปิดแอปแล้วเห็นเนื้อหาทันที ไม่ต้องรอเน็ต) ----------

    /** แคชฟีดพร้อมเวลาที่บันทึก — savedAt=0 คือแคชรุ่นเก่าที่ไม่มีเวลา (ถือว่าเก่าแล้ว) */
    data class FeedCache(val savedAt: Long, val videos: List<VideoItem>)

    private fun feedCacheDir(): java.io.File? =
        appContext?.let { java.io.File(it.filesDir, "feed_cache") }

    fun readFeedCache(key: String): FeedCache = runCatching {
        val file = java.io.File(feedCacheDir(), "feed_" + key.hashCode() + ".json")
        if (!file.isFile) return FeedCache(0L, emptyList())
        when (val root = org.json.JSONTokener(file.readText()).nextValue()) {
            is JSONObject -> FeedCache(
                savedAt = root.optLong("at", 0L),
                videos = parseArray(root.optJSONArray("items")?.toString()) { videoFromJson(it) },
            )
            // แคชรุ่น 0.4-m1 เก็บเป็น array ล้วน ไม่มีเวลา → ต้องรีเฟรช
            is JSONArray -> FeedCache(0L, parseArray(root.toString()) { videoFromJson(it) })
            else -> FeedCache(0L, emptyList())
        }
    }.getOrDefault(FeedCache(0L, emptyList()))

    fun writeFeedCache(key: String, videos: List<VideoItem>) {
        runCatching {
            val dir = feedCacheDir() ?: return
            dir.mkdirs()
            val file = java.io.File(dir, "feed_" + key.hashCode() + ".json")
            // เขียนไฟล์ชั่วคราวแล้ว rename — กันอ่านไฟล์ครึ่ง ๆ หลัง process ตายกลางคัน
            val tmp = java.io.File(dir, file.name + ".tmp")
            val payload = JSONObject()
                .put("at", System.currentTimeMillis())
                .put("items", JSONArray().apply { videos.take(30).forEach { put(videoToJson(it)) } })
            tmp.writeText(payload.toString())
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    fun clearFeedCache() {
        runCatching { feedCacheDir()?.deleteRecursively() }
    }

    // ---------- JSON helpers ----------

    fun videoToJson(v: VideoItem): JSONObject = JSONObject()
        .put("id", v.id)
        .put("title", v.title)
        .put("channel", v.channel)
        .put("meta", v.meta)
        .put("duration", v.duration)
        .put("thumb", v.thumbnailUrl)
        .put("tabId", v.tabId)
        .put("progress", v.progress.toDouble())
        .put("channelId", v.channelId)

    fun videoFromJson(o: JSONObject): VideoItem = VideoItem(
        id = o.optString("id"),
        title = o.optString("title"),
        channel = o.optString("channel"),
        meta = o.optString("meta"),
        duration = o.optString("duration"),
        thumbnailUrl = o.optString("thumb"),
        tabId = o.optString("tabId", "all"),
        progress = o.optDouble("progress", 0.0).toFloat(),
        channelId = o.optString("channelId"),
    )

    private fun <T> parseArray(raw: String?, mapper: (JSONObject) -> T): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<T>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            runCatching { out += mapper(obj) }
        }
        return out
    }

    private fun <T> toJson(items: List<T>, mapper: (T) -> JSONObject): String =
        JSONArray().apply { items.forEach { put(mapper(it)) } }.toString()
}
