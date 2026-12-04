package com.depromeet.team1.core.member

import com.depromeet.team1.core.common.error.AppException
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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
