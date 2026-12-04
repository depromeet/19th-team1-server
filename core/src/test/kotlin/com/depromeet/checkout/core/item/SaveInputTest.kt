package com.depromeet.checkout.core.item

import com.depromeet.checkout.core.common.error.AppException
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SaveInputTest {
    @Test
    fun `링크만 넣으면 그대로 쓴다`() {
        assertEquals("https://blog.naver.com/abc/1", SaveInput.extractUrl("https://blog.naver.com/abc/1"))
    }

    @Test
    fun `글이 섞여 있으면 링크 부분만 뽑는다`() {
        val url = SaveInput.extractUrl("이거 나중에 보기 https://youtu.be/abc123?t=90 주말에")

        assertEquals("https://youtu.be/abc123?t=90", url)
    }

    @Test
    fun `링크가 여러 개면 첫 번째를 쓴다`() {
        val url = SaveInput.extractUrl("http://a.com/1 그리고 https://b.com/2")

        assertEquals("http://a.com/1", url)
    }

    @Test
    fun `스킴은 대소문자를 가리지 않는다`() {
        assertEquals("HTTPS://a.com", SaveInput.extractUrl("HTTPS://a.com"))
    }

    @Test
    fun `http 나 https 가 아닌 주소는 링크로 보지 않는다`() {
        val e = assertFailsWith<AppException> { SaveInput.extractUrl("ftp://a.com www.b.com") }

        assertEquals(ItemError.ITEM_INVALID_URL, e.errorCode)
    }

    @Test
    fun `스킴 뒤에 아무것도 없으면 링크로 보지 않는다`() {
        val e = assertFailsWith<AppException> { SaveInput.extractUrl("https:// 보기") }

        assertEquals(ItemError.ITEM_INVALID_URL, e.errorCode)
    }

    @Test
    fun `빈 값이면 링크를 찾을 수 없다`() {
        listOf(null, "", "   ").forEach {
            val e = assertFailsWith<AppException> { SaveInput.extractUrl(it) }

            assertEquals(ItemError.ITEM_INVALID_URL, e.errorCode)
        }
    }

    @Test
    fun `뽑은 링크가 2048자면 받는다`() {
        val url = "https://a.com/" + "x".repeat(2048 - "https://a.com/".length)

        assertEquals(url, SaveInput.extractUrl("메모 $url"))
    }

    @Test
    fun `뽑은 링크가 2048자를 넘으면 너무 길다`() {
        val url = "https://a.com/" + "x".repeat(2049 - "https://a.com/".length)

        val e = assertFailsWith<AppException> { SaveInput.extractUrl(url) }

        assertEquals(ItemError.ITEM_URL_TOO_LONG, e.errorCode)
    }

    @Test
    fun `메모는 앞뒤 공백을 뺀다`() {
        assertEquals("주말에 볼 것", SaveInput.memo("  주말에 볼 것\n"))
    }

    @Test
    fun `메모가 없거나 비었거나 공백만이면 메모 없음이다`() {
        listOf(null, "", " \t\n ").forEach { assertNull(SaveInput.memo(it)) }
    }

    @Test
    fun `메모의 앞뒤 공백은 JS trim 이 지우는 문자와 같다`() {
        // BOM(U+FEFF), 줄 바꿈 문자(U+2028), 넓은 공백(U+3000)은 JS trim 이 지운다
        assertEquals("메모", SaveInput.memo("\uFEFF\u2028\u3000메모\u00A0\uFEFF"))
        assertNull(SaveInput.memo("\uFEFF"))
    }

    @Test
    fun `JS trim 이 지우지 않는 제어 문자는 메모에 남긴다`() {
        assertEquals("\u001F메모", SaveInput.memo("\u001F메모"))
    }

    @Test
    fun `메모는 앞뒤 공백을 뺀 뒤 200자까지 받는다`() {
        val memo = "가".repeat(200)

        assertEquals(memo, SaveInput.memo("  $memo  "))
    }

    @Test
    fun `메모가 앞뒤 공백을 뺀 뒤 200자를 넘으면 너무 길다`() {
        val e = assertFailsWith<AppException> { SaveInput.memo("가".repeat(201)) }

        assertEquals(ItemError.ITEM_MEMO_TOO_LONG, e.errorCode)
    }
}
