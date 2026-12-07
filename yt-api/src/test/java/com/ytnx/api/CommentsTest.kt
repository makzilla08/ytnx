package com.ytnx.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ทดสอบการอ่านความคิดเห็น 2 ชั้น:
 * 1) fixture = response จริงที่บันทึกไว้ (กันรูปแบบ YouTube เปลี่ยนแล้วโค้ดพังโดยไม่รู้ตัว)
 * 2) live = ยิง API จริง เพื่อยืนยันว่า token/bootstrap ยังใช้ได้
 */
class CommentsTest {

    private fun fixture(): String =
        javaClass.classLoader!!.getResourceAsStream("comments-page.json")!!
            .bufferedReader()
            .use { it.readText() }

    @Test
    fun parsesEntityBasedPageFromRealResponse() {
        val result = CommentParser.parse(JSONObject(fixture()))
        assertTrue("ต้องได้ Page ไม่ใช่ ${result::class.simpleName}", result is CommentsResult.Page)
        val page = (result as CommentsResult.Page).value

        assertTrue("ควรเจอความคิดเห็นอย่างน้อย 10 รายการ (ได้ ${page.comments.size})", page.comments.size >= 10)
        assertNotNull("หน้าถัดไปต้องมี token", page.next)
        assertTrue("token ต้องไม่ว่าง", page.next!!.isNotBlank())

        page.comments.forEach {
            assertTrue("id ว่าง", it.id.isNotBlank())
            assertTrue("ข้อความว่าง (${it.id})", it.text.isNotBlank())
            assertTrue("ชื่อผู้เขียนว่าง (${it.id})", it.author.isNotBlank())
        }
        assertTrue("ควรมี like อย่างน้อย 1 รายการ", page.comments.any { it.likeLabel.isNotBlank() })
        assertEquals("ต้องไม่มีความคิดเห็นซ้ำ", page.comments.size, page.comments.distinctBy { it.id }.size)
    }

    @Test
    fun liveFirstPageAndNextPage() {
        val client = InnertubeClient()
        val videoId = "dQw4w9WgXcQ"

        val first = client.comments(videoId)
        assertTrue("ยิงจริงต้องได้ Page ไม่ใช่ ${first::class.simpleName}", first is CommentsResult.Page)
        val page1 = (first as CommentsResult.Page).value
        assertTrue("หน้าแรกควรมีความคิดเห็น", page1.comments.isNotEmpty())
        val token = page1.next
        assertNotNull("หน้าแรกต้องมี token ต่อ", token)

        val second = client.comments(videoId, token)
        assertTrue("หน้าถัดไปต้องได้ Page", second is CommentsResult.Page)
        val page2 = (second as CommentsResult.Page).value
        assertTrue("หน้าถัดไปควรมีความคิดเห็น", page2.comments.isNotEmpty())
        assertNotEquals("หน้าถัดไปต้องไม่ซ้ำหน้าแรกทั้งหมด", page1.comments.map { it.id }, page2.comments.map { it.id })
    }

    @Test
    fun commentsDisabledVideoIsReported() {
        // คลิปที่ปิดความคิดเห็น (YouTube Rewind 2018)
        val result = InnertubeClient().comments("YbJOTdZBX1g")
        assertTrue(
            "คลิปที่ปิดคอมเมนต์ต้องได้ Disabled/Unavailable ไม่ใช่ Page (ได้ ${result::class.simpleName})",
            result is CommentsResult.Disabled || result is CommentsResult.Unavailable,
        )
    }
}
