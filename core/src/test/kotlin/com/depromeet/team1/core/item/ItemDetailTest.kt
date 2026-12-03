package com.depromeet.team1.core.item

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItemDetailTest {
    @Test
    fun `원문 주소에 유튜브 시작 시점을 붙인다`() {
        val item = savedItem(
            id = 1,
            platform = Platform.YOUTUBE,
            originalUrl = "https://www.youtube.com/watch?v=abc",
            videoStartSeconds = 90,
        )

        assertEquals("https://www.youtube.com/watch?v=abc&t=90", ItemDetail.of(item).originalUrl)
    }

    @Test
    fun `원문을 연 적이 있으면 확인이고 북마크한 시각이 있으면 북마크다`() {
        val item = savedItem(id = 1, confirmedAt = AT, bookmarkedAt = AT)

        val detail = ItemDetail.of(item)

        assertTrue(detail.confirmed)
        assertTrue(detail.bookmarked)
    }

    @Test
    fun `정리 실패 저장물은 원인과 버튼 상태를 함께 준다`() {
        val item = savedItem(id = 1, processStatus = ProcessStatus.FAILED, failCode = ItemFailReason.ACCESS_DENIED)

        val detail = ItemDetail.of(item)

        assertEquals(ItemFailReason.ACCESS_DENIED, detail.failReason)
        assertEquals(ItemRetryState.HIDDEN, detail.retry)
        assertEquals(ItemReclassifyState.HIDDEN, detail.reclassify)
        assertFalse(detail.linkOnly)
    }

    @Test
    fun `정리 실패가 아니면 실패 원인이 없다`() {
        val detail = ItemDetail.of(savedItem(id = 1, processStatus = ProcessStatus.DONE))

        assertNull(detail.failReason)
        assertEquals(ItemRetryState.HIDDEN, detail.retry)
    }

    @Test
    fun `원인이 기록되지 않은 정리 실패는 일시적 오류로 본다`() {
        val detail = ItemDetail.of(savedItem(id = 1, processStatus = ProcessStatus.FAILED, failCode = null))

        assertEquals(ItemFailReason.TEMPORARY, detail.failReason)
        assertEquals(ItemRetryState.AVAILABLE, detail.retry)
    }

    @Test
    fun `정리가 끝난 미분류 링크만 저장물은 링크만이고 재분류할 수 있다`() {
        val item = savedItem(id = 1, collectLevel = CollectLevel.LINK_MEMO, title = null, category = null)

        val detail = ItemDetail.of(item)

        assertTrue(detail.linkOnly)
        assertEquals(ItemReclassifyState.AVAILABLE, detail.reclassify)
    }

    companion object {
        private val AT = Instant.parse("2026-12-02T00:00:00Z")
    }
}
