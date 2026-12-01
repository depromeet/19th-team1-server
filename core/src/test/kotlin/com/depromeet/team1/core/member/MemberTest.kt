package com.depromeet.team1.core.member

import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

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
    fun `약관에 동의하면 지금 버전과 동의 시각을 이력에 더한다`() {
        val member = Member.create("나현", null, NOW)

        val agreed = member.agreeToTerms(setOf(TermsType.SERVICE, TermsType.PRIVACY), LATER)

        assertEquals(
            setOf(
                TermsAgreement(TermsType.SERVICE, TermsType.SERVICE.currentVersion, LATER),
                TermsAgreement(TermsType.PRIVACY, TermsType.PRIVACY.currentVersion, LATER),
            ),
            agreed.termsAgreements.toSet(),
        )
        assertEquals(emptySet(), agreed.missingRequiredTerms())
        assertEquals(LATER, agreed.updatedAt)
    }

    @Test
    fun `같은 약관의 같은 버전에 다시 동의해도 이력에는 하나만 남는다`() {
        val member = Member.create("나현", null, NOW).agreeToTerms(setOf(TermsType.SERVICE), NOW)

        val again = member.agreeToTerms(setOf(TermsType.SERVICE), LATER)

        assertSame(member, again)
        assertEquals(
            listOf(TermsAgreement(TermsType.SERVICE, TermsType.SERVICE.currentVersion, NOW)),
            again.termsAgreements,
        )
    }

    @Test
    fun `예전 버전에만 동의한 약관은 다시 동의해야 하고 예전 이력은 남긴다`() {
        val old = TermsAgreement(TermsType.SERVICE, "0", NOW)
        val member = Member.create("나현", null, NOW).copy(termsAgreements = listOf(old))

        val agreed = member.agreeToTerms(setOf(TermsType.SERVICE), LATER)

        assertEquals(setOf(TermsType.SERVICE, TermsType.PRIVACY), member.missingRequiredTerms())
        assertEquals(
            listOf(old, TermsAgreement(TermsType.SERVICE, TermsType.SERVICE.currentVersion, LATER)),
            agreed.termsAgreements,
        )
    }

    @Test
    fun `같은 약관의 같은 버전 동의가 두 번 든 회원은 만들 수 없다`() {
        val agreement = TermsAgreement(TermsType.SERVICE, "1", NOW)

        assertFailsWith<IllegalArgumentException> {
            Member.create("나현", null, NOW).copy(termsAgreements = listOf(agreement, agreement.copy(agreedAt = LATER)))
        }
    }

    companion object {
        private val NOW = Instant.parse("2026-11-21T03:00:00Z")
        private val LATER = NOW.plusSeconds(60)
    }
}
