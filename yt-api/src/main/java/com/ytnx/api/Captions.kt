package com.ytnx.api

/**
 * คำบรรยาย: แปลง json3 ของ YouTube เป็น cue พร้อมแสดง
 *
 * ขอด้วย `&fmt=json3` — ได้ event พร้อมเวลา (แม่นกว่า VTT ที่มีแท็ก <c> และการขึ้นบรรทัดปนกัน)
 * ย้ายมาจากโปรเจค ytnx_tv (โค้ดของเราเอง) เพื่อให้ฝั่งมือถือวาดซับเองด้วย Compose
 * (SubtitleView ของ media3 จัดตำแหน่งบรรทัดไทยยาวแล้วล้นขอบจอ)
 */

object CaptionCues {

    /** ช่องว่างระหว่าง event ที่ยอมให้รวมเป็นบรรทัดเดียวกัน */
    private const val MERGE_GAP_MS = 400L

    /** ความยาวสูงสุดของ cue หลังรวม (ตัวอักษร) */
    private const val MERGE_MAX_CHARS = 96

    /**
     * แปลง json3 ของ YouTube → cue ที่อ่านง่าย
     *
     * json3 ของ ASR ให้ event ละ 1-3 คำ ถ้าแสดงดิบ ๆ จะกระพริบถี่ จึงรวม event
     * ที่ต่อเนื่องกัน (ช่องว่างไม่เกิน [MERGE_GAP_MS]) เป็นบรรทัดเดียว
     */
    fun fromJson3(json: String): List<CaptionCue> {
        val root = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return emptyList()
        val events = root.optJSONArray("events") ?: return emptyList()
        val out = ArrayList<CaptionCue>(events.length() / 2 + 1)
        for (i in 0 until events.length()) {
            val e = events.optJSONObject(i) ?: continue
            val segs = e.optJSONArray("segs") ?: continue
            val text = buildString {
                for (s in 0 until segs.length()) {
                    val seg = segs.optJSONObject(s) ?: continue
                    append(seg.optString("utf8"))
                }
            }.replace('\n', ' ').trim()
            if (text.isEmpty()) continue

            val start = e.optLong("tStartMs", -1L).takeIf { it >= 0 } ?: continue
            val duration = e.optLong("dDurationMs", 0L)
            val end = start + duration

            val last = out.lastOrNull()
            val merges = last != null &&
                start - last.endMs <= MERGE_GAP_MS &&
                (last.text.length + text.length) <= MERGE_MAX_CHARS
            if (merges && last != null) {
                out[out.lastIndex] = last.copy(
                    endMs = maxOf(last.endMs, end),
                    text = mergeText(last.text, text),
                )
            } else {
                out.add(CaptionCue(start, end, text))
            }
        }
        // event ที่ไม่ระบุความยาว → ใช้เวลาเริ่มของ cue ถัดไปเป็นจุดจบ
        for (i in out.indices) {
            val cue = out[i]
            if (cue.endMs <= cue.startMs) {
                val nextStart = out.getOrNull(i + 1)?.startMs ?: (cue.startMs + 3_000L)
                out[i] = cue.copy(endMs = nextStart)
            }
        }
        return out
    }

    /** ข้อความที่ควรแสดง ณ เวลานั้น (null = ไม่มีคำบรรยาย) */
    fun textAt(cues: List<CaptionCue>, positionMs: Long): String? =
        cues.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }?.text

    private fun mergeText(left: String, right: String): String {
        // ภาษาที่ไม่เว้นวรรค (ไทย/จีน/ญี่ปุ่น) → ต่อติดกัน ภาษาที่เว้นวรรค → คั่นด้วยช่องว่าง
        val needSpace = left.lastOrNull()?.isAsciiWordChar() == true &&
            right.firstOrNull()?.isAsciiWordChar() == true
        return if (needSpace) "$left $right" else left + right
    }

    private fun Char.isAsciiWordChar(): Boolean = this.isLetterOrDigit() && this.code < 128
}
