package com.depromeet.checkout.core.member

import com.depromeet.checkout.core.common.error.AppException
import com.depromeet.checkout.core.common.error.CommonError
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthServiceTest {
    private val memberRepository = FakeMemberRepository()
    private val kakao = FakeOAuthClient()
    private val authService = AuthService(
        listOf(kakao),
        memberRepository,
        FakeRefreshTokenRepository(),
        FakeAccessTokenIssuer(),
        AuthSettings(refreshTokenReuseGrace = Duration.ofSeconds(30)),
        Clock.fixed(NOW, ZoneOffset.UTC),
    )

    @Test
    fun `처음 보는 카카오 계정이면 회원과 로그인 수단을 만든다`() {
        kakao.register("code", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", "user@example.com"))

        val result = authService.login(AuthProvider.KAKAO, "code", REDIRECT_URI)

        assertTrue(result.newMember)
        val member = memberRepository.findById(result.memberId)!!
        assertEquals("나현", member.nickname)
        assertEquals("user@example.com", member.email)
        assertEquals(NOW, member.createdAt)
        assertEquals(result.memberId, memberRepository.findActiveCredential(AuthProvider.KAKAO, "kakao-1")?.memberId)
    }

    @Test
    fun `로그인 요청의 리다이렉트 URI 로 제공자와 인가 코드를 교환한다`() {
        kakao.register("code", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))

        authService.login(AuthProvider.KAKAO, "code", "http://localhost:3000/auth/kakao/callback")

        assertEquals(listOf("http://localhost:3000/auth/kakao/callback"), kakao.redirectUris)
    }

    @Test
    fun `이미 가입한 카카오 계정이면 같은 회원으로 로그인한다`() {
        kakao.register("first", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))
        kakao.register("second", OAuthUser(AuthProvider.KAKAO, "kakao-1", "바뀐 닉네임", null))
        val first = authService.login(AuthProvider.KAKAO, "first", REDIRECT_URI)

        val second = authService.login(AuthProvider.KAKAO, "second", REDIRECT_URI)

        assertFalse(second.newMember)
        assertEquals(first.memberId, second.memberId)
        assertEquals(1, memberRepository.findCredentials(first.memberId).size)
    }

    @Test
    fun `연결을 끊은 카카오 계정으로 로그인하면 새 회원으로 가입한다`() {
        val oldMember = memberRepository.save(Member.create("예전 회원", null, NOW))
        memberRepository.saveCredential(
            MemberCredential.create(oldMember.id!!, AuthProvider.KAKAO, "kakao-1", NOW).copy(revokedAt = NOW),
        )
        kakao.register("code", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))

        val result = authService.login(AuthProvider.KAKAO, "code", REDIRECT_URI)

        assertTrue(result.newMember)
        assertNotEquals(oldMember.id, result.memberId)
    }

    @Test
    fun `카카오 닉네임이 없으면 기본 닉네임으로 가입한다`() {
        kakao.register("code", OAuthUser(AuthProvider.KAKAO, "kakao-1", null, null))

        val result = authService.login(AuthProvider.KAKAO, "code", REDIRECT_URI)

        assertEquals("회원", memberRepository.findById(result.memberId)!!.nickname)
    }

    @Test
    fun `카카오 닉네임이 30자를 넘으면 30자까지만 쓴다`() {
        kakao.register("code", OAuthUser(AuthProvider.KAKAO, "kakao-1", "가".repeat(40), null))

        val result = authService.login(AuthProvider.KAKAO, "code", REDIRECT_URI)

        assertEquals("가".repeat(30), memberRepository.findById(result.memberId)!!.nickname)
    }

    @Test
    fun `카카오가 인가 코드를 거절하면 회원을 만들지 않는다`() {
        val error = assertFailsWith<AppException> { authService.login(AuthProvider.KAKAO, "unknown", REDIRECT_URI) }

        assertEquals(AuthError.AUTH_INVALID_OAUTH_CODE, error.errorCode)
        assertEquals(null, memberRepository.findActiveCredential(AuthProvider.KAKAO, "kakao-1"))
    }

    @Test
    fun `필수 약관에 동의하지 않은 회원은 로그인 결과에 약관 동의가 필요하다고 알린다`() {
        kakao.register("code", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))

        val result = authService.login(AuthProvider.KAKAO, "code", REDIRECT_URI)

        assertTrue(result.termsAgreementRequired)
    }

    @Test
    fun `약관에 동의하면 종류와 현재 버전과 동의 시각을 기록한다`() {
        val memberId = signedUpMemberId()

        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        assertEquals(
            setOf(
                Triple(TermsType.SERVICE, TermsType.SERVICE.currentVersion, NOW),
                Triple(TermsType.PRIVACY, TermsType.PRIVACY.currentVersion, NOW),
            ),
            termsAgreements(memberId).map { Triple(it.type, it.version, it.at) }.toSet(),
        )
        assertTrue(termsAgreements(memberId).all { it.action == TermsAction.AGREED })
        assertEquals(NOW, memberRepository.findById(memberId)!!.updatedAt)
    }

    @Test
    fun `동의를 철회한 필수 약관은 다음 로그인에서 다시 동의해야 하고 다시 동의하면 기록을 더한다`() {
        kakao.register("first", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))
        kakao.register("second", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))
        val memberId = authService.login(AuthProvider.KAKAO, "first", REDIRECT_URI).memberId
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))
        memberRepository.appendTermsAgreements(
            memberId,
            listOf(TermsAgreement(TermsType.SERVICE, TermsType.SERVICE.currentVersion, TermsAction.WITHDRAWN, NOW)),
            NOW,
        )

        val result = authService.login(AuthProvider.KAKAO, "second", REDIRECT_URI)
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        assertTrue(result.termsAgreementRequired)
        assertEquals(
            listOf(TermsAction.AGREED, TermsAction.AGREED, TermsAction.WITHDRAWN, TermsAction.AGREED),
            termsAgreements(memberId).map { it.action },
        )
    }

    @Test
    fun `필수 약관에 모두 동의한 회원은 다음 로그인에서 약관 동의가 필요 없다`() {
        kakao.register("first", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))
        kakao.register("second", OAuthUser(AuthProvider.KAKAO, "kakao-1", "나현", null))
        val memberId = authService.login(AuthProvider.KAKAO, "first", REDIRECT_URI).memberId
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        val result = authService.login(AuthProvider.KAKAO, "second", REDIRECT_URI)

        assertFalse(result.termsAgreementRequired)
    }

    @Test
    fun `동의하지 않은 필수 약관이 빠져 있으면 거절하고 아무것도 기록하지 않는다`() {
        val memberId = signedUpMemberId()

        val error = assertFailsWith<AppException> { authService.agreeToTerms(memberId, setOf(TermsType.SERVICE)) }

        assertEquals(AuthError.AUTH_REQUIRED_TERMS_NOT_AGREED, error.errorCode)
        assertTrue(termsAgreements(memberId).isEmpty())
    }

    @Test
    fun `이미 동의한 약관에 다시 동의해도 한 번만 기록한다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        assertEquals(2, termsAgreements(memberId).size)
    }

    @Test
    fun `회원 행이 없으면 약관 동의를 로그인이 필요하다고 거절한다`() {
        val error = assertFailsWith<AppException> {
            authService.agreeToTerms(999, setOf(TermsType.SERVICE, TermsType.PRIVACY))
        }

        assertEquals(AuthError.AUTH_UNAUTHORIZED, error.errorCode)
    }

    @Test
    fun `필수 약관에 모두 동의한 회원은 외부 AI 전송 검사를 통과한다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        authService.requireExternalAiAllowed(memberId)

        assertTrue(authService.canSendToExternalAi(memberId))
    }

    @Test
    fun `외부 AI 전송 동의를 철회한 회원은 외부 AI 전송 검사에서 403 으로 막는다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY, TermsType.AI_TRANSFER))
        memberRepository.appendTermsAgreements(
            memberId,
            listOf(TermsAgreement(TermsType.AI_TRANSFER, "1", TermsAction.WITHDRAWN, NOW)),
            NOW,
        )

        val error = assertFailsWith<AppException> { authService.requireExternalAiAllowed(memberId) }

        assertEquals(AuthError.AUTH_TERMS_AGREEMENT_REQUIRED, error.errorCode)
        assertFalse(authService.canSendToExternalAi(memberId))
    }

    @Test
    fun `회원 행이 없으면 외부 AI 로 보낼 수 없고 검사는 로그인이 필요하다고 거절한다`() {
        val error = assertFailsWith<AppException> { authService.requireExternalAiAllowed(999) }

        assertEquals(AuthError.AUTH_UNAUTHORIZED, error.errorCode)
        assertFalse(authService.canSendToExternalAi(999))
    }

    @Test
    fun `내 정보는 닉네임 로그인 방식 가린 이메일 가입 시각과 약관 상태를 준다`() {
        kakao.register("me", OAuthUser(AuthProvider.KAKAO, "kakao-me", "나현", "hyeon@kakao.com"))
        val memberId = authService.login(AuthProvider.KAKAO, "me", REDIRECT_URI).memberId

        val info = authService.myInfo(memberId)

        assertEquals(
            MyInfo(
                memberId = memberId,
                nickname = "나현",
                loginProvider = AuthProvider.KAKAO,
                email = "hy****@kakao.com",
                joinedAt = NOW,
                termsAgreementRequired = true,
                aiTransferAgreed = true,
            ),
            info,
        )
    }

    @Test
    fun `외부 AI 전송 동의를 철회하면 내 정보의 aiTransferAgreed 만 거짓이 되고 termsAgreementRequired 는 그대로다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))
        val beforeWithdrawal = authService.myInfo(memberId)

        authService.withdrawTerms(memberId, TermsType.AI_TRANSFER)
        val afterWithdrawal = authService.myInfo(memberId)

        assertTrue(beforeWithdrawal.aiTransferAgreed)
        assertFalse(beforeWithdrawal.termsAgreementRequired)
        assertFalse(afterWithdrawal.aiTransferAgreed)
        assertFalse(afterWithdrawal.termsAgreementRequired)
    }

    @Test
    fun `필수 약관 동의가 남았고 철회하지 않은 회원은 aiTransferAgreed 가 참이고 termsAgreementRequired 도 참이다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))
        memberRepository.appendTermsAgreements(
            memberId,
            listOf(TermsAgreement(TermsType.PRIVACY, "1", TermsAction.WITHDRAWN, NOW)),
            NOW,
        )

        val info = authService.myInfo(memberId)

        assertTrue(info.aiTransferAgreed)
        assertTrue(info.termsAgreementRequired)
        assertFalse(authService.canSendToExternalAi(memberId))
    }

    @Test
    fun `이메일이 없으면 내 정보의 이메일은 null 이다`() {
        val memberId = signedUpMemberId()

        assertNull(authService.myInfo(memberId).email)
    }

    @Test
    fun `이메일 앞부분이 두 글자 이하면 그 글자를 남기고 가린다`() {
        assertEquals("a****@kakao.com", MyInfo.maskEmail("a@kakao.com"))
        assertEquals("ab****@kakao.com", MyInfo.maskEmail("ab@kakao.com"))
    }

    @Test
    fun `회원 행이 없으면 내 정보를 로그인이 필요하다고 거절한다`() {
        val error = assertFailsWith<AppException> { authService.myInfo(999) }

        assertEquals(AuthError.AUTH_UNAUTHORIZED, error.errorCode)
    }

    @Test
    fun `외부 AI 전송 동의를 철회하면 철회 기록을 더하고 외부 AI 로 보낼 수 없다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY, TermsType.AI_TRANSFER))

        authService.withdrawTerms(memberId, TermsType.AI_TRANSFER)

        assertEquals(TermsAction.WITHDRAWN, termsAgreements(memberId).last().action)
        assertFalse(authService.canSendToExternalAi(memberId))
    }

    @Test
    fun `이미 철회한 외부 AI 전송 동의를 다시 철회해도 기록을 더하지 않는다`() {
        val memberId = signedUpMemberId()
        authService.withdrawTerms(memberId, TermsType.AI_TRANSFER)
        val recorded = termsAgreements(memberId).size

        authService.withdrawTerms(memberId, TermsType.AI_TRANSFER)

        assertEquals(recorded, termsAgreements(memberId).size)
    }

    @Test
    fun `외부 AI 전송 동의가 아닌 약관은 철회를 400 으로 거절하고 기록하지 않는다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        val error = assertFailsWith<AppException> { authService.withdrawTerms(memberId, TermsType.SERVICE) }

        assertEquals(CommonError.INVALID_INPUT, error.errorCode)
        assertEquals(2, termsAgreements(memberId).size)
    }

    @Test
    fun `철회한 뒤 약관 동의로 외부 AI 전송에 다시 동의하면 동의 기록을 더하고 다시 보낼 수 있다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))
        authService.withdrawTerms(memberId, TermsType.AI_TRANSFER)

        authService.agreeToTerms(memberId, setOf(TermsType.AI_TRANSFER))

        assertEquals(TermsAction.AGREED, termsAgreements(memberId).last().action)
        assertTrue(authService.canSendToExternalAi(memberId))
    }

    @Test
    fun `약관 동의 상태는 종류마다 상태를 준다`() {
        val memberId = signedUpMemberId()
        authService.agreeToTerms(memberId, setOf(TermsType.SERVICE, TermsType.PRIVACY))

        val statuses = authService.termsAgreementStatuses(memberId)

        assertEquals(listOf(TermsType.SERVICE, TermsType.PRIVACY, TermsType.AI_TRANSFER), statuses.map { it.type })
        assertTrue(statuses.all { it.agreed })
    }

    @Test
    fun `회원 행이 없으면 철회와 약관 동의 상태를 로그인이 필요하다고 거절한다`() {
        val withdraw = assertFailsWith<AppException> { authService.withdrawTerms(999, TermsType.AI_TRANSFER) }
        val statuses = assertFailsWith<AppException> { authService.termsAgreementStatuses(999) }

        assertEquals(AuthError.AUTH_UNAUTHORIZED, withdraw.errorCode)
        assertEquals(AuthError.AUTH_UNAUTHORIZED, statuses.errorCode)
    }

    private fun termsAgreements(memberId: Long): List<TermsAgreement> =
        memberRepository.findById(memberId)!!.termsAgreements

    private fun signedUpMemberId(): Long {
        kakao.register("signup", OAuthUser(AuthProvider.KAKAO, "kakao-signup", "나현", null))
        return authService.login(AuthProvider.KAKAO, "signup", REDIRECT_URI).memberId
    }

    companion object {
        private val NOW = Instant.parse("2026-11-21T03:00:00Z")
        private const val REDIRECT_URI = "https://web.example.com/auth/kakao/callback"
    }
}
