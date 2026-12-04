package com.depromeet.checkout.core.member

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemberTest {
    @Test
    fun `새 회원은 활성 상태다`() {
        assertEquals(MemberStatus.ACTIVE, Member.create("나현", null, NOW).status)
    }

    @Test
    fun `닉네임이 비어 있거나 30자를 넘으면 만들 수 없다`() {
        assertFailsWith<IllegalArgumentException> { Member.create(" ", null, NOW) }
        assertFailsWith<IllegalArgumentException> { Member.create("가".repeat(31), null, NOW) }
    }

    @Test
    fun `탈퇴 시각 없이 탈퇴 상태일 수 없다`() {
        assertFailsWith<IllegalArgumentException> {
            Member.create("나현", null, NOW).copy(status = MemberStatus.WITHDRAWN)
        }
    }

    @Test
    fun `새 회원은 동의한 약관이 없다`() {
        val member = Member.create("나현", null, NOW)

        assertEquals(emptyList(), member.termsAgreements)
        assertEquals(setOf(TermsType.SERVICE, TermsType.PRIVACY), member.missingRequiredTerms())
    }

    @Test
    fun `약관에 동의하면 지금 버전의 동의 기록을 만든다`() {
        val member = Member.create("나현", null, NOW)

        val added = member.newTermsAgreements(setOf(TermsType.SERVICE, TermsType.PRIVACY), LATER)

        assertEquals(
            setOf(agreed(TermsType.SERVICE, LATER), agreed(TermsType.PRIVACY, LATER)),
            added.toSet(),
        )
    }

    @Test
    fun `이미 동의한 상태인 약관은 다시 기록하지 않는다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = listOf(agreed(TermsType.SERVICE, NOW)))

        val added = member.newTermsAgreements(setOf(TermsType.SERVICE), LATER)

        assertEquals(emptyList(), added)
    }

    @Test
    fun `동의 철회 다시 동의를 쌓으면 마지막 기록으로 동의 상태를 판단한다`() {
        val agreedOnce = listOf(agreed(TermsType.SERVICE, NOW), agreed(TermsType.PRIVACY, NOW))
        val withdrawn = agreedOnce + withdrawn(TermsType.SERVICE, LATER)
        val agreedAgain = withdrawn + agreed(TermsType.SERVICE, LATER.plusSeconds(60))
        val member = Member.create("나현", null, NOW)

        assertEquals(emptySet(), member.copy(termsAgreements = agreedOnce).missingRequiredTerms())
        assertEquals(setOf(TermsType.SERVICE), member.copy(termsAgreements = withdrawn).missingRequiredTerms())
        assertEquals(emptySet(), member.copy(termsAgreements = agreedAgain).missingRequiredTerms())
    }

    @Test
    fun `철회한 약관에 다시 동의하면 동의 기록을 만든다`() {
        val member = Member.create("나현", null, NOW)
            .copy(termsAgreements = listOf(agreed(TermsType.SERVICE, NOW), withdrawn(TermsType.SERVICE, LATER)))

        val added = member.newTermsAgreements(setOf(TermsType.SERVICE), LATER)

        assertEquals(listOf(agreed(TermsType.SERVICE, LATER)), added)
    }

    @Test
    fun `예전 버전에만 동의한 약관은 다시 동의해야 한다`() {
        val old = TermsAgreement(TermsType.SERVICE, "0", TermsAction.AGREED, NOW)
        val member = Member.create("나현", null, NOW).copy(termsAgreements = listOf(old))

        val added = member.newTermsAgreements(setOf(TermsType.SERVICE), LATER)

        assertEquals(setOf(TermsType.SERVICE, TermsType.PRIVACY), member.missingRequiredTerms())
        assertEquals(listOf(agreed(TermsType.SERVICE, LATER)), added)
    }

    @Test
    fun `필수 약관에 모두 동의한 회원은 외부 AI 로 보낼 수 있다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = requiredAgreed(NOW))

        assertTrue(member.canSendToExternalAi())
    }

    @Test
    fun `필수 약관 동의가 남은 회원은 외부 AI 로 보낼 수 없다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = listOf(agreed(TermsType.SERVICE, NOW)))

        assertFalse(member.canSendToExternalAi())
    }

    @Test
    fun `외부 AI 전송 동의를 철회한 회원은 외부 AI 로 보낼 수 없다`() {
        val member = Member.create("나현", null, NOW).copy(
            termsAgreements = requiredAgreed(NOW) + agreed(TermsType.AI_TRANSFER, NOW) +
                withdrawn(TermsType.AI_TRANSFER, LATER),
        )

        assertFalse(member.canSendToExternalAi())
    }

    @Test
    fun `외부 AI 전송 동의를 철회했다가 다시 동의하면 외부 AI 로 보낼 수 있다`() {
        val member = Member.create("나현", null, NOW).copy(
            termsAgreements = requiredAgreed(NOW) + withdrawn(TermsType.AI_TRANSFER, LATER) +
                agreed(TermsType.AI_TRANSFER, LATER.plusSeconds(60)),
        )

        assertTrue(member.canSendToExternalAi())
    }

    @Test
    fun `탈퇴하면 탈퇴 상태와 탈퇴 시각을 가진 회원을 돌려준다`() {
        val member = Member.create("나현", null, NOW)

        val withdrawn = member.withdraw(LATER)

        assertEquals(MemberStatus.WITHDRAWN, withdrawn.status)
        assertEquals(LATER, withdrawn.withdrawnAt)
        assertEquals(LATER, withdrawn.updatedAt)
    }

    @Test
    fun `이미 탈퇴한 회원은 다시 탈퇴할 수 없다`() {
        val withdrawn = Member.create("나현", null, NOW).withdraw(LATER)

        assertFailsWith<IllegalStateException> { withdrawn.withdraw(LATER) }
    }

    @Test
    fun `탈퇴한 회원은 외부 AI 로 보낼 수 없다`() {
        val member = Member.create("나현", null, NOW)
            .copy(termsAgreements = requiredAgreed(NOW), status = MemberStatus.WITHDRAWN, withdrawnAt = LATER)

        assertFalse(member.canSendToExternalAi())
    }

    @Test
    fun `외부 AI 전송 동의를 철회하면 지금 버전의 철회 기록을 만든다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = listOf(agreed(TermsType.AI_TRANSFER, NOW)))

        assertEquals(withdrawn(TermsType.AI_TRANSFER, LATER), member.newTermsWithdrawal(TermsType.AI_TRANSFER, LATER))
    }

    @Test
    fun `외부 AI 전송 동의 기록이 없는 회원이 철회해도 철회 기록을 만든다`() {
        val member = Member.create("나현", null, NOW)

        assertEquals(withdrawn(TermsType.AI_TRANSFER, LATER), member.newTermsWithdrawal(TermsType.AI_TRANSFER, LATER))
    }

    @Test
    fun `이미 철회한 상태면 철회 기록을 다시 만들지 않는다`() {
        val member = Member.create("나현", null, NOW)
            .copy(termsAgreements = listOf(agreed(TermsType.AI_TRANSFER, NOW), withdrawn(TermsType.AI_TRANSFER, LATER)))

        assertNull(member.newTermsWithdrawal(TermsType.AI_TRANSFER, LATER.plusSeconds(60)))
    }

    @Test
    fun `철회할 수 없는 약관은 철회 기록을 만들 수 없다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = requiredAgreed(NOW))

        assertFailsWith<IllegalArgumentException> { member.newTermsWithdrawal(TermsType.SERVICE, LATER) }
    }

    @Test
    fun `약관 동의 상태는 종류마다 지금 버전의 동의 여부와 마지막 동의 시각을 준다`() {
        val member = Member.create("나현", null, NOW).copy(
            termsAgreements = listOf(
                agreed(TermsType.SERVICE, NOW),
                agreed(TermsType.AI_TRANSFER, NOW),
                withdrawn(TermsType.AI_TRANSFER, LATER),
            ),
        )

        val statuses = member.termsAgreementStatuses().associateBy { it.type }

        assertEquals(TermsAgreementStatus(TermsType.SERVICE, true, "1", true, NOW), statuses[TermsType.SERVICE])
        assertEquals(TermsAgreementStatus(TermsType.PRIVACY, true, "1", false, null), statuses[TermsType.PRIVACY])
        assertEquals(
            TermsAgreementStatus(TermsType.AI_TRANSFER, false, "1", false, NOW),
            statuses[TermsType.AI_TRANSFER],
        )
    }

    @Test
    fun `외부 AI 전송 동의 기록이 없으면 동의한 상태로 보고 동의 시각은 없다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = requiredAgreed(NOW))

        val status = member.termsAgreementStatuses().single { it.type == TermsType.AI_TRANSFER }

        assertEquals(TermsAgreementStatus(TermsType.AI_TRANSFER, false, "1", true, null), status)
    }

    @Test
    fun `외부 AI 전송 동의 기록이 없으면 동의한 상태로 본다`() {
        assertTrue(Member.create("나현", null, NOW).aiTransferAgreed())
    }

    @Test
    fun `외부 AI 전송 동의의 마지막 기록이 철회면 동의하지 않은 상태다`() {
        val member = Member.create("나현", null, NOW)
            .copy(termsAgreements = listOf(agreed(TermsType.AI_TRANSFER, NOW), withdrawn(TermsType.AI_TRANSFER, LATER)))

        assertFalse(member.aiTransferAgreed())
    }

    @Test
    fun `필수 약관 동의가 남아도 철회하지 않았으면 외부 AI 전송 동의 상태는 참이고 외부 AI 로는 보낼 수 없다`() {
        val member = Member.create("나현", null, NOW).copy(termsAgreements = listOf(agreed(TermsType.SERVICE, NOW)))

        assertTrue(member.aiTransferAgreed())
        assertFalse(member.canSendToExternalAi())
    }

    private fun requiredAgreed(at: Instant) = TermsType.entries.filter { it.required }.map { agreed(it, at) }

    private fun agreed(type: TermsType, at: Instant) = TermsAgreement(type, type.currentVersion, TermsAction.AGREED, at)

    private fun withdrawn(type: TermsType, at: Instant) =
        TermsAgreement(type, type.currentVersion, TermsAction.WITHDRAWN, at)

    companion object {
        private val NOW = Instant.parse("2026-11-21T03:00:00Z")
        private val LATER = NOW.plusSeconds(60)
    }
}
