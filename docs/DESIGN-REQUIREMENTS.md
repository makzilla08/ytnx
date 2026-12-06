# ข้อกำหนดการออกแบบ & ไกด์นำทาง — แอป YouTube ไร้โฆษณา (TV + มือถือ)

- สถานะ: **v0.1 ร่างแรก** · จัดทำ 5 ธ.ค. 2026
- Working title: **`ytnx`** (ตั้งชื่อจริง/แบรนด์ภายหลัง)
- ที่อยู่โปรเจค: `~/Projects/ytnx`
- ใช้คู่กัน 3 ไฟล์: ไฟล์นี้ (ข้อกำหนด) · `docs/KNOWLEDGE.md` (องค์ความรู้+ผลวิเคราะห์) · `PROJECT_MEMORY.md` (สถานะงานล่าสุด)

---

## 1. วิสัยทัศน์ & เป้าหมาย

แอป open-source เล่น YouTube **ไม่มีโฆษณา** ทำงานเต็มรูปแบบบน **Android TV และมือถือ** ด้วยฐานโค้ดเดียวกัน โดย:

1. **ไม่ดัดแปลงโค้ด Google** — ไม่ decompile/rebuild YouTube APK (ผิดลิขสิทธิ์ + อ่านไม่รู้เรื่อง 97.5% ถูก R8 ตัดชื่อ)
2. **ไม่มีโฆษณา "โดยการออกแบบ" (by construction)** — ไม่ใช่ ad-blocker แต่ไม่เคยรับ/ไม่เคย parse ข้อมูลโฆษณาจาก server
3. **ฟีเจอร์หลักเทียบเท่าแอปทางการ**: เรียกดูหน้าแรก · ค้นหา · เล่นวิดีโอ (คุณภาพสูง/HDR/4K) · ประวัติ · resume · สมัครสมาชิกช่อง · ซับไตเติล
4. **รองรับ 2 form factor**: ทีวี (10-foot UI, D-pad, remote) + มือถือ (touch, gesture)

### เป้าหมายคุณภาพ (acceptance ระดับแอป)
- เล่นวิดีโอได้ภายใน ≤ 3 วินาทีจากกดเล่น (warm) / ≤ 6 วินาที (cold)
- ฟีเจอร์หลักทั้งหมดใช้ได้โดย **ไม่ต้องล็อกอิน Google** (v1)
- แอปไม่มีโฆษณา 100% ของทุก format (pre-roll/mid-roll/banner/overlay/sponsored card)
- ทนทานต่อการเปลี่ยนแปลงของ YouTube: ล่มแล้ว recover เองได้ (client rotation) ไม่ต้องรออัปเดตแอปทันที

---

## 2. ขอบเขต (Scope)

### M0 — Spike (พิสูจน์ทางเทคนิค 1-2 วัน)
- เรียก `POST youtubei/v1/player` สำเร็จ → ได้ stream URL → เล่นด้วย Media3 ได้จริง **บนทีวีจริง + มือถือจริง**
- สรุปสถานะ sig / n-sig / PoToken ว่าต้องทำขั้นไหนถึงเล่นได้ (อ่าน `docs/KNOWLEDGE.md` §2-3)
- **Done = วิดีโอเล่นบนทีวีผ่าน remoteได้**

### M1 — MVP ทีวี
- หน้าแรก/เรียกดู + ค้นหา + เล่นวิดีโอ + ซับไตเติล + ประวัติ/resume (local) + ตั้งค่า
- Client rotation + error recovery พื้นฐาน
- **Done = ใช้ดู YouTube แทนแอปทางการได้จริงในชีวิตประจำวัน (ทีวี)**

### M2 — มือถือ
- UI สัมผัส (ตารางวิดีโอ, swipe, gesture ย้อนกลับ) + background/PiP + ดาวน์โหลดประวัติ/ช่อง
- **Done = APK เดียวกัน (หรือ flavor) ใช้ได้ทั้งทีวี+มือถือ**

### M3 — ของเสริม
- SponsorBlock (ข้ามช่วง sponsor) · DeArrow · home-screen channels (TV) · cast/second-screen · สมัครสมาชิกช่อง+รายการ (เก็บ local หรือผ่าน account) · แจ้งเตือนคลิปใหม่

### Non-goals (v1) — ทำภายหลังหรือไม่ทำเลย
- ล็อกอิน Google จริง (ใช้ TV pairing/cookies แบบ NewPipe ทีหลัง) · ดาวน์โหลดดูออฟไลน์ · Premium codecs ที่ผูกบัญชี · แจกจ่าย Play Store (ใช้ sideload/F-Droid/GitHub Releases)
- ไม่ทำ ad-blocker ฝั่ง client (ทางเลือกที่ถูกปฏิเสธ — ดู §4)

---

## 3. ข้อกำหนดฟังก์ชัน (Functional Requirements)

| ID | ข้อกำหนด |
|---|---|
| FR-1 | **เล่นวิดีโอ**: DASH/HLS adaptive · เลือกคุณภาพเอง/auto · เล่นต่อเนื่อง (up next) · ระบบเสียง/ซับหลาย轨 · จำตำแหน่ง resume |
| FR-2 | **ไร้โฆษณาโดยการออกแบบ**: parse เฉพาะ `playabilityStatus` + `streamingData` + `captions` เท่านั้น — **ห้ามอ่าน/เก็บ/ส่งต่อ field `adPlacements`, `playerAds`, `adSlots` เด็ดขาด** (เขียนเป็น lint rule ในโปรเจค) + เลือก Innertube client ที่ไม่ส่ง ad break |
| FR-3 | **SponsorBlock**: ดึง segment จาก API สาธารณะ → seek อัตโนมัติ (3 โหมด: เงียบ/ toast/ dialog) + สีบน seekbar |
| FR-4 | **เรียกดู/ค้นหา**: หน้าแรก (trending/feed) · ค้นหา (autocomplete+ล้างประวัติ) · หน้าช่อง/playlist · หน้าคอมเมนต์ |
| FR-5 | **ประวัติ/สมัคร/resume**: เก็บ local (Room) ไม่พึ่งบัญชี · resume ทุกวิดีโอ · ดูต่ออัตโนมัติ |
| FR-6 | **ทีวี UX**: เล่นด้วย remote ได้ทุกหน้า (D-pad ครบ) · โฟกัสชัดเจน · ค้นหาด้วยรีโมต (IME บนทีวี) · home-screen channels · ปุ่มลัดบน remote (play/pause/seek) |
| FR-7 | **มือถือ UX**: touch ทั้งหมด · swipe ย้อนกลับ · gesture เล่น/หยุด · full-screen landscape อัตโนมัติ · PiP |
| FR-8 | **ความทนทาน**: ถ้า client ใดเล่นไม่ได้ → สลับ client ถัดไปอัตโนมัติ (chainตายตัว) → ลดคุณภาพ → reload → แจ้ง user พร้อมปุ่มลองใหม่ · ไม่ crash เมื่อ response เปลี่ยนรูปแบบ |
| FR-9 | **ตั้งค่า**: คุณภาพเริ่มต้น · ซับอัตโนมัติ+ภาษา · SponsorBlock on/off ต่อหมวด · โหมดเด็ก/เซ็นเซอร์ · ประวัติล้างได้ · ขั้นสูง: client ที่ใช้, จำลอง PoToken |
| FR-10 | **ภาษาไทย**: UI เป็นไทย+อังกฤษ (values-th) · ฟอนต์ไทยแสดงถูกต้องทุกจอ · ค้นหาไทยได้ |

---

## 4. การตัดสินใจสถาปัตยกรรม (ADR ย่อ)

| เรื่อง | ตัดสินใจ | เหตุผล | ทางเลือกที่ปฏิเสธ |
|---|---|---|---|
| ภาษา | Kotlin 100% | modern, coroutines | Java |
| SDK | minSdk **26** · target/compile **37** (เท่า YouTube app) | ทีวีรุ่นเก่าส่วนใหญ่ยัง ≥26; target 37 กัน Play policy + ตรงค่าจริงที่วัดจาก APK | minSdk 21 (ทำให้เสีย code path เปล่า) |
| **Player** | **Media3 ExoPlayer (androidx.media3)** | maintain โดย Google, DASH/HLS/DRM/PiP ครบ, มี extension SABR? (ต้องเช็ค) | fork ExoPlayer แบบ SmartTube (ดูแลยาก, 994 ไฟล์ vendored) |
| **API layer** | เขียนเอง: OkHttp + kotlinx.serialization บนแบบแผน MediaServiceCore | 代码 น้อย+เข้าใจเอง, SmartTube **MIT** ให้ใช้แบบแผนได้, เลือกได้ว่าจะ copy ไหม | NewPipeExtractor ตรง ๆ (GPL-3 → ผูกแอปเป็น GPL), WebView wrapper (เปราะบาง) |
| **UI** | Compose ทั้งคู่: phone + **Compose for TV** (androidx.tv) | codebase เดียว, modern; Leanback ถูกหยุดพัฒนา | Leanback (ใช้โดย SmartTube แต่ maintenance ต่ำ) — ถ้าเจอปัญหา D-pad หนักค่อย fallback |
| DI | Hilt | มาตรฐาน, สวมกับ MVVM | manual singleton แบบ SmartTube (ตามยากเมื่อโปรเจคโต) |
| Async | Coroutines + Flow | มาตรฐาน | RxJava (SmartTube ใช้) |
| Local | Room (history/subs) + DataStore (settings) | | SharedPreferences |
| Architecture | MVVM + ชั้น data/domainบาง ๆ | ไม่ over-engineer | Clean architecture เต็มรูปแบบ (usecase ทุกจุด) |

### สถาปัตยกรรมเป้าหมาย (ชั้น)

```
┌─────────────────────────────────────────────┐
│ UI:  :app-tv (Compose TV)   :app-phone (Compose) │  ← module เดียวหรือ flavor 2 ตัว
├─────────────────────────────────────────────┤
│ domain:  models + usecases (บาง)            │
├─────────────────────────────────────────────┤
│ data:  repositories                         │
│  ├─ YouTubeRepository ──────────────┐       │
│  ├─ HistoryRepository (Room)        │       │
│  └─ SponsorBlockRepository (HTTP)   │       │
├─────────────────────────────────────┼───────┤
│ :yt-api  (Innertube client)         │       │
│  ├─ ClientsRegistry (TV/WEB/IOS/…) ← rotation chain │
│  ├─ PlayerApi (/player) · Browse/Search/Next │
│  ├─ StreamExtraction (sig, n-sig, PoToken)   │
│  └─ Format → MPD/HLS builder        │       │
├─────────────────────────────────────┴───────┤
│ :player  (Media3 wrapper + error controller) │
└─────────────────────────────────────────────┘
```

**ข้อห้ามเชิงสถาปัตยกรรม (hard rules)**
1. ห้ามชั้น UI ยิง HTTP ตรง — ผ่าน repository เสมอ
2. ห้ามมี code path ใดอ่านฟิลด์โฆษณา (FR-2) — violation = bug ระดับ blocker
3. ค่า hardcode ทั้งหมด (client version, API key, endpoint) อยู่ไฟล์เดียว `YtConstants` — เผื่อแก้เมื่อ YouTube เปลี่ยน
4. ทุก error จาก network ต้องจบเป็น sealed class ที่ UI แปลเป็นข้อความ+ปุ่มลองใหม่ได้ (ห้าม crash)

---

## 5. องค์ความรู้ที่ต้องรู้ก่อนเขียนโค้ด (สรุปย่อ — เต็มที่ `docs/KNOWLEDGE.md`)

1. **Innertube** = API ภายในของ YouTube (`youtubei/v1/player`, `/browse`, `/search`, `/next`) ไม่มีเอกสารทางการ — แอปทางการ/เบราว์เซอร์ใช้ทั้งคู่
   - **กลยุทธ์ client ที่พิสูจน์แล้วจาก NewPipe**: **`VISIONOS` (id 101) เรียก `/player` เพื่อเอา stream** (YouTube ไม่ส่งโฆษณา) + **`WEB` (id 1) สำหรับ list/metadata** + `visitorData` สด (POST `visitor_id`) + cookie `SOCS` ทุก request (ดู KNOWLEDGE §6.1)
2. **ทำไมไม่มีโฆษณา (by construction)**: โฆษณาถูกขับโดย field `adPlacements`/`adBreaks` ใน player response + client profile ที่ใช้ — แอปเรา parse เฉพาะ `streamingData` และใช้ client ที่ YouTube ไม่ส่ง ad break → สตรีมที่ได้ไม่มีโฆษณา ไม่ต้องบล็อกอะไรเลย (พิสูจน์แล้วจาก SmartTube)
3. **อุปสรรคทางเทคนิคที่ทำให้ app ตายได้**:
   - **sig / n-sig** — URL สตรีมถูกเข้ารหัส ต้องถอดด้วย JS ที่ extract จาก YouTube (`nsigsolver`)
   - **PoToken** (Proof of Origin) — บาง client ต้องมี token สร้างผ่าน WebView/V8 หรือ service ภายนอก
   - **SABR** — สตรีมโปรโตคอลใหม่ของ YouTube ที่ยังไม่รองรับเต็มที่ใน Media3
   - **client rotation** — YouTube บล็อก/ลดสิทธิ client เป็นระยะ → ต้องมี chain fallback (ดู §6 ของ KNOWLEDGE)
4. **License**: ห้ามคัดลอกโค้ดโดยไม่ดู license (GPL-3 ผูกแอปต้องเปิด GPL-3 · MIT ใช้ได้ยืดหยุ่น) — ดูตารางใน KNOWLEDGE §5
5. **Trademark**: ห้ามใช้ชื่อ/ไอคอน/สีแบรนด์ YouTube (อย่างเป็นทางการ) ในแอป — ใช้ชื่อ+ไอคอนของตัวเอง

---

## 6. แผนงาน & Definition of Done

| Milestone | เนื้อหา | Done = |
|---|---|---|
| M0 spike | พิสูจน์ `/player` + Media3 เล่นได้ | เล่นได้บนทีวีจริง (adb) + มือถือจริง |
| M1 TV MVP | browse/search/play/history/resume/settings + rotation | ใช้ดูแทนแอปทางการได้ 1 สัปดาห์โดยไม่ต้องเปิด YouTube app |
| M2 phone | UI สัมผัส + PiP + build variant เดียวจบ | APK เดียวใช้ 2 อุปกรณ์ |
| M3 extras | SponsorBlock, DeArrow, home channels, subs | ฟีเจอร์ครบตาม FR-3/FR-5 |

- **ทดสอบทุก milestone บนอุปกรณ์จริง** (ทีวี Aconatic + Infinix) ห้ามประกาศ done จาก emulator อย่างเดียว

---

## 7. ความเสี่ยง & Mitigation

| ความเสี่ยง | ผลกระทบ | Mitigation |
|---|---|---|
| YouTube เปลี่ยน API/sig | เล่นไม่ได้ | client rotation + constants อยู่ไฟล์เดียว + ตามชุมชน (NewPipe/SmartTube/MediaServiceCore) เร็ว |
| PoToken บังคับกับทุก client | เล่นไม่ได้ | spike ตั้งแต่ M0 รู้สภาพจริงเร็ว; fallback ผ่าน WebView หรือ client ที่ยังไม่บังคับ |
| SABR ถูกบังคับ | สตรีมใหม่เล่นไม่ได้ | ติดตาม Media3 extension; fallback ไป HLS manifest ที่ยังให้ |
| GPL contamination | ถูกบังคับเปิดซอร์ส | ดูตาราง license ก่อนคัดลอกทุกครั้ง (บันทึกใน AGENTS.md) |
| ToS/กฎหมาย | ใช้ส่วนตัวได้ แต่เสี่ยง | sideload ส่วนตัว ห้ามขึ้น Play Store ในชื่อ/แบบที่ทำให้เข้าใจผิด |
| Compose TV มีข้อจำกัด D-pad | UI ทีวีช้า | spike D-pad ใน M0; fallback = Leanback ตาม SmartTube |

---

## 8. แหล่งอ้างอิง

- source ที่ clone ไว้: `/tmp/opencode/yt-app-design/refs/{NewPipe,NewPipeExtractor,SmartTube}` (ถ้า /tmp หาย → clone ใหม่ shallow)
- ผลวิเคราะห์ APK จริง + SmartTube/Brave รายละเอียด: `docs/KNOWLEDGE.md`
- endpoint/ค่าจริงที่วัดจาก APK ผู้ใช้: ดู KNOWLEDGE §1
