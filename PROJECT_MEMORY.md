# PROJECT_MEMORY — ytnx

> อัปเดตเมื่อจบงานแต่ละรอบ · อ่านเมื่อเริ่มทำงานในโปรเจคนี้

## ⚠️ การแบ่งโปรเจค (สำคัญ — อ่านก่อนแตะโค้ด)
- **`~/Projects/ytnx` = แอปหลัก สำหรับ "มือถือ"** (`applicationId com.ytnx.app`, flavor `phone`, `src/phone`) — งานมือถือทั้งหมดทำที่นี่
- **`~/Projects/ytnx_tv` = สำหรับ "ทีวี" เท่านั้น** (`applicationId com.ytnx.app.tv`, namespace `com.ytnx.tv`) — แยกโปรเจค ไม่ใช่ flavor ในโปรเจคนี้
- ในโปรเจคนี้ **ไม่ต้องแก้ `src/tv`** (ค้างไว้เป็นมรดก) และห้าม revert TV จากที่นี่ — งานทีวีไปทำที่ `~/Projects/ytnx_tv`
- ค่าเริ่มต้นเมื่อผู้ใช้พูดว่า "ytnx" เฉย ๆ = โปรเจคนี้ (มือถือ) · ถ้าจะทำทีวีให้ย้ายไป `~/Projects/ytnx_tv`

## สถานะปัจจุบัน (10 ธ.ค. 2026 — v0.4-m4 Playback stability fixes)
- **ขั้น**: M1 เสร็จสมบูรณ์ทั้ง `phone` (`com.ytnx.app`) และ `tv` (`com.ytnx.app.tv`) — ติดตั้งและทดสอบจริงบน Infinix X6532 และทีวี Aconatic 4K (`192.168.1.88:35107`) แล้ว
- **ล่าสุด (10 ธ.ค. 2026)**: Release **v0.4-m4** (versionCode 8) — แก้การเล่นค้าง/หยุดระหว่างทาง
  - `PlaybackService`: เพิ่มบัฟเฟอร์ (min 30s, playback 10s, rebuffer 15s) + prioritize time over size
  - `MainActivity`: Stall watchdog 15s→8s, max retry 2→3, error handling แยก recoverable (IO/NETWORK/BEHIND_LIVE_WINDOW/READ_POSITION) retry 800ms
  - APK: `app-phone-debug.apk` ติดตั้งบน Infinix X6532 สำเร็จ · Release: https://github.com/makzilla08/ytnx/releases/tag/v0.4-m4

## สถานะก่อนหน้า (6 ธ.ค. 2026 — M1 Phone + TV UI เสร็จ & ทดสอบจริงแล้ว)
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

## อัปเดต 9 ธ.ค. 2026 — 0.4-m1 ขึ้นมือถือจริง + release v0.4-m1
- ติดตั้ง `app-phone-debug.apk` (versionCode 4) บน Infinix X6532 ผ่าน adb USB — ทดสอบ: หน้าแรก, ค้นหา "lofi", เล่น HLS, แท็บคอมเมนต์ (8 รายการ + "แสดงความคิดเห็นครบแล้ว"), เพลย์ลิสต์, คลัง (ออฟไลน์ 6 / ประวัติ 31 / 1.6 GB), เล่นเบื้องหลัง (HOME แล้ว media_session ยัง PLAYING + notification)
- แก้บั๊ก: เปิดแอปใหม่ → แตะมินิเพลเยอร์ → full player จอดำ เพราะ player ยังไม่มี media (currentVideo มาจาก history) — เพิ่ม `onEnsurePlayback` ใน MainActivity เรียก `playVideo(resumeFromHistory = true)` เมื่อ `controller.currentMediaItem == null`; ส่ง callback ผ่าน AppScreen ทั้ง phone/tv · commit `c3615dd`
- Release: https://github.com/makzilla08/ytnx/releases/tag/v0.4-m1 — assets `app-phone-debug.apk` + `app-tv-debug.apk`
- หมายเหตุ: แท็บ "คิวเล่น" เมื่อ activeQueue ว่างจะ fallback เป็น `feedVideos` (ตั้งแต่ M1) — ยังไม่ได้เปลี่ยน · TV ยังไม่แสดงคอมเมนต์

## อัปเดต 9 ธ.ค. 2026 — แท็บความสนใจ: dialog "จัดการ" เลื่อนได้ + มี scrollbar
- อาการ: มือถือมีแท็บความสนใจ 14 แท็บ → dialog "จัดการแท็บความสนใจ" ล้นจอ แต่เลื่อนไม่ได้ (Column เปล่าใน AlertDialog) แท็บท้าย ๆ เข้าไม่ถึง
- แก้: ครอบ `verticalScroll` + `heightIn(max = 420.dp)` และวาด scrollbar บาง 3dp ด้านขวา (`Modifier.verticalScrollBar`, drawWithContent) แสดงเฉพาะเมื่อเนื้อหายาวเกินกรอบ
- ทดสอบบน Infinix X6532 จริง: 14 แท็บ — เห็น scrollbar, ปัดเลื่อนถึงแท็บสุดท้าย "ตัวเทพุตบอล" ได้ (ไม่แตะข้อมูลแท็บของผู้ใช้)

## อัปเดต 9 ธ.ค. 2026 — 0.4-m2: ฟีดหน้าแรก/แท็บเป็นเนื้อหาล่าสุด + ไม่ซ้ำเดิม
- อาการที่ผู้ใช้แจ้ง: หน้าแรกและทุกแท็บขึ้นเนื้อหาซ้ำเดิม ไม่ยอมอัปเดต และเป็นคลิปเดือนก่อน/ปีก่อน/หลายปีก่อน
- สาเหตุ 1 (หลัก): ฟีดใช้ `InnertubeClient.search(query)` แบบ relevance ล้วน — คำค้นกว้างอย่าง "เพลงฮิต ฟังสบาย" จึงได้คลิปยอดวิวสูงเก่า ๆ; ทดสอบ PC พบ relevance คืน 6 เดือน/5 ปี ขณะที่ใส่ `params=CAISBAgCEAE=` (sortBy=date + type=video) คืน 2–23 ชั่วโมง
- สาเหตุ 2: แคชไม่มี TTL — memory cache ไม่หมดอายุตลอด session + ไฟล์ดิสก์ไม่มี timestamp; ปุ่มรีเฟรชแท็บกดแล้วไม่ทำงานเพราะ `loadTabFeed` ชน memory cache แล้ว return (ไม่มี force)
- สาเหตุ 3: หน้าแรก mix แค่ 2 คำค้นตายตัว ("ข่าววันนี้ ล่าสุด" + แท็บแรก) ทุกครั้ง → ซ้ำเดิม
- แก้ `yt-api/InnertubeClient.kt`: `search(query, sortByDate=false, useCache=true)` — ใส่ `params=CAISBAgCEAE=` เมื่อ sortByDate, cache key แยก `q|newest`
- แก้ `YtnxStore`: แคชฟีดรูปแบบ `{"at":<epoch>,"items":[...]}` + `FeedCache(savedAt, videos)`; แคชรุ่นเก่า (array ล้วน) ถือว่า savedAt=0 → รีเฟรช
- แก้ `MainActivity`: TTL 30 นาที (สด = ใช้แคช, เก่า = โชว์ของเดิมแล้วดึงใหม่เบื้องหลัง), `feedRequestId` กันผลลัพธ์แท็บเก่ามาทับแท็บใหม่, หน้าแรกหมุนทีละ 3 แท็บต่อการรีเฟรช (`homeRotation`), `onResume` รีเฟรชตาม TTL, callback ใหม่ `onRefreshTab` ให้ปุ่มรีเฟรชแท็บ force จริง (phone + tv)
- ทดสอบบน Infinix X6532: เคลียร์แคช → เปิดแอป แท็บ "ข่าว" ได้ LIVE #คุยข่าวเช้าวันที่ 9 ธ.ค. (3 ชม.), แท็บ "แมนยู" ได้ LIVE/ข่าวปัจจุบัน, หน้าแรกได้ไฮไลท์ UCL 26/27 (8 ชม.) + สปอยล์อนิเมะ (1 ชม.), กดรีเฟรชแล้วลำดับ/เนื้อหาเปลี่ยนจริง + ไฟล์แคช mtime อัปเดต; ไม่มี crash ใน logcat
- เวอร์ชัน: 0.4-m2 (versionCode 5)

## อัปเดต 9 ธ.ค. 2026 — 0.4-m3: ฟีดผสม ล่าสุด+ตรงเรื่อง+ยอดนิยม, หน้าแรก ข่าว+ความสนใจ, เปิดแท็บซ้ำรีเฟรช
- อาการที่ผู้ใช้แจ้ง: แท็บ "ยอดนิยม" ควรเป็นข่าว+ความสนใจล่าสุด · แต่ละแท็บควรมีล่าสุด+เหมาะสม+ยอดนิยม · ตอนนี้เป็นล่าสุดอย่างเดียวและบางแท็บมีคลิปเดียว
- สาเหตุ: ใช้ `params=CAISBAgCEAE=` = sortBy=date + **กรอง "อัปโหลดวันนี้"** + type=video → แท็บเฉพาะทาง (เช่น ทำทุเรียน) มีของวันนี้ไม่กี่ชิ้น; ไม่มี popular/relevance ผสม
- วัดจริงจาก PC (YouTube WEB 12/2026): `CAISBAgDEAE=` = date sort + สัปดาห์นี้ + video (20 ผล ครบทุกแท็บที่ทดสอบ) · `CAMSBAgDEAE=` = view sort + สัปดาห์นี้ + video (ยอดนิยมสด) · `CAMSBAgB...` ลำดับฟิลด์ผิด = ตอบว่าง
- `yt-api`: เปลี่ยน `search(sortByDate:Boolean)` → `search(sort: SearchSort)` โดยมี `RELEVANCE`/`NEWEST`/`POPULAR` (cache key `q|SORT`) — ช่องค้นหา/related ยังใช้ relevance
- `MainActivity`: `mixedQueryVideos()` ยิง 3 sort พร้อมกันต่อคำค้น → `interleaveDiverse()` สลับอันดับ + dedupe + จำกัดช่องเดิม 2 คลิป/ฟีด (ผ่อนเป็น 4 ถ้ายังไม่ครบ) → 30 คลิป
- หน้าแรก (แท็บ "ยอดนิยม"): `HOME_NEWS_QUERY="ข่าววันนี้ ล่าสุด"` ทุกครั้ง + ความสนใจจากแท็บผู้ใช้หมุนครั้งละ 2 แท็บ (เว้นแท็บข่าว/เว้นช่วงด้วย stride) × `NEWEST` — ข่าว+ความสนใจล่าสุดจริง
- กันยิงซ้ำ: `inFlightFeedKey` (token `cacheKey#requestId`) — กดแท็บรัว ๆ ไม่ยิงซ้ำ; cache key ขึ้น `v2` (แคชเก่าไม่ถูกใช้)
- เปิดแท็บซ้ำ = **stale-while-revalidate**: โชว์แคชทันทีก่อนแล้วดึงใหม่เบื้องหลังทุกครั้ง (`alwaysRefresh=true`); กลับเข้าแอป/เปิดแอปใหม่ใช้ TTL 30 นาที; onCreate โหลดแท็บที่เลือกไว้ (เดิมโหลดหน้าแรกทับ)
- ทดสอบ Infinix X6532 (v0.4-m3 versionCode 6): หน้าแรก 30 คลิป/23 ช่อง ผสมข่าว 5 ชม.+ฟุตบอล 12 ชม.+สายบันเทิง · แท็บข่าว 30 คลิป/18 ช่อง (โหนกระแสไม่เกิน 3) · "ทำทุเรียน" 30 คลิป/23 ช่อง (เดิม ~1) · เปิดแท็บข่าวซ้ำ: mtime คงเดิมตอนเปิด (โชว์แคช) แล้ว +39 วิหลังรีเฟรชเสร็จ; HOME→กลับเข้าแอป mtime ไม่เปลี่ยน (TTL) · TV flavor build ผ่าน

## QA มือถือ 11 ธ.ค. 2026 (ก่อนแก้ v0.4-m5)
- รายงานเต็ม `docs/QA-2026-12-11-phone.md` · สกรีนช็อต `~/Pictures/ytnx-qa-2026-12-11/`
- Cold start: debug 5.2 วิ → release 2.0 วิ (Settings 0.88) · hot 0.12 วิ · no crash/ANR, janky 8.9%
- Playback "หยุด/เล่นไม่ได้" reproduce ด้วยการตัดเน็ต: `IO_NETWORK_CONNECTION_FAILED` → re-fetch fail → error อังกฤษทับวิดีโอ → เน็ตกลับมาไม่ฟื้นเอง (watchdog ไม่เคยถูก schedule, stallRetries ไม่ reset, ไม่มี network callback)
- บั๊กแฝง: `parseFormats()` `substringBefore(";")` ทำให้กรอง VP9 ใน `bestPlayable()` ไม่ทำงาน · HLS มี AVC+VP9 · muxed=0 จาก VISIONOS
- UI: fullscreen แนวนอนไม่ immersive, หมุนจอเพลเยอร์เลย์เอาต์เพี้ยน, placeholder ค้นหาซ้อน
- หมายเหตุ: บนเครื่อง Infinix ตอนนี้เป็น **release APK** (sign ด้วย ~/.android/debug.keystore, versionCode 8) ที่ build จาก working tree — กลับเป็น debug ได้ด้วย `adb install -r app/build/outputs/apk/phone/debug/app-phone-debug.apk`

## 11 ธ.ค. 2026 บ่าย — v0.4-m5 (commit 82ffa1e) แก้ครบ P0-P3
- **ผลวัดบนเครื่องจริง**: cold start debug m4 5.2 วิ → release m5 **0.49-0.75 วิ** (R8 + ย้าย init ออก main) · APK 14→2.3 MB · เน็ตตัดแล้วเปิดคืน → **เล่นต่อเองภายใน ~4 วิ** จากตำแหน่งเดิม · decoder เป็น `c2.mtk.avc.decoder` (HLS กรอง VP9/AV1 ที่ `player/YtnxMediaSourceFactory.kt`)
- ทดสอบแล้ว: fullscreen immersive เต็มจอจริง ออกแล้วบาร์กลับ, ฟีด/ค้นหา/เล่น/เบื้องหลังปกติ ไม่ crash
- **ยังไม่ได้ทดสอบ 1 จุด**: edit สุดท้ายย้าย resizeMode ไป `LaunchedEffect(isFullscreen, playerView)` — ตั้งใจแก้อาการ "ออกจาก fullscreen แล้วภาพยังถูก zoom" · build debug ผ่านแล้วแต่ยังไม่ได้ติดตั้ง/เช็กบนเครื่อง
- **เครื่อง Infinix ตอนนี้**: ติดตั้ง **release 0.4-m5** (sign debug key) ที่ build ก่อน edit สุดท้าย · ข้อมูลผู้ใช้ครบ
- APK ทุกเวอร์ชันเก็บใน `dist/` (gitignore): m4 debug/release, m5 debug/release · ก่อนแก้มี branch `backup/pre-qa-2026-12-11` และ `wip/pre-qa-2026-12-11` + patch `dist/wip-2026-12-11-before-qa.patch`
- **ยังไม่ push** — commit ใหม่ 3 อันอยู่ local (b3d1145 channel, 89349ae qa, 82ffa1e fix)
- เหลืองาน: เช็ก resizeMode ตอนออก fullscreen, พิจารณา baseline profile (ตอนนี้เร็วพอแล้ว), muxed=0 จาก VISIONOS → fallback ไม่มีเสียง (ยังไม่ merge audio)

## 13 ธ.ค. 2026 — v0.4-m6: เสียงต้นฉบับ + คุณภาพดาวน์โหลด + เมนูในคลัง + แก้ ANR
- **เสียงอัตโนมัติ (dubbed-auto) ถูกเลือกเป็นค่าเริ่มต้น**: master HLS ของคลิป multi-audio เรียง `NAME="American English - dubbed-auto"` ก่อน `NAME="ไทย - original"` ทั้งคู่ `DEFAULT=NO` → ดาวน์โหลด/media3 หยิบตัวแรก = อังกฤษ
- แก้: `player/HlsAudioTracks.kt` ใหม่ (ถอด `YT-EXT-XTAGS` base64 protobuf → `original`/`dubbed-auto`, fallback ชื่อมี `original`/`dubbed`) · `YtnxMediaSourceFactory.FilteringParser` เขียน master ใหม่ก่อนป้อน media3 (`withoutDubbed`) · `OfflineDownloader` ใช้ `pickOriginal` + เขียน master ในเครื่องด้วย `NAME`/`LANGUAGE` จริง · unit test `player/src/test/.../HlsAudioTracksTest.kt` 5 เคสผ่าน
- **คุณภาพดาวน์โหลด**: ค่าเริ่มต้น 720p → **360p** (migrate ครั้งเดียวด้วย `settings_quality_default_v2`) + เพิ่มตัวเลือก **"เสียงเท่านั้น"** (`OfflineDownloader.download(audioOnly=true)` เขียน master แบบ audio-only, เก็บ `.ytnx` ไว้แสดงผล)
- **คลัง > ออฟไลน์/ประวัติ**: ทุกแถวมีปุ่ม ⋮ เปิดเมนู `VideoActionDialog` (เล่นทันที / เล่นถัดไป / เพิ่มเข้าคิวเล่น / ดูช่อง / เพิ่มในเพลย์ลิสต์ / ลบ) — ลบเปลี่ยนชื่อตามที่มา ("ลบออกจากเครื่อง" / "ลบออกจากประวัติ")
- **ANR ตอนลบ/วัดพื้นที่ (สาเหตุจริง)**: `OfflineDownloader.delete()` + `totalBytes()` เดินไฟล์หลายพัน segment บน main thread → "Input dispatching timed out" (trace `/data/anr/anr_2026-12-12-16-36-58-057`) · แก้เป็น `deleteOfflineInBackground()` + `refreshStorageBytes()` (thread + `storageBytes` ผ่าน `runOnUiThread`) — ทดสอบลบบนเครื่องจริงแล้วแอปไม่ค้าง
- ทดสอบ Infinix X6532: ดาวน์โหลด `78uURXI_MQI` → `master.m3u8` มี `NAME="ไทย - original",LANGUAGE="th"` (ยืนยันด้วย `run-as`) · คลัง 20 รายการ เมนู ⋮ ใช้งานได้ · เล่นออฟไลน์ได้ใน release build · เพิ่ม "ดูภายหลัง" 7→8 สำเร็จ · `session_queue_json` มีคลิปที่เพิ่มจากคลัง
- versionCode 10 / versionName 0.4-m6 · APK: `dist/ytnx-0.4-m6-phone-release-debugkey.apk`

## 14 ธ.ค. 2026 — UI 2 ภาษา (ไทย/อังกฤษ) ในตั้งค่า (commit 4b3ca4f, ยังไม่ push)
- ตั้งค่า > ภาษา: **ตามเครื่อง (System)** / **ไทย** / **English** — ค่าเริ่มต้น = ตามเครื่อง (เครื่องภาษาไทย → ไทย, อื่น ๆ → อังกฤษ) · แตะเปลี่ยนได้ทันทีทั้งแอปโดยไม่ต้องปิด/เปิดใหม่
- สถาปัตยกรรม: `app/src/main/java/com/ytnx/app/i18n/Lang.kt` — `Lang.tl(th, en)` อ่าน `Lang.current` (Compose mutableState) จึง recompose เอง · `AppLanguage {SYSTEM,THAI,ENGLISH}` · `LanguageSection.kt` = ตัวเลือกในตั้งค่าใช้ร่วม phone+TV
- เก็บค่า: `YtnxSettings.language` ("system"|"th"|"en") → `YtnxStore` key `settings_language` · `MainActivity.onCreate` เรียก `Lang.apply(settings.language)` และ apply ซ้ำใน `onSettingsChange`
- แปล 189 literal: phone AppScreen 108, tv AppScreen 36, MainActivity 31, OfflineDownloader 14 (codemod: `/tmp/ytnx/codemod_i18n.py` + mapping `/tmp/ytnx/i18n.tsv` — `/tmp` หายได้)
- **ไม่แปล (ตั้งใจ)**: ชื่อแท็บ/เพลย์ลิสต์/คิวเพราะเป็นข้อมูลผู้ใช้ที่ persist, ค่าคงที่ `YtnxSettings.AUDIO_ONLY` (เก็บไทยเดิม แต่แสดงเป็น Audio only ด้วย `qualityLabel()`), `HOME_NEWS_QUERY` (คำค้นหา YouTube), ข้อความใน log, เมตาดาต้าในไฟล์ .m3u8
- แก้เลย์เอาต์ตาม: บาร์ล่าง "Subscriptions" เคยขึ้น 2 บรรทัด → font 9sp + maxLines 1 + softWrap false; ข้อความสวิตช์ตั้งค่าเพิ่ม `weight(1f)` ไม่ให้ชนปุ่ม
- ทดสอบจริงบน Infinix X6532 (debug APK, Wi‑Fi adb `192.168.1.91:43927`): เปลี่ยนเป็นภาษาอังกฤษเห็นผลทันทีใน Settings/Home/Library, กลับไทยได้, รีสตาร์ทแล้วคงค่า · สกรีนช็อต `~/Pictures/ytnx-i18n-2026-12-14/`
- **ขอบเขต: เฉพาะมือถือ** — ผู้ใช้สั่ง "ทำเฉพาะกับมือถือ" จึง revert TV ออกทั้งหมด (commit ถัดมา): `app/src/tv/.../AppScreen.kt` กลับเป็นเวอร์ชันก่อน i18n ไม่มีตัวเลือกภาษาและใช้ข้อความไทยเหมือนเดิม · ไฟล์ shared (Lang/i18n) ยังอยู่แต่ TV ไม่เรียกใช้
- build `:app:assemblePhoneDebug` + `:app:assembleTvDebug` ผ่านทั้งคู่
- ยังค้างจากก่อนหน้า: เช็ก resizeMode ออก fullscreen, baseline profile, muxed=0 จาก VISIONOS (ไม่มีเสียงถ้า fallback)

## 15 ธ.ค. 2026 — ซับไตเติลบนมือถือ (เลือกภาษาได้) + แก้ "เล่นไม่ได้ชั่วคราว"
- **อาการผู้ใช้**: เล่นวิดีโอไม่ได้ทั้งแบบสดและจากคลัง ขึ้น "เล่นไม่ได้ชั่วคราว"
- **สาเหตุจริง (logcat เครื่องจริง)**: `ERROR_CODE_FAILED_RUNTIME_CHECK` → `IllegalStateException: Legacy decoding is disabled, can't handle text/vtt samples (expected application/x-media3-cues)`
  - โค้ดซับช่วงแรกแปะ `SubtitleConfiguration` **ทุกแทร็ก (คลิปหนึ่งมี 40–50 ภาษา)** ลง media item ทุกคลิป + ใช้ `SingleSampleMediaSource` (media3 1.5 ไม่มีช่องใส่ `SubtitleParser`) → ตัวเล่นล้มก่อนเริ่มเล่น
  - `availableCaptions` ไม่ถูกล้างตอนเปลี่ยนคลิป → เล่นจากคลัง (ไฟล์ local ไม่ fetch ใหม่) ยังแปะซับของคลิปเก่า → พังด้วย
- **แก้**: `YtnxMediaSourceFactory.subtitleSource()` = `ProgressiveMediaSource` + `SubtitleExtractor(WebvttParser(), format)` แล้ว merge ด้วย `MergingMediaSource` · แนบเฉพาะภาษาที่เลือก (ไม่ใช่ 50) · `playVideo()` ล้าง `availableCaptions` ทุกครั้ง · `selectCaption()` ประกอบ media item ใหม่แล้ว seek กลับจุดเดิม (สลับภาษาได้ระหว่างเล่น)
- **UI**: ชิป "CC" บนตัวเล่น (แดง + รหัสภาษาเมื่อเปิด) · ชีตเลือกภาษา (ปิด / ภาษาของเครื่องขึ้นก่อน / ที่เหลือตาม YouTube) · ซับสไตล์เดียวกับทีวี = ตัวขาวล้วน serif ไม่มีพื้นดำ + เงาจาง (`subtitleView` ใน `bindPlayerView`)
- **ดีขึ้นสำหรับ debug**: ข้อความ "เล่นไม่ได้ชั่วคราว" แสดงรหัส error ต่อท้ายเมื่อ build เป็น debuggable (`ERROR_CODE_...`) — ครั้งหน้าจะรู้สาเหตุทันที
- ทดสอบ Infinix X6532 (Wireless debugging `192.168.1.78:35043`): เปิดซับไทยแล้วขึ้นตรงเวลา, ไม่มี error ใน logcat, เล่นเต็มจอ/slide ปกติ
- **วาดซับเองด้วย Compose แล้ว** (15 ธ.ค. 2026 ต่อมา): `SubtitleView` ของ media3 จัดตำแหน่งบรรทัดไทยยาวผิด → ตัวหนังสือล้นขอบซ้าย/ล่าง แก้ไม่หายด้วยการลดขนาด
  - `yt-api/Captions.kt` (`CaptionCues.fromJson3` + `textAt`) ย้ายจาก `ytnx_tv` · `InnertubeClient.fetchCaptionCues(track)` ขอ `&fmt=json3`
  - `MainActivity`: `captionCues`/`captionText` + `captionTicker` (250ms อ่าน `controller.currentPosition`) · เลือกภาษาแล้วดึง cue ทันที (ไม่ต้อง prepare ใหม่ = สลับภาษาไม่สะดุด) · จำภาษาไว้ใช้กับคลิปถัดไป
  - UI: `PhonePlayerScreen` วาด `Text` ในกล่องวิดีโอ — `textAlign = Center`, `maxLines 3`, เงาดำ blur 8, เยื้องล่าง 18dp (แนวตั้ง) / 64dp (เต็มจอ), ขนาด 16sp แนวตั้ง · 20sp เต็มจอ
  - ปิด `subtitleView` ของ media3 (`View.GONE`) และถอดโค้ด merge subtitle ใน `YtnxMediaSourceFactory` ออก (ไม่ต้องใช้แล้ว)
  - ทดสอบ Infinix X6532: แนวตั้ง 2 บรรทัดกึ่งกลางไม่ล้นจอ · เต็มจอ 1 บรรทัดขนาด 20sp อยู่เหนือขอบล่าง

## 23 ธ.ค. 2026 — v0.4-m7: คิวเล่นต่อและเพลย์ลิสต์
- อาการ: เพิ่มวิดีโอเข้าคิวได้ แต่เมื่อรายการปัจจุบันจบ รายการถัดไปไม่เริ่มเล่น
- สาเหตุ: playback-ended callback จับ `activeQueue` ค่าเริ่มต้นที่ว่างไว้ ไม่เห็นคิวที่เพิ่มภายหลัง
- แก้ `app/src/phone/java/com/ytnx/app/ui/AppScreen.kt`: ใช้ `rememberUpdatedState` ให้ callback อ่านคิวล่าสุดทุกครั้ง
- แก้เพลย์ลิสต์: “เล่นทั้งหมด” และการเลือกวิดีโอจะใส่เฉพาะรายการถัดไปในคิว ไม่ใส่รายการปัจจุบันซ้ำ
- ทดสอบบน Infinix X6532 ผ่าน USB: เพิ่มเข้าคิว/เปิดหน้าเพลย์ลิสต์ได้, build และเปิดแอปไม่มี crash
- Build: `assemblePhoneDebug` ผ่าน · APK ติดตั้งสำเร็จ · versionName `0.4-m6`, versionCode `10`
- Git: commit `e645ca6`, tag `v0.4-m7`, pushed to `main`
- Release: https://github.com/makzilla08/ytnx/releases/tag/v0.4-m7
