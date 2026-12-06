# องค์ความรู้ — ไกด์สำหรับสร้างแอป YouTube ไร้โฆษณา

> จัดทำ 5 ธ.ค. 2026 จาก (1) ผลวิเคราะห์ APK จริงบนมือถือผู้ใช้ (2) source SmartTube (3) source NewPipe/NewPipeExtractor
> คู่กับ `docs/DESIGN-REQUIREMENTS.md`

---

## 1. ผลวิเคราะห์ APK จริง (บนเครื่องผู้ใช้ — Infinix X6532)

### 1.1 YouTube v21.47.483 (`com.google.android.youtube`)
- **ขนาด/โครง**: base.apk 67.7 MB + 3 split (armeabi_v7a, th, xhdpi) · base ไม่มี native lib
- **โค้ด**: 8 DEX = 52 MB · **85,198 คลาส ถูก R8 ตัดชื่อ 97.5%** (ชื่อจริงเหลือ 2,107) · 82 activities
- **SDK**: minSdk 32 · targetSdk/compileSdk **37**
- **กลไกโฆษณา**: ไม่มี Google Mobile Ads SDK (`gms/ads` = 0) — โฆษณาเป็นของ YouTube เองทั้งหมด
  - string ที่พบ: `AdBreak` 38 · `ad_break` 28 · `adSlot` 18 · `playerAd` 14
  - โฮสต์: `ads.g.doubleclick.net`, `adservice.google.com` (pagead/conv), `googleads.g.doubleclick.net`
  - **โฆษณาถูกขับโดย server response** (`adPlacements`/`adBreaks` ใน player response) — client เป็นแค่ผู้เล่น
- **API ภายใน**: `youtubei/v1` (Innertube) — 355 string · client ที่ใช้: WEB, ANDROID, MWEB, TVHTML5…
- **สตรีม**: ExoPlayer + Widevine (98 string) · attestation/integrity 48 string
- **ข้อสรุป**: rebuild จาก APK นี้ไม่ได้ทั้งเทคนิค (อ่านไม่รู้เรื่อง+ผูก GMS) และกฎหมาย (ลิขสิทธิ์ Google)

### 1.2 Brave v1.100.59 (`com.brave.browser`) — reference ด้าน adblock (ทางเลือกที่เราไม่ใช้)
- Chromium: DEX 3.6 MB (shell) + `libchrome.so` 113 MB · AdBlockEngine ฝัง native
- component filter list จาก `adblock-data.s3.brave.com` (EasyList) + request blocking + cosmetic filtering
- **ข้อจำกัด**: วิดีโอโฆษณาฝังในสตรีม → network blocking เอาไม่หมด ต้อง JS injection → เราจึงเลือกทาง "by construction" แทน

---

## 2. ทำไม "ไม่มีโฆษณา" ทำได้โดยไม่ต้องบล็อก (พิสูจน์จาก SmartTube)

เส้นทางสตรีมจริง:
1. แอปเรียก `POST /youtubei/v1/player` (videoId + client profile) → ได้ response
2. response มีทั้ง `streamingData` ( formats วิดีโอ) **และ** `adPlacements`/`playerAds`/`adBreaks` (ตำแหน่ง+สตรีมโฆษณา)
3. แอปทางการ parse **ทั้งสองส่วน** → โหลดสตรีมโฆษณามาเล่นคั่น
4. **แอปเรา parse เฉพาะ `streamingData` + `playabilityStatus` + `captions`** → field โฆษณาถูกทิ้งตั้งแต่ต้น → ไม่มีอะไรให้เล่น
5. บวกกับ **การเลือก client** (TV/WEB/IOS/ANDROID_VR) ที่ YouTube ส่ง ad break น้อย/ไม่ส่ง → สตรีมที่ได้สะอาดจริง

**หลักฐาน**: SmartTube ไม่มี ad-blocker เลย (grep = 0 hits) และไม่มีฟิลด์โฆษณาถูก parse (`VideoInfo.java` อ่านแค่ playabilityStatus/formats/captions) — ทำงานได้จริงมาหลายปี

→ **กฎการออกแบบ**: "โฆษณา = ข้อมูลที่เราไม่เคยอ่าน" ไม่ใช่ "โฆษณา = สิ่งที่เราบล็อก"

---

## 3. อุปสรรคทางเทคนิคที่ต้องผ่านให้ได้ (ทำไมแอปใหม่ถึงเจ๊งง่าย)

| อุปสรรค | คืออะไร | วิธีรับมือ (จาก SmartTube/NewPipe) |
|---|---|---|
| **sig / n-sig** | URL สตรีม (`youtubei/googlevideo`) ถูกเซ็น + n-param ถูกเข้ารหัส ต้องถอดด้วย JS ที่ extract จาก YouTube เอง | `nsigsolver/yt.solver.core.js` รันใน WebView/V8 · cache ผล |
| **PoToken** (Proof of Origin) | บาง client/ช่วงเวลา บังคับ token พิสูจน์ origin | สร้างผ่าน WebView/V8 (`potokennp2`), fallback cloud (`PoTokenCloudService`), `PoTokenGate` รอ/สลับ client |
| **SABR** | สตรีมโปรโตคอลใหม่ของ YouTube (ไม่ใช่ DASH/HLS ปกติ) | SmartTube มี `library/sabr/` ใน ExoPlayer fork · Media3 ยังไม่ครบ → fallback HLS/DASH |
| **client rotation** | YouTube บล็อก/จำกัด client เป็นระยะ | chain fallback เรียงตายตัว + error controller สลับอัตโนมัติ (ดู §6) |
| **session/config** | ต้อง bootstrap (`/sw.js_data` → `/v1/config`) ก่อนเรียก API บางอย่าง | `Session.kt` — invalidate เมื่อเล่นไม่ได้ |

**บทเรียน**: M0 spike ต้องพิสูจน์ข้อ 1-2 นี้ก่อนสร้าง UI อะไรเลย ถ้า PoToken บังคับทุก client จะได้รู้ตั้งแต่แรก

---

## 4. SmartTube — อ้างอิงสถาปัตยกรรม (สรุป)

### 4.1 ชั้น API
- App ไม่คุย HTTP เอง → `ServiceManager` → `MediaItemService.getFormatInfoObserve(videoId)`
  - `MSC:youtubeapi/service/YouTubeMediaItemService.java` · façade `YouTubeServiceManager.instance()`
- **Endpoints**: `POST www.youtube.com/youtubei/v1/player` · bootstrap `GET /sw.js_data` + `POST /v1/config` · `/browse`, `/search`, `/next`, `/comments`, `/player` , `/reel/reel_item_watch`
- **Client registry** (`AppClient.kt`): TV (TVHTML5), TV_LEGACY, TV_EMBED, WEB, MWEB, ANDROID, ANDROID_VR, IOS, VISIONOS… เวอร์ชัน+API key hardcode ใน `Constants.kt`
- **เส้นทางสตรีม**: `/player` → `MediaItemFormatInfoImpl.kt` → `Player.kt decipher()` (sig+n-sig+PoToken) → **ประกอบ MPD เอง** (`YouTubeMPDBuilder`) หรือ HLS url-list → `VideoLoaderController` → `ExoPlayerController.openDash/openHls/...`

### 4.2 Player
- ใช้ fork **ExoPlayer 2.10.6 (Amazon)** vendored 994 ไฟล์ + `library/sabr/` — **เราไม่ทำแบบนี้** (ใช้ Media3 แทน) แต่ยืมแนวคิด: `TrackSelectorManager` (เลือกคุณภาพ/HDR), `BlacklistMediaCodecSelector` (blacklist codec ตามอุปกรณ์), `AutoFrameRateController` (สลับ refresh rate ตามวิดีโอ)

### 4.3 โครงสร้าง & UX ทีวี (ก๊อปป้ายแนวคิดได้)
- โมดูล: `smarttubetv` (UI) + **`common` (core: presenters + playback controllers 11 ตัว ~6,200 บรรทัด)** + `leanbackassistant` (home channels)
- Pattern เดิม = MVP + singleton ไม่มี DI → เราใช้ MVVM+Hilt แทน
- **D-pad chain**: `MotherActivity` → `GlobalKeyTranslator` (gamepad→DPAD) → `PlayerKeyTranslator` (UP/DOWN=seek speed) → `PlaybackFragment.onDispatchKeyEvent`
- **Resume**: `VideoStateService` = {videoId, positionMs, durationMs, speed} ลง local
- **Home channels**: `ChannelsProvider.java` (Android TV channels) + `launchers/*LauncherActivity`

### 4.4 SponsorBlock (ฟีเจอร์ "skip" จริง ๆ)
- `SponsorBlockController.java` (425 บรรทัด): poll ทุก 1 วิ → `getSponsorSegmentsObserve` → seek ผ่าน (3 โหมด: silent / toast / dialog)
- ปุ่มใน player: `ContentBlockAction` · สีบน seekbar: `SeekBarSegment` · เก็บ per-category+per-channel: `SponsorBlockData`
- คู่กัน: **DeArrow** (ลด clickbait — `ClickbaitRemover.java`), blocked channels

### 4.5 Resilience (หัวใจของความทนทาน)
- **Client rotation chain** (`FormatInfoWrapper.kt CLIENT_LIST` เรียงตายตัว):
  `TV → TV_SAMSUNG → WEB → VISIONOS → TV_DOWNGRADED → WEB_EMBED → IOS → GEO → MWEB → ANDROID_VR`
  - cascade `firstPlayable()`: playable → มี urlFormats → error สุดท้าย
- **ErrorFixerController** (558 บรรทัด): error/buffering นาน → `switchNextClient()` → ไม่ได้ → switch engine → ลดคุณภาพ → ปิดซับ → reload → ยอมแพ้
- constants hardcode แก้เอง (`Constants.kt`), session `invalidate()`, cache 2 ชั้น

> ⚠️ submodules `MediaServiceCore/` + `SharedModules/` ไม่ได้ถูก clone มาด้วย — ต้อง `git submodule update --init` ถ้าจะดูเพิ่ม (path ขึ้นต้น `MSC:` ทั้งหมด)

---

## 5. License — ก่อนคัดลอกโค้ดทุกครั้ง

| โปรเจค | License | ความหมาย |
|---|---|---|
| NewPipe | **GPL-3.0** | คัดลอกโค้ด → แอปเราต้องเป็น GPL-3.0 |
| NewPipeExtractor | **GPL-3.0** | เหมือนกัน — ใช้เป็น "ความรู้/แบบแผน" ได้ แต่ copy โค้ด = ผูก GPL |
| SmartTube (repo หลัก) | **MIT** | ใช้/ดัดแปลงได้ยืดหยุ่น ต้องคง copyright notice |
| MediaServiceCore/SharedModules (submodule ของ SmartTube) | **ยังไม่ได้เช็ค** | ต้อง clone มาดู LICENSE ก่อนใช้ |
| ExoPlayer fork ที่ SmartTube vendor (Amazon build) | Apache-2.0 (ตาม upstream) | OK |

**กฎ**: จะ copy โค้ดจากที่ไหน → เช็ค license ไฟล์นั้นก่อน + บันทึกใน PROJECT_MEMORY.md ว่า copy อะไรจากไหน
**Trademark**: ห้ามใช้ชื่อ/ไอคอน/สี YouTube ใน UI (ใช้แบรนด์ตัวเอง)

---

## 6. NewPipe / NewPipeExtractor — อ้างอิงสถาปัตยกรรม

> source: branch `dev`, NewPipeExtractor @ `8e4b1fb` (1 ธ.ค. 2026) · NewPipe @ `4221c9e` (4 ธ.ค. 2026) · NPE = NewPipeExtractor, NP = NewPipe

### 6.1 การดึงสตรีม (Endpoint + Client ที่ใช้จริง — **สำคัญสุดสำหรับเรา**)
- **Endpoints** (`NPE/.../youtube/YoutubeParsingHelper.java`):
  - `YOUTUBEI_V1_URL = https://www.youtube.com/youtubei/v1/` (WEB-family) · `YOUTUBEI_V1_GAPIS_URL = https://youtubei.googleapis.com/youtubei/v1/` (non-web) · ทุก call ต่อ `?prettyPrint=false`
  - ใช้: `player`, `next`, `browse`, `search`, `guide`, `visitor_id`, `music/get_search_suggestions`
- **Client ที่ใช้จริง (คือหัวใจ)**:
  - **`VISIONOS` (id 101)** → ใช้กับ **`/player` เพื่อเอา stream URLs** (TV/visionOS client = YouTube ไม่ส่งโฆษณา) — URL: `youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t=<generateTParameter>&id=<videoId>` + header `X-Goog-Api-Format-Version: 2` (`YoutubeStreamHelper.getVisionOsPlayerResponse()`)
  - **`WEB` (id 1)** → metadata ทั้งหมด (`next`, `browse`, `search`, `guide`) + videoDetails/thumbnails (ย่อย)
  - `WEB_REMIX` (67) → YouTube Music · `WEB_MUSIC_ANALYTICS` (31) → Charts
  - **ไม่มี ANDROID/IOS/TVHTML5/MWEB ถูกส่งเลย** ตอนนี้ (regex เหลือแค่ไว้ classify URL)
- **บังคับ**: `visitorData` (POST `visitor_id` ก่อนเสมอ) + cookie `SOCS` (consent) + body `contentCheckOk=true`, `racyCheckOk=true`, `cpn`
- **เส้นทาง** (`YoutubeStreamExtractor.onFetchPage()`): ① `fetchVisionOsClient()` → `streamingData` (แหล่งเดียวของสตรีม) ② `setStreamType()` ③ WEB metadata (best-effort, exception ถูกกลืน) ④ POST `next` → related/comments

### 6.2 ทำไมไม่มีโฆษณา (ยืนยันซ้ำ 2 ปัจจัย — ตรงกับ SmartTube)
1. **ปัจจัยหลัก: ไม่มี code path ที่จะเล่นโฆษณามาแต่แรก** — โฆษณา YouTube ไม่ได้อยู่ในสตรีมเนื้อหา แต่เป็น metadata `adPlacements`/`adSlots` ที่ web player ใช้โหลด creative แยกมาต่อใน JS → NewPipe ไม่รัน player JS (มีแค่ lexer ถอด sig/n-param) ไม่มี ad SDK และสร้าง `MediaSource` เองจาก `formats`/`adaptiveFormats`
   - **Grep `adPlacements|adSlots|playerAds|adBreak|companionAd|adSlotRenderer` ใน NPE = 0 hits** (เจอเฉพาะใน base.js ที่ download มาทดสอบ)
   - ฟิลด์ที่อ่านจริง: `playabilityStatus`, `videoDetails`, `streamingData.formats`/`adaptiveFormats`/`hlsManifestUrl`/`dashManifestUrl`, `microformat`, `captions.captionTracks`, `storyboards`
2. **ปัจจัยรอง: client = VISIONOS** — mock response ทั้ง 123 ตัวในชุดทดสอบ **ไม่มี key โฆษณาเลย** (แต่แม้มี ก็จะถูกทิ้งเพราะไม่มีคนอ่าน)
- ไอเดีย "ads" ที่มีในโค้ด = `FoundAdException` (ปฏิเสธ URL redirect จาก `googleads.g.doubleclick.net`) + `isAd()` (กรอง private/deleted ไม่ใช่บล็อกโฆษณา)

### 6.3 Player stack (บทเรียน: อย่า copy สองยุคพร้อมกัน)
- **ExoPlayer 2.19.1 แบบเก่า (ยังไม่ใช่ Media3!)** + RxJava 3 · core อยู่ `NP/app/.../player/Player.java` (2,496 บรรทัด), `PlayerService` (MediaSession), `PlaybackResolver` (สร้าง Progressive/DASH/HLS/MergingMediaSource), `MediaSourceManager` (retry/backoff), `YoutubeHttpDataSource`, seekbar preview จาก storyboards
- **UI กำลังย้ายครึ่งทาง**: Fragment เก่า (single-activity + NavigationHelper statics, ไม่มี Jetpack Navigation) + **`shared` module ใหม่ = Compose Multiplatform + Navigation3 + Koin** (AGP 9.5.2, Kotlin 2.4.21, Room 3.0.3, OkHttp 5.5.1) — 439 ไฟล์ใน app + 277 ใน extractor
- **DI**: app เก่า = manual singleton · shared ใหม่ = Koin → เราเลือก Hilt ตั้งแต่แรก (ไม่ต้องย้ายทีหลัง)

### 6.4 Resilience (แบบแผนที่ควรก๊อปปัญญา — ดูข้อ 4 ของ §7)
- **Typed exception tree** จาก `playabilityStatus`: `AgeRestricted`, `Private`, `Geographic`, `PaidContent`, `AccountTerminated`, `SignInConfirmNotBot` (บอทเช็ค → ข้อความ "เปลี่ยน network/VPN อย่าล็อกอิน"), `ReCaptchaException` (429 → WebView challenge)
- **Response guards**: 404 / body <50 bytes / redirect `/oops` / content-type HTML → error ชัดเจน (`getValidJsonResponseBody`)
- **จับ response ปลอม**: YouTube เปลี่ยน response เป็น "content not available" เมื่อเจอ client ภายนอก → ตรวจด้วย `videoDetails.videoId` ที่คืนมา (`isPlayerResponseNotValid`)
- **Client version แบบ live-extract**: ดึงจาก `sw.js` → HTML → hardcoded fallback (probe ก่อนใช้เสมอ) + cookie `SOCS` กัน consent redirect
- **JS deobfuscation**: `FUNCTION_REGEXES` 7 แบบ fallback + cache + clearAllCaches() เมื่อพัง
- **PoToken**: interface มีแล้วแต่ยังเป็น no-op (ยังไม่ถึงขั้นใช้ — VISIONOS ยังไม่บังคับ) → **สรุป: ตอนนี้ NewPipe ยังไม่ต้อง PoToken**
- **CI safety net**: 132 ไฟล์เทสต์ + mock response บันทึกไว้ → รันเทสต์ซ้ำเมื่อ YouTube เปลี่ยน (อันนี้ทำตามได้ตั้งแต่ M0)
- **ไม่มี client rotation ฝั่ง player**: VISIONOS พัง = extraction ล้มทั้งหมด (จุดอ่อน — เราจะแก้โดยใส่ rotation แบบ SmartTube)

### 6.5 Login — **ไม่ล็อกอินโดยเจตนา**
- ไม่มี activity ล็อกอินเลย, ไม่มี OAuth — "subscribe ได้โดยไม่ต้องมีบัญชี" (เก็บ local)
- ใช้แค่ cookie นิรนาม: `SOCS` (consent), `PREF=f2=8000000` (restricted mode), `VISITOR_INFO1_LIVE` (Mix playlist), `visitorData`
- คลิป age-restricted/members ที่ต้องล็อกอิน → โยน exception ชัดเจน ไม่เงียบ

### 6.6 Design takeaways ที่ NewPipe ให้ไว้ (ใช้ตรง ๆ)
1. **กลยุทธ์ client = VISIONOS สำหรับ `/player` + WEB สำหรับ list/metadata** + visitorData สด + SOCS ทุก request
2. **ไม่มีโฆษณา = structural**: parse เฉพาะ streamingData, ห้าม embed player JS นอกจากถอด sig/n-param, เล่นด้วย MediaSource ของเราเอง
3. **Resilience ที่ควรขโมย**: exception tree + response guards + live client-version + multi-regex deobfuscation + mock regression tests + retry-vs-report
4. **ข้อควรระวัง**: VISIONOS = single point of failure (ต้องเพิ่ม rotation เอง) · PoToken/SABR จะมาถึง (เตรียมไว้) · อย่า copy ทั้ง Fragment เก่าและ Compose ใหม่ — เลือกชั้นเดียวตั้งแต่ต้น

---

## 7. สรุปทางเลือกสถาปัตยกรรมสำหรับแอปเรา

| ส่วน | เลือก | อ้างอิงจาก |
|---|---|---|
| ไม่มีโฆษณา | parse เฉพาะ streamingData + เลือก client ที่ไม่ส่ง ad break | SmartTube (พิสูจน์แล้ว) |
| ดึงสตรีม | Innertube client เขียนเอง: **VISIONOS(101) สำหรับ `/player` + WEB(1) สำหรับ list** + visitorData/SOCS + sig/n-sig/PoToken | **NewPipe (พิสูจน์แล้ว — ไม่ต้อง PoToken ตอนนี้)** + MediaServiceCore (MIT) |
| เล่น | Media3 ExoPlayer + ต่อ MPD/HLS ที่ประกอบเอง | SmartTube concept + modernize |
| ทนทาน | client rotation chain + error controller | SmartTube `CLIENT_LIST` + `ErrorFixerController` |
| SponsorBlock | HTTP API สาธารณะ + seek อัตโนมัติ | SmartTube concept |
| UI ทีวี | Compose for TV, D-pad chain แบบ SmartTube | SmartTube UX |
| UI มือถือ | Compose | — |
