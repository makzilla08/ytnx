package com.ytnx.player

import java.util.Base64
import java.util.Locale

/**
 * เลือกแทร็กเสียง "ต้นฉบับ" จาก master playlist (HLS) ของ YouTube
 *
 * ปัญหา: YouTube แนบเสียงพากย์อัตโนมัติ (auto-dub) มาใน master เดียวกับต้นฉบับ
 * และตั้ง DEFAULT=NO ทั้งคู่:
 * ```
 * #EXT-X-MEDIA:...,TYPE=AUDIO,GROUP-ID="233",LANGUAGE="en-US",NAME="American English - dubbed-auto",DEFAULT=NO
 * #EXT-X-MEDIA:...,TYPE=AUDIO,GROUP-ID="233",LANGUAGE="th",NAME="ไทย - original",DEFAULT=NO
 * ```
 * ตัวเล่น/ตัวดาวน์โหลดที่หยิบ "ตัวแรก" จะได้เสียงพากย์อังกฤษแทนเสียงจริงของผู้พูด
 *
 * ตัวระบุที่เชื่อถือได้คือ `YT-EXT-XTAGS` = base64 ของ protobuf ที่มีคำว่า
 * `original` หรือ `dubbed-auto` (ไม่ขึ้นกับภาษาที่แสดงใน NAME) — ถ้าไม่มีค่อยดู NAME
 */
object HlsAudioTracks {

    /** rendition เสียงหนึ่งรายการใน master playlist (URI ยังไม่ resolve) */
    data class Audio(
        val groupId: String,
        val uri: String,
        val name: String,
        val language: String,
        val isDefault: Boolean,
        val isOriginal: Boolean,
        val isDubbed: Boolean,
    )

    /** rendition TYPE=AUDIO ทั้งหมดใน master playlist */
    fun audiosIn(master: String): List<Audio> = master.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("#EXT-X-MEDIA:") }
        .mapNotNull { line ->
            val a = parseAttrs(line.substringAfter(":"))
            if (!a["TYPE"].equals("AUDIO", true)) return@mapNotNull null
            val uri = a["URI"].orEmpty()
            if (uri.isBlank()) return@mapNotNull null
            val name = a["NAME"].orEmpty()
            val xtags = decodeXtags(a["YT-EXT-XTAGS"])
            Audio(
                groupId = a["GROUP-ID"].orEmpty(),
                uri = uri,
                name = name,
                language = a["LANGUAGE"].orEmpty(),
                isDefault = a["DEFAULT"].equals("YES", true),
                isOriginal = xtags.contains("original") || name.contains("original", true),
                isDubbed = xtags.contains("dubbed") || name.contains("dubbed", true),
            )
        }
        .toList()

    /**
     * เลือกแทร็กต้นฉบับในกลุ่มเสียงของ variant · ไม่มีต้นฉบับ → ตัวที่ไม่ใช่พากย์
     * → ตัว default → ตัวแรก (พฤติกรรมเดิม ไม่ให้เล่นไม่ได้)
     */
    fun pickOriginal(audios: List<Audio>, groupId: String?): Audio? {
        val pool = audios.filter { groupId.isNullOrBlank() || it.groupId == groupId }
            .ifEmpty { audios }
        return pool.firstOrNull { it.isOriginal }
            ?: pool.firstOrNull { it.isDefault && !it.isDubbed }
            ?: pool.firstOrNull { !it.isDubbed }
            ?: pool.firstOrNull()
    }

    /**
     * ตัด rendition พากย์อัตโนมัติออกจาก master playlist (ให้เหลือต้นฉบับ)
     * - กลุ่มที่มีต้นฉบับอยู่แล้ว = ตัดตัวพากย์ในกลุ่มนั้นทิ้ง
     * - กลุ่มที่มีแต่พากย์ (ไม่มีต้นฉบับ) = ปล่อยไว้ทั้งกลุ่ม ไม่ให้เล่นไม่ได้
     * - ไม่มีอะไรต้องตัด = คืนข้อความเดิม
     */
    fun withoutDubbed(master: String): String {
        val audios = audiosIn(master)
        if (audios.none { it.isDubbed }) return master
        val originalGroups = audios.filter { it.isOriginal }.map { it.groupId }.toSet()
        if (originalGroups.isEmpty()) return master

        val out = StringBuilder(master.length)
        for (raw in master.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-MEDIA:")) {
                val a = parseAttrs(line.substringAfter(":"))
                val group = a["GROUP-ID"].orEmpty()
                val isAudio = a["TYPE"].equals("AUDIO", true)
                val isDubbed = decodeXtags(a["YT-EXT-XTAGS"]).contains("dubbed") ||
                    a["NAME"].orEmpty().contains("dubbed", true)
                if (isAudio && group in originalGroups && isDubbed) continue
            }
            out.append(raw).append('\n')
        }
        return out.toString()
    }

    /** อ่าน attribute ของแท็ก HLS (`KEY=VALUE,KEY="VALUE,WITH,COMMA"`) */
    fun parseAttrs(input: String): Map<String, String> {
        val out = HashMap<String, String>()
        var i = 0
        val s = input
        while (i < s.length) {
            val eq = s.indexOf('=', i)
            if (eq < 0) break
            val key = s.substring(i, eq).trim().trimStart(',')
            var j = eq + 1
            var value: String
            if (j < s.length && s[j] == '"') {
                val end = s.indexOf('"', j + 1)
                value = if (end < 0) s.substring(j + 1) else s.substring(j + 1, end)
                i = if (end < 0) s.length else end + 1
            } else {
                var end = s.indexOf(',', j)
                if (end < 0) end = s.length
                value = s.substring(j, end)
                i = end
            }
            if (key.isNotEmpty()) out[key.trim().uppercase(Locale.ROOT)] = value
            while (i < s.length && (s[i] == ',' || s[i] == ' ')) i++
        }
        return out
    }

    /** base64 protobuf ของ YouTube → ข้อความ lowercase (ว่างถ้าถอดไม่ได้) */
    private fun decodeXtags(config: String?): String {
        if (config.isNullOrBlank()) return ""
        val cleaned = config.trim().trim('"')
        return runCatching {
            val padded = cleaned + "=".repeat((4 - cleaned.length % 4) % 4)
            val bytes = runCatching { Base64.getDecoder().decode(padded) }
                .getOrElse { Base64.getUrlDecoder().decode(padded) }
            String(bytes, Charsets.ISO_8859_1).lowercase(Locale.ROOT)
        }.getOrDefault("")
    }
}
