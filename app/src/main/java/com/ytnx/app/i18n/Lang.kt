package com.ytnx.app.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * ภาษาของ UI — SYSTEM = ตามภาษาเครื่อง (ไทย → ไทย, อื่น ๆ → อังกฤษ)
 *
 * ใช้State ของ Compose เป็นตัวเก็บภาษาปัจจุบัน อ่านค่าผ่าน [Lang.current]
 * ในคอมโพสจึง recompose เองทันทีเมื่อผู้ใช้เปลี่ยนภาษาในหน้าตั้งค่า (ไม่ต้องปิดแอป)
 */
enum class AppLanguage(val id: String) {
    SYSTEM("system"),
    THAI("th"),
    ENGLISH("en"),
    ;

    companion object {
        fun fromId(id: String?): AppLanguage = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

object Lang {

    /** ภาษาที่ผู้ใช้เลือกไว้ (เก็บใน YtnxSettings.language) */
    var language: AppLanguage by mutableStateOf(AppLanguage.SYSTEM)

    /** ภาษาที่ใช้จริงตอนนี้: "th" หรือ "en" */
    var current: String by mutableStateOf("th")

    fun apply(language: AppLanguage) {
        this.language = language
        current = when (language) {
            AppLanguage.THAI -> "th"
            AppLanguage.ENGLISH -> "en"
            AppLanguage.SYSTEM -> if (Locale.getDefault().language == "th") "th" else "en"
        }
    }

    /** ตั้งค่าภาษาจากค่าใน store ("system" | "th" | "en") */
    fun apply(id: String?) = apply(AppLanguage.fromId(id))

    /** แปลข้อความ: [tl]("ไทย", "English") */
    fun tl(th: String, en: String): String = if (current == "en") en else th

    val isEnglish: Boolean get() = current == "en"
}
