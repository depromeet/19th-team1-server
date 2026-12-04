package com.depromeet.checkout.core.item

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItemDetailTest {
    private fun detailOf(item: SavedItem) = ItemDetail.of(item, FakeRegistrableDomains())

    @Test
    fun `원문 주소의 도메인으로 플랫폼 이름을 정한다`() {
        val item = savedItem(id = 1, originalUrl = "https://brunch.co.kr/@abc/1")

        assertEquals("브런치", detailOf(item).platformName)
    }

    @Test
    fun `표에 없는 도메인의 플랫폼 이름은 등록 도메인의 이름 부분이다`() {
        val item = savedItem(id = 1, originalUrl = "https://blog.example.com/1")

        assertEquals("example", detailOf(item).platformName)
    }

    @Test
    fun `원문 주소에 유튜브 시작 시점을 붙인다`() {
        val item = savedItem(
            id = 1,
            platform = Platform.YOUTUBE,
            originalUrl = "https://www.youtube.com/watch?v=abc",
            videoStartSeconds = 90,
        )

        assertEquals("https://www.youtube.com/watch?v=abc&t=90", detailOf(item).originalUrl)
    }

    @Test
    fun `원문을 연 적이 있으면 확인이고 북마크한 시각이 있으면 북마크다`() {
        val item = savedItem(id = 1, confirmedAt = AT, bookmarkedAt = AT)

        val detail = detailOf(item)

        assertTrue(detail.confirmed)
        assertTrue(detail.bookmarked)
    }

    @Test
    fun `정리 실패 저장물은 원인과 버튼 상태를 함께 준다`() {
        val item = savedItem(id = 1, processStatus = ProcessStatus.FAILED, failCode = ItemFailReason.ACCESS_DENIED)

        val detail = detailOf(item)

        assertEquals(ItemFailReason.ACCESS_DENIED, detail.failReason)
        assertEquals(ItemRetryState.HIDDEN, detail.retry)
        assertEquals(ItemReclassifyState.HIDDEN, detail.reclassify)
        assertFalse(detail.linkOnly)
    }

    @Test
    fun `정리 실패가 아니면 실패 원인이 없다`() {
        val detail = detailOf(savedItem(id = 1, processStatus = ProcessStatus.DONE))

        assertNull(detail.failReason)
        assertEquals(ItemRetryState.HIDDEN, detail.retry)
    }

    @Test
    fun `원인이 기록되지 않은 정리 실패는 일시적 오류로 본다`() {
        val detail = detailOf(savedItem(id = 1, processStatus = ProcessStatus.FAILED, failCode = null))

        assertEquals(ItemFailReason.TEMPORARY, detail.failReason)
        assertEquals(ItemRetryState.AVAILABLE, detail.retry)
    }

    @Test
    fun `정리가 끝난 미분류 링크만 저장물은 링크만이고 재분류할 수 있다`() {
        val item = savedItem(id = 1, collectLevel = CollectLevel.LINK_MEMO, title = null, category = null)

        val detail = detailOf(item)

        assertTrue(detail.linkOnly)
        assertEquals(ItemReclassifyState.AVAILABLE, detail.reclassify)
    }

    companion object {
        private val AT = Instant.parse("2026-12-02T00:00:00Z")
    }
}
