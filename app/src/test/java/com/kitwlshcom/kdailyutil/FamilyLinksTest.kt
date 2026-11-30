package com.kitwlshcom.kdailyutil

import com.kitwlshcom.kdailyutil.data.repository.FamilyRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 📺 블로그·유튜브 링크(doc/K_SERIES_LINKS.md §5 ③ — K달인 `FamilyRegistryTest`와 같은 4건).
 */
class FamilyLinksTest {

    private val self = "com.kitwlshcom.kdailyutil"

    private val json = """
        {
          "links": {
            "blog": "https://blog.naver.com/kitwlsh",
            "youtube": "https://www.youtube.com/@kitwlsh",
            "feedback": "https://blog.naver.com/kitwlsh/224494363320"
          },
          "apps": [
            { "id": "com.kitwlshcom.kdailyutil",
              "guideUrl": "https://blog.naver.com/kitwlsh/224483289558",
              "videoUrl": "https://youtu.be/0jJiQZblFsQ" },
            { "id": "com.kitwlshcom.kdalin",
              "guideUrl": "https://blog.naver.com/kitwlsh/224494380234",
              "videoUrl": "https://youtu.be/fTcCYMvIZL8" },
            { "id": "com.kitwlshcom.kjuldaleum" }
          ]
        }
    """.trimIndent()

    @Test
    fun `공통 링크와 이 앱의 영상·글을 읽는다`() {
        val l = FamilyRepository.parseLinks(json, self)
        assertEquals("https://blog.naver.com/kitwlsh", l.blog)
        assertEquals("https://www.youtube.com/@kitwlsh", l.youtube)
        assertEquals("https://blog.naver.com/kitwlsh/224494363320", l.feedback)
        assertEquals("https://blog.naver.com/kitwlsh/224483289558", l.guideUrl)
        assertEquals("https://youtu.be/0jJiQZblFsQ", l.videoUrl)
    }

    @Test
    fun `다른 앱의 영상은 가져오지 않고 없는 칸은 null`() {
        val l = FamilyRepository.parseLinks(json, "com.kitwlshcom.kjuldaleum")
        assertNull(l.guideUrl)
        assertNull(l.videoUrl)
        assertEquals("https://blog.naver.com/kitwlsh", l.blog)
    }

    /** 🔴 호스트는 정확히 일치 — `contains`로 보면 뒤의 둘이 통과한다. */
    @Test
    fun `https와 허용 호스트만 연다`() {
        listOf(
            "http://blog.naver.com/kitwlsh",
            "https://evil.com/blog.naver.com",
            "https://blog.naver.com.evil.com/x",
            "https://blog.naver.com@evil.com/x",
            "intent://youtube.com#Intent;end",
            "javascript:alert(1)",
            "",
        ).forEach { assertNull(it, FamilyRepository.sanitizeLink(it)) }
        listOf(
            "https://m.blog.naver.com/kitwlsh",
            "https://youtu.be/abc",
            "https://m.youtube.com/@kitwlsh",
            "https://youtube.com/watch?v=x",
        ).forEach { assertEquals(it, FamilyRepository.sanitizeLink(it)) }
    }

    /** 번들 사본(첫 실행·오프라인 폴백)에 이 앱의 링크 다섯 칸이 다 있어야 한다 — 정본을 옛것으로 덮으면 깨진다. */
    @Test
    fun `번들 family_json에 이 앱의 링크가 다 있다`() {
        val text = java.io.File("src/main/res/raw/family.json").readText()
        val l = FamilyRepository.parseLinks(text, self)
        listOf(l.blog, l.youtube, l.feedback, l.guideUrl, l.videoUrl).forEach { assertTrue(l.toString(), it != null) }
    }

    @Test
    fun `links가 없거나 JSON이 깨지면 빈 값`() {
        assertTrue(FamilyRepository.parseLinks("""{"apps":[]}""", self).isEmpty)
        assertTrue(FamilyRepository.parseLinks("{깨진", self).isEmpty)
        assertTrue(FamilyRepository.parseLinks(null, self).isEmpty)
    }
}
