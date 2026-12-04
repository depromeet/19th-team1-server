package com.depromeet.checkout.core.member

import com.depromeet.checkout.core.common.error.AppException
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MemberStatusServiceTest {
    private val memberRepository = FakeMemberRepository()
    private val service = MemberStatusService(memberRepository)

    @Test
    fun `활성 회원이면 통과한다`() {
        val member = memberRepository.save(Member.create("나현", null, NOW))

        service.requireActive(member.id!!)
    }

    @Test
    fun `탈퇴한 회원이면 로그인이 필요하다고 거절한다`() {
        val member = memberRepository.save(Member.create("나현", null, NOW).withdraw(NOW))

        val error = assertFailsWith<AppException> { service.requireActive(member.id!!) }

        assertEquals(AuthError.AUTH_UNAUTHORIZED, error.errorCode)
    }

    @Test
    fun `회원 행이 없으면 로그인이 필요하다고 거절한다`() {
        val error = assertFailsWith<AppException> { service.requireActive(999) }

        assertEquals(AuthError.AUTH_UNAUTHORIZED, error.errorCode)
    }

    companion object {
        private val NOW = Instant.parse("2026-12-05T03:00:00Z")
    }
}
