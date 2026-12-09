package com.ytnx.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Innertube client — ดึงสตรีม YouTube ผ่าน client VISIONOS (id 101)
 *
 * สเปกทั้งหมดมาจากการวัดจาก source NewPipeExtractor (ดู KNOWLEDGE.md §6.1):
 * - POST youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t=<12-char>&id=<videoId>
 * - visitorData บังคับ: POST www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false ก่อนเสมอ
 * - Header: User-Agent (visionOS) + X-Goog-Api-Format-Version: 2
 * - Body: context{client{VISIONOS/1.04, WATCH, MOBILE, Apple/RealityDevice17,1, visionOS/26.6.0.23O770}}
 *         + videoId + contentCheckOk + racyCheckOk + cpn
 *
 * ห้ามอ่านฟิลด์โฆษณาใด ๆ (กฎเหล็กใน DESIGN-REQUIREMENTS.md FR-2)
 */
class InnertubeClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    companion object {
        private const val PLAYER_URL = "https://youtubei.googleapis.com/youtubei/v1/player"
        private const val VISITOR_ID_URL = "https://www.youtube.com/youtubei/v1/visitor_id"
        private const val NEXT_URL = "https://www.youtube.com/youtubei/v1/next"
        private const val PRETTY_PRINT = "prettyPrint=false"

        private const val CLIENT_NAME = "VISIONOS"
        private const val CLIENT_VERSION = "1.04"
        private const val DEVICE_MODEL = "RealityDevice17,1"
        private const val OS_VERSION = "26.6.0.23O770"
        private const val UA_VERSION = "26_6_0"

        // CPN alphabet (วัดจาก NewPipe) — ใช้สร้าง t param (12 ตัว) และ cpn (16 ตัว)
        private const val CPN_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        private const val SEARCH_CACHE_MS = 5 * 60 * 1000L

        /**
         * พารามิเตอร์ search (protobuf base64) — วัดจริงจาก YouTube WEB 12/2026
         * NEWEST: เรียงตามวันที่อัปโหลด + กรอง "สัปดาห์นี้" + ชนิดวิดีโอ
         *         → คลิปล่าสุดจริงและมีพอให้ฟีดไม่เหลือชิ้นเดียว (แบบเดิมกรองแค่ "วันนี้")
         * POPULAR: เรียงตามยอดวิว + กรอง "สัปดาห์นี้" + ชนิดวิดีโอ
         *         → ยอดนิยมที่ยังสด ไม่ดึงคลิปหลายปีก่อนเข้ามาปน
         * (ถ้าใส่ type filter ผิดลำดับ YouTube จะตอบว่าง/ไม่เรียง — ลำดับฟิลด์จึงสำคัญ)
         */
        private const val SP_NEWEST = "CAISBAgDEAE="
        private const val SP_POPULAR = "CAMSBAgDEAE="

        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    /**
     * วิธีเรียงผลค้นหา — ฟีดผสมทั้งสามแบบเพื่อให้ได้ทั้งของใหม่ ตรงเรื่อง และยอดนิยม
     * RELEVANCE = ค่าเริ่มต้นของ YouTube (ไม่ต้องส่ง params)
     */
    enum class SearchSort(internal val params: String?) {
        RELEVANCE(null),
        NEWEST(SP_NEWEST),
        POPULAR(SP_POPULAR),
    }

    @Volatile private var visitorData: String? = null

    /**
     * cache ผลค้นหา 5 นาที — ลดงานเน็ต/ถอดรหัสซ้ำเมื่อสลับแท็บไปมา (ทีวีช้า)
     * ใช้ ConcurrentHashMap เพราะตอนเปิดแอปยิง 2 คำค้นพร้อมกัน
     */
    private val searchCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<SearchResultItem>>>()

    private val hl: String = Locale.getDefault().language.ifBlank { "en" }
    private val gl: String = Locale.getDefault().country.ifBlank { "US" }
    private val userAgent: String =
        "com.google.visionos.youtube/$CLIENT_VERSION($DEVICE_MODEL; U; CPU visionOS $UA_VERSION like Mac OS X; $gl)"

    /** ดึงสตรีมของวิดีโอ — retry 1 ครั้งด้วย visitorData ใหม่ถ้า player ล้ม */
    @Synchronized
    fun fetch(videoId: String): PlayerResult {
        val vd = visitorData ?: fetchVisitorData().also { visitorData = it }
        return try {
            playerRequest(videoId, vd)
        } catch (e: Exception) {
            // visitorData อาจถูกเพิกเฉย → ขอใหม่แล้วยิงซ้ำ 1 ครั้ง
            val fresh = fetchVisitorData()
            visitorData = fresh
            playerRequest(videoId, fresh)
        }
    }

    private fun buildContext(visitor: String?): JSONObject {
        val client = JSONObject()
            .put("clientName", CLIENT_NAME)
            .put("clientVersion", CLIENT_VERSION)
            .put("clientScreen", "WATCH")
            .put("platform", "MOBILE")
            .put("deviceMake", "Apple")
            .put("deviceModel", DEVICE_MODEL)
            .put("osName", "visionOS")
            .put("osVersion", OS_VERSION)
        if (visitor != null) client.put("visitorData", visitor)

        return JSONObject()
            .put("client", client)
            .put("hl", hl)
            .put("gl", gl)
            .put("utcOffsetMinutes", 0)
            .put(
                "request",
                JSONObject()
                    .put("internalExperimentFlags", JSONArray())
                    .put("useSsl", true),
            )
            .put("user", JSONObject().put("lockedSafetyMode", false))
    }

    private fun randomNonce(len: Int): String = buildString(len) {
        repeat(len) { append(CPN_ALPHABET[java.util.concurrent.ThreadLocalRandom.current().nextInt(CPN_ALPHABET.length)]) }
    }

    private fun post(url: String, body: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("X-Goog-Api-Format-Version", "2")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        http.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw YtExtractionException("HTTP ${resp.code} จาก ${url.substringBefore("?")}: ${text.take(300)}")
            }
            if (text.length < 50) throw YtExtractionException("response สั้นผิดปกติ (${text.length} bytes)")
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                throw YtExtractionException("response ไม่ใช่ JSON: ${text.take(200)}", e)
            }
        }
    }

    private fun fetchVisitorData(): String {
        val body = JSONObject().put("context", buildContext(null))
        val json = post("$VISITOR_ID_URL?$PRETTY_PRINT", body)
        val vd = json.optJSONObject("responseContext")?.optString("visitorData").orEmpty()
        if (vd.isEmpty()) throw YtExtractionException("ไม่ได้ visitorData")
        return vd
    }

    private fun playerRequest(videoId: String, visitor: String): PlayerResult {
        val cpn = randomNonce(16)
        val t = randomNonce(12)
        val body = JSONObject()
            .put("context", buildContext(visitor))
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .put("cpn", cpn)

        val url = "$PLAYER_URL?$PRETTY_PRINT&t=$t&id=$videoId"
        val json = post(url, body)

        // ===== parse: อ่านเฉพาะ playabilityStatus / videoDetails / streamingData / captions เท่านั้น =====
        val playability = json.optJSONObject("playabilityStatus")
        val status = playability?.optString("status").orEmpty()
        if (status.isNotEmpty() && status != "OK") {
            val reason = playability?.optString("reason").orEmpty().ifBlank { status }
            throw YtExtractionException("เล่นไม่ได้ ($status): $reason")
        }

        val streaming = json.optJSONObject("streamingData")
            ?: throw YtExtractionException("ไม่มี streamingData (status=$status)")

        val details = json.optJSONObject("videoDetails")
        val hls = streaming.optString("hlsManifestUrl").ifBlank { null }
        val dash = streaming.optString("dashManifestUrl").ifBlank { null }

        val muxed = parseFormats(streaming.optJSONArray("formats"))
        val adaptive = parseFormats(streaming.optJSONArray("adaptiveFormats"))
        val (videoOnly, audioOnly) = adaptive.partition { !it.mimeType.startsWith("audio") }

        if (hls == null && muxed.isEmpty() && videoOnly.isEmpty()) {
            throw YtExtractionException("ไม่มีสตรีมเล่นได้ (formats=0, adaptive video=0)")
        }

        return PlayerResult(
            videoId = videoId,
            title = details?.optString("title").orEmpty().ifBlank { videoId },
            author = details?.optString("author").orEmpty(),
            durationSec = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L,
            hlsUrl = hls,
            dashUrl = dash,
            muxed = muxed,
            videoOnly = videoOnly,
            audioOnly = audioOnly,
        )
    }

    private fun parseFormats(array: JSONArray?): List<StreamFormat> {
        if (array == null) return emptyList()
        val out = ArrayList<StreamFormat>(array.length())
        for (i in 0 until array.length()) {
            val f = array.optJSONObject(i) ?: continue
            val u = f.optString("url").ifBlank { null } ?: continue // cipher/sig ยังไม่รองรับใน M0
            val mime = f.optString("mimeType").substringBefore(";")
            if (mime.isBlank()) continue
            out.add(
                StreamFormat(
                    url = u,
                    mimeType = mime,
                    width = f.optInt("width"),
                    height = f.optInt("height"),
                    bitrate = f.optInt("bitrate"),
                    itag = f.optInt("itag"),
                ),
            )
        }
        return out
    }

    data class SearchResultItem(
        val id: String,
        val title: String,
        val channel: String,
        val meta: String,
        val duration: String,
        val thumbnailUrl: String,
    )

    /**
     * ค้นหา YouTube
     *
     * @param sort RELEVANCE = ตรงเรื่อง (ค่าเริ่มต้น) · NEWEST = ล่าสุด · POPULAR = ยอดวิวสูง
     * @param useCache false = ข้ามแคช 5 นาที (ฟีดมีแคชของตัวเองแล้ว และต้องเห็นคลิปใหม่ทันทีเมื่อกดรีเฟรช)
     */
    fun search(query: String, sort: SearchSort = SearchSort.RELEVANCE, useCache: Boolean = true): List<SearchResultItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val cacheKey = "$q|${sort.name}"
        if (useCache) {
            val cached = searchCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.first < SEARCH_CACHE_MS) {
                return cached.second
            }
        }
        val body = JSONObject()
            .put("context", webContext())
            .put("query", q)
        sort.params?.let { body.put("params", it) }
        val json = post("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", body)
        val out = mutableListOf<SearchResultItem>()
        collectVideoRenderers(json, out)
        val result = out.distinctBy { it.id }.take(20)
        if (searchCache.size > 12) searchCache.clear()
        searchCache[cacheKey] = System.currentTimeMillis() to result
        return result
    }

    // ---------------- ความคิดเห็น ----------------

    /**
     * โหลดความคิดเห็นของวิดีโอ — continuation = null คือหน้าแรก
     *
     * หน้าแรกต้องยิง `next` ด้วย videoId ก่อนเพื่อเอา token ของ panel ความคิดเห็น
     * แล้วยิง `next` ด้วย continuation อีกครั้ง (YouTube ไม่ส่งตัวความคิดเห็นมาในรอบแรก)
     */
    fun comments(videoId: String, continuation: String? = null): CommentsResult {
        return try {
            val context = webContext()
            if (continuation != null) {
                val json = post(
                    "$NEXT_URL?$PRETTY_PRINT",
                    JSONObject().put("context", context).put("continuation", continuation),
                )
                CommentParser.parse(json)
            } else {
                val bootstrap = post(
                    "$NEXT_URL?$PRETTY_PRINT",
                    JSONObject().put("context", context).put("videoId", videoId),
                )
                val panel = CommentParser.findPanel(bootstrap)
                    ?: return if (CommentParser.commentsDisabled(bootstrap)) {
                        CommentsResult.Disabled
                    } else {
                        CommentsResult.Unavailable
                    }
                val token = CommentParser.panelToken(panel) ?: return CommentsResult.Unavailable
                val json = post(
                    "$NEXT_URL?$PRETTY_PRINT",
                    JSONObject().put("context", context).put("continuation", token),
                )
                CommentParser.parse(json)
            }
        } catch (e: IOException) {
            CommentsResult.Failure
        } catch (e: YtExtractionException) {
            CommentsResult.Failure
        } catch (e: org.json.JSONException) {
            CommentsResult.Failure
        }
    }

    /** context แบบ WEB — ใช้กับ search/comments (搜索引擎และคอมเมนต์ไม่รับ VISIONOS) */
    private fun webContext(): JSONObject {
        val visitor = visitorData ?: fetchVisitorData().also { visitorData = it }
        return JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20241126.01.00")
                .put("hl", hl)
                .put("gl", gl)
                .put("visitorData", visitor),
        )
    }

    private fun collectVideoRenderers(node: Any?, out: MutableList<SearchResultItem>) {
        when (node) {
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                if (vr != null) {
                    val id = vr.optString("videoId")
                    if (id.isNotEmpty()) {
                        val title = extractRunsText(vr.optJSONObject("title"))
                        val channel = extractRunsText(vr.optJSONObject("ownerText"))
                        val views = vr.optJSONObject("shortViewCountText")?.optString("simpleText").orEmpty()
                        val published = vr.optJSONObject("publishedTimeText")?.optString("simpleText").orEmpty()
                        val duration = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty().ifEmpty { "LIVE" }
                        val meta = listOf(views, published).filter { it.isNotEmpty() }.joinToString(" · ")
                        out += SearchResultItem(
                            id = id,
                            title = title.ifEmpty { id },
                            channel = channel.ifEmpty { "YouTube" },
                            meta = meta,
                            duration = duration,
                            thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                        )
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectVideoRenderers(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out)
                }
            }
        }
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }
}
