# AGENTS.md — ytnx (แอป YouTube ไร้โฆษณา — **โครงการนี้ = มือถือ**)

## ภาพรวม (1 บรรทัด)
แอป open-source เล่น YouTube ไม่มีโฆษณา (by construction, ไม่ใช่ ad-blocker) · Kotlin + Media3 + Compose · เริ่ม 5 ธ.ค. 2026

## ขอบเขตโปรเจค (สำคัญ)
- **`~/Projects/ytnx` (ที่นี่) = แอปมือถือ** `com.ytnx.app` · build ด้วย flavor `phone` (`assemblePhoneDebug`) · โค้ด UI อยู่ `app/src/phone/`
- **`~/Projects/ytnx_tv` = แอปทีวี** `com.ytnx.app.tv` — แยกโปรเจคต่างหาก ไม่ใช่ flavor ของที่นี่ · งานทีวีไปทำที่นี่
- `app/src/tv/` ในโปรเจคนี้เป็นของเก่าที่ค้างไว้ — ไม่ต้องแก้ ไม่ต้อง revert งานทีวีจากที่นี่

## เอกสารคู่มือ (อ่านก่อนเริ่มงานเสมอ)
- `docs/DESIGN-REQUIREMENTS.md` — ข้อกำหนด+ADR+milestone (ไกด์หลัก)
- `docs/KNOWLEDGE.md` — องค์ความรู้: ผลวิเคราะห์ APK, Innertube, sig/PoToken, SmartTube reference, license table
- `PROJECT_MEMORY.md` — สถานะงาน/ค้าง/บทเรียน (อัปเดตเมื่อจบงาน)

## Path ที่ต้องรู้
- SDK: `~/Android/Sdk` · build-tools 34.0.0 · gradle wrapper ใช้ของโปรเจค (ถ้าไม่มี: `~/Projects/android-dev/gradle-8.11.1`)
- source อ้างอิง (shallow clones): `/tmp/opencode/yt-app-design/refs/{NewPipe,NewPipeExtractor,SmartTube}` — **`/tmp` หายได้** ถ้าหมดให้ clone ใหม่ `git clone --depth 1`
- อุปกรณ์ทดสอบ: มือถือ Infinix (adb ผ่าน USB ตรง) · ทีวี Aconatic `adb connect 192.168.1.88:<พอร์ต>` (พอร์ตเปลี่ยนทุกครั้ง — ดูบนทีวีที่หน้าจับคู่ Wi‑Fi)

## คำสั่งหลัก
- **build (ไม่มี wrapper ในโปรเจค — เรียก gradle ตรง):**
  `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ~/Projects/android-dev/gradle-8.11.1/bin/gradle -p ~/Projects/ytnx assembleDebug`
  (default Java = 25 ใช้กับ Gradle 8.11.1 ไม่เสถียร → ต้องชี้ java-21 เสมอ)
- ติดตั้งมือถือ: `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- ติดตั้งทีวี: `adb connect <ip:port> && adb install -r <apk>` (ทีวีใช้ port 35107 แต่เปลี่ยนได้)
- รัน lint: คำสั่งเดียวกัน + `lint`

## กฎเหล็ก (ห้ามฝ่าฝืน)
1. **ห้ามอ่าน/เก็บ field โฆษณา** (`adPlacements`, `playerAds`, `adSlots`) ในโค้ด API layer เด็ดขาด — นี่คือหัวใจของ "ไม่มีโฆษณา" (ดู KNOWLEDGE §2)
2. **ห้าม decompile/ดัดแปลง/คัดลอกโค้ดจาก YouTube APK ของ Google** — ใช้เป็นความรู้เท่านั้น
3. **เช็ค license ก่อนคัดลอกโค้ดจาก reference** — NewPipe/Extractor = GPL-3.0 (คัดลอก → แอปต้อง GPL-3.0) · SmartTube = MIT · ดูตาราง KNOWLEDGE §5 และบันทึกใน PROJECT_MEMORY ทุกครั้ง
4. **ห้ามใช้ชื่อ/ไอคอน/สีแบรนด์ YouTube** ใน UI — ใช้แบรนด์ของตัวเอง
5. ทดสอบบน **อุปกรณ์จริง** (ทีวี/มือถือ) ก่อนประกาศ done — ห้ามจบจาก emulator อย่างเดียว
6. ค่า hardcode ทั้งหมด (client version, API key, endpoint) ใส่ `YtConstants` ไฟล์เดียว — ห้ามกระจาย

## Gotcha ที่รู้แล้ว
- disk เครื่องเหลือ ~49 GB (95% แล้ว) — อย่าเก็บ build cache/clone ใหญ่โดยไม่จำเป็น
- submodules ของ SmartTube (`MediaServiceCore`, `SharedModules`) ไม่ถูก clone มาด้วย — ต้อง `git submodule update --init` ถ้าจะดู
- target/compile SDK แอป YouTube จริง = **37** — ใช้เท่านั้นถ้าต้องการเทียบ behavior
- `/tmp` หายได้ — source refs อยู่ใน `/tmp/opencode/yt-app-design/refs` (clone ใหม่ได้ด้วย depth 1)

## สถานะปัจจุบัน
ดูหัวข้อ "สถานะปัจจุบัน" ใน `PROJECT_MEMORY.md` (ใหม่สุดอยู่บน) — อย่าเชื่อวันที่ในบรรทัดนี้ ให้เชื่อ PROJECT_MEMORY
- ณ 15 ธ.ค. 2026: มือถือ v0.4-m5+ · ซับไตเติลเลือกภาษาได้ (Compose overlay) · แก้ "เล่นไม่ได้ชั่วคราว" แล้ว
