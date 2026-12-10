package com.ytnx.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ทดสอบ parse หน้า channel (browse แท็บวิดีโอ):
 * response จริงปี 2026 ส่ง lockupViewModel ไม่ใช่ videoRenderer
 * fixture ดัดแปลงจาก response จริง (Lofi Girl, 10 ธ.ค. 2026) ให้โครงสร้างตรงเป๊ะ
 */
class ChannelBrowseTest {

    private fun fixture(): String =
        """
        {
          "contents": {
            "twoColumnBrowseResultsRenderer": {
              "tabs": [
                {
                  "tabRenderer": {
                    "title": "วิดีโอ",
                    "selected": true,
                    "content": {
                      "richGridRenderer": {
                        "contents": [
                          {
                            "richItemRenderer": {
                              "content": {
                                "lockupViewModel": {
                                  "contentId": "1rL3Fj80pCY",
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "contentImage": {
                                    "thumbnailViewModel": {
                                      "overlays": [
                                        {
                                          "thumbnailBottomOverlayViewModel": {
                                            "badges": [
                                              { "thumbnailBadgeViewModel": { "text": "14:34" } }
                                            ]
                                          }
                                        }
                                      ]
                                    }
                                  },
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "TFT x Lofi Girl - Prismatic Tour" },
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            { "metadataParts": [ { "text": { "content": "Lofi Girl" } } ] },
                                            { "metadataParts": [
                                                { "text": { "content": "การดู 1.1 แสน ครั้ง" } },
                                                { "text": { "content": "2 วันที่ผ่านมา" } }
                                            ] }
                                          ]
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            }
                          },
                          {
                            "richItemRenderer": {
                              "content": {
                                "lockupViewModel": {
                                  "contentId": "jfKfPfyJRdk",
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "contentImage": { "thumbnailViewModel": { "overlays": [] } },
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "lofi hip hop radio" },
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            { "metadataParts": [ { "text": { "content": "Lofi Girl" } } ] },
                                            { "metadataParts": [ { "text": { "content": "28K กำลังดู" } } ] }
                                          ]
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            }
                          },
                          {
                            "richItemRenderer": {
                              "content": {
                                "lockupViewModel": {
                                  "contentId": "PL12345678901",
                                  "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                  "metadata": { "lockupMetadataViewModel": { "title": { "content": "เพลย์ลิสต์" } } }
                                }
                              }
                            }
                          }
                        ]
                      }
                    }
                  }
                }
              ]
            }
          }
        }
        """.trimIndent()

    @Test
    fun parsesLockupVideosAndSkipsNonVideos() {
        val items = InnertubeClient().parseChannelBrowse(
            JSONObject(fixture()),
            browseId = "UCSJ4gkVC6NrvII8umztf0Ow",
            channelName = "Lofi Girl",
        )

        assertEquals(2, items.size)
        val first = items[0]
        assertEquals("1rL3Fj80pCY", first.id)
        assertEquals("TFT x Lofi Girl - Prismatic Tour", first.title)
        assertEquals("Lofi Girl", first.channel)
        assertEquals("UCSJ4gkVC6NrvII8umztf0Ow", first.channelId)
        assertEquals("14:34", first.duration)
        assertEquals("การดู 1.1 แสน ครั้ง · 2 วันที่ผ่านมา", first.meta)
        // ไม่มี badge ความยาว (เช่นไลฟ์) → LIVE ตามพฤติกรรมเดิมของ search
        assertEquals("LIVE", items[1].duration)
    }

    @Test
    fun extractBrowseIdSkipsDialogRun() {
        // คลิปร่วม: run แรกเป็น dialog (ไม่มี browseEndpoint) — ต้องหยิบ run ที่มี browseId
        val owner = JSONObject(
            """
            { "runs": [
                { "text": "A และ B", "navigationEndpoint": { "showDialogCommand": {} } },
                { "text": "A", "navigationEndpoint": { "browseEndpoint": { "browseId": "UCAAAAAAAAAAAAAAAAAAAAAA" } } }
            ] }
            """.trimIndent(),
        )
        assertEquals("UCAAAAAAAAAAAAAAAAAAAAAA", InnertubeClient().extractBrowseId(owner))
        assertEquals("", InnertubeClient().extractBrowseId(null))
        assertTrue(InnertubeClient().extractBrowseId(JSONObject("""{ "runs": [] }""")).isEmpty())
    }
}
