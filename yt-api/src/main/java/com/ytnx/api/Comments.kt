package com.ytnx.api

import org.json.JSONArray
import org.json.JSONObject

/** ความคิดเห็นหนึ่งรายการจาก YouTube (YouTube ส่งมาเป็น entity ไม่ใช่ renderer ตรง ๆ แล้ว) */
data class VideoComment(
    val id: String,
    val author: String,
    val avatarUrl: String,
    val text: String,
    val publishedLabel: String,
    val likeLabel: String,
)

/** หน้าความคิดเห็น — next = token สำหรับหน้าถัดไป (null = หมดแล้ว) */
data class CommentPage(
    val comments: List<VideoComment>,
    val next: String?,
    val headerLabel: String?,
)

sealed interface CommentsResult {
    data class Page(val value: CommentPage) : CommentsResult
    /** เจ้าของวิดีโอปิดความคิดเห็น */
    data object Disabled : CommentsResult
    /** คลิปนี้ไม่มีความคิดเห็นให้โหลด */
    data object Unavailable : CommentsResult
    /** เน็ต/เซิร์ฟเวอร์ล้ม — ลองใหม่ได้ */
    data object Failure : CommentsResult
}

/**
 * ตัวแกะ JSON จาก endpoint `next`
 *
 * YouTube เปลี่ยนรูปแบบเป็น entity-based: เนื้อความ/ผู้เขียน/like อยู่ใน
 * `frameworkUpdates.entityBatchUpdate.mutations[].payload.commentEntityPayload`
 * ส่วนโครงสร้าง (ลำดับ + token หน้าถัดไป) อยู่ใน
 * `reloadContinuationItemsCommand.continuationItems[]`
 */
internal object CommentParser {
    private const val COMMENTS_TARGET = "engagement-panel-comments-section"

    fun findPanel(root: JSONObject): JSONObject? = findFirst(root) { node ->
        node.optJSONObject("engagementPanelSectionListRenderer")
            ?.takeIf { it.optString("targetId") == COMMENTS_TARGET }
    }

    fun panelToken(panel: JSONObject): String? = collectTokens(panel).firstOrNull()

    fun commentsDisabled(root: JSONObject): Boolean = findTrueFlag(root, "commentsDisabled")

    fun parse(root: JSONObject): CommentsResult {
        val entities = LinkedHashMap<String, VideoComment>()
        collectEntityComments(root, entities)
        collectLegacyComments(root, entities)

        val next = topLevelNextToken(root)
        val header = findObject(root, "countText")?.let { text(it) }?.takeIf { it.isNotBlank() }

        if (entities.isEmpty()) {
            return when {
                commentsDisabled(root) -> CommentsResult.Disabled
                next != null || header != null -> CommentsResult.Page(CommentPage(emptyList(), next, header))
                else -> CommentsResult.Unavailable
            }
        }
        return CommentsResult.Page(CommentPage(entities.values.toList(), next, header))
    }

    /** หา flag boolean จริงใน JSON — ห้ามสแกนสตริงทั้งก้อน (ข้อความคอมเมนต์อาจมีคำว่า "ปิดความคิดเห็น" ก็ได้) */
    private fun findTrueFlag(root: Any?, key: String): Boolean = when (root) {
        is JSONObject -> root.optBoolean(key, false) || run {
            val keys = root.keys()
            var found = false
            while (keys.hasNext() && !found) found = findTrueFlag(root.opt(keys.next()), key)
            found
        }
        is JSONArray -> (0 until root.length()).any { findTrueFlag(root.opt(it), key) }
        else -> false
    }

    // ---------- entity-based (รูปแบบปัจจุบัน) ----------

    private fun collectEntityComments(root: JSONObject, out: MutableMap<String, VideoComment>) {
        val mutations = findObject(root, "entityBatchUpdate")?.optJSONArray("mutations") ?: return
        for (i in 0 until mutations.length()) {
            val payload = mutations.optJSONObject(i)?.optJSONObject("payload") ?: continue
            val entity = payload.optJSONObject("commentEntityPayload") ?: continue
            val props = entity.optJSONObject("properties") ?: continue
            // เอาเฉพาะความคิดเห็นระดับบน — การตอบกลับมี replyLevel > 0
            if (props.optInt("replyLevel", 0) > 0) continue
            val id = props.optString("commentId")
            val body = props.optJSONObject("content")?.optString("content").orEmpty()
            if (id.isBlank() || body.isBlank()) continue
            val author = entity.optJSONObject("author")
            val toolbar = entity.optJSONObject("toolbar")
            out.putIfAbsent(
                id,
                VideoComment(
                    id = id,
                    author = author?.optString("displayName").orEmpty().ifBlank { "ไม่ทราบชื่อ" },
                    avatarUrl = author?.optString("avatarThumbnailUrl").orEmpty(),
                    text = body.trim(),
                    publishedLabel = props.optString("publishedTime"),
                    likeLabel = toolbar?.optString("likeCountNotliked").orEmpty()
                        .ifBlank { toolbar?.optString("likeCountLiked").orEmpty() },
                ),
            )
        }
    }

    // ---------- renderer-based (รูปแบบเก่า/สำรอง) ----------

    private fun collectLegacyComments(root: JSONObject, out: MutableMap<String, VideoComment>) {
        walk(root) { node ->
            val comment = node.optJSONObject("comment")?.optJSONObject("commentRenderer")
                ?: node.optJSONObject("commentRenderer")
                ?: return@walk
            val id = comment.optString("commentId")
            val body = text(comment.optJSONObject("contentText"))
            if (id.isBlank() || body.isBlank()) return@walk
            out.putIfAbsent(
                id,
                VideoComment(
                    id = id,
                    author = text(comment.optJSONObject("authorText")).ifBlank { "ไม่ทราบชื่อ" },
                    avatarUrl = "",
                    text = body.trim(),
                    publishedLabel = text(comment.optJSONObject("publishedTimeText")),
                    likeLabel = text(comment.optJSONObject("voteCount")),
                ),
            )
        }
    }

    // ---------- token ----------

    /** token ของรายการความคิดเห็น (continuationItemRenderer ตัวสุดท้ายในลิสต์) */
    private fun topLevelNextToken(root: JSONObject): String? {
        var token: String? = null
        walk(root) { node ->
            val items = node.optJSONArray("continuationItems") ?: return@walk
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i)?.optJSONObject("continuationItemRenderer") ?: continue
                item.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { token = it }
            }
        }
        return token
    }

    private fun collectTokens(node: Any, out: MutableList<String> = mutableListOf()): List<String> {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("continuationCommand")
                    ?.optString("token")?.takeIf { it.isNotBlank() }?.let { out += it }
                node.optJSONObject("nextContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { out += it }
                val keys = node.keys()
                while (keys.hasNext()) collectTokens(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectTokens(node.opt(i), out)
        }
        return out
    }

    // ---------- helpers ----------

    private fun walk(value: Any?, visit: (JSONObject) -> Unit) {
        when (value) {
            is JSONObject -> {
                visit(value)
                val keys = value.keys()
                while (keys.hasNext()) walk(value.opt(keys.next()), visit)
            }
            is JSONArray -> for (i in 0 until value.length()) walk(value.opt(i), visit)
        }
    }

    private fun findFirst(value: Any?, predicate: (JSONObject) -> JSONObject?): JSONObject? {
        when (value) {
            is JSONObject -> {
                predicate(value)?.let { return it }
                val keys = value.keys()
                while (keys.hasNext()) findFirst(value.opt(keys.next()), predicate)?.let { return it }
            }
            is JSONArray -> for (i in 0 until value.length()) {
                findFirst(value.opt(i), predicate)?.let { return it }
            }
        }
        return null
    }

    /** หา object แรกที่อยู่ใต้ key ที่ระบุ (คืนค่าของ key ไม่ใช่ตัวแม่) */
    private fun findObject(value: Any?, key: String): JSONObject? {
        when (value) {
            is JSONObject -> {
                value.optJSONObject(key)?.let { return it }
                val keys = value.keys()
                while (keys.hasNext()) findObject(value.opt(keys.next()), key)?.let { return it }
            }
            is JSONArray -> for (i in 0 until value.length()) {
                findObject(value.opt(i), key)?.let { return it }
            }
        }
        return null
    }

    fun text(value: JSONObject?): String {
        if (value == null) return ""
        value.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = value.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
    }
}
