# PROJECT_MEMORY — ytnx

> อัปเดตเมื่อจบงานแต่ละรอบ · อ่านเมื่อเริ่มทำงานในโปรเจคนี้

## สถานะปัจจุบัน (6 ธ.ค. 2026 — M1 Phone + TV UI เสร็จ & ทดสอบจริงแล้ว)
- **ขั้น**: M1 เสร็จสมบูรณ์ทั้ง `phone` (`com.ytnx.app`) และ `tv` (`com.ytnx.app.tv`) — ติดตั้งและทดสอบจริงบน Infinix X6532 และทีวี Aconatic 4K (`192.168.1.88:35107`) แล้ว
- Done แล้ว (6 ธ.ค. 2026):
  - **Phone UI (`src/phone`, `com.ytnx.app`)**:
    - บาร์ล่าง 4 แท็บ: `หน้าแรก` · `การติดตาม` (แยกดูตามช่อง + เพิ่มช่อง) · `เพลย์ลิสต์` · `คลัง` (ออฟไลน์)
    - เล่นต่อเนื่องเมื่อปิดจอ / สลับแอปได้ (`WAKE_LOCK` + `USAGE_MEDIA` + `WAKE_MODE_NETWORK`)
    - เต็มจอแนวตั้งก่อน (`FULL_SENSOR`) แล้วหมุนแนวนอนตามเครื่อง + ซ่อนบาร์ล่าง
    - Player: รายละเอียดพับ/กางได้, แท็บเนื้อหาเสริม (`คิวเล่น` / `คล้ายกัน` / `จากช่องนี้`) พร้อมปุ่ม `⋮` ทุกรายการ
  - **TV UI (`src/tv`, `com.ytnx.app.tv`)**:
    - แยก `applicationIdSuffix = ".tv"` ชัดเจน, ตัดโหมดดาวน์โหลดออก, เน้นหาเนื้อหาง่าย + เล่นต่อเนื่องอัตโนมัติ
    - หยุดเล่นทันทีเมื่อเปลี่ยนแอปหรือปิดจอ (`onStop` เฉพาะ `.tv`)
  - **ร่วมกัน**:
    - แท็บมาตรฐาน: `ยอดนิยม`, `ข่าว`, `เพลง`, `กีฬา`, `เทคโนโลยี`, `Social`, `บันเทิง` + เพิ่ม/ลบ/เรียง/รีเฟรชแท็บ Custom
    - กรอบว่างสีดำระหว่างรอโหลดฟีด (ไม่มีคลิปตัวอย่าง)
    - โลโก้แอป: สามเหลี่ยมส้มแดง (`#FF4500`) บนพื้นขาว (`#FFFFFF`)
    - GitHub: `https://github.com/makzilla08/ytnx` (Release `v0.1-m1`)

## ผลทดสอบ M0 (5 ธ.ค. 2026)
- **มือถือ (Infinix)**: ✅ ติดตั้ง+เล่นจริง — fetch 0.7 วิ → HLS เล่น "Me at the zoo" สำเร็จ · **โทนมืดใช้ได้แล้ว**
- **ทีวี (Aconatic)**: ✅ ติดตั้ง APK `tv` flavor สำเร็จ (LEANBACK_LAUNCHER + banner) · โทนมืดใช้ได้ · ✅ แก้โฟกัสสำเร็จ (uiautomator ยืนยัน focus = `videoIdInput`) — ⏸ การกดเล่นด้วย remote ยังไม่จบ (EditText กลืนลูกศร → แก้เป็น imeOptions actionGo = ENTER เล่น แล้ว แต่ยังไม่ได้ทดสอบเพราะทีวีไม่ว่าง)
- **แก้แล้วรอบ TV**: โฟกัสถูกแย่งโดย playerView/logView → ปิด focusable + `onWindowFocusChanged` ขอโฟกัสกลับ · เติม default videoId ให้ไม่ต้องพิมพ์

## งานถัดไป (ลำดับ)
1. ทดสอบ TV: เปิดแอป → กด **ENTER** บนรีโมต (ช่องกรอกมี ID อยู่แล้ว) → ยืนยันเล่น + ลอง D-pad ทั่วไป
2. ติดตั้ง build ล่าสุด (มี actionGo+prefill) บนมือถือด้วย (`assemblePhoneDebug` build แล้ว)
3. **M1**: UI จริงด้วย Compose (หน้าแรก/ค้นหา/เล่น) — ผู้ใช้ติงว่า UI spike ห่วย (โทนมืดแล้วขั้นแรก)
4. ตัดสินใจชื่อแอปจริง + แพ็กเกจ name (ยังเป็น `com.ytnx.app`)

## การตัดสินใจที่ตกลงแล้ว
- ไม่มีโฆษณา **by construction** (ไม่ parse ฟิลด์โฆษณา + เลือก client ที่ไม่ส่ง ad break) — เหตุผล+หลักฐาน: KNOWLEDGE §2
- ไม่ decompile YouTube APK · ไม่สร้าง ad-blocker
- Stack: Kotlin · minSdk 26 / target 37 · Media3 · Compose (phone) + Compose for TV · Hilt · Coroutines/Flow · Room+DataStore · MVVM ชั้นบาง (ดู ADR ใน DESIGN-REQUIREMENTS §4)
- Player ไม่ fork แบบ SmartTube (ใช้ Media3 แทน)
- อ้างอิง license: SmartTube=MIT (ใช้แบบแผน/โค้ดได้), NewPipe*=GPL-3.0 (คัดลอก = แอปต้อง GPL-3.0) → เลือก **เขียนเองอิงแบบแผน** เพื่อไม่ผูก GPL

## บทเรียน / กับดัก
- โฆษณาของ YouTube = server-driven (`adPlacements` ใน player response) — ไม่ใช่คนละสตรีมเสมอไป; การไม่ parse = ไม่มีโฆษณาจริงตามที่ SmartTube พิสูจน์
- อุปสรรคที่ทำให้แอปใหม่เจ๊ง: sig/n-sig, PoToken, SABR — ต้อง spike ตั้งแต่ M0 (KNOWLEDGE §3)
- ทีวี Aconatic ต่อ adb ผ่านพอร์ตที่เปลี่ยนทุกครั้ง (35107 ล่าสุด) — เปิดหน้าจับคู่ Wi‑Fi บนทีวีเพื่อดูพอร์ตใหม่
- **กับดัก build ytnx**: `HlsMediaSource` อยู่ที่ `androidx.media3.exoplayer.hls.*` (ไม่ใช่ `…exoplayer.source.*`) · ใช้ `implementation` กับ dependency ที่โผล่ใน public signature → compile app ล่ม ต้องเป็น `api` · build ด้วย `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64` + gradle 8.11.1 (default Java 25 ไม่เหมาะ) · **ไม่มี wrapper ในโปรเจค** (ตามแบบ EcoNx)
- **ผลทดสอบ API จาก PC**: VISIONOS+visitorData ใช้ได้จริง ได้ HLS URL ทันที (12/2026) — ไม่ต้อง PoToken, ไม่ต้องถอด sig (URL มากับ response ตรง ๆ)

## บันทึกการคัดลอกโค้ด (license audit)
*(ยังไม่มี — ทุกครั้งที่ copy โค้ดจาก reference ให้จดที่นี่: ไฟล์ไหน จากโปรเจคไหน, license)*
