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
    - GitHub: `https://github.com/makzilla08/ytnx` (Release `v0.2-m1` — แนบ `app-phone-debug.apk` + `app-tv-debug.apk`)

## ตรวจซ้ำ M1 บนอุปกรณ์จริง (7 ธ.ค. 2026 06:2x)
- มือถือ `com.ytnx.app` v0.1-m0 (build 6 ธ.ค. 09:16): หน้าแรก/การติดตาม/เพลย์ลิสต์/คลัง/ค้นหา + player เต็มจอ (ข้าม 5/15 วิ, seek, ปุ่มตั้งค่า) ใช้งานได้ · ไม่มีโฆษณา
- ทีวี `com.ytnx.app.tv` (MainActivity = `com.ytnx.app.MainActivity` ไม่ใช่ `.tv.MainActivity`): แท็บโหลดครบ, D-pad มี focus ring, ENTER บนการ์ด → เล่นเต็มจอทันที (ไม่มีหน้ารายละเอียดแยก), BACK กลับกริด, หน้าค้นหามีช่องกรอก + ปุ่มค้นหา
- หมายเหตุค้าง: สถานะบาร์มือถือทับวิดีโอตอน player (ยังไม่ทำ inset) · ทีวีการ์ด→player ตรง ไม่มีหน้า detail
- สกรีนช็อต: `/tmp/opencode/ytnx-shots/` (phone-01..06, tv-01..06) — `/tmp` หายได้
- adb ทีวีรอบนี้: pair ที่ `192.168.1.88:35747` (code 6 หลัก) → connect พอร์ตจริงจาก `adb mdns services` = `192.168.1.88:45661` (พอร์ต connect ≠ พอร์ต pair)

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

\n## อัปเดต 7 ธ.ค. 2026 — TV sidebar auto-hide + background playback\n- TV UI: sidebar ซ่อนอัตโนมัติหลังเลือก, แสดงเมื่อกด D-pad Left (onKeyEvent) ใน `app/src/tv/.../AppScreen.kt`\n- Background playback: MainActivity.onStop หยุดเฉพาะ `.tv` (package suffix `.tv`); phone ยังเล่นเบื้องหลังได้\n- BackHandler ใน TV player: pause ก่อนปิด player\n- ติดตั้ง TV APK สำเร็จบน 192.168.1.88:45661\n"
*(ยังไม่มี — ทุกครั้งที่ copy โค้ดจาก reference ให้จดที่นี่: ไฟล์ไหน จากโปรเจคไหน, license)*

## อัปเดต 7 ธ.ค. 2026 — 0.3-m1: จำงาน + เล่นเบื้องหลังจริง (MediaSessionService)
- เพิ่ม `player/.../PlaybackService.kt` (`MediaSessionService`) — ExoPlayer ย้ายไปอยู่ใน service, Activity ต่อผ่าน `MediaController` (เดิม player อยู่ใน Activity จึงหยุดเมื่อ process ตาย)
- Notification + คุมจาก lockscreen ได้ (ขอ POST_NOTIFICATIONS ตอนเปิด), ปัดแอปออกจาก recents ระหว่างเล่น = เล่นต่อ, `onTaskRemoved` หยุดเฉพาะตอนไม่ได้เล่น
- คิวเล่น persist ผ่าน `YtnxStore.sessionQueue` (เดิม `remember` อยู่ใน RAM) — ปิด/ถูกฆ่าแล้วไม่หาย
- เปิดแอปใหม่: มินิเพลเยอร์ถือคลิปล่าสุด (จาก history) กดเล่นแล้วไปต่อจากตำแหน่งเดิม (ไม่มี card "เล่นต่อ" บนหน้าแรกตามที่ผู้ใช้ขอ)
- ดาวน์โหลด: persist สถานะ RUNNING/INTERRUPTED + `DownloadState.INTERRUPTED`, หน้าคลังโชว์ "ใช้พื้นที่ X" + ปุ่ม "ลบทั้งหมด"; ไฟล์อยู่ `filesDir/offline` (internal, ลบเมื่อถอนแอป)
- ตรวจบน Infinix X6532: เล่น → HOME → `am kill` → media_session ยัง PLAYING; ปัดจาก recents แล้วยังเล่น; APK 0.3-m1 (versionCode 3) build + ติดตั้งผ่าน
- หมายเหตุพื้นที่: YTNx เก่า `com.chue.ytnx` ยังกิน 8.4 GB ที่ `/sdcard/Android/data/com.chue.ytnx/files/media` (25 คลิป) — ยังไม่ได้ลบ

## อัปเดต 7 ธ.ค. 2026 — 0.4-m1: แท็บความคิดเห็นใต้ตัวเล่น
- `yt-api/.../Comments.kt` — `InnertubeClient.comments(videoId, continuation)` ผ่าน `next` (WEB client): รอบแรกเอา token จาก `engagementPanels[targetId=engagement-panel-comments-section]` แล้วยิง `next` ด้วย continuation
- YouTube ส่งคอมเมนต์แบบ entity แล้ว → อ่าน `frameworkUpdates.entityBatchUpdate.mutations[].payload.commentEntityPayload` (content/author/publishedTime/likeCountNotliked) + token หน้าถัดไปจาก `reloadContinuationItemsCommand.continuationItems[].continuationItemRenderer` (รองรับ `commentRenderer` แบบเก่าด้วย)
- UI: แท็บที่ 4 "คอมเมนต์" ใต้ตัวเล่น (คิวเล่น/คล้ายกัน/ช่องนี้/คอมเมนต์) — avatar, ชื่อ, เวลา, ข้อความ, ไลก์, ปุ่ม "ดูความคิดเห็นเพิ่มเติม", ข้อความเมื่อปิดคอมเมนต์/วิดีโอไม่มีความคิดเห็น
- โหลดเมื่อเลือกแท็บเท่านั้น + กันยิงซ้ำคลิปเดิม (`commentsVideoId`), เปลี่ยนคลิป = ล้างของเก่าอัตโนมัติ
- ทดสอบ: `:yt-api:testDebugUnitTest` (fixture จาก response จริง + live 2 หน้า + คลิปปิดคอมเมนต์) ผ่าน; ทดสอบ UI บน emulator `t35` (720x1560) — โหลด 20 คอมเมนต์, กดโหลดเพิ่มได้, เปลี่ยนคลิปแล้วรีเฟรชถูก
- TV: รับพารามิเตอร์คอมเมนต์แล้วแต่ยังไม่แสดงผล (ตัวเล่น TV เป็น fullscreen + overlay คล้ายกัน) — งานถัดไป
- หมายเหตุ: ต้องมี `testImplementation("org.json:json:20240303")` ใน yt-api ไม่งั้น unit test เจอ org.json stub ของ Android
