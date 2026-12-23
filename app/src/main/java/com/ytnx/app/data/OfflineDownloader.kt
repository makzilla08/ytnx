package com.ytnx.app.data

import android.content.Context
import com.ytnx.app.i18n.Lang
import com.ytnx.app.ui.model.VideoItem
import com.ytnx.player.HlsAudioTracks
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DownloadCancelled : Exception(Lang.tl("ยกเลิกการดาวน์โหลดแล้ว", "Download cancelled"))

data class DownloadResult(
    val folder: String,
    val quality: String,
    val bytes: Long,
    val segmentCount: Int,
)

/**
 * ดาวน์โหลด HLS ไว้เล่นออฟไลน์ — ไม่พึ่ง Media3 DownloadService
 *
 * วิธี: ดึง master playlist → เลือก variant (<= maxWidth) + audio rendition
 * → ดาวน์โหลดทุก segment/init/key ลงโฟลเดอร์ของวิดีโอ → เขียน playlist ใหม่ให้ชี้ไฟล์ในเครื่อง
 * → เล่นด้วย HlsMediaSource จาก master.m3u8 (relative URI เป็นไฟล์ในเครื่อง)
 *
 * ข้อจำกัด: ไม่รองรับ EXT-X-BYTERANGE และไม่รองรับไลฟ์สตรีม (ต้องมี playlist แบบ VOD)
 */
object OfflineDownloader {

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun folderFor(context: Context, videoId: String): File =
        File(File(context.filesDir, "offline"), videoId)

    fun masterFile(context: Context, videoId: String): File =
        File(folderFor(context, videoId), "master.m3u8")

    fun thumbFile(context: Context, videoId: String): File =
        File(folderFor(context, videoId), "thumb.jpg")

    /** URI รูปปกสำหรับเล่นออฟไลน์ — ใช้ไฟล์ในเครื่องถ้ามี ไม่งั้นคืน URL เดิม */
    fun thumbModel(context: Context, videoId: String, fallback: String): Any {
        val file = thumbFile(context, videoId)
        return if (file.isFile) file else fallback
    }

    fun historyThumbFile(context: Context, videoId: String): File =
        File(File(context.filesDir, "thumbs"), "$videoId.jpg")

    /** เก็บรูปปกรายการประวัติไว้ดูออฟไลน์ (เรียกครั้งเดียวต่อวิดีโอ) */
    fun cacheHistoryThumb(context: Context, videoId: String, url: String?) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        val target = historyThumbFile(context, videoId)
        if (target.isFile) return
        target.parentFile?.mkdirs()
        runCatching { fetchToFile(url, target, AtomicBoolean(false)) {} }
    }

    /** รูปปกของรายการประวัติ: ไฟล์ออฟไลน์ > ไฟล์ประวัติ > URL */
    fun historyThumbModel(context: Context, videoId: String, fallback: String): Any = when {
        thumbFile(context, videoId).isFile -> thumbFile(context, videoId)
        historyThumbFile(context, videoId).isFile -> historyThumbFile(context, videoId)
        else -> fallback
    }

    fun isDownloaded(context: Context, videoId: String): Boolean =
        masterFile(context, videoId).isFile

    /**
     * พื้นที่ที่ไฟล์ออฟไลน์ใช้จริง (ไบต์) — เดินไฟล์ทุกไฟล์
     *
     * ระวัง: คลังจริงบนเครื่องมี ~150,000 ไฟล์ (18 GB) → เดินรอบหนึ่งใช้เวลา ~9 วินาที
     * (วัดจริงบน Infinix 15 ธ.ค. 2026) ห้ามเรียกบน main thread และไม่ควรเรียกทุกครั้งที่เปิดแอป
     * → ใช้ [cachedBytes] ตอนเปิดแอป, เรียกตัวนี้เฉพาะเมื่อแคชถูกทำเครื่องหมายว่าเก่า ([invalidateBytes])
     */
    fun totalBytes(context: Context): Long = scanStorage(context).totalBytes

    /** ผลการเดินดูโฟลเดอร์ออฟไลน์หนึ่งรอบ: ขนาดรวม + ขนาดแยกตามคลิป */
    data class StorageScan(val totalBytes: Long, val perVideo: Map<String, Long>)

    /**
     * เดินไฟล์ทุกไฟล์ครั้งเดียว ได้ทั้งขนาดรวมและขนาดต่อคลิป
     * (ใช้เติมข้อมูลให้รายการเก่าที่ไม่มีขนาดบันทึกไว้ — งานหนัก เรียกจาก background เท่านั้น)
     */
    fun scanStorage(context: Context): StorageScan {
        val root = File(context.filesDir, "offline")
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return StorageScan(0L, emptyMap())
        var total = 0L
        val per = HashMap<String, Long>(dirs.size)
        for (dir in dirs) {
            var size = 0L
            dir.walkTopDown().forEach { if (it.isFile) size += it.length() }
            per[dir.name] = size
            total += size
        }
        return StorageScan(total, per)
    }

    /** เวลาที่ไฟล์ออฟไลน์ถูกเขียนครั้งล่าสุด — ใช้เป็น "วันที่โหลด" ของรายการเก่า */
    fun savedAtMillis(context: Context, videoId: String): Long =
        masterFile(context, videoId).lastModified()

    // ---------- แคชขนาดพื้นที่ (กันเปิดแอปช้าเพราะเดินไฟล์แสนไฟล์) ----------

    private const val PREFS = "ytnx_offline_v1"
    private const val KEY_BYTES = "offline_bytes"
    private const val KEY_DIRTY = "offline_bytes_dirty"

    /** ขนาดที่แคชไว้ — อ่านได้ทันที (ไม่แตะดิสก์) */
    fun cachedBytes(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_BYTES, 0L)

    /** ทำเครื่องหมายว่าแคชเก่า (เรียกหลังดาวน์โหลดเสร็จ/ลบไฟล์) */
    fun invalidateBytes(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_DIRTY, true).apply()
    }

    /**
     * คืนขนาดพื้นที่: ใช้แคชถ้ายังไม่เก่า ไม่งั้นเดินไฟล์จริง (งานหนัก) แล้วเก็บลงแคช
     * เรียกจาก background thread เท่านั้น
     */
    fun refreshBytesIfNeeded(context: Context): Long {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cached = p.getLong(KEY_BYTES, 0L)
        if (!p.getBoolean(KEY_DIRTY, false) && cached > 0L) return cached
        val bytes = totalBytes(context)
        p.edit().putLong(KEY_BYTES, bytes).putBoolean(KEY_DIRTY, false).apply()
        return bytes
    }

    /** เก็บค่าที่วัดได้ลงแคช (ให้การเปิดแอปครั้งต่อไปไม่ต้องเดินไฟล์) */
    fun storeBytes(context: Context, bytes: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_BYTES, bytes).putBoolean(KEY_DIRTY, false).apply()
    }

    fun delete(context: Context, videoId: String) {
        folderFor(context, videoId).deleteRecursively()
    }

    /**
     * ลบโฟลเดอร์ที่โหลดไม่จบ (ไม่มี master.m3u8) — เรียกตอนเปิดแอป
     * กันไฟล์ครึ่ง ๆ กลาง ๆ กินพื้นที่เมื่อ process ถูกฆ่า/ผู้ใช้ปิดแอประหว่างโหลด
     */
    fun cleanupOrphans(context: Context): Int {
        val root = File(context.filesDir, "offline")
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return 0
        var removed = 0
        for (dir in dirs) {
            if (!File(dir, "master.m3u8").isFile) {
                if (dir.deleteRecursively()) removed++
            }
        }
        return removed
    }

    fun download(
        context: Context,
        video: VideoItem,
        hlsUrl: String,
        maxWidth: Int = 1280,
        /** true = เก็บเฉพาะเสียงต้นฉบับ (ไม่โหลดภาพ) */
        audioOnly: Boolean = false,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): DownloadResult {
        val dir = folderFor(context, video.id).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        try {
            val masterText = getText(hlsUrl)
            val master = parseMaster(masterText, hlsUrl)
            onProgress(0.02f, Lang.tl("เลือกคุณภาพ", "Select a quality"))

            if (audioOnly) {
                val audio = HlsAudioTracks.pickOriginal(master.audio, null)
                    ?: throw IllegalStateException(Lang.tl("คลิปนี้ไม่มีแทร็กเสียงแยกให้โหลด", "This video has no separate audio track to download"))
                android.util.Log.i("ytnx", Lang.tl("ดาวน์โหลดเฉพาะเสียง: ${audio.name} (${audio.language})", "Downloading audio only: ${audio.name} (${audio.language})"))
                var audioBytes = 0L
                val stats = downloadPlaylist(audio.uri, dir, "audio", cancelled) { b ->
                    audioBytes += b
                    onProgress(0.05f + 0.9f * (audioBytes.toFloat() / 8_000_000f), Lang.tl("เสียง ${humanSize(audioBytes)}", "Audio ${humanSize(audioBytes)}"))
                }
                writeAudioOnlyMaster(dir, audio)
                saveThumbnail(video.thumbnailUrl, File(dir, "thumb.jpg"))
                onProgress(1f, Lang.tl("เสร็จแล้ว", "Finished"))
                return DownloadResult(
                    folder = dir.name,
                    quality = YtnxSettings.AUDIO_ONLY,
                    bytes = audioBytes,
                    segmentCount = stats.segments,
                )
            }

            val variant = pickVariant(master.variants, maxWidth)
            // เสียงต้นฉบับเท่านั้น — YouTube ส่งเสียงพากย์อัตโนมัติ (dubbed-auto) มาเป็นตัวแรกด้วย
            val audio = HlsAudioTracks.pickOriginal(master.audio, variant.audioGroup)
            android.util.Log.i("ytnx", "ดาวน์โหลดเสียง: ${audio?.name} (${audio?.language}) dubbed=${audio?.isDubbed}")

            val totalUnits = 1 + (if (audio != null) 1 else 0)
            var done = 0
            var bytes = 0L
            var segments = 0

            fun step() {
                done++
                onProgress(0.05f + 0.9f * (done.toFloat() / totalUnits), Lang.tl("ดาวน์โหลด ${done}/${totalUnits}", "Downloading ${done}/${totalUnits}"))
            }

            if (audio != null) {
                val r = downloadPlaylist(audio.uri, dir, "audio", cancelled) { b ->
                    bytes += b
                    onProgress(0.05f + 0.9f * (done.toFloat() / totalUnits), Lang.tl("เสียง ${humanSize(bytes)}", "Audio ${humanSize(bytes)}"))
                }
                segments += r.segments
                step()
            }

            val videoStats = downloadPlaylist(variant.uri, dir, "video", cancelled) { b ->
                bytes += b
                onProgress(0.05f + 0.9f * (done.toFloat() / totalUnits), Lang.tl("วิดีโอ ${humanSize(bytes)}", "Video ${humanSize(bytes)}"))
            }
            segments += videoStats.segments
            step()

            val quality = if (variant.height > 0) "${variant.height}p" else "auto"
            writeMaster(dir, variant, audio, quality)
            saveThumbnail(video.thumbnailUrl, File(dir, "thumb.jpg"))
            onProgress(1f, Lang.tl("เสร็จแล้ว", "Finished"))

            return DownloadResult(
                folder = dir.name,
                quality = quality,
                bytes = bytes,
                segmentCount = segments,
            )
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    // ---------- playlist ----------

    private class Variant(
        val uri: String,
        val bandwidth: Long,
        val width: Int,
        val height: Int,
        val codecs: String,
        val audioGroup: String?,
    )

    private class Master(val variants: List<Variant>, val audio: List<HlsAudioTracks.Audio>)

    private fun parseMaster(text: String, baseUrl: String): Master {
        if (!text.contains("#EXT-X-STREAM-INF")) {
            // เป็น media playlist เดี่ยว (ไม่มีเสียงแยก) — ใช้เป็น variant เดียว
            return Master(
                variants = listOf(Variant(baseUrl, 0, 0, 0, "", null)),
                audio = emptyList(),
            )
        }
        val variants = mutableListOf<Variant>()
        var pendingInf: Map<String, String>? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-STREAM-INF:") -> pendingInf = HlsAudioTracks.parseAttrs(line.substringAfter(":"))
                line.isEmpty() || line.startsWith("#") -> Unit
                pendingInf != null -> {
                    val a = pendingInf!!
                    val res = a["RESOLUTION"].orEmpty()
                    val w = res.substringBefore("x").toIntOrNull() ?: 0
                    val h = res.substringAfter("x", "").toIntOrNull() ?: 0
                    variants += Variant(
                        uri = resolve(baseUrl, line),
                        bandwidth = a["BANDWIDTH"]?.toLongOrNull() ?: 0L,
                        width = w,
                        height = h,
                        codecs = a["CODECS"].orEmpty(),
                        audioGroup = a["AUDIO"],
                    )
                    pendingInf = null
                }
            }
        }
        if (variants.isEmpty()) throw IllegalStateException(Lang.tl("ไม่พบคุณภาพวิดีโอใน playlist", "No video quality found in the playlist"))
        val audio = HlsAudioTracks.audiosIn(text).map { it.copy(uri = resolve(baseUrl, it.uri)) }
        return Master(variants, audio)
    }

    private fun pickVariant(variants: List<Variant>, maxWidth: Int): Variant {
        val eligible = variants.filter { it.width == 0 || it.width <= maxWidth }
        val pool = eligible.ifEmpty { variants }
        return pool.maxByOrNull { it.bandwidth } ?: variants.first()
    }

    private class PlaylistStats(val fileName: String, val segments: Int)

    private fun downloadPlaylist(
        url: String,
        dir: File,
        prefix: String,
        cancelled: AtomicBoolean,
        onBytes: (Long) -> Unit,
    ): PlaylistStats {
        val text = getText(url)
        if (text.contains("#EXT-X-BYTERANGE")) {
            throw IllegalStateException(Lang.tl("สตรีมนี้ใช้ byte-range ซึ่งยังไม่รองรับ", "This stream uses byte-range, which isn't supported yet"))
        }
        val lines = text.lines()
        val total = lines.count { it.isNotBlank() && !it.trimStart().startsWith("#") }
        if (total == 0) throw IllegalStateException(Lang.tl("playlist ว่าง", "Empty playlist"))

        val out = StringBuilder()
        var index = 0
        var initIndex = 0
        var keyIndex = 0

        for (raw in lines) {
            val line = raw.trim()
            when {
                line.isEmpty() -> out.append('\n')

                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = HlsAudioTracks.parseAttrs(line.substringAfter(":"))
                    val keyUri = attrs["URI"]
                    if (keyUri == null || attrs["METHOD"] == "NONE") {
                        out.append(line).append('\n')
                    } else {
                        val name = "${prefix}_key_${keyIndex++}.bin"
                        fetchToFile(resolve(url, keyUri), File(dir, name), cancelled, onBytes)
                        val replaced = line.replace("URI=\"$keyUri\"", "URI=\"$name\"")
                        out.append(replaced).append('\n')
                    }
                }

                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = HlsAudioTracks.parseAttrs(line.substringAfter(":"))
                    val mapUri = attrs["URI"]
                    if (mapUri == null) {
                        out.append(line).append('\n')
                    } else {
                        val name = "${prefix}_init_${initIndex++}.mp4"
                        fetchToFile(resolve(url, mapUri), File(dir, name), cancelled, onBytes)
                        val replaced = line.replace("URI=\"$mapUri\"", "URI=\"$name\"")
                        out.append(replaced).append('\n')
                    }
                }

                line.startsWith("#") -> out.append(line).append('\n')

                else -> {
                    val segUri = resolve(url, line)
                    val ext = segUri.substringBefore('?').substringAfterLast('.', "ts").take(4)
                    val name = "${prefix}_${index.toString().padStart(5, '0')}.$ext"
                    fetchToFile(segUri, File(dir, name), cancelled, onBytes)
                    out.append(name).append('\n')
                    index++
                }
            }
        }

        val fileName = "$prefix.m3u8"
        File(dir, fileName).writeText(out.toString())
        return PlaylistStats(fileName, index)
    }

    private fun writeMaster(dir: File, variant: Variant, audio: HlsAudioTracks.Audio?, quality: String) {
        val sb = StringBuilder()
        sb.append("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-INDEPENDENT-SEGMENTS\n")
        if (audio != null) {
            sb.append(audioMediaLine(audio)).append('\n')
        }
        val codecs = variant.codecs.ifBlank {
            if (audio != null) "avc1.64001f,mp4a.40.2" else "avc1.64001f"
        }
        val res = if (variant.width > 0 && variant.height > 0) ",RESOLUTION=${variant.width}x${variant.height}" else ""
        val audioAttr = if (audio != null) ",AUDIO=\"aud\"" else ""
        val bw = variant.bandwidth.takeIf { it > 0 } ?: 2_000_000L
        sb.append("#EXT-X-STREAM-INF:BANDWIDTH=$bw,CODECS=\"$codecs\"$res$audioAttr\n")
        sb.append("video.m3u8\n")
        File(dir, "master.m3u8").writeText(sb.toString())
        File(dir, ".ytnx").writeText("$quality\n")
    }

    /** master สำหรับไฟล์ "เสียงเท่านั้น": variant เดียวที่เป็น audio playlist */
    private fun writeAudioOnlyMaster(dir: File, audio: HlsAudioTracks.Audio) {
        val sb = StringBuilder()
        sb.append("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-INDEPENDENT-SEGMENTS\n")
        sb.append("#EXT-X-STREAM-INF:BANDWIDTH=128000,CODECS=\"mp4a.40.2\"\n")
        sb.append("audio.m3u8\n")
        File(dir, "master.m3u8").writeText(sb.toString())
        File(dir, ".ytnx").writeText("${YtnxSettings.AUDIO_ONLY}\n")
    }

    /** บรรทัด #EXT-X-MEDIA ของเสียงในเครื่อง — เก็บชื่อ/ภาษาเดิมไว้ให้เห็นว่าเป็น "ต้นฉบับ" */
    private fun audioMediaLine(audio: HlsAudioTracks.Audio): String {
        val name = audio.name.ifBlank { "เสียงต้นฉบับ" }.replace("\"", "")
        val lang = if (audio.language.isNotBlank()) ",LANGUAGE=\"${audio.language}\"" else ""
        return "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"aud\",NAME=\"$name\"$lang,DEFAULT=YES,AUTOSELECT=YES,URI=\"audio.m3u8\""
    }

    // ---------- http ----------

    private fun saveThumbnail(url: String?, target: File) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        // รูปปกไม่สำคัญเท่าวิดีโอ — พังก็ข้าม
        runCatching { fetchToFile(url, target, AtomicBoolean(false)) {} }
    }

    private fun getText(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException(Lang.tl("HTTP ${resp.code} — ดาวน์โหลดไม่สำเร็จ", "HTTP ${resp.code} — download failed"))
            return resp.body?.string() ?: throw IllegalStateException(Lang.tl("ไม่ได้รับข้อมูล playlist", "No playlist data received"))
        }
    }

    private fun fetchToFile(url: String, target: File, cancelled: AtomicBoolean, onBytes: (Long) -> Unit) {
        var attempt = 0
        while (true) {
            if (cancelled.get()) throw DownloadCancelled()
            try {
                val req = Request.Builder().url(url).header("User-Agent", UA).build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException(Lang.tl("body ว่าง", "Empty body"))
                    target.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        var written = 0L
                        while (body.byteStream().read(buf).also { read = it } > 0) {
                            if (cancelled.get()) throw DownloadCancelled()
                            out.write(buf, 0, read)
                            written += read
                        }
                        onBytes(written)
                    }
                }
                return
            } catch (e: DownloadCancelled) {
                throw e
            } catch (e: Exception) {
                attempt++
                if (attempt >= 3) throw e
                Thread.sleep(300L * attempt)
            }
        }
    }

    private fun resolve(baseUrl: String, candidate: String): String {
        if (candidate.startsWith("http://") || candidate.startsWith("https://")) return candidate
        val base = baseUrl.substringBefore('?')
        return base.substringBeforeLast('/') + "/" + candidate
    }

    fun humanSize(bytes: Long): String = when {
        bytes >= 1L shl 30 -> String.format("%.1f GB", bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> String.format("%.0f MB", bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> String.format("%.0f KB", bytes / (1L shl 10).toDouble())
        else -> "$bytes B"
    }
}
