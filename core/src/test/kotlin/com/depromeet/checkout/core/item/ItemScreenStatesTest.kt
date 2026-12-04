package com.depromeet.checkout.core.item

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItemScreenStatesTest {
    @Test
    fun `제목과 썸네일이 있으면 A 카드다`() {
        assertEquals(ItemCardType.A, ItemCardType.of(title = "제목", thumbnailUrl = "https://img.example.com/1.png"))
    }

    @Test
    fun `제목만 있으면 B 카드다`() {
        assertEquals(ItemCardType.B, ItemCardType.of(title = "제목", thumbnailUrl = null))
    }

    @Test
    fun `제목이 없으면 썸네일이 있어도 C 카드다`() {
        assertEquals(ItemCardType.C, ItemCardType.of(title = null, thumbnailUrl = "https://img.example.com/1.png"))
    }

    @Test
    fun `빈 제목은 제목이 없는 것으로 본다`() {
        assertEquals(ItemCardType.C, ItemCardType.of(title = "  ", thumbnailUrl = null))
    }

    @Test
    fun `정리가 끝난 링크만 저장물은 링크만이다`() {
        assertTrue(isLinkOnly(ProcessStatus.DONE, CollectLevel.LINK_MEMO))
    }

    @Test
    fun `정리 실패한 링크만 저장물은 링크만이 아니다`() {
        assertFalse(isLinkOnly(ProcessStatus.FAILED, CollectLevel.LINK_MEMO))
    }

    @Test
    fun `내용을 받은 저장물은 제목이 없어도 링크만이 아니다`() {
        assertFalse(isLinkOnly(ProcessStatus.DONE, CollectLevel.AUTO))
    }

    @Test
    fun `정리 실패가 아니면 다시 정리 버튼이 없다`() {
        assertEquals(ItemRetryState.HIDDEN, ItemRetryState.of(failReason = null))
    }

    @Test
    fun `원문 접근 제한이면 다시 정리 버튼이 없다`() {
        assertEquals(ItemRetryState.HIDDEN, ItemRetryState.of(ItemFailReason.ACCESS_DENIED))
    }

    @Test
    fun `일시적 오류와 하루 한도 초과는 다시 정리할 수 있다`() {
        assertEquals(ItemRetryState.AVAILABLE, ItemRetryState.of(ItemFailReason.TEMPORARY))
        assertEquals(ItemRetryState.AVAILABLE, ItemRetryState.of(ItemFailReason.DAILY_LIMIT))
    }

    @Test
    fun `정리 실패면 재분류 버튼이 없다`() {
        assertEquals(ItemReclassifyState.HIDDEN, reclassifyState(ProcessStatus.FAILED, category = null))
    }

    @Test
    fun `카테고리가 있으면 재분류 버튼이 없다`() {
        assertEquals(ItemReclassifyState.HIDDEN, reclassifyState(ProcessStatus.DONE, Category.PLACE))
    }

    @Test
    fun `정리 전이나 정리 중이면 재분류할 준비가 안 됐다`() {
        assertEquals(ItemReclassifyState.NOT_READY, reclassifyState(ProcessStatus.PENDING, category = null))
        assertEquals(ItemReclassifyState.NOT_READY, reclassifyState(ProcessStatus.PROCESSING, category = null))
    }

    @Test
    fun `정리가 끝난 미분류 저장물은 재분류할 수 있다`() {
        assertEquals(ItemReclassifyState.AVAILABLE, reclassifyState(ProcessStatus.DONE, category = null))
    }

    @Test
    fun `재분류 중이면 다시 누를 수 없고 분류 중으로 보인다`() {
        assertEquals(
            ItemReclassifyState.IN_PROGRESS,
            reclassifyState(ProcessStatus.DONE, category = null, reclassifying = true, limitReached = true),
        )
    }

    @Test
    fun `재분류 중에 카테고리를 직접 고르면 재분류 버튼이 없다`() {
        assertEquals(
            ItemReclassifyState.HIDDEN,
            reclassifyState(ProcessStatus.DONE, Category.PLACE, reclassifying = true),
        )
    }

    @Test
    fun `오늘 재분류를 다 썼으면 미분류 저장물도 누를 수 없다`() {
        assertEquals(
            ItemReclassifyState.LIMIT_REACHED,
            reclassifyState(ProcessStatus.DONE, category = null, limitReached = true),
        )
    }

    @Test
    fun `오늘 재분류를 다 써도 정리 전이면 준비가 안 된 것으로 보인다`() {
        assertEquals(
            ItemReclassifyState.NOT_READY,
            reclassifyState(ProcessStatus.PENDING, category = null, limitReached = true),
        )
    }

    private fun reclassifyState(
        processStatus: ProcessStatus,
        category: Category?,
        reclassifying: Boolean = false,
        limitReached: Boolean = false,
    ) = ItemReclassifyState.of(processStatus, category, reclassifying, limitReached)
}
