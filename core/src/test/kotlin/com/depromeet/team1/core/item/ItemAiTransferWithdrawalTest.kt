package com.depromeet.team1.core.item

import com.depromeet.team1.core.common.FixedClock
import com.depromeet.team1.core.common.error.AppException
import com.depromeet.team1.core.member.AuthError
import com.depromeet.team1.core.member.FakeMemberRepository
import com.depromeet.team1.core.member.Member
import com.depromeet.team1.core.member.TermsAction
import com.depromeet.team1.core.member.TermsAgreement
import com.depromeet.team1.core.member.TermsType
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 외부 AI 전송 동의를 철회한 회원(PRD COMMON-03). 외부 AI 로 보내는 저장물 API 만 막고 보기 · 정리 API 는 그대로 둔다. */
class ItemAiTransferWithdrawalTest {
    private val items = FakeSavedItemRepository()
    private val members = FakeMemberRepository()
    private val service = itemService(items, members, clock = FixedClock(NOW))
    private val memberId = members.save(withdrawnMember()).id!!
    private val itemId = items.put(savedItem(memberId = memberId)).id!!

    @Test
    fun `철회한 회원은 새로 저장할 수 없다`() {
        val error = assertFailsWith<AppException> { service.save(memberId, "https://example.com/a", null) }

        assertEquals(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, error.errorCode)
    }

    @Test
    fun `철회한 회원은 메모를 쓸 수 없다`() {
        val error = assertFailsWith<AppException> { service.writeMemo(memberId, itemId, "메모") }

        assertEquals(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, error.errorCode)
    }

    @Test
    fun `철회한 회원은 카테고리를 직접 고를 수 없다`() {
        val error = assertFailsWith<AppException> { service.chooseCategory(memberId, itemId, Category.WORK_STUDY) }

        assertEquals(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, error.errorCode)
    }

    @Test
    fun `철회한 회원도 현황 목록 상세를 볼 수 있다`() {
        service.summary(memberId)
        service.list(memberId, ItemFilter.ALL, cursor = null, size = 20)

        assertEquals(itemId, service.detail(memberId, itemId).itemId)
    }

    @Test
    fun `철회한 회원도 원문 열기 북마크 조회 기록 삭제를 할 수 있다`() {
        service.open(memberId, itemId, null)
        service.bookmark(memberId, itemId)
        service.unbookmark(memberId, itemId)
        service.view(memberId, itemId, null)

        service.delete(memberId, itemId)
    }

    private fun withdrawnMember() = Member.create("승환", null, NOW).copy(
        termsAgreements = TermsType.entries.map { TermsAgreement(it, it.currentVersion, TermsAction.AGREED, NOW) } +
            TermsAgreement(TermsType.AI_TRANSFER, TermsType.AI_TRANSFER.currentVersion, TermsAction.WITHDRAWN, NOW),
    )

    companion object {
        private val NOW = Instant.parse("2026-12-12T03:00:00Z")
    }
}
