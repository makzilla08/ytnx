package com.ytnx.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * เทสต์เลือกแทร็กเสียงต้นฉบับจาก master playlist จริงของ YouTube
 * (ตัดมาจากคลิปที่มีเสียงพากย์อัตโนมัติ — ดู PROJECT_MEMORY 13 ธ.ค. 2026)
 */
class HlsAudioTracksTest {

    /** master จริงย่อ: กลุ่มเสียง 233 มีทั้งพากย์อังกฤษ (dubbed-auto) และต้นฉบับไทย */
    private val dubbedMaster = """
        #EXTM3U
        #EXT-X-INDEPENDENT-SEGMENTS
        #EXT-X-MEDIA:URI="https://x/dub.m3u8",TYPE=AUDIO,GROUP-ID="233",LANGUAGE="en-US",NAME="American English - dubbed-auto",YT-EXT-XTAGS="ChQKBWFjb250EgtkdWJiZWQtYXV0bwoNCgRsYW5nEgVlbi1VUw",DEFAULT=NO,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://x/orig.m3u8",TYPE=AUDIO,GROUP-ID="233",LANGUAGE="th",NAME="ไทย - original",YT-EXT-XTAGS="ChEKBWFjb250EghvcmlnaW5hbAoKCgRsYW5nEgJ0aA",DEFAULT=NO,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://x/sub.m3u8",TYPE=SUBTITLES,GROUP-ID="vtt",LANGUAGE="th",NAME="ไทย",DEFAULT=NO,AUTOSELECT=YES
        #EXT-X-STREAM-INF:BANDWIDTH=1276671,CODECS="avc1.64001f,mp4a.40.2",RESOLUTION=854x480,AUDIO="233"
        https://x/video.m3u8
    """.trimIndent()

    /** master จริงของคลิปเสียงเดียว: สองกลุ่ม (HE-AAC / AAC-LC) ชื่อ "Default" ทั้งคู่ */
    private val singleAudioMaster = """
        #EXTM3U
        #EXT-X-MEDIA:URI="https://x/a.m3u8",TYPE=AUDIO,GROUP-ID="233",NAME="Default",DEFAULT=YES,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://x/b.m3u8",TYPE=AUDIO,GROUP-ID="234",NAME="Default",DEFAULT=YES,AUTOSELECT=YES
        #EXT-X-STREAM-INF:BANDWIDTH=1276671,CODECS="avc1.64001f,mp4a.40.2",RESOLUTION=854x480,AUDIO="234"
        https://x/video.m3u8
    """.trimIndent()

    @Test
    fun `อ่าน rendition เสียงและรู้ว่าแทร็กไหนพากย์ แทร็กไหนต้นฉบับ`() {
        val audios = HlsAudioTracks.audiosIn(dubbedMaster)
        assertEquals(2, audios.size)

        val dub = audios.first { it.language == "en-US" }
        assertTrue("NAME dubbed-auto ต้องถูกมองว่าเป็นพากย์", dub.isDubbed)
        assertFalse(dub.isOriginal)

        val original = audios.first { it.language == "th" }
        assertTrue("NAME - original ต้องถูกมองว่าเป็นต้นฉบับ", original.isOriginal)
        assertFalse(original.isDubbed)
    }

    @Test
    fun `เลือกเสียงต้นฉบับ ไม่ใช่พากย์อังกฤษตัวแรก`() {
        val picked = HlsAudioTracks.pickOriginal(HlsAudioTracks.audiosIn(dubbedMaster), "233")
        assertEquals("https://x/orig.m3u8", picked?.uri)
        assertEquals("th", picked?.language)
    }

    @Test
    fun `ไม่มีต้นฉบับในลิสต์ ต้องไม่เลือกแทร็กพากย์`() {
        val dubOnly = """
            #EXTM3U
            #EXT-X-MEDIA:URI="https://x/dub.m3u8",TYPE=AUDIO,GROUP-ID="233",NAME="American English - dubbed-auto",DEFAULT=YES,AUTOSELECT=YES
            #EXT-X-STREAM-INF:BANDWIDTH=100,RESOLUTION=640x360,AUDIO="233"
            https://x/video.m3u8
        """.trimIndent()
        // มีแต่พากย์ → ต้องยอมใช้ตัวนั้น (ไม่ให้เล่นไม่ได้)
        assertEquals("https://x/dub.m3u8", HlsAudioTracks.pickOriginal(HlsAudioTracks.audiosIn(dubOnly), "233")?.uri)
    }

    @Test
    fun `ตัดแทร็กพากย์ออกจาก master เก็บต้นฉบับและซับไว้`() {
        val filtered = HlsAudioTracks.withoutDubbed(dubbedMaster)
        assertFalse("บรรทัดเสียงพากย์ต้องหายไป", filtered.contains("dub.m3u8"))
        assertTrue(filtered.contains("orig.m3u8"))
        assertTrue("ซับไตเติลต้องอยู่ครบ", filtered.contains("sub.m3u8"))
        assertTrue("variant ต้องอยู่ครบ", filtered.contains("video.m3u8"))
    }

    @Test
    fun `คลิปเสียงเดียวต้องไม่ถูกแตะ`() {
        assertEquals(singleAudioMaster, HlsAudioTracks.withoutDubbed(singleAudioMaster))
        val picked = HlsAudioTracks.pickOriginal(HlsAudioTracks.audiosIn(singleAudioMaster), "234")
        assertEquals("https://x/b.m3u8", picked?.uri)
        assertFalse(picked!!.isDubbed)
    }
}
