package com.ytnx.app.i18n

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytnx.app.ui.theme.AccentRed
import com.ytnx.app.ui.theme.BgBase
import com.ytnx.app.ui.theme.BgElevated
import com.ytnx.app.ui.theme.TextPrimary
import com.ytnx.app.ui.theme.TextSecondary

/**
 * ตัวเลือกภาษาของ UI ในหน้าตั้งค่า (ใช้ร่วมกันทั้ง phone และ TV)
 *
 * แตะแล้วเปลี่ยนทันทีทั้งแอป — ไม่ต้องปิด/เปิดใหม่ (ปุ่ม "บันทึก" เก็บค่าลงเครื่องให้อยู่ถาวร)
 * ชื่อตัวเลือกเขียนในภาษาของตัวเองเสมอ: ตามเครื่อง / ไทย / English
 */
@Composable
fun LanguageSection(
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column {
        Text(Lang.tl("ภาษา", "Language"), color = TextSecondary, fontSize = 12.sp)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            AppLanguage.entries.forEach { option ->
                val isSelected = selected == option.id
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) TextPrimary else BgElevated)
                        .clickable { onSelect(option.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = option.displayName(),
                        color = if (isSelected) BgBase else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** ชื่อที่แสดงของแต่ละภาษา — "ตามเครื่อง" แปลตามภาษาที่ใช้อยู่, "ไทย"/"English" คงเดิม */
fun AppLanguage.displayName(): String = when (this) {
    AppLanguage.SYSTEM -> Lang.tl("ตามเครื่อง", "System")
    AppLanguage.THAI -> "ไทย"
    AppLanguage.ENGLISH -> "English"
}

/** ป้ายคุณภาพดาวน์โหลด — ค่าที่เก็บในเครื่องเป็น "เสียงเท่านั้น" แต่แสดงตามภาษาที่เลือก */
fun qualityLabel(quality: String): String =
    if (quality == com.ytnx.app.data.YtnxSettings.AUDIO_ONLY) Lang.tl("เสียงเท่านั้น", "Audio only") else quality

/** สีของข้อความป้ายคุณภาพที่เลือกอยู่ — ให้ตรงกันทั้ง phone/TV */
val QualityAccent = AccentRed
